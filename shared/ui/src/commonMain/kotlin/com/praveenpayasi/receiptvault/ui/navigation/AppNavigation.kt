package com.praveenpayasi.receiptvault.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import com.praveenpayasi.receiptvault.ui.dashboard.DashboardRoute
import com.praveenpayasi.receiptvault.ui.expense.ExpenseEditorRoute
import com.praveenpayasi.receiptvault.ui.search.SearchRoute
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic

@Serializable
sealed interface Route : NavKey {
    @Serializable
    data object Dashboard : Route

    @Serializable
    data class ExpenseEditor(
        val expenseId: String? = null,
    ) : Route

    @Serializable
    data object Search : Route

    @Serializable
    data object Settings : Route
}

/**
 * Where the Sync & Settings screen lives. It is deliberately *native* on each platform, so the
 * shared navigation only knows how to reach it:
 * - Android renders its Jetpack Compose screen inside the shared back stack ([InApp]).
 * - iOS pushes a SwiftUI screen on its own NavigationStack ([External]).
 */
sealed interface SettingsHost {
    class InApp(
        val content: @Composable (onBack: () -> Unit) -> Unit,
    ) : SettingsHost

    class External(
        val open: () -> Unit,
    ) : SettingsHost
}

// iOS has no reflection, so back-stack keys are registered for (de)serialization explicitly.
@OptIn(ExperimentalSerializationApi::class)
private val navigationConfig =
    SavedStateConfiguration {
        serializersModule =
            SerializersModule {
                polymorphic(NavKey::class) {
                    subclassesOfSealed<Route>()
                }
            }
    }

@Composable
fun AppNavigation(
    settingsHost: SettingsHost,
    modifier: Modifier = Modifier,
) {
    val backStack = rememberNavBackStack(navigationConfig, Route.Dashboard)

    fun openSettings() =
        when (settingsHost) {
            is SettingsHost.InApp -> backStack.add(Route.Settings)
            is SettingsHost.External -> settingsHost.open()
        }

    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                // Scopes each screen's ViewModel to its back-stack entry; cleared when popped.
                rememberViewModelStoreNavEntryDecorator(),
            ),
        entryProvider =
            entryProvider {
                entry<Route.Dashboard> {
                    DashboardRoute(
                        onAddExpense = { backStack.add(Route.ExpenseEditor()) },
                        onOpenExpense = { id -> backStack.add(Route.ExpenseEditor(id)) },
                        onSearch = { backStack.add(Route.Search) },
                        onOpenSettings = ::openSettings,
                    )
                }
                entry<Route.ExpenseEditor> { route ->
                    ExpenseEditorRoute(expenseId = route.expenseId, onDone = { backStack.removeLastOrNull() })
                }
                entry<Route.Search> {
                    SearchRoute(
                        onBack = { backStack.removeLastOrNull() },
                        onOpenExpense = { id -> backStack.add(Route.ExpenseEditor(id)) },
                    )
                }
                entry<Route.Settings> {
                    (settingsHost as? SettingsHost.InApp)?.content?.invoke { backStack.removeLastOrNull() }
                }
            },
    )
}
