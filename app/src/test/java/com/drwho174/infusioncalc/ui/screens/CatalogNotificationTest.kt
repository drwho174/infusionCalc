package com.drwho174.infusioncalc.ui.screens

import com.drwho174.infusioncalc.ui.navigation.ArchiveUndoEvent
import com.drwho174.infusioncalc.ui.navigation.consumeArchiveUndo
import com.drwho174.infusioncalc.ui.viewmodel.ArchiveRestoreFeedback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogNotificationTest {
    @Test
    fun `restore captures displaced undo token and clears exactly it`() {
        val oldUndo = ArchiveUndoEvent("old", "Old", token = 1L)
        val restore =
            CatalogNotification.Restore(
                feedback = ArchiveRestoreFeedback.NotFound,
                displacedUndoToken = oldUndo.token,
            )
        var pendingUndo: ArchiveUndoEvent? = oldUndo

        pendingUndo = consumeArchiveUndo(pendingUndo, restore.displacedUndoToken!!)

        assertNull(pendingUndo)
    }

    @Test
    fun `restore formed before new undo does not clear that new undo`() {
        val oldUndo = ArchiveUndoEvent("old", "Old", token = 1L)
        val restore =
            CatalogNotification.Restore(
                feedback = ArchiveRestoreFeedback.NotFound,
                displacedUndoToken = oldUndo.token,
            )
        var pendingUndo: ArchiveUndoEvent? = oldUndo

        val newerUndo = ArchiveUndoEvent("new", "New", token = 2L)
        pendingUndo = newerUndo
        pendingUndo = consumeArchiveUndo(pendingUndo, restore.displacedUndoToken!!)

        assertEquals(newerUndo, pendingUndo)
    }

    @Test
    fun `undo displaced before coordinator processing is cleared`() {
        val oldUndo = ArchiveUndoEvent("old", "Old", token = 1L)
        val restore =
            CatalogNotification.Restore(
                feedback = ArchiveRestoreFeedback.Restored,
                displacedUndoToken = oldUndo.token,
            )
        var pendingUndo: ArchiveUndoEvent? = oldUndo

        // Координатор обрабатывает Restore, не показывая вытесненный Undo.
        pendingUndo = consumeArchiveUndo(pendingUndo, restore.displacedUndoToken!!)

        assertNull(pendingUndo)
    }

    @Test
    fun `new undo arriving while restore is processed survives old cleanup`() {
        val oldUndo = ArchiveUndoEvent("old", "Old", token = 1L)
        val restore =
            CatalogNotification.Restore(
                feedback = ArchiveRestoreFeedback.BuiltIn,
                displacedUndoToken = oldUndo.token,
            )
        var pendingUndo: ArchiveUndoEvent? = oldUndo

        val newUndo = ArchiveUndoEvent("new", "New", token = 2L)
        pendingUndo = newUndo
        pendingUndo = consumeArchiveUndo(pendingUndo, restore.displacedUndoToken!!)
        assertEquals(newUndo, pendingUndo)

        // Завершение активного нового Undo очищает только его token.
        pendingUndo = consumeArchiveUndo(pendingUndo, newUndo.token)
        assertNull(pendingUndo)
    }

    @Test
    fun `old token does not clear newer pending undo`() {
        val newerUndo = ArchiveUndoEvent("new", "New", token = 2L)

        assertEquals(newerUndo, consumeArchiveUndo(newerUndo, 1L))
        assertNull(consumeArchiveUndo(newerUndo, 2L))
    }
}
