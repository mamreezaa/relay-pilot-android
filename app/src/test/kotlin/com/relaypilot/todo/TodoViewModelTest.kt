package com.relaypilot.todo

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import java.io.IOException
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TodoViewModelTest {
    private val main = StandardTestDispatcher()
    private val buyMilk = Todo(1, "Buy milk", done = false)
    private val oatMilk = Todo(2, "Oat milk", done = false)

    @Before
    fun setMain() = Dispatchers.setMain(main)

    @After
    fun resetMain() = Dispatchers.resetMain()

    @Test
    fun `AC4 the tasks are loaded once at launch`() {
        val todos = listOf(buyMilk)
        val answer = CompletableDeferred<List<Todo>>()
        var calls = 0
        val model = model(load = {
            calls++
            answer.await()
        })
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

    @Test
    fun `AC12 an added task is the last one and the field is empty`() {
        val model = loadedModel { oatMilk }
        model.addAndWait("Oat milk")
        assertEquals(ListState.Loaded(listOf(buyMilk, oatMilk)), model.list)
        assertEquals(TextFieldValue(), model.draft)
        assertNull(model.message)
    }

    @Test
    fun `AC14 spaces around the title are removed`() {
        val titles = mutableListOf<String>()
        val model = loadedModel {
            titles += it
            oatMilk
        }
        model.addAndWait("  Oat milk  ")
        assertEquals(listOf("Oat milk"), titles)
    }

    @Test
    fun `AC15 an empty title does nothing`() {
        var calls = 0
        val model = loadedModel {
            calls++
            oatMilk
        }
        for (text in listOf("", "   ")) {
            model.addAndWait(text)
            assertEquals(0, calls)
            assertNull(model.message)
            assertEquals(ListState.Loaded(listOf(buyMilk)), model.list)
            assertEquals(TextFieldValue(text), model.draft)
        }
    }

    @Test
    fun `AC16 repeated adds save once and the task shows after the answer`() {
        val answer = CompletableDeferred<Todo>()
        var calls = 0
        val model = loadedModel {
            calls++
            answer.await()
        }
        model.edit(TextFieldValue("Oat milk"))
        repeat(3) {
            model.add()
            main.scheduler.advanceUntilIdle()
        }
        model.edit(TextFieldValue("Eggs"))
        assertEquals(TextFieldValue("Oat milk"), model.draft)
        assertEquals(ListState.Loaded(listOf(buyMilk)), model.list)

        answer.complete(oatMilk)
        main.scheduler.advanceUntilIdle()
        assertEquals(ListState.Loaded(listOf(buyMilk, oatMilk)), model.list)
        assertEquals(1, calls)
    }

    @Test
    fun `AC17 a refused title keeps the text and the list`() {
        val model = loadedModel { throw TitleRefused("title must be 1-200 characters") }
        val title = "a".repeat(201)
        model.addAndWait(title)
        assertEquals("title must be 1-200 characters", model.message)
        assertEquals(TextFieldValue(title), model.draft)
        assertEquals(ListState.Loaded(listOf(buyMilk)), model.list)
    }

    @Test
    fun `AC18 the message goes when the text changes`() {
        val model = loadedModel { throw TitleRefused("title must be 1-200 characters") }
        model.addAndWait("a".repeat(201))

        model.edit(model.draft.copy(selection = TextRange(0)))
        assertEquals("title must be 1-200 characters", model.message)

        model.edit(TextFieldValue("a".repeat(200)))
        assertNull(model.message)
    }

    @Test
    fun `AC18 the message goes when the same text is added after all`() {
        var failure: Exception? = TitleRefused("title must be 1-200 characters")
        val model = loadedModel {
            failure?.let { throw it }
            oatMilk
        }
        model.addAndWait("Oat milk")
        assertEquals("title must be 1-200 characters", model.message)

        failure = null
        model.add()
        main.scheduler.advanceUntilIdle()
        assertNull(model.message)
    }

    @Test
    fun `a failed add says so and can be repeated`() {
        var calls = 0
        val model = loadedModel {
            calls++
            throw IOException("no connection")
        }
        model.addAndWait("Oat milk")
        assertEquals(CANT_REACH, model.message)
        assertEquals(TextFieldValue("Oat milk"), model.draft)
        assertEquals(ListState.Loaded(listOf(buyMilk)), model.list)

        model.add()
        main.scheduler.advanceUntilIdle()
        assertEquals(2, calls)
    }

    @Test
    fun `a cancelled add is not a failed one and can be repeated`() {
        var calls = 0
        val model = loadedModel {
            calls++
            throw CancellationException("cancelled")
        }
        model.addAndWait("Oat milk")
        assertNull(model.message)

        model.add()
        main.scheduler.advanceUntilIdle()
        assertEquals(2, calls)
    }

    @Test
    fun `a task added during the first load loads the whole list again`() {
        val answers = List(2) { CompletableDeferred<List<Todo>>() }
        var loads = 0
        val model = model(load = { answers[loads++].await() }, add = { oatMilk })
        model.addAndWait("Oat milk")
        assertEquals(TextFieldValue(), model.draft)
        assertEquals(2, loads)

        answers[0].complete(listOf(buyMilk))
        main.scheduler.advanceUntilIdle()
        assertEquals(ListState.Loading, model.list)

        answers[1].complete(listOf(buyMilk, oatMilk))
        main.scheduler.advanceUntilIdle()
        assertEquals(ListState.Loaded(listOf(buyMilk, oatMilk)), model.list)
        assertTrue(model.scrollToEnd)
    }

    @Test
    fun `a cancelled load that fails later keeps the reloaded list`() {
        val firstLoad = CompletableDeferred<List<Todo>>()
        var loads = 0
        val model = model(
            load = {
                // Like the real request, the first load doesn't notice that it is cancelled.
                if (loads++ == 0) withContext(NonCancellable) { firstLoad.await() } else listOf(buyMilk, oatMilk)
            },
            add = { oatMilk },
        )
        main.scheduler.advanceUntilIdle()
        model.addAndWait("Oat milk")
        assertEquals(ListState.Loaded(listOf(buyMilk, oatMilk)), model.list)

        firstLoad.completeExceptionally(IOException("connection reset"))
        main.scheduler.advanceUntilIdle()
        assertEquals(ListState.Loaded(listOf(buyMilk, oatMilk)), model.list)
        assertEquals(2, loads)
    }

    @Test
    fun `a task shows once when the first load ends while it is saved`() {
        // The first load may or may not hold the new task.
        for (first in listOf(listOf(buyMilk), listOf(buyMilk, oatMilk))) {
            val firstLoad = CompletableDeferred<List<Todo>>()
            val saved = CompletableDeferred<Todo>()
            var loads = 0
            val model = model(
                load = { if (loads++ == 0) firstLoad.await() else listOf(buyMilk, oatMilk) },
                add = { saved.await() },
            )
            model.addAndWait("Oat milk")
            firstLoad.complete(first)
            main.scheduler.advanceUntilIdle()
            assertEquals(ListState.Loaded(first), model.list)

            saved.complete(oatMilk)
            main.scheduler.advanceUntilIdle()
            assertEquals(ListState.Loaded(listOf(buyMilk, oatMilk)), model.list)
            assertEquals(2, loads)
        }
    }

    @Test
    fun `AC20 Try again shows the spinner and then the tasks`() {
        val answer = CompletableDeferred<List<Todo>>()
        var loads = 0
        val model = model(
            load = { if (loads++ == 0) throw IOException("no connection") else answer.await() },
            add = { throw IOException("no connection") },
        )
        main.scheduler.advanceUntilIdle()
        model.addAndWait("Oat milk")
        fun assertOnlyTheListIs(expected: ListState) {
            assertEquals(expected, model.list)
            assertEquals(CANT_REACH, model.message)
            assertEquals(TextFieldValue("Oat milk"), model.draft)
        }
        assertOnlyTheListIs(ListState.Failed)

        model.retry()
        assertOnlyTheListIs(ListState.Loading)
        main.scheduler.advanceUntilIdle()
        assertOnlyTheListIs(ListState.Loading)

        answer.complete(listOf(buyMilk))
        main.scheduler.advanceUntilIdle()
        assertOnlyTheListIs(ListState.Loaded(listOf(buyMilk)))
    }

    @Test
    fun `AC21 Try again can fail and be repeated`() {
        var loads = 0
        val model = model(load = { if (++loads < 3) throw IOException("no connection") else listOf(buyMilk) })
        main.scheduler.advanceUntilIdle()

        model.retry()
        main.scheduler.advanceUntilIdle()
        assertEquals(ListState.Failed, model.list)
        assertEquals(2, loads)

        model.retry()
        main.scheduler.advanceUntilIdle()
        assertEquals(ListState.Loaded(listOf(buyMilk)), model.list)
    }

    @Test
    fun `Try again does nothing while the tasks load or show`() {
        val answer = CompletableDeferred<List<Todo>>()
        var loads = 0
        val model = model(load = {
            loads++
            answer.await()
        })
        main.scheduler.advanceUntilIdle()
        model.retry()
        main.scheduler.advanceUntilIdle()
        assertEquals(1, loads)

        answer.complete(listOf(buyMilk))
        main.scheduler.advanceUntilIdle()
        model.retry()
        main.scheduler.advanceUntilIdle()
        assertEquals(ListState.Loaded(listOf(buyMilk)), model.list)
        assertEquals(1, loads)
    }

    @Test
    fun `a task shows once when Try again runs while it is saved`() {
        // The load of Try again may or may not hold the new task.
        for (second in listOf(listOf(buyMilk), listOf(buyMilk, oatMilk))) {
            val saved = CompletableDeferred<Todo>()
            var loads = 0
            val model = model(
                load = {
                    when (++loads) {
                        1 -> throw IOException("no connection")
                        2 -> second
                        else -> listOf(buyMilk, oatMilk)
                    }
                },
                add = { saved.await() },
            )
            main.scheduler.advanceUntilIdle()
            model.addAndWait("Oat milk")
            model.retry()
            main.scheduler.advanceUntilIdle()
            assertEquals(ListState.Loaded(second), model.list)

            saved.complete(oatMilk)
            main.scheduler.advanceUntilIdle()
            assertEquals(ListState.Loaded(listOf(buyMilk, oatMilk)), model.list)
            assertEquals(3, loads)
        }
    }

    @Test
    fun `AC23 a task added after a failed load brings up the whole list`() {
        var loads = 0
        val model = model(
            load = { if (++loads == 1) throw IOException("no connection") else listOf(buyMilk, oatMilk) },
            add = { oatMilk },
        )
        main.scheduler.advanceUntilIdle()
        model.addAndWait("Oat milk")
        assertEquals(ListState.Loaded(listOf(buyMilk, oatMilk)), model.list)
        assertEquals(TextFieldValue(), model.draft)
        assertNull(model.message)
        assertEquals(2, loads)
    }

    @Test
    fun `AC24 when the load after an add fails the field is empty`() {
        var loads = 0
        val model = model(
            load = {
                loads++
                throw IOException("no connection")
            },
            add = { oatMilk },
        )
        main.scheduler.advanceUntilIdle()
        model.addAndWait("Oat milk")
        assertEquals(ListState.Failed, model.list)
        assertEquals(TextFieldValue(), model.draft)
        assertNull(model.message)
        assertEquals(2, loads)
    }

    @Test
    fun `AC34 the list scrolls to the end once per added task`() {
        var failure: Exception? = null
        val model = loadedModel {
            failure?.let { throw it }
            oatMilk
        }
        assertFalse(model.scrollToEnd)

        model.addAndWait("Oat milk")
        assertTrue(model.scrollToEnd)

        model.scrolledToEnd()
        assertFalse(model.scrollToEnd)

        failure = TitleRefused("title must be 1-200 characters")
        model.addAndWait("a".repeat(201))
        assertFalse(model.scrollToEnd)
    }

    @Test
    fun `a pasted line break becomes a space`() {
        val model = loadedModel { oatMilk }
        model.edit(TextFieldValue("Oat\r\nmilk\nEggs", TextRange(9)))
        assertEquals(TextFieldValue("Oat  milk Eggs", TextRange(9)), model.draft)
    }

    private fun model(
        load: suspend () -> List<Todo>,
        add: suspend (String) -> Todo = { throw AssertionError("nothing is added here") },
    ) = TodoViewModel(load, add)

    private fun listAfter(failure: Exception): ListState {
        val model = model(load = { throw failure })
        main.scheduler.advanceUntilIdle()
        return model.list
    }

    private fun loadedModel(add: suspend (String) -> Todo): TodoViewModel {
        val model = model(load = { listOf(buyMilk) }, add = add)
        main.scheduler.advanceUntilIdle()
        return model
    }

    private fun TodoViewModel.addAndWait(text: String) {
        edit(TextFieldValue(text))
        add()
        main.scheduler.advanceUntilIdle()
    }
}
