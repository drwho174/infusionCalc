package com.drwho174.infusioncalc.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import com.drwho174.infusioncalc.BuildConfig
import com.drwho174.infusioncalc.ui.about.AboutScreen
import com.drwho174.infusioncalc.ui.navigation.AboutKey
import com.drwho174.infusioncalc.ui.navigation.ArchiveKey
import com.drwho174.infusioncalc.ui.navigation.ArchiveUndoEvent
import com.drwho174.infusioncalc.ui.navigation.CalculatorKey
import com.drwho174.infusioncalc.ui.navigation.CatalogKey
import com.drwho174.infusioncalc.ui.navigation.DisclaimerKey
import com.drwho174.infusioncalc.ui.navigation.EditorKey
import com.drwho174.infusioncalc.ui.navigation.FolderSettingsKey
import com.drwho174.infusioncalc.ui.navigation.SettingsKey
import com.drwho174.infusioncalc.ui.navigation.TciKey
import com.drwho174.infusioncalc.ui.navigation.TciModelsKey
import com.drwho174.infusioncalc.ui.navigation.WeightKey
import com.drwho174.infusioncalc.ui.navigation.consumeArchiveUndo
import com.drwho174.infusioncalc.ui.navigation.navSerializersModule
import com.drwho174.infusioncalc.ui.navigation.openCalculatorAfterEditorSave
import com.drwho174.infusioncalc.ui.navigation.returnToCatalogAfterEditorSave
import com.drwho174.infusioncalc.ui.screens.ArchiveScreen
import com.drwho174.infusioncalc.ui.screens.CalculatorScreen
import com.drwho174.infusioncalc.ui.screens.CatalogScreen
import com.drwho174.infusioncalc.ui.screens.DisclaimerScreen
import com.drwho174.infusioncalc.ui.screens.EditorScreen
import com.drwho174.infusioncalc.ui.screens.FolderSettingsScreen
import com.drwho174.infusioncalc.ui.screens.SettingsScreen
import com.drwho174.infusioncalc.ui.screens.TciModelsScreen
import com.drwho174.infusioncalc.ui.screens.TciScreen
import com.drwho174.infusioncalc.ui.screens.WeightScreen
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

private val navigationConfig =
    SavedStateConfiguration {
        serializersModule = navSerializersModule
    }

/** Длительность перехода между экранами — половина стандартных 700 мс. */
private const val TRANSITION_DURATION_MILLIS = 350

private val screenTransition: AnimatedContentTransitionScope<Scene<NavKey>>.() -> ContentTransform = {
    ContentTransform(
        targetContentEnter = fadeIn(tween(TRANSITION_DURATION_MILLIS)),
        initialContentExit = fadeOut(tween(TRANSITION_DURATION_MILLIS)),
    )
}

@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod")
fun AppNav(
    disclaimerAccepted: Boolean,
    onAcceptDisclaimer: () -> Unit,
    openTci: Boolean = false,
    onOpenTciConsumed: () -> Unit = {},
) {
    val startKey: NavKey =
        when {
            openTci -> CatalogKey
            disclaimerAccepted -> WeightKey
            else -> DisclaimerKey
        }
    val backStack = rememberNavBackStack(navigationConfig, startKey)
    var undoToken by remember { mutableLongStateOf(0L) }
    var pendingArchiveUndo by remember { mutableStateOf<ArchiveUndoEvent?>(null) }

    LaunchedEffect(openTci) {
        if (openTci) {
            if (backStack.none { it is CatalogKey }) backStack.add(CatalogKey)
            if (backStack.lastOrNull() !is TciKey) backStack.add(TciKey)
            onOpenTciConsumed()
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        transitionSpec = screenTransition,
        popTransitionSpec = screenTransition,
        entryDecorators =
            listOf<NavEntryDecorator<NavKey>>(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
        entryProvider =
            entryProvider {
                entry<DisclaimerKey> {
                    DisclaimerScreen(
                        onAccept = {
                            onAcceptDisclaimer()
                            backStack.add(WeightKey)
                        },
                    )
                }
                entry<WeightKey> {
                    val leaveWeight: () -> Unit = {
                        if (backStack.any { it is CatalogKey }) {
                            backStack.removeLastOrNull()
                        } else {
                            backStack.add(CatalogKey)
                        }
                    }
                    WeightScreen(
                        viewModel = koinViewModel(),
                        onContinue = leaveWeight,
                        onSkip = leaveWeight,
                    )
                }
                entry<CatalogKey> {
                    CatalogScreen(
                        viewModel = koinViewModel(),
                        onOpenDrug = { drugId -> backStack.add(CalculatorKey(drugId)) },
                        onOpenTci = { backStack.add(TciKey) },
                        onAddDrug = { backStack.add(EditorKey()) },
                        onOpenSettings = { backStack.add(SettingsKey) },
                        onEditWeight = { backStack.add(WeightKey) },
                        onOpenArchive = { backStack.add(ArchiveKey) },
                        pendingUndo = pendingArchiveUndo,
                        onUndoConsumed = { token ->
                            val wasCurrent = pendingArchiveUndo?.token == token
                            pendingArchiveUndo = consumeArchiveUndo(pendingArchiveUndo, token)
                            wasCurrent
                        },
                    )
                }
                entry<ArchiveKey> {
                    ArchiveScreen(
                        viewModel = koinViewModel(),
                        onBack = { backStack.removeLastOrNull() },
                    )
                }
                entry<CalculatorKey> { key ->
                    CalculatorScreen(
                        viewModel = koinViewModel(key = key.drugId) { parametersOf(key.drugId) },
                        onBack = { backStack.removeLastOrNull() },
                        onEditDrug = { backStack.add(EditorKey(key.drugId)) },
                        onEditionCreated = { newId ->
                            if (backStack.lastOrNull() is CalculatorKey) {
                                backStack.removeLastOrNull()
                            }
                            backStack.add(CalculatorKey(newId))
                        },
                        onArchived = { drug ->
                            if (backStack.lastOrNull() is CalculatorKey) {
                                backStack.removeLastOrNull()
                            }
                            if (backStack.lastOrNull() !is CatalogKey) {
                                backStack.add(CatalogKey)
                            }
                            undoToken += 1L
                            pendingArchiveUndo =
                                ArchiveUndoEvent(
                                    drugId = drug.id,
                                    drugName = drug.nameRu,
                                    token = undoToken,
                                )
                        },
                    )
                }
                entry<EditorKey> { key ->
                    EditorScreen(
                        viewModel =
                            koinViewModel(key = key.drugId ?: "new") {
                                parametersOf(key.drugId ?: "")
                            },
                        onBack = { backStack.removeLastOrNull() },
                        onCalculate = { savedId ->
                            backStack.openCalculatorAfterEditorSave(savedId)
                        },
                        onSaved = { _ ->
                            backStack.returnToCatalogAfterEditorSave()
                        },
                    )
                }
                entry<SettingsKey> {
                    SettingsScreen(
                        viewModel = koinViewModel(),
                        onBack = { backStack.removeLastOrNull() },
                        onOpenAbout = { backStack.add(AboutKey) },
                        onOpenFolderSettings = { backStack.add(FolderSettingsKey) },
                    )
                }
                entry<FolderSettingsKey> {
                    FolderSettingsScreen(
                        viewModel = koinViewModel(),
                        onBack = { backStack.removeLastOrNull() },
                    )
                }
                entry<AboutKey> {
                    AboutScreen(
                        versionName = BuildConfig.VERSION_NAME,
                        onBack = { backStack.removeLastOrNull() },
                    )
                }
                entry<TciKey> {
                    TciScreen(
                        viewModel = koinViewModel(),
                        onBack = { backStack.removeLastOrNull() },
                        onOpenHelp = { backStack.add(TciModelsKey) },
                    )
                }
                entry<TciModelsKey> {
                    TciModelsScreen(onBack = { backStack.removeLastOrNull() })
                }
            },
    )
}
