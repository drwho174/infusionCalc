package com.drwho174.infusioncalc.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.drwho174.infusioncalc.ui.theme.InfusionCalcTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi", application = android.app.Application::class)
class AddDrugsToFolderDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun tciItemIsAvailableForFolder() {
        composeRule.setContent {
            InfusionCalcTheme {
                AddDrugsToFolderDialog(
                    folderName = "Test",
                    drugs = emptyList(),
                    tciAvailable = true,
                    onDismiss = {},
                    onConfirm = {},
                )
            }
        }

        composeRule.onNodeWithText("Propofol").assertIsDisplayed()
        composeRule.onNodeWithText("TCI").assertIsDisplayed()
    }
}
