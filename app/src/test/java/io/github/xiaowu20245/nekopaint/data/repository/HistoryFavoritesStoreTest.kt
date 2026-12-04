package io.github.xiaowu20245.nekopaint.data.repository

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HistoryFavoritesStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun toggleAndReloadPersistAcrossInstances() = runTest {
        val dir = tempFolder.newFolder("favs")
        val store = HistoryFavoritesStore(dir, json)

        assertTrue(store.toggle("p-1"))
        assertTrue(store.toggle("p-2"))
        assertEquals(setOf("p-1", "p-2"), store.favorites.value)

        assertFalse(store.toggle("p-1"))
        assertEquals(setOf("p-2"), store.favorites.value)

        val reloaded = HistoryFavoritesStore(dir, json)
        reloaded.ensureLoaded()
        assertEquals(setOf("p-2"), reloaded.favorites.value)
    }

    @Test
    fun removeAllAndBlankPromptIdsBehaveSafely() = runTest {
        val dir = tempFolder.newFolder("favs-remove")
        val store = HistoryFavoritesStore(dir, json)

        assertFalse(store.toggle("  "))
        assertTrue(store.toggle("p-1"))
        assertTrue(store.toggle("p-2"))
        store.removeAll(listOf("p-1", "missing"))

        assertEquals(setOf("p-2"), store.favorites.value)
    }
}
