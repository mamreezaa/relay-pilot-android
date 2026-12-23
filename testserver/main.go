// Testserver runs fresh copies of the to-do server for the emulator tests. An app on the emulator can't start a
// process on the computer, so it asks this helper to, on the device's port 18091. `adb reverse` connects the ports.
package main

import (
	"bytes"
	"context"
	"errors"
	"flag"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/http/httputil"
	"net/url"
	"os"
	"os/exec"
	"os/signal"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
	"syscall"
	"time"
)

const controlPort = "18091"

func main() {
	backend := flag.String("backend", "", "folder of relay-pilot-backend")
	adb := flag.String("adb", "adb", "path of adb")
	flag.Parse()

	// When Gradle dies, a write to its closed pipe must not end the helper before it has cleaned up.
	signal.Ignore(syscall.SIGPIPE)
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	go func() {
		io.Copy(io.Discard, os.Stdin)
		stop()
	}()
	if err := run(ctx, *backend, *adb); err != nil {
		fmt.Fprintln(os.Stderr, err)
		os.Exit(1)
	}
}

// run answers the tests' requests until ctx ends, then leaves the device's ports as they were.
func run(ctx context.Context, backend, adb string) (err error) {
	if _, err := os.Stat(filepath.Join(backend, "go.mod")); err != nil {
		return fmt.Errorf("the to-do server isn't in %s: set the Gradle property backendDir to the folder of "+
			"relay-pilot-backend, for example -PbackendDir=../relay-pilot-backend", backend)
	}
	h := &helper{ctx: ctx, adb: adb, before: map[string]string{}, servers: map[string]*server{}}
	list, err := h.reverse("--list")
	if err != nil {
		return err
	}
	for line := range strings.Lines(list) {
		if f := strings.Fields(line); len(f) == 3 { // transport, device side, computer side
			h.before[f[1]] = f[2]
		}
	}

	tmp, err := os.MkdirTemp("", "testserver-")
	if err != nil {
		return err
	}
	defer os.RemoveAll(tmp)
	h.binary = filepath.Join(tmp, "server")
	// Without -buildvcs=false, go runs git there, which may write to the backend's .git folder.
	build := exec.CommandContext(ctx, "go", "build", "-buildvcs=false", "-o", h.binary, ".")
	build.Dir = backend
	if out, err := build.CombinedOutput(); err != nil {
		return fmt.Errorf("can't build the server in %s: %w\n%s", backend, err, out)
	}

	mux := http.NewServeMux()
	mux.HandleFunc("POST /start", h.answer(h.start))
	mux.HandleFunc("POST /stop", h.answer(h.stop))
	mux.HandleFunc("GET /count", h.answer(h.count))
	mux.HandleFunc("POST /reset", h.answer(h.reset))
	_, port, err := serve(mux)
	if err != nil {
		return err
	}
	if _, err := h.reverse("tcp:"+controlPort, port); err != nil {
		return err
	}
	fmt.Println("ready")
	<-ctx.Done()
	h.mu.Lock() // for good, so that no request starts a server after this
	_, err = h.reset(nil)
	return errors.Join(err, h.unmap(controlPort))
}

type helper struct {
	ctx         context.Context
	adb, binary string
	before      map[string]string // the device's `adb reverse` entries from before this run

	mu      sync.Mutex
	servers map[string]*server // by device port
}

func (h *helper) answer(do func(*http.Request) (string, error)) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		h.mu.Lock()
		defer h.mu.Unlock()
		text, err := do(r)
		if err != nil {
			http.Error(w, err.Error(), http.StatusInternalServerError)
			return
		}
		io.WriteString(w, text)
	}
}

func (h *helper) start(r *http.Request) (string, error) {
	devicePort := r.FormValue("port")
	if err := h.end(devicePort); err != nil {
		return "", err
	}
	s, err := launch(h.ctx, h.binary)
	for try := 1; err != nil; try++ {
		// Only a lost port is worth another try, which gets a new one. It fails at once, so the tries don't add up
		// to more than the tests wait for.
		if !errors.Is(err, errPortTaken) || try == 10 {
			return "", fmt.Errorf("try %d: %w", try, err)
		}
		s, err = launch(h.ctx, h.binary)
	}
	target := "tcp:" + s.port
	special := r.FormValue("slow") + r.FormValue("silent") + r.FormValue("faked")
	if special != "" || r.FormValue("count") == "true" {
		var handler http.Handler
		if handler, err = s.counting(r.Form); err == nil {
			s.proxy, target, err = serve(handler)
		}
	}
	if err == nil {
		_, err = h.reverse("tcp:"+devicePort, target)
	}
	if err != nil {
		s.kill()
		return "", err
	}
	h.servers[devicePort] = s
	return fmt.Sprintf(`{"port":%s}`, s.port), nil
}

// stop ends the server but keeps the device's port, as when a person stops their server.
func (h *helper) stop(r *http.Request) (string, error) {
	s := h.servers[r.FormValue("port")]
	if s == nil {
		return "", fmt.Errorf("no server on device port %s", r.FormValue("port"))
	}
	s.kill()
	return "", nil
}

func (h *helper) count(r *http.Request) (string, error) {
	s := h.servers[r.FormValue("port")]
	if s == nil || s.proxy == nil {
		return "", fmt.Errorf("no server that counts on device port %s", r.FormValue("port"))
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	return fmt.Sprint(s.counts[r.FormValue("request")]), nil
}

func (h *helper) reset(*http.Request) (string, error) {
	var errs []error
	for port := range h.servers {
		errs = append(errs, h.end(port))
	}
	return "", errors.Join(errs...)
}

func (h *helper) end(devicePort string) error {
	s := h.servers[devicePort]
	if s == nil {
		return nil
	}
	delete(h.servers, devicePort)
	s.kill()
	return h.unmap(devicePort)
}

// unmap puts back the port's entry from before this run, or removes it when there was none.
func (h *helper) unmap(devicePort string) error {
	args := []string{"--remove", "tcp:" + devicePort}
	if target, ok := h.before["tcp:"+devicePort]; ok {
		args = []string{"tcp:" + devicePort, target}
	}
	_, err := h.reverse(args...)
	return err
}

// reverse runs `adb reverse` on the device that ANDROID_SERIAL names, or on the only one.
func (h *helper) reverse(args ...string) (string, error) {
	// Not h.ctx: the clean-up needs adb after that has ended.
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	out, err := exec.CommandContext(ctx, h.adb, append([]string{"reverse"}, args...)...).CombinedOutput()
	if err != nil {
		if bytes.Contains(out, []byte("more than one device")) {
			out = append(out, "Set ANDROID_SERIAL to the one to test on; `adb devices` lists them."...)
		}
		return "", fmt.Errorf("adb reverse %s: %w\n%s", strings.Join(args, " "), err, out)
	}
	return string(out), nil
}

// A server is one running copy of the to-do server.
type server struct {
	port   string
	cmd    *exec.Cmd
	exited chan struct{}

	proxy  *http.Server // nil when it doesn't count
	mu     sync.Mutex
	counts map[string]int // by method and path, such as "GET /todos"
}

var errPortTaken = errors.New("another process took the free port first")

// launch starts a server on a free port. The server takes only a port's number, so another process can take the port
// just before the server does; the error is then errPortTaken.
func launch(ctx context.Context, binary string) (*server, error) {
	free, err := net.Listen("tcp", ":0")
	if err != nil {
		return nil, err
	}
	free.Close()
	s := &server{port: portOf(free), cmd: exec.CommandContext(ctx, binary), exited: make(chan struct{})}
	var out bytes.Buffer
	s.cmd.Stdout, s.cmd.Stderr = &out, &out
	s.cmd.Env = append(os.Environ(), "PORT="+s.port)
	if err := s.cmd.Start(); err != nil {
		return nil, err
	}
	go func() {
		s.cmd.Wait()
		close(s.exited)
	}()

	timeout := time.After(5 * time.Second)
	for answered := false; ; {
		select {
		case <-s.exited:
			err := fmt.Errorf("the server ended instead of listening on port %s:\n%s", s.port, &out)
			if strings.Contains(out.String(), syscall.EADDRINUSE.Error()) {
				err = fmt.Errorf("%w: %w", errPortTaken, err)
			}
			return nil, err
		case <-timeout:
			s.kill()
			return nil, fmt.Errorf("the server didn't answer on port %s within 5 seconds:\n%s", s.port, &out)
		case <-time.After(50 * time.Millisecond):
			// The first answer could come from another process that took the port, while this server ends
			// because of that. So an answer counts only when this server still runs one round later.
			if answered {
				return s, nil
			}
			answered = s.isEmpty()
		}
	}
}

func (s *server) isEmpty() bool {
	client := http.Client{Timeout: time.Second, Transport: &http.Transport{DisableKeepAlives: true}}
	res, err := client.Get("http://127.0.0.1:" + s.port + "/todos")
	if err != nil {
		return false
	}
	defer res.Body.Close()
	body, err := io.ReadAll(res.Body)
	return err == nil && string(body) == "[]"
}

// counting counts every request and passes it on to the server, the slow one ("GET /todos") only after 3 seconds.
// The silent one never gets an answer, and the faked one gets the status and body from options.
func (s *server) counting(options url.Values) (http.Handler, error) {
	s.counts = map[string]int{}
	status, err := strconv.Atoi(options.Get("status"))
	if err != nil && options.Has("faked") {
		return nil, fmt.Errorf("the faked answer's status: %w", err)
	}
	forward := httputil.NewSingleHostReverseProxy(&url.URL{Scheme: "http", Host: "127.0.0.1:" + s.port})
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		request := r.Method + " " + r.URL.Path
		s.mu.Lock()
		s.counts[request]++
		s.mu.Unlock()
		switch request {
		case options.Get("slow"):
			select {
			case <-time.After(3 * time.Second):
			case <-s.exited: // the next server may get the same port, and this request isn't for that one
				http.Error(w, "the server has ended", http.StatusBadGateway)
				return
			}
		case options.Get("silent"):
			io.Copy(io.Discard, r.Body) // only after the body does the context end when the client goes away
			select {
			case <-r.Context().Done():
			case <-s.exited:
			}
			return
		case options.Get("faked"):
			w.WriteHeader(status)
			io.WriteString(w, options.Get("body"))
			return
		}
		forward.ServeHTTP(w, r)
	}), nil
}

func (s *server) kill() {
	if s.proxy != nil {
		s.proxy.Close()
	}
	s.cmd.Process.Kill()
	<-s.exited
}

// serve runs handler on a free port and returns that as an `adb reverse` target.
func serve(handler http.Handler) (*http.Server, string, error) {
	l, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return nil, "", err
	}
	s := &http.Server{Handler: handler}
	go s.Serve(l)
	return s, "tcp:" + portOf(l), nil
}

func portOf(l net.Listener) string {
	return fmt.Sprint(l.Addr().(*net.TCPAddr).Port)
}
