package io.github.xiaowu20245.nekopaint.feature.chat

import io.github.xiaowu20245.nekopaint.data.repository.chat.ChatSessionFileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ChatHistoryStoreFileTest {

    private lateinit var dir: File
    private lateinit var fileStore: ChatSessionFileStore

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
    }

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("nekopaint-chat-sessions").toFile()
        fileStore = ChatSessionFileStore(dir)
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun savingOneSessionDoesNotRewriteOthers() = runTest {
        val store = ChatHistoryStore(fileStore, json)
        store.save("a", "first-a", revision = 1)
        store.save("b", "first-b", revision = 2)

        val bBefore = fileStore.read("b")
        store.save("a", "second-a", revision = 3)

        assertEquals(bBefore, fileStore.read("b"))
        assertEquals("second-a", store.loadSession("a").single().text)
        assertEquals(2, dir.listFiles()!!.count { it.extension == "json" })
    }

    @Test
    fun deletedSessionKeepsTombstoneAndRejectsStaleSave() = runTest {
        val store = ChatHistoryStore(fileStore, json)
        store.save("session", "before-delete", revision = 1)

        val deleted = store.deleteSession("session")
        assertTrue(deleted is ChatSessionSaveResult.Saved)
        assertTrue(store.listSessions().none { it.id == "session" })
        assertTrue(store.loadSession("session").isEmpty())
        assertNotNull(fileStore.read("session"))

        val stale = store.save("session", "resurrect", revision = 2)
        assertTrue(stale is ChatSessionSaveResult.Rejected)
    }

    @Test
    fun legacySingleKeyIsMigratedToPerSessionFiles() = runTest {
        val legacyRaw = ChatHistoryCodec.saveSession(
            json = json,
            existingRaw = null,
            sessionId = "legacy-a",
            promptId = null,
            title = "Legacy",
            mode = ChatMode.CHAT,
            messages = listOf(message("legacy-message")),
            revision = 7,
        )
        var cleared = false
        val store = ChatHistoryStore(
            fileStore = fileStore,
            json = json,
            legacyRawProvider = { legacyRaw },
            clearLegacy = { cleared = true },
        )

        assertEquals(listOf("legacy-a"), store.listSessions().map { it.id })
        assertEquals("legacy-message", store.loadSession("legacy-a").single().text)
        assertTrue(cleared)
        assertEquals(1, dir.listFiles()!!.count { it.extension == "json" })
    }

    @Test
    fun migrationStillRunsWhenPartialFilesExistWithoutMarker() = runTest {
        val existing = ChatHistoryCodec.saveSession(
            json = json,
            existingRaw = null,
            sessionId = "existing",
            promptId = null,
            title = "Existing",
            mode = ChatMode.CHAT,
            messages = listOf(message("existing-message")),
            revision = 1,
        )
        fileStore.write("existing", existing!!)
        val legacyRaw = ChatHistoryCodec.saveSession(
            json = json,
            existingRaw = null,
            sessionId = "legacy-b",
            promptId = null,
            title = "Legacy B",
            mode = ChatMode.CHAT,
            messages = listOf(message("legacy-b-message")),
            revision = 2,
        )
        var cleared = false
        val store = ChatHistoryStore(
            fileStore = fileStore,
            json = json,
            legacyRawProvider = { legacyRaw },
            clearLegacy = { cleared = true },
        )

        assertEquals(
            setOf("existing", "legacy-b"),
            store.listSessions().map { it.id }.toSet(),
        )
        assertTrue(fileStore.isMigrated())
        assertTrue(cleared)
    }

    @Test
    fun sharedStoreSerializesConcurrentRevisionAllocation() = runTest {
        val storeA = ChatHistoryStore(fileStore, json)
        val storeB = ChatHistoryStore(fileStore, json)
        val results = coroutineScope {
            (1..10).map { index ->
                async(Dispatchers.Default) {
                    val store = if (index % 2 == 0) storeA else storeB
                    store.saveSessionWithNextRevision(
                        sessionId = "shared",
                        promptId = null,
                        title = "Shared",
                        mode = ChatMode.CHAT,
                        messages = listOf(message("message-$index")),
                    )
                }
            }.awaitAll()
        }

        assertTrue(results.all { it is ChatSessionSaveResult.Saved })
        assertEquals(1, dir.listFiles()!!.count { it.extension == "json" })
    }

    private suspend fun ChatHistoryStore.save(
        sessionId: String,
        text: String,
        revision: Long,
    ): ChatSessionSaveResult = saveSession(
        sessionId = sessionId,
        promptId = null,
        title = "Session",
        mode = ChatMode.CHAT,
        messages = listOf(message(text)),
        revision = revision,
    )

    private fun message(text: String) = ChatUiMessage(
        id = 1L,
        role = ChatRole.USER,
        text = text,
    )
}
