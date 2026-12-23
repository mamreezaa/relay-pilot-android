#!/usr/bin/env bash
# Runs the README's two emulator test commands on each given emulator, one after another, and keeps the
# pictures and results of each Android version in build/emulator-tests/android-<version>/, those of the first
# command (the build with another address) in other-address/ there.
# Arguments that start with - go to Gradle. Ends with 1 if a version failed.
set -euo pipefail
trap 'exit 130' INT # Ctrl-C ends the script too, not only the Gradle run

cd "$(dirname "${BASH_SOURCE[0]}")/.."
pictures=app/build/outputs/connected_android_test_additional_output
results=app/build/outputs/androidTest-results/connected
only_other_address=com.relaypilot.todo.ServerTest#testAC2AppUsesTheAddressItWasBuiltWith

emulators=()
gradle=(./gradlew connectedDebugAndroidTest)
for argument in "$@"; do
    case "$argument" in
        -*) gradle+=("$argument") ;;
        *) emulators+=("$argument") ;;
    esac
done
if [ "${#emulators[@]}" -eq 0 ]; then
    echo "Usage: ci/emulator-tests.sh <serial>... [-P...]   (\`adb devices\` lists the serials)" >&2
    exit 2
fi

# run_tests <folder> [-P...]: one command, its pictures and results go to the folder, also when it fails.
# The old output goes first: a run that ends early must not pass on another run's pictures.
run_tests() {
    local to=$1
    shift
    rm -rf "$pictures" "$results"
    ANDROID_SERIAL="$serial" "${gradle[@]}" "$@" || result=failed
    mkdir -p "$to"
    keep "$pictures" "$to/pictures" 'qa-*.png'
    keep "$results" "$to/results" 'TEST-*.xml'
}

# keep <from> <to> <name>: Gradle makes its folders before the tests, so a copy without such a file is a failure.
keep() {
    if ! cp -R "$1" "$2" || [ -z "$(find "$2" -name "$3")" ]; then
        summary+="$2: no $3"$'\n'
        result=failed
    fi
}

exit_code=0
summary=""
versions=" "
for serial in "${emulators[@]}"; do
    version=$(adb -s "$serial" shell getprop ro.build.version.release) || version=""
    if [ -z "$version" ]; then
        summary+="$serial: failed, adb can't reach it"$'\n'
        exit_code=1
        continue
    fi
    if [[ "$versions" == *" $version "* ]]; then
        summary+="Android $version ($serial): failed, another emulator has this version"$'\n'
        exit_code=1
        continue
    fi
    versions+="$version "

    folder=build/emulator-tests/android-$version
    rm -rf "$folder"
    result=passed
    run_tests "$folder/other-address" -PserverUrl=http://localhost:9000 \
        "-Pandroid.testInstrumentationRunnerArguments.class=$only_other_address"
    run_tests "$folder"
    [ "$result" = passed ] || exit_code=1
    summary+="Android $version ($serial): $result, $folder"$'\n'
done

printf '\n%s' "$summary"
exit "$exit_code"
