package com.mudal.tracker.ui

import com.mudal.tracker.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mudal.tracker.data.merchant.LocalMerchantDisplay
import com.mudal.tracker.data.merchant.displayMerchantName
import com.mudal.tracker.navigation.safePopBackStack
import com.mudal.tracker.presentation.navigation.BottomNavItem
import com.mudal.tracker.presentation.navigation.goHome
import com.mudal.tracker.presentation.accounts.AddAccountScreen
import com.mudal.tracker.presentation.accounts.ManageAccountsScreen
import com.mudal.tracker.presentation.accounts.ManageAccountsViewModel
import com.mudal.tracker.presentation.home.HomeScreen
import com.mudal.tracker.presentation.subscriptions.SubscriptionsScreen
import com.mudal.tracker.presentation.transactions.TransactionsScreen
import com.mudal.tracker.ui.components.MudalBottomNavigation
import com.mudal.tracker.ui.components.SpotlightTutorial
import com.mudal.tracker.ui.components.WhatsNewDialog
import com.mudal.tracker.ui.screens.settings.AppearanceScreen
import com.mudal.tracker.ui.screens.settings.FAQScreen
import com.mudal.tracker.ui.screens.settings.SettingsScreen
import com.mudal.tracker.ui.viewmodel.MainViewModel
import com.mudal.tracker.ui.viewmodel.SpotlightViewModel
import com.mudal.tracker.ui.viewmodel.ThemeViewModel
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

@Composable
fun MainScreen(
    rootNavController: NavHostController? = null,
    navController: NavHostController? = null,
    themeViewModel: ThemeViewModel? = null,
    spotlightViewModel: SpotlightViewModel? = null,
    mainViewModel: MainViewModel? = null,
    initialCategory: String? = null,
    initialPeriod: String? = null,
    initialCurrency: String? = null
) {
    val navController = navController ?: rememberNavController()
    val themeViewModel = themeViewModel ?: hiltViewModel()
    val spotlightViewModel = spotlightViewModel ?: hiltViewModel()
    val mainViewModel = mainViewModel ?: hiltViewModel()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val baseRoute = currentRoute?.substringBefore("?") ?: ""
    val spotlightState by spotlightViewModel.spotlightState.collectAsState()
    val themeState by themeViewModel.themeUiState.collectAsState()

    // What's New dialog state
    val whatsNewVersion by mainViewModel.whatsNewVersion.collectAsState()

    // The rule every merchant label goes through: a user-defined alias wins,
    // otherwise the bank's own text is shown. Provided through a
    // CompositionLocal so every transaction-rendering composable
    // (TransactionItem, TransactionDetailScreen header, etc.) applies the same
    // rule without prop-drilling the alias map everywhere.
    val merchantAliases by mainViewModel.merchantAliases.collectAsState()
    val merchantDisplay = remember(merchantAliases) {
        { raw: String? -> displayMerchantName(raw, merchantAliases) }
    }

    // Haze state for blur effects
    val hazeState = remember { HazeState() }

    val isHomeScreen = baseRoute == "home"

    // Back from non-Home tab goes to Home instead of popping (prevents overlap)
    BackHandler(enabled = !isHomeScreen) {
        navController.goHome()
    }

    // Hiding the tab you're on (or the one under Settings) sends you Home, once,
    // on the next tab you land on. Other ways into a hidden tab's screen (e.g.
    // Home cards) keep working afterwards. Saveable so a rotation between
    // hiding and going back doesn't drop the redirect. (#912)
    val hiddenTabs = themeState.hiddenNavTabs
    var lastHiddenTabs by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    var fallBackPending by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(themeState.isLoading, hiddenTabs) {
        if (themeState.isLoading) return@LaunchedEffect
        if (lastHiddenTabs?.containsAll(hiddenTabs) == false) fallBackPending = true
        lastHiddenTabs = ArrayList(hiddenTabs)
    }
    LaunchedEffect(fallBackPending, baseRoute) {
        if (!fallBackPending || BottomNavItem.all.none { it.route == baseRoute }) return@LaunchedEffect
        fallBackPending = false
        if (BottomNavItem.fallbackFor(baseRoute, hiddenTabs) != null) {
            navController.goHome()
        }
    }

    // Navigate to transactions with filter if provided
    LaunchedEffect(initialCategory) {
        if (initialCategory != null) {
            val route = buildString {
                append("transactions")
                val params = mutableListOf<String>()
                val encoded = java.net.URLEncoder.encode(initialCategory, "UTF-8")
                params.add("category=$encoded")
                initialPeriod?.let { params.add("period=$it") }
                initialCurrency?.let { params.add("currency=$it") }
                if (params.isNotEmpty()) {
                    append("?")
                    append(params.joinToString("&"))
                }
            }
            navController.navigate(route) {
                launchSingleTop = true
            }
        }
    }

    CompositionLocalProvider(LocalMerchantDisplay provides merchantDisplay) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // What's New Dialog
            whatsNewVersion?.let { version ->
                WhatsNewDialog(
                    version = version,
                    onDismiss = { mainViewModel.dismissWhatsNew() }
                )
            }

            // NavHost — NO padding, fills the full screen
            NavHost(
                navController = navController,
                startDestination = "home",
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState),
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { ExitTransition.None }
            ) {
                composable(
                    route = "home",
                    content = { _: NavBackStackEntry ->
                        val homeViewModel: com.mudal.tracker.presentation.home.HomeViewModel = hiltViewModel()
                        HomeScreen(
                            viewModel = homeViewModel,
                            navController = rootNavController ?: navController,
                            coverStyle = themeState.coverStyle,
                            blurEffects = themeState.blurEffectsEnabled,
                            onNavigateToSettings = {
                                navController.navigate("settings") {
                                    launchSingleTop = true
                                }
                            },
                            onNavigateToTransactions = {
                                navController.navigate("transactions") {
                                    launchSingleTop = true
                                }
                            },
                            onNavigateToTransactionsWithSearch = {
                                navController.navigate("transactions?focusSearch=true") {
                                    launchSingleTop = true
                                }
                            },
                            onNavigateToSubscriptions = {
                                navController.navigate("plans") {
                                    popUpTo(navController.graph.startDestinationId) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onNavigateToRecurring = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.RecurringTransactions
                                ) { launchSingleTop = true }
                            },
                            onNavigateToBudgets = {
                                navController.navigate("budgets") {
                                    popUpTo(navController.graph.startDestinationId) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onNavigateToLoans = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.Loans
                                ) { launchSingleTop = true }
                            },
                            onLoanClick = { loanId ->
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.LoanDetail(loanId)
                                ) { launchSingleTop = true }
                            },
                            onNavigateToManageAccounts = {
                                navController.navigate("manage_accounts") {
                                    launchSingleTop = true
                                }
                            },
                            onNavigateToAddScreen = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.AddTransaction()
                                ) { launchSingleTop = true }
                            },
                            onTransactionClick = { transactionId ->
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.TransactionDetail(transactionId)
                                ) { launchSingleTop = true }
                            },
                            onNavigateToTransactionGroups = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.TransactionGroups
                                ) { launchSingleTop = true }
                            },
                            onGroupClick = { groupId ->
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.TransactionGroupDetail(groupId)
                                ) { launchSingleTop = true }
                            },
                            onGoalClick = { goalId ->
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.GoalDetail(goalId)
                                ) { launchSingleTop = true }
                            },
                            onTransactionTypeClick = { type ->
                                val route = if (type != null) {
                                    "transactions?type=$type"
                                } else {
                                    "transactions"
                                }
                                navController.navigate(route) {
                                    launchSingleTop = true
                                }
                            },
                            onFabPositioned = { position ->
                                spotlightViewModel.updateFabPosition(position)
                            }
                        )
                    }
                )

                composable(
                    route = "transactions?category={category}&merchant={merchant}&period={period}&currency={currency}&focusSearch={focusSearch}&type={type}&startDate={startDate}&endDate={endDate}&account={account}&tag={tag}",
                    arguments = listOf(
                        navArgument("category") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("merchant") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("period") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("currency") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("focusSearch") {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                        navArgument("type") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("startDate") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("endDate") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("account") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("tag") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    ),
                    content = { backStackEntry: NavBackStackEntry ->
                        val category = backStackEntry.arguments?.getString("category")
                        val merchant = backStackEntry.arguments?.getString("merchant")
                        val period = backStackEntry.arguments?.getString("period")
                        val currency = backStackEntry.arguments?.getString("currency")
                        val focusSearch = backStackEntry.arguments?.getBoolean("focusSearch") ?: false
                        val transactionType = backStackEntry.arguments?.getString("type")
                        val startDate = backStackEntry.arguments?.getString("startDate")?.toLongOrNull()
                        val endDate = backStackEntry.arguments?.getString("endDate")?.toLongOrNull()
                        val account = backStackEntry.arguments?.getString("account")
                        val tag = backStackEntry.arguments?.getString("tag")

                        TransactionsScreen(
                            modifier = Modifier.imePadding(),
                            initialCategory = category,
                            initialMerchant = merchant,
                            initialPeriod = period,
                            initialCurrency = currency,
                            initialCustomStartEpochDay = startDate,
                            initialCustomEndEpochDay = endDate,
                            initialAccount = account,
                            initialTag = tag,
                            focusSearch = focusSearch,
                            initialTransactionType = transactionType,
                            // No back arrow for a plain tab tap; show it for a filtered
                            // drill-down (Home category/search) so the user can return. (#635)
                            showBackButton = category != null || merchant != null ||
                                period != null || currency != null || focusSearch ||
                                transactionType != null || startDate != null || endDate != null ||
                                account != null || tag != null,
                            // The bottom nav is overlaid on this route — always reserve clearance.
                            reserveBottomBarSpace = true,
                            onNavigateBack = {
                                navController.safePopBackStack()
                            },
                            onTransactionClick = { transactionId ->
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.TransactionDetail(transactionId)
                                ) { launchSingleTop = true }
                            },
                            onAddTransactionClick = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.AddTransaction()
                                ) { launchSingleTop = true }
                            },
                            onNavigateToSettings = {
                                navController.navigate("settings") {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                )

                composable(
                    route = "subscriptions",
                    content = { _: NavBackStackEntry ->
                        SubscriptionsScreen(
                            onNavigateBack = {
                                if (navController.currentBackStackEntry?.lifecycle?.currentState == androidx.lifecycle.Lifecycle.State.RESUMED) {
                                    if (!navController.popBackStack()) {
                                        navController.goHome()
                                    }
                                }
                            },
                            onAddSubscriptionClick = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.AddTransaction(startOnSubscription = true)
                                ) { launchSingleTop = true }
                            }
                        )
                    }
                )

                composable(
                    route = "budgets",
                    content = { _: NavBackStackEntry ->
                        com.mudal.tracker.presentation.budgetgroups.BudgetGroupsScreen(
                            showBackButton = false,
                            onNavigateToGroupEdit = { groupId ->
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.BudgetGroupEdit(groupId)
                                ) { launchSingleTop = true }
                            },
                            onNavigateToHistory = { groupId, year, month ->
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.BudgetHistory(groupId, year, month)
                                ) { launchSingleTop = true }
                            },
                            onNavigateToCategory = { category, yearMonth, currency ->
                                val encoded = java.net.URLEncoder.encode(category, "UTF-8")
                                navController.navigate("transactions?category=$encoded&period=$yearMonth&currency=$currency") {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                )

                composable(
                    route = "plans",
                    content = { _: NavBackStackEntry ->
                        com.mudal.tracker.presentation.plans.GoalsAndSubscriptionsScreen(
                            showBackButton = false,
                            onNavigateToGoal = { goalId ->
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.GoalDetail(goalId)
                                ) { launchSingleTop = true }
                            },
                            onNavigateToGoalEdit = { goalId ->
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.GoalEdit(goalId)
                                ) { launchSingleTop = true }
                            },
                            onAddSubscriptionClick = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.AddTransaction(startOnSubscription = true)
                                ) { launchSingleTop = true }
                            }
                        )
                    }
                )

                composable(
                    route = "analytics",
                    content = { _: NavBackStackEntry ->
                        com.mudal.tracker.ui.screens.analytics.AnalyticsScreen(
                            onNavigateToChat = {
                                navController.navigate("chat") {
                                    launchSingleTop = true
                                }
                            },
                            onNavigateToTransactions = { drill ->
                                val route = buildString {
                                    append("transactions")
                                    val params = mutableListOf<String>()
                                    drill.category?.let {
                                        val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                                        params.add("category=$encoded")
                                    }
                                    drill.merchant?.let {
                                        val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                                        params.add("merchant=$encoded")
                                    }
                                    drill.period?.let {
                                        params.add("period=$it")
                                    }
                                    drill.currency?.let {
                                        params.add("currency=$it")
                                    }
                                    drill.startDateEpochDay?.let {
                                        params.add("startDate=$it")
                                    }
                                    drill.endDateEpochDay?.let {
                                        params.add("endDate=$it")
                                    }
                                    drill.account?.let {
                                        params.add("account=${android.net.Uri.encode(it)}")
                                    }
                                    drill.tag?.let {
                                        params.add("tag=${android.net.Uri.encode(it)}")
                                    }
                                    drill.type?.let {
                                        params.add("type=$it")
                                    }
                                    if (params.isNotEmpty()) {
                                        append("?")
                                        append(params.joinToString("&"))
                                    }
                                }
                                navController.navigate(route) {
                                    launchSingleTop = true
                                }
                            },
                            onNavigateToHome = {
                                navController.goHome()
                            }
                        )
                    }
                )

                composable(
                    route = "chat",
                    content = { _: NavBackStackEntry ->
                        com.mudal.tracker.ui.screens.chat.ChatScreen(
                            modifier = Modifier.imePadding(),
                            onNavigateToSettings = {
                                navController.navigate("settings") {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                )

                composable(
                    route = "settings",
                    content = { _: NavBackStackEntry ->
                        SettingsScreen(
                            themeViewModel = themeViewModel,
                            showBackButton = false,
                            onNavigateBack = {
                                navController.safePopBackStack()
                            },
                            onNavigateToCategories = {
                                navController.navigate("categories") {
                                    launchSingleTop = true
                                }
                            },
                            onNavigateToUnrecognizedSms = {
                                navController.navigate("unrecognized_sms") {
                                    launchSingleTop = true
                                }
                            },
                            onNavigateToManageAccounts = {
                                navController.navigate("manage_accounts") {
                                    launchSingleTop = true
                                }
                            },
                            onNavigateToFaq = {
                                navController.navigate("faq") {
                                    launchSingleTop = true
                                }
                            },
                            onNavigateToRules = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.Rules
                                ) { launchSingleTop = true }
                            },
                            onNavigateToBudgets = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.BudgetGroups()
                                ) { launchSingleTop = true }
                            },
                            onNavigateToLoans = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.Loans
                                ) { launchSingleTop = true }
                            },
                            onNavigateToRecurring = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.RecurringTransactions
                                ) { launchSingleTop = true }
                            },
                            onNavigateToExchangeRates = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.ExchangeRates
                                ) { launchSingleTop = true }
                            },
                            onNavigateToAppearance = {
                                navController.navigate("appearance") {
                                    launchSingleTop = true
                                }
                            },
                            onNavigateToTransactionGroups = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.TransactionGroups
                                ) { launchSingleTop = true }
                            },
                            onNavigateToWebhooks = {
                                rootNavController?.navigate(
                                    com.mudal.tracker.navigation.Webhooks
                                ) { launchSingleTop = true }
                            }
                        )
                    }
                )

                composable(
                    route = "appearance",
                    content = { _: NavBackStackEntry ->
                        AppearanceScreen(
                            onNavigateBack = {
                                navController.safePopBackStack()
                            },
                            themeViewModel = themeViewModel
                        )
                    }
                )

                composable(
                    route = "categories",
                    content = { _: NavBackStackEntry ->
                        com.mudal.tracker.presentation.categories.CategoriesScreen(
                            onNavigateBack = {
                                navController.safePopBackStack()
                            }
                        )
                    }
                )

                composable(
                    route = "unrecognized_sms",
                    content = { _: NavBackStackEntry ->
                        com.mudal.tracker.ui.screens.unrecognized.UnrecognizedSmsScreen(
                            onNavigateBack = {
                                navController.safePopBackStack()
                            }
                        )
                    }
                )

                composable(
                    route = "faq",
                    content = { _: NavBackStackEntry ->
                        FAQScreen(
                            onNavigateBack = {
                                navController.safePopBackStack()
                            }
                        )
                    }
                )

                composable(
                    route = "manage_accounts",
                    content = { _: NavBackStackEntry ->
                        val viewModel: ManageAccountsViewModel = hiltViewModel()
                        ManageAccountsScreen(
                            viewModel = viewModel,
                            onNavigateBack = {
                                navController.safePopBackStack()
                            },
                            onNavigateToAddAccount = {
                                navController.navigate("add_account") {
                                    launchSingleTop = true
                                }
                            },
                            onNavigateToBalanceHistory = { bankName, accountLast4 ->
                                navController.navigate(
                                    "balance_history/${android.net.Uri.encode(bankName)}/${android.net.Uri.encode(accountLast4)}"
                                ) {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                )

                composable(
                    route = "balance_history/{bankName}/{accountLast4}",
                    arguments = listOf(
                        androidx.navigation.navArgument("bankName") { type = androidx.navigation.NavType.StringType },
                        androidx.navigation.navArgument("accountLast4") { type = androidx.navigation.NavType.StringType }
                    ),
                    content = { _: NavBackStackEntry ->
                        com.mudal.tracker.presentation.accounts.BalanceHistoryScreen(
                            onNavigateBack = {
                                navController.safePopBackStack()
                            }
                        )
                    }
                )

                composable(
                    route = "add_account",
                    content = { _: NavBackStackEntry ->
                        val viewModel: ManageAccountsViewModel = hiltViewModel()
                        AddAccountScreen(
                            viewModel = viewModel,
                            onNavigateBack = {
                                navController.safePopBackStack()
                            }
                        )
                    }
                )
            }

            // Bottom navigation OVERLAID on content
            // Wait for prefs so a hidden tab never flashes in on launch.
            if (!themeState.isLoading && baseRoute in listOf("home", "transactions", "budgets", "plans", "settings")) {
                MudalBottomNavigation(
                    navController = navController,
                    currentDestination = navBackStackEntry?.destination,
                    hiddenTabs = hiddenTabs,
                    blurEffects = themeState.blurEffectsEnabled,
                    hazeState = hazeState,
                    onAddClick = null,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            // Spotlight Tutorial overlay - outside Scaffold to overlay everything
            if (baseRoute == "home" && spotlightState.showTutorial && spotlightState.fabPosition != null) {
                val homeViewModel: com.mudal.tracker.presentation.home.HomeViewModel? =
                    navController.currentBackStackEntry?.let { hiltViewModel(it) }

                SpotlightTutorial(
                    isVisible = true,
                    targetPosition = spotlightState.fabPosition,
                    message = stringResource(R.string.spotlight_scan_sms),
                    onDismiss = {
                        spotlightViewModel.dismissTutorial()
                    },
                    onTargetClick = {
                        homeViewModel?.scanSmsMessages()
                    }
                )
            }
        }
    }
}
