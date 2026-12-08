package com.palan.hisaab.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.palan.hisaab.ui.guide.GuideScreen
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.palan.hisaab.data.HisaabRepository
import com.palan.hisaab.data.SettingsRepository
import com.palan.hisaab.ui.account.AccountScreen
import com.palan.hisaab.ui.home.HomeScreen
import com.palan.hisaab.ui.settings.SettingsScreen
import com.palan.hisaab.ui.split.SplitDetailsScreen
import com.palan.hisaab.ui.split.SplitExpenseScreen
import com.palan.hisaab.ui.split.SplitHistoryScreen

object Routes {
    const val HOME = "home"
    const val ACCOUNT = "account/{accountId}"
    const val SETTINGS = "settings"
    const val SPLIT = "split"
    const val GUIDE = "guide"
    const val SPLIT_HISTORY = "split_history"
    const val SPLIT_DETAILS = "split_details/{splitId}"
    fun account(id: Long) = "account/$id"
    fun splitDetails(id: Long) = "split_details/$id"
}

@Composable
fun HisaabNavHost(
    repository: HisaabRepository,
    settingsRepository: SettingsRepository,
    sharedStatement: android.net.Uri? = null,
    onStatementHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    // First launch: show the how-to guide once. Defaults to "seen" until settings load, so existing screens never flash.
    val guideSeen by remember(settingsRepository) { settingsRepository.settings.map { it.guideSeen } }.collectAsState(initial = true)
    LaunchedEffect(guideSeen) {
        if (!guideSeen) navController.navigate(Routes.GUIDE)
    }

    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                repository = repository,
                settingsRepository = settingsRepository,
                onOpenAccount = { id -> navController.navigate(Routes.account(id)) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenSplit = { navController.navigate(Routes.SPLIT) },
                onOpenSplitDetails = { splitId -> navController.navigate(Routes.splitDetails(splitId)) }
            )
        }
        composable(
            route = Routes.ACCOUNT,
            arguments = listOf(navArgument("accountId") { type = NavType.LongType })
        ) { backStackEntry ->
            val accountId = backStackEntry.arguments?.getLong("accountId") ?: 0L
            AccountScreen(
                repository = repository,
                settingsRepository = settingsRepository,
                accountId = accountId,
                onBack = { navController.popBackStack() },
                onOpenSplitDetails = { splitId -> navController.navigate(Routes.splitDetails(splitId)) }
            )
        }
        composable(Routes.GUIDE) {
            GuideScreen(onFinish = {
                scope.launch { settingsRepository.setGuideSeen(true) }
                navController.popBackStack()
            })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                settingsRepository = settingsRepository,
                repository = repository,
                onOpenAccount = { id -> navController.navigate(Routes.account(id)) },
                onOpenGuide = { navController.navigate(Routes.GUIDE) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.SPLIT) {
            SplitExpenseScreen(
                repository = repository,
                onDone = { navController.popBackStack(Routes.HOME, inclusive = false) },
                onBack = { navController.popBackStack() },
                onOpenHistory = { navController.navigate(Routes.SPLIT_HISTORY) }
            )
        }
        composable(Routes.SPLIT_HISTORY) {
            SplitHistoryScreen(
                repository = repository,
                onBack = { navController.popBackStack() },
                onOpenSplitDetails = { splitId -> navController.navigate(Routes.splitDetails(splitId)) }
            )
        }
        composable(
            route = Routes.SPLIT_DETAILS,
            arguments = listOf(navArgument("splitId") { type = NavType.LongType })
        ) { backStackEntry ->
            val splitId = backStackEntry.arguments?.getLong("splitId") ?: 0L
            SplitDetailsScreen(
                repository = repository,
                splitId = splitId,
                onBack = { navController.popBackStack() }
            )
        }
    }

    // A Google Pay statement PDF shared into the app: preview it and import into the "UPI" account.
    sharedStatement?.let { uri ->
        com.palan.hisaab.ui.importstatement.GpayImportHost(
            uri = uri,
            repository = repository,
            onClose = onStatementHandled,
            onOpenAccount = { id ->
                onStatementHandled()
                navController.navigate(Routes.account(id))
            }
        )
    }
}
