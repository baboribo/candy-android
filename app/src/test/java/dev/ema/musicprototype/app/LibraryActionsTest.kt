package dev.ema.musicprototype.app

import dev.ema.musicprototype.domain.CatalogScope
import dev.ema.musicprototype.domain.LibraryEdit
import dev.ema.musicprototype.domain.LibraryMembership
import dev.ema.musicprototype.domain.ServiceAction
import dev.ema.musicprototype.domain.ServiceToggle
import dev.ema.musicprototype.domain.MusicCatalog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import dev.ema.musicprototype.testing.FakeCatalog
import dev.ema.musicprototype.testing.failure
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
/** Writes run in the background scope; runCurrent() lets them finish (the fake answers at once). */
class LibraryActionsTest {
    private val catalog = FakeCatalog()
    private val changes = CatalogChanges()
    private fun TestScope.actions() = LibraryActions(catalog, changes, backgroundScope)
    private val saved = LibraryMembership("PL1", isSaved = false)
    private val key = LibraryActions.Key.Save("PL1")

    @Test fun aWriteShowsAtOnceAndInvalidatesWhatItChanged() = runTest {
        val actions = actions()
        actions.setSaved(saved, true)
        assertEquals(true, actions.value(key, saved.isSaved))
        assertTrue(actions.isWriting(key))
        runCurrent()
        assertFalse(actions.isWriting(key))
        assertEquals(1, changes.revision(CatalogScope.Library))
        assertEquals(listOf<LibraryEdit>(LibraryEdit.Save("PL1", true)), catalog.applied)
    }

    @Test fun aFailedWriteIsUndoneAndReportedWithWhatWasTried() = runTest {
        catalog.applyResult = { throw failure }
        val actions = actions()
        actions.setSaved(saved, true)
        runCurrent()
        // Back to what the data said.
        assertEquals(false, actions.value(key, saved.isSaved))
        assertEquals(LibraryEdit.Save("PL1", true), actions.failure?.edit)
        assertEquals(0, changes.revision(CatalogScope.Library))
        actions.dismissFailure()
        assertNull(actions.failure)
    }

    @Test fun aFailureAfterAnEarlierWriteReturnsToThatWrite() = runTest {
        val actions = actions()
        actions.setSaved(saved, true)
        runCurrent()
        catalog.applyResult = { throw failure }
        actions.setSaved(saved, false)
        runCurrent()
        assertEquals(true, actions.value(key, saved.isSaved))
    }

    @Test fun aSecondTapWaitsForTheWriteInFlight() = runTest {
        val actions = actions()
        actions.setSaved(saved, true)
        actions.setSaved(saved, false)
        runCurrent()
        assertEquals(1, catalog.applied.size)
        assertEquals(true, actions.value(key, saved.isSaved))
    }

    @Test fun sessionResetClearsAllKeysAndFailures() = runTest {
        val actions = actions()
        val toggle = ServiceToggle(ServiceAction("on"), ServiceAction("off"), null)
        actions.setSaved(saved, true)
        actions.setPinned("p", toggle, true)
        actions.setInLibrary("s", toggle, true)
        actions.setLiked("s", true)
        runCurrent()
        catalog.applyResult = { throw failure }
        actions.setSaved(saved, false)
        runCurrent()
        assertTrue(actions.failure != null)
        actions.resetLikes()
        for (k in listOf(key, LibraryActions.Key.Pin("p"), LibraryActions.Key.SongInLibrary("s"), LibraryActions.Key.Like("s"))) {
            assertNull(actions.value(k, null))
            assertFalse(actions.isWriting(k))
        }
        assertNull(actions.failure)
    }

    @Test fun aLateSaveCannotFinishTheNextAccountsWrite() = runTest {
        val old = CompletableDeferred<Unit>()
        val fresh = CompletableDeferred<Unit>()
        var first = true
        val slow = object : MusicCatalog by catalog {
            override suspend fun apply(edit: LibraryEdit): Set<CatalogScope> {
                val gate = if (first) old else fresh
                first = false
                withContext(NonCancellable) { gate.await() }
                return setOf(CatalogScope.Library)
            }
        }
        val actions = LibraryActions(slow, changes, backgroundScope)
        actions.setSaved(saved, true)
        runCurrent()
        actions.resetLikes()
        actions.setSaved(saved, false)
        runCurrent()
        old.complete(Unit)
        runCurrent()
        assertTrue(actions.isWriting(key))
        assertEquals(false, actions.value(key, null))
        assertEquals(0, changes.revision(CatalogScope.Library))
        fresh.complete(Unit)
        runCurrent()
        assertFalse(actions.isWriting(key))
    }
}
