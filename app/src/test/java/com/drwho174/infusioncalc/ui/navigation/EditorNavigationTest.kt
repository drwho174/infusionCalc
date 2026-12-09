package com.drwho174.infusioncalc.ui.navigation

import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Test

class EditorNavigationTest {
    @Test
    fun `save returns from calculator editor to catalog`() {
        val stack =
            mutableListOf<NavKey>(
                CatalogKey,
                CalculatorKey("built-in"),
                EditorKey("built-in"),
            )

        stack.returnToCatalogAfterEditorSave()

        assertEquals(listOf<NavKey>(CatalogKey), stack)
    }

    @Test
    fun `save returns from catalog editor to catalog`() {
        val stack = mutableListOf<NavKey>(CatalogKey, EditorKey(null))

        stack.returnToCatalogAfterEditorSave()

        assertEquals(listOf<NavKey>(CatalogKey), stack)
    }

    @Test
    fun `save without catalog restores catalog instead of emptying stack`() {
        val stack = mutableListOf<NavKey>(EditorKey(null))

        stack.returnToCatalogAfterEditorSave()

        assertEquals(listOf<NavKey>(CatalogKey), stack)
    }

    @Test
    fun `calculate replaces old calculator with saved copy`() {
        val stack =
            mutableListOf<NavKey>(
                CatalogKey,
                CalculatorKey("built-in"),
                EditorKey("built-in"),
            )

        stack.openCalculatorAfterEditorSave("copy")

        assertEquals(
            listOf<NavKey>(CatalogKey, CalculatorKey("copy")),
            stack,
        )
    }

    @Test
    fun `calculate from catalog opens saved drug`() {
        val stack = mutableListOf<NavKey>(CatalogKey, EditorKey(null))

        stack.openCalculatorAfterEditorSave("new-id")

        assertEquals(
            listOf<NavKey>(CatalogKey, CalculatorKey("new-id")),
            stack,
        )
    }
}
