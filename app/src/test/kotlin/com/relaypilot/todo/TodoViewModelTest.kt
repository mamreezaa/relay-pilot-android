package com.relaypilot.todo

import java.io.IOException
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.json.JSONException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TodoViewModelTest {
    private val main = StandardTestDispatcher()

    @Before
    fun setMain() = Dispatchers.setMain(main)

    @After
    fun resetMain() = Dispatchers.resetMain()

    @Test
    fun `AC4 the tasks are loaded once at launch`() {
        val todos = listOf(Todo(1, "Buy milk", done = false))
        val answer = CompletableDeferred<List<Todo>>()
        var calls = 0
        val model = TodoViewModel {
            calls++
            answer.await()
        }
        main.scheduler.advanceUntilIdle()
        assertEquals(ListState.Loading, model.list)

        answer.complete(todos)
        main.scheduler.advanceUntilIdle()
        assertEquals(ListState.Loaded(todos), model.list)
        assertEquals(1, calls)
    }

    @Test
    fun `a failed load is not a crash`() {
        assertEquals(ListState.Failed, listAfter(IOException("no connection")))
        assertEquals(ListState.Failed, listAfter(JSONException("unreadable")))
    }

    @Test
    fun `a cancelled load is not a failed one`() =
        assertEquals(ListState.Loading, listAfter(CancellationException("the screen is gone")))

    private fun listAfter(failure: Exception): ListState {
        val model = TodoViewModel { throw failure }
        main.scheduler.advanceUntilIdle()
        return model.list
    }
}
