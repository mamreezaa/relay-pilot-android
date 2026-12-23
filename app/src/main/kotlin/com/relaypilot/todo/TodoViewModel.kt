package com.relaypilot.todo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

sealed interface ListState {
    data object Loading : ListState
    data class Loaded(val todos: List<Todo>) : ListState
    data object Failed : ListState
}

const val CANT_REACH = "Can't reach the server"

class TodoViewModel(
    private val loadTodos: suspend () -> List<Todo>,
    private val addTodo: suspend (String) -> Todo,
) : ViewModel() {
    var list: ListState by mutableStateOf(ListState.Loading)
        private set

    /** The text in the field for a new task. */
    var draft by mutableStateOf(TextFieldValue())
        private set

    /** Why the last add failed. */
    var message: String? by mutableStateOf(null)
        private set

    /** A task was added, and the list hasn't scrolled to it yet. */
    var scrollToEnd by mutableStateOf(false)
        private set

    private var loading: Job? = null
    private var saving: Job? = null
    private val isSaving get() = saving?.isActive == true

    init {
        load()
    }

    fun edit(new: TextFieldValue) {
        if (isSaving) return
        // One space for each character, so that the cursor stays right.
        val text = new.text.replace('\r', ' ').replace('\n', ' ')
        if (text != draft.text) message = null
        draft = new.copy(text = text)
    }

    fun add() {
        val title = draft.text.trim()
        if (title.isEmpty() || isSaving) return
        // A load that ends during the save may or may not hold the new task, so the state before it counts.
        val before = list
        saving = viewModelScope.launch {
            try {
                val todo = addTodo(title)
                draft = TextFieldValue()
                message = null
                scrollToEnd = true
                if (before is ListState.Loaded) list = ListState.Loaded(before.todos + todo) else load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: TitleRefused) {
                message = e.message
            } catch (_: Exception) {
                message = CANT_REACH
            }
        }
    }

    fun retry() {
        if (list == ListState.Failed) load()
    }

    fun scrolledToEnd() {
        scrollToEnd = false
    }

    private fun load() {
        loading?.cancel()
        list = ListState.Loading
        loading = viewModelScope.launch {
            list = try {
                ListState.Loaded(loadTodos())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A request that was cancelled can still fail later. That must not replace the newer list.
                ensureActive()
                ListState.Failed
            }
        }
    }
}
