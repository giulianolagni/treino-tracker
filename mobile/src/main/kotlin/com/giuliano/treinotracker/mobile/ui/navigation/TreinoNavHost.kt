package com.giuliano.treinotracker.mobile.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.giuliano.treinotracker.mobile.R
import com.giuliano.treinotracker.mobile.data.WorkoutRepository
import com.giuliano.treinotracker.mobile.timer.RestTimer
import com.giuliano.treinotracker.mobile.ui.backup.BackupScreen
import com.giuliano.treinotracker.mobile.ui.backup.BackupViewModel
import com.giuliano.treinotracker.mobile.ui.history.HistoryScreen
import com.giuliano.treinotracker.mobile.ui.history.HistoryViewModel
import com.giuliano.treinotracker.mobile.ui.home.HomeScreen
import com.giuliano.treinotracker.mobile.ui.home.HomeViewModel
import com.giuliano.treinotracker.mobile.ui.plans.PlansScreen
import com.giuliano.treinotracker.mobile.ui.plans.PlansViewModel
import com.giuliano.treinotracker.mobile.ui.workout.WorkoutExecutionScreen
import com.giuliano.treinotracker.mobile.ui.workout.WorkoutExecutionViewModel

private enum class Tab(
    val route: String,
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
) {
    HOME("home", R.string.tab_home, R.drawable.ic_home),
    PLANS("plans", R.string.tab_plans, R.drawable.ic_plans),
    HISTORY("history", R.string.tab_history, R.drawable.ic_history),
    BACKUP("backup", R.string.tab_backup, R.drawable.ic_backup),
}

private const val WORKOUT_ROUTE = "workout/{sessionId}"
private const val SESSION_ID = "sessionId"

@Composable
fun TreinoNavHost(
    repository: WorkoutRepository,
    restTimer: RestTimer,
    createBackupViewModel: () -> BackupViewModel,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = {
            // A execução do treino ocupa a tela inteira.
            if (currentRoute != WORKOUT_ROUTE) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                            label = { Text(stringResource(tab.label)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Tab.HOME.route,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Tab.HOME.route) {
                HomeScreen(
                    viewModel = viewModel(
                        factory = viewModelFactory { initializer { HomeViewModel(repository) } },
                    ),
                    onOpenWorkout = { sessionId ->
                        navController.navigate("workout/$sessionId") { launchSingleTop = true }
                    },
                )
            }
            composable(Tab.PLANS.route) {
                PlansScreen(
                    viewModel = viewModel(
                        factory = viewModelFactory { initializer { PlansViewModel(repository) } },
                    ),
                )
            }
            composable(Tab.HISTORY.route) {
                HistoryScreen(
                    viewModel = viewModel(
                        factory = viewModelFactory { initializer { HistoryViewModel(repository) } },
                    ),
                )
            }
            composable(Tab.BACKUP.route) {
                BackupScreen(
                    viewModel = viewModel(
                        factory = viewModelFactory { initializer { createBackupViewModel() } },
                    ),
                )
            }
            composable(
                route = WORKOUT_ROUTE,
                arguments = listOf(navArgument(SESSION_ID) { type = NavType.LongType }),
            ) { entry ->
                val sessionId = requireNotNull(entry.arguments).getLong(SESSION_ID)
                WorkoutExecutionScreen(
                    viewModel = viewModel(
                        factory = viewModelFactory {
                            initializer {
                                WorkoutExecutionViewModel(repository, sessionId, restTimer)
                            }
                        },
                    ),
                    onClose = { navController.popBackStack(Tab.HOME.route, inclusive = false) },
                )
            }
        }
    }
}
