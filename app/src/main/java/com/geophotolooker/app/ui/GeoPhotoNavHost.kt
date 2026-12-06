package com.geophotolooker.app.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.geophotolooker.app.AppContainer
import com.geophotolooker.app.ui.calendar.CalendarScreen
import com.geophotolooker.app.ui.calendar.CalendarViewModel
import com.geophotolooker.app.ui.daydetail.DayDetailScreen
import com.geophotolooker.app.ui.daydetail.DayDetailViewModel
import com.geophotolooker.app.ui.report.ReportScreen
import com.geophotolooker.app.ui.settings.SettingsScreen
import com.geophotolooker.app.ui.settings.SettingsViewModel

private object Routes {
    const val CALENDAR = "calendar"
    const val DAY_DETAIL = "day/{dateIso}"
    const val REPORT = "report/{dateIso}"
    const val SETTINGS = "settings"

    fun dayDetail(dateIso: String) = "day/$dateIso"
    fun report(dateIso: String) = "report/$dateIso"
}

@Composable
fun GeoPhotoNavHost(container: AppContainer) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.CALENDAR
    ) {
        composable(Routes.CALENDAR) {
            val vm: CalendarViewModel = viewModel(
                factory = CalendarViewModel.factory(
                    repository = container.dayAnalysisRepository,
                    sessionManager = container.analysisSessionManager
                )
            )
            CalendarScreen(
                viewModel = vm,
                onSelectDate = { date ->
                    navController.navigate(Routes.dayDetail(date.toString()))
                },
                onOpenSettings = {
                    navController.navigate(Routes.SETTINGS)
                }
            )
        }

        composable(
            route = Routes.DAY_DETAIL,
            arguments = listOf(navArgument("dateIso") { type = NavType.StringType })
        ) { backStackEntry ->
            val dateIso = backStackEntry.arguments?.getString("dateIso") ?: return@composable
            val vm: DayDetailViewModel = viewModel(
                key = "day_$dateIso",
                factory = DayDetailViewModel.factory(
                    dateIso = dateIso,
                    repository = container.dayAnalysisRepository,
                    settingsRepository = container.settingsRepository,
                    sessionManager = container.analysisSessionManager
                )
            )
            DayDetailScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenReport = { navController.navigate(Routes.report(dateIso)) }
            )
        }

        composable(
            route = Routes.REPORT,
            arguments = listOf(navArgument("dateIso") { type = NavType.StringType })
        ) { backStackEntry ->
            val dateIso = backStackEntry.arguments?.getString("dateIso") ?: return@composable
            val vm: DayDetailViewModel = viewModel(
                key = "report_$dateIso",
                factory = DayDetailViewModel.factory(
                    dateIso = dateIso,
                    repository = container.dayAnalysisRepository,
                    settingsRepository = container.settingsRepository,
                    sessionManager = container.analysisSessionManager
                )
            )
            ReportScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onKeepForLater = {
                    navController.popBackStack(Routes.CALENDAR, inclusive = false)
                },
                onDayValidated = {
                    navController.popBackStack(Routes.CALENDAR, inclusive = false)
                }
            )
        }

        composable(Routes.SETTINGS) {
            val vm: SettingsViewModel = viewModel(
                factory = SettingsViewModel.factory(container.settingsRepository)
            )
            SettingsScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
