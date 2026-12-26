package dev.djabari.growingexpensetracker.ai

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.ChangeOutcome
import dev.djabari.growingexpensetracker.spec.ComponentSpec
import dev.djabari.growingexpensetracker.spec.ComponentType
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.spec.ItemRef
import dev.djabari.growingexpensetracker.spec.Parameter
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AiChatTest {
    private val database = Room
        .inMemoryDatabaseBuilder<AppDatabase>(ApplicationProvider.getApplicationContext<Context>())
        .setDriver(AndroidSQLiteDriver())
        .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val provider = FakeProvider()
    private val interfaces = InterfaceStore(database)
    private val book = Book(budgetPostNames = mapOf(7L to "Very secret budget"), sourceNames = mapOf(3L to "Secret bank"))
    private val basic = layout(ReadyLayout.BASIC)
    private val card = ComponentSpec("life", ComponentType.BUDGET_CARD, budget = ItemRef.AskUser)
    private val withCard = basic.copy(screens = basic.screens.map { if (it.id == "home") it.copy(components = it.components + card) else it })
    private val chat = chat(provider)

    private fun chat(provider: AiProvider) = AiChat(database, interfaces, InterfaceDesigner(provider, basic), { book }, scope)

    @AfterTest
    fun close() {
        scope.cancel()
        database.close()
    }

    private suspend fun until(condition: (ChatState) -> Boolean) = withTimeout(10_000) { chat.state.first(condition) }

    /** Sends [text] and waits for the answer. */
    private suspend fun say(text: String, answer: AiResult): ChatState {
        provider.then(answer)
        val before = chat.state.value.messages.size
        chat.send(text)
        return until { !it.working && it.messages.size > before }
    }

    private suspend fun start() {
        interfaces.load()
        interfaces.save(basic, book)
    }

    @Test
    fun `a change is applied, survives a restart and can be undone`() = runBlocking {
        start()
        val state = say("Add my budget", answer("Added", withCard))
        assertEquals(withCard, interfaces.saved.value!!.spec)
        assertEquals(ChangeOutcome.APPLIED, state.messages.last().outcome)
        assertEquals(1, state.messages.last().changes.size)

        val restarted = chat(provider).apply { load() }
        assertEquals(state.messages, restarted.state.value.messages)
        assertEquals(basic, InterfaceStore(database).run { load(); saved.value!!.previous })

        chat.undo()
        until { it.messages.last().outcome == ChangeOutcome.UNDONE }
        assertEquals(basic, interfaces.saved.value!!.spec)
        assertNull(interfaces.saved.value!!.previous)

        say("Now something else", answer("Ok"))
        assertContains(provider.requests.last().message, "You: Added\n(The user undid this change.)")
    }

    @Test
    fun `what the app can do is shown without asking the AI`() = runBlocking {
        start()
        val failed = AiResult.Failure(AiFailure.OFFLINE)
        provider.then(failed)
        chat.send("Add my budget")
        until { it.failure != null && !it.working }
        val asked = provider.requests.size
        chat.showOverview("What can it do?", "Everything")
        val state = until { it.messages.size == 3 }
        assertEquals(listOf(false, false, true), state.messages.map { it.overview })
        // Trying again would send the wrong question.
        assertNull(state.failure)
        chat.retry()
        // Asked twice in a row, it is still there.
        chat.showOverview("What can it do?", "Everything")
        assertEquals(asked, provider.requests.size)
        assertEquals(state.messages, chat(provider).apply { load() }.state.value.messages)
        assertEquals(state.messages, chat.state.value.messages)

        // The AI only gets the text, not what is in the app.
        say("Thanks", answer("You're welcome"))
        assertContains(provider.requests.last().message, "You: Everything")
        assertFalse("Secret" in provider.requests.last().message)
    }

    @Test
    fun `filled-in transactions wait for the user and are settled once`() = runBlocking {
        start()
        val state = say("Lunch 5 and bus 2", transactions(spoken("5", notes = "lunch"), spoken("2", notes = "bus")))
        val message = state.messages.last()
        assertEquals(listOf(EntryState.OPEN, EntryState.OPEN), message.entries.map { it.state })
        assertEquals(basic, interfaces.saved.value!!.spec)

        chat.settle(message.id, 0, EntryState.SAVED)
        chat.settle(message.id, 1, EntryState.DISMISSED)
        val restarted = chat(provider).apply { load() }
        assertEquals(chat.state.value.messages, restarted.state.value.messages)
        assertEquals(listOf(EntryState.SAVED, EntryState.DISMISSED), restarted.state.value.messages.last().entries.map { it.state })

        say("Thanks", answer("You're welcome"))
        assertContains(provider.requests.last().message, "You filled in 2. The user saved 1 and dismissed 1.")
    }

    @Test
    fun `picking an item keeps the undo step`() = runBlocking {
        start()
        say("Add my budget", answer("Added", withCard))
        interfaces.pick("life", Parameter.BUDGET, ItemRef.Item(Entity.BUDGET, 7), book)
        assertContains(interfaces.saved.value!!.spec!!.toJson(), "budget_7")
        assertEquals(basic, interfaces.saved.value!!.previous)
    }

    @Test
    fun `a removal waits for a yes`() = runBlocking {
        start()
        interfaces.save(withCard, book)
        provider.then(answer("Removed", basic), answer("Removed again", basic))
        chat.send("Remove the card")
        until { it.proposal != null && !it.working }
        assertEquals(withCard, interfaces.saved.value!!.spec)
        chat.send("Ignored while waiting")
        chat.declineProposal()
        until { it.messages.last().outcome == ChangeOutcome.DECLINED }
        assertEquals(withCard, interfaces.saved.value!!.spec)
        assertEquals(2, chat.state.value.messages.size)

        chat.send("Yes, remove it")
        until { it.proposal != null && !it.working }
        chat.acceptProposal()
        until { it.messages.last().outcome == ChangeOutcome.APPLIED }
        assertEquals(basic, interfaces.saved.value!!.spec)
        assertContains(provider.requests.last().message, "The user declined this change")
    }

    @Test
    fun `after a failure the message is kept and can be sent again`() = runBlocking {
        start()
        provider.then(AiResult.Failure(AiFailure.OFFLINE), answer("Hello"))
        chat.send("Hi")
        until { it.failure == AiFailure.OFFLINE && !it.working }
        assertEquals(listOf("Hi"), chat.state.value.messages.map { it.text })
        chat.retry()
        val state = until { !it.working && it.messages.size == 2 }
        assertEquals(listOf("Hi", "Hello"), state.messages.map { it.text })
        assertNull(state.failure)
        assertEquals(basic, interfaces.saved.value!!.spec)
    }

    @Test
    fun `cancelling keeps the interface and allows a new message`() = runBlocking {
        start()
        val started = CompletableDeferred<Unit>()
        val slow = object : AiProvider {
            override suspend fun generate(request: AiRequest): AiResult {
                started.complete(Unit)
                return CompletableDeferred<AiResult>().await()
            }
        }
        val slowChat = chat(slow)
        slowChat.send("Hi")
        started.await()
        slowChat.cancel()
        withTimeout(5_000) { slowChat.state.first { !it.working } }
        assertNull(slowChat.state.value.failure)
        assertEquals(basic, interfaces.saved.value!!.spec)
    }

    @Test
    fun `names of the user's items are never sent`() = runBlocking {
        start()
        say("Add my budget", answer("Added", withCard))
        interfaces.pick("life", Parameter.BUDGET, ItemRef.Item(Entity.BUDGET, 7), book)
        say("Anything else?", answer("No"))
        provider.requests.forEach {
            val sent = it.instructions + it.message + it.responseSchema
            assertFalse("ecret" in sent)
        }
        assertContains(provider.requests.last().message, "budget_7")
    }

    @Test
    fun `deleting the conversation keeps the interface`() = runBlocking {
        start()
        say("Add my budget", answer("Added", withCard))
        chat.deleteConversation()
        until { it.messages.isEmpty() }
        assertEquals(emptyList(), database.chatDao().messages())
        assertEquals(withCard, interfaces.saved.value!!.spec)
    }
}
