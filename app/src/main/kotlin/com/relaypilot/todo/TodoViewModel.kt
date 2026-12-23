package com.relaypilot.todo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

sealed interface ListState {
    data object Loading : ListState
    data class Loaded(val todos: List<Todo>) : ListState
    data object Failed : ListState
}

class TodoViewModel(loadTodos: suspend () -> List<Todo>) : ViewModel() {
    var list: ListState by mutableStateOf(ListState.Loading)
        private set

    init {
        viewModelScope.launch {
            list = try {
                ListState.Loaded(loadTodos())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ListState.Failed
            }
        }
    }
}
