package com.drwho174.infusioncalc.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArchiveUndoEventTest {
    @Test
    fun `old token does not clear newer event`() {
        val newer = ArchiveUndoEvent(drugId = "new", drugName = "New", token = 2L)

        assertEquals(newer, consumeArchiveUndo(newer, 1L))
        assertNull(consumeArchiveUndo(newer, 2L))
    }
}
