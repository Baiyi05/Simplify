package com.simplify.app.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simplify.app.data.session.SessionMode
import com.simplify.app.data.session.SessionStore
import com.simplify.app.ui.screens.welcome.WelcomeRoute
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.simplify.app.R
import com.simplify.app.ui.components.BottomNavBar
import com.simplify.app.ui.components.BottomNavItem
import com.simplify.app.ui.screens.add.AddActions
import com.simplify.app.ui.screens.add.AddRequests
import com.simplify.app.ui.screens.add.AddRoute
import com.simplify.app.ui.screens.add.ImportFailedRoute
import com.simplify.app.ui.screens.add.ImportReadingRoute
import com.simplify.app.ui.screens.add.ImportReviewRoute
import com.simplify.app.ui.screens.ask.AskRequests
import com.simplify.app.ui.screens.ask.AskRoute
import com.simplify.app.ui.screens.ask.InsightsRoute
import com.simplify.app.ui.screens.autolog.AutoLogSetupRoute
import com.simplify.app.ui.screens.budget.BudgetRoute
import com.simplify.app.ui.screens.spending.PaymentDetailRoute
import com.simplify.app.ui.screens.spending.PaymentDetailViewModel
import com.simplify.app.ui.screens.spending.QuickAddRoute
import com.simplify.app.ui.screens.spending.SpendingRoute
import com.simplify.app.ui.screens.settings.SettingsRoute
import com.simplify.app.ui.screens.summary.SummaryActions
import com.simplify.app.ui.screens.summary.SummaryRoute

/** The five bottom-bar tabs, in order. */
enum class Tab(val route: String, @StringRes val label: Int, @DrawableRes val icon: Int, @DrawableRes val selectedIcon: Int) {
    Summary("summary", R.string.tab_summary, R.drawable.ic_nav_summary, R.drawable.ic_nav_summary_selected),
    Spending("spending", R.string.tab_spending, R.drawable.ic_nav_spending, R.drawable.ic_nav_spending_selected),
    Add("add", R.string.tab_add, R.drawable.ic_nav_add, R.drawable.ic_nav_add_selected),
    Ask("ask", R.string.tab_ask, R.drawable.ic_nav_ask, R.drawable.ic_nav_ask_selected),
    Budget("budget", R.string.tab_budget, R.drawable.ic_nav_budget, R.drawable.ic_nav_budget_selected),
}

/** Screens pushed on top of a tab. */
private object Routes {
    const val QUICK_ADD = "quick-add"
    const val PAYMENT = "payment/{id}"
    fun payment(id: Long) = "payment/$id"
    const val SETTINGS = "settings"
    const val IMPORT_READING = "import/reading"
    const val IMPORT_REVIEW = "import/review"
    const val IMPORT_FAILED = "import/failed"
    const val LAST_WEEK = "last-week?from={from}"
    fun lastWeek(from: Tab) = "last-week?from=${from.route}"
    const val AUTOLOG_SETUP = "autolog-setup"
}

/** Switch tab the standard way: one copy of each tab, its scroll and state kept. */
fun NavController.openTab(tab: Tab) = navigate(tab.route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/**
 * End a flow and show [tab]'s first screen. Unlike [openTab], the finished flow is dropped,
 * not saved with its tab, so coming back to the tab never reopens a finished screen.
 */
private fun NavController.finishTo(tab: Tab) {
    popBackStack(graph.findStartDestination().id, inclusive = false)
    if (tab != Tab.Summary) navigate(tab.route) { launchSingleTop = true }
}

/** After saving: show Spending (where the toast appears), not whatever screen opened the form. */
private fun NavController.backToSpending() {
    if (!popBackStack(Tab.Spending.route, inclusive = false)) finishTo(Tab.Spending)
}

@Composable
private fun MainBottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val items = Tab.entries.map { BottomNavItem(stringResource(it.label), it.icon, it.selectedIcon) }
    BottomNavBar(items, selected.ordinal, { onSelect(Tab.entries[it]) })
}

/**
 * Welcome while nobody is signed in (first launch, after Sign out); the tabs otherwise.
 * Welcome sits outside the tab graph, so signing out drops every tab's back stack.
 */
@Composable
fun SimplifyApp() {
    val session by SessionStore.session.collectAsStateWithLifecycle()
    if (session.mode == SessionMode.None) WelcomeRoute()
    else key(session) { SimplifyNavGraph() } // new account, fresh screens on its data
}

@Composable
private fun SimplifyNavGraph() {
    val nav = rememberNavController()
    val bar: @Composable (Tab) -> Unit = { tab -> MainBottomBar(tab) { nav.openTab(it) } }

    NavHost(navController = nav, startDestination = Tab.Summary.route) {
        composable(Tab.Summary.route) {
            SummaryRoute(
                actions = SummaryActions(
                    openSettings = { nav.navigate(Routes.SETTINGS) },
                    openBudget = { nav.openTab(Tab.Budget) },
                    openAsk = { nav.openTab(Tab.Ask) },
                    openLastWeek = { nav.navigate(Routes.lastWeek(Tab.Summary)) },
                    openAutoLogSetup = { nav.navigate(Routes.AUTOLOG_SETUP) },
                    openImport = { nav.openTab(Tab.Add) },
                ),
                bottomBar = { bar(Tab.Summary) },
            )
        }
        composable(Tab.Spending.route) {
            SpendingRoute(
                onOpenPayment = { nav.navigate(Routes.payment(it)) },
                onQuickAdd = { nav.navigate(Routes.QUICK_ADD) },
                bottomBar = { bar(Tab.Spending) },
            )
        }
        composable(Routes.QUICK_ADD) {
            QuickAddRoute(onBack = { nav.popBackStack() }, onSaved = { nav.backToSpending() })
        }
        composable(Routes.PAYMENT, arguments = listOf(navArgument(PaymentDetailViewModel.ARG_ID) { type = NavType.LongType })) {
            PaymentDetailRoute(onBack = { nav.popBackStack() }, onDone = { nav.backToSpending() })
        }
        composable(Tab.Add.route) {
            AddRoute(
                actions = AddActions(
                    openReading = { nav.navigate(Routes.IMPORT_READING) },
                    openQuickAdd = { nav.navigate(Routes.QUICK_ADD) },
                    openFailed = { nav.navigate(Routes.IMPORT_FAILED) },
                    openSettings = { nav.navigate(Routes.SETTINGS) },
                ),
                bottomBar = { bar(Tab.Add) },
            )
        }
        composable(Routes.IMPORT_READING) {
            ImportReadingRoute(
                onReview = { nav.navigate(Routes.IMPORT_REVIEW) { popUpTo(Routes.IMPORT_READING) { inclusive = true } } },
                onFailed = { nav.navigate(Routes.IMPORT_FAILED) { popUpTo(Routes.IMPORT_READING) { inclusive = true } } },
                onCancel = { nav.popBackStack() },
            )
        }
        composable(Routes.IMPORT_REVIEW) {
            ImportReviewRoute(onImported = { nav.finishTo(Tab.Spending) }, onCancel = { nav.popBackStack() })
        }
        composable(Routes.IMPORT_FAILED) {
            val backToAdd = { request: AddRequests.Request ->
                if (!nav.popBackStack(Tab.Add.route, inclusive = false)) nav.finishTo(Tab.Add)
                AddRequests.events.send(request)
            }
            ImportFailedRoute(
                onBack = { nav.popBackStack() },
                onChooseAnotherPdf = { backToAdd(AddRequests.Request.PickPdf) },
                onTryScreenshot = { backToAdd(AddRequests.Request.PickScreenshot) },
                onTurnOnAutoLog = { nav.navigate(Routes.AUTOLOG_SETUP) },
            )
        }
        composable(Tab.Ask.route) {
            AskRoute(
                openLastWeek = { nav.navigate(Routes.lastWeek(Tab.Ask)) },
                openSpending = { nav.openTab(Tab.Spending) },
                bottomBar = { bar(Tab.Ask) },
            )
        }
        composable(Tab.Budget.route) { BudgetRoute(bottomBar = { bar(Tab.Budget) }) }

        composable(Routes.SETTINGS) {
            SettingsRoute(
                onBack = { nav.popBackStack() },
                onScenarioShown = { nav.popBackStack(Tab.Summary.route, inclusive = false) },
                onCheckSetup = { nav.navigate(Routes.AUTOLOG_SETUP) },
                onDeleted = { nav.finishTo(Tab.Summary) },
                bottomBar = { bar(Tab.Summary) },
            )
        }
        composable(Routes.LAST_WEEK, arguments = listOf(navArgument("from") { type = NavType.StringType; defaultValue = Tab.Summary.route })) { entry ->
            val from = Tab.entries.firstOrNull { it.route == entry.arguments?.getString("from") } ?: Tab.Summary
            InsightsRoute(
                onBack = { nav.popBackStack() },
                onAskAboutWeek = { question ->
                    // One-shot: Ask AI takes the question when it is on screen.
                    AskRequests.events.send(question)
                    if (!nav.popBackStack(Tab.Ask.route, inclusive = false)) {
                        nav.popBackStack()
                        nav.openTab(Tab.Ask)
                    }
                },
                bottomBar = { bar(from) },
            )
        }
        composable(Routes.AUTOLOG_SETUP) {
            AutoLogSetupRoute(onBack = { nav.popBackStack() }, onDone = { nav.finishTo(Tab.Summary) })
        }
    }
}
