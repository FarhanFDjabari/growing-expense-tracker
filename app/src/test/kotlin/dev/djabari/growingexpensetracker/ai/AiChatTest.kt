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
import kotlin.test.assertTrue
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
    private val desk = FakeDesk(AppSetting.SHAKE to "off", AppSetting.DECIMALS to "2", AppSetting.DRIVE_BACKUP to "off", AppSetting.GEMINI_NANO to "on")
    private val chat = chat(provider)

    private fun chat(provider: AiProvider) = AiChat(database, interfaces, InterfaceDesigner(provider, basic), { book }, scope, desk)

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

        chat.undo(chat.state.value.messages.last { it.changesInterface })
        until { it.messages.last().outcome == ChangeOutcome.UNDONE }
        assertEquals(basic, interfaces.saved.value!!.spec)
        assertNull(interfaces.saved.value!!.previous)

        say("Now something else", answer("Ok"))
        assertContains(provider.requests.last().message, "You: Added\n(The user undid this change.)")
    }

    private fun ChatState.results() = messages.last().settings.map { "${it.setting} ${it.value} ${it.result}" }

    @Test
    fun `a setting is changed, survives a restart and can be undone`() = runBlocking {
        start()
        val state = say("Shake to add, and no decimals", settings("Done", "shake on", "decimals 0", "gemini_nano on"))
        assertEquals(listOf("SHAKE on DONE", "DECIMALS 0 DONE", "GEMINI_NANO on SAME"), state.results())
        assertEquals(basic, interfaces.saved.value!!.spec)
        assertEquals(state.messages, chat(provider).apply { load() }.state.value.messages)

        chat.undo(state.messages.last())
        until { it.messages.last().outcome == ChangeOutcome.UNDONE }
        assertEquals(listOf("SHAKE on", "DECIMALS 0", "DECIMALS 2", "SHAKE off"), desk.written)
        // Once is enough.
        chat.undo(chat.state.value.messages.last())
        say("Ok", answer("Ok"))
        assertEquals(4, desk.written.size)
        assertContains(provider.requests.last().message, "You: Done\n(The user undid this change.)")
    }

    @Test
    fun `what needs the user is left to them`() = runBlocking {
        start()
        val state = say("Back up to Drive every week", settings("You can turn it on below", "drive_backup on", "drive_backup_every week"))
        // Without a backup there is no "every week" yet. Turning it on comes first.
        assertEquals(listOf("DRIVE_BACKUP on USER"), state.results())
        assertNull(state.messages.last().outcome)
        assertEquals(emptyList(), desk.written)
        say("Thanks", answer("Ok"))
        assertContains(provider.requests.last().message, "(Settings: drive_backup on was left to the user)")
        // Nor does it learn what is set.
        assertFalse("gemini_nano on" in provider.requests.last().message)
    }

    @Test
    fun `a setting that can't be changed says so`() = runBlocking {
        start()
        desk.refuses = true
        val state = say("No decimals", settings("Done", "decimals 0"))
        assertEquals(listOf("DECIMALS 0 REFUSED"), state.results())
        assertNull(state.messages.last().outcome)
    }

    @Test
    fun `the interface and settings change together and are undone together`() = runBlocking {
        start()
        val state = say("Add my budget and shake", settings("Added, and turned on", "shake on", "gemini_nano off", "drive_backup on", spec = withCard))
        val message = state.messages.last()
        assertEquals("Added, and turned on", message.text)
        assertEquals(listOf("SHAKE on DONE", "GEMINI_NANO off DONE", "DRIVE_BACKUP on USER"), state.results())
        assertTrue(message.changes.isNotEmpty())
        assertEquals(withCard, interfaces.saved.value!!.spec)
        assertEquals(state.messages, chat(provider).apply { load() }.state.value.messages)
        // One of them was set by hand since then, and stays.
        desk.now[AppSetting.GEMINI_NANO] = "on"
        desk.written.clear()
        chat.undo(message)
        until { it.messages.last().outcome == ChangeOutcome.UNDONE }
        assertEquals(basic, interfaces.saved.value!!.spec)
        assertEquals(listOf("SHAKE off"), desk.written)
        // Once is enough.
        chat.undo(message)
        say("Ok", answer("Ok"))
        assertEquals(basic, interfaces.saved.value!!.spec)
        assertEquals(1, desk.written.size)
    }

    @Test
    fun `only the last change of the interface can be undone`() = runBlocking {
        start()
        val first = say("Add my budget and shake", settings("Added", "shake on", spec = withCard)).messages.last()
        say("No, take it away", settings("Gone", "shake off", spec = basic))
        // It asks before it removes something.
        chat.acceptProposal()
        val second = until { it.messages.last().text == "Gone" }.messages.last()
        chat.undo(first)
        chat.undo(second)
        until { it.messages.last().outcome == ChangeOutcome.UNDONE }
        assertEquals(ChangeOutcome.APPLIED, chat.state.value.messages.first { it.id == first.id }.outcome)
        assertEquals(withCard, interfaces.saved.value!!.spec)
        assertEquals("on", desk.now[AppSetting.SHAKE])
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
    fun `a payment keeps the user's own words for the form`() = runBlocking {
        start()
        val state = say("Lunch 5 and bus 2", payment())
        assertEquals("Lunch 5 and bus 2", state.messages.last().line)
        assertEquals(basic, interfaces.saved.value!!.spec)
        val restarted = chat(provider).apply { load() }
        assertEquals(chat.state.value.messages, restarted.state.value.messages)
        assertEquals(null, say("Thanks", answer("You're welcome")).messages.last().line)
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
