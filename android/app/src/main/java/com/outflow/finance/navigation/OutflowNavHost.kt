package com.outflow.finance.navigation

import android.content.Context
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.util.lerp
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.outflow.domain.calculation.AnalyticsCalculator
import com.outflow.domain.calculation.SafeToSpendCalculator
import com.outflow.finance.worker.BudgetAlertWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import com.outflow.domain.model.Account
import com.outflow.domain.model.Budget
import com.outflow.domain.model.Category
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.SafeToSpendResult
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.model.TransactionStatus
import com.outflow.finance.core.database.DatabaseSeeder
import com.outflow.finance.core.designsystem.FloatingPillNavBar
import com.outflow.finance.core.designsystem.LocalReducedMotion
import com.outflow.finance.core.designsystem.LocalTabPageOffset
import com.outflow.finance.core.designsystem.OutflowMotionSpecs
import com.outflow.finance.core.designsystem.OutflowTab
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.preferences.UserPreferences
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.data.repository.AccountRepository
import com.outflow.finance.data.repository.BudgetRepository
import com.outflow.finance.data.repository.CategoryRepository
import com.outflow.finance.data.repository.TransactionRepository
import com.outflow.finance.feature.accounts.AccountsScreen
import com.outflow.finance.feature.analytics.AnalyticsScreen
import com.outflow.finance.feature.budgets.BudgetsScreen
import com.outflow.finance.feature.budgets.SafeToSpendScreen
import com.outflow.finance.feature.export.ExportScreen
import com.outflow.finance.feature.goals.SavingsGoalsScreen
import com.outflow.finance.feature.home.HomeScreen
import com.outflow.finance.feature.insights.AssistantChatScreen
import com.outflow.finance.feature.insights.InsightsScreen
import com.outflow.finance.feature.onboarding.OnboardingScreen
import com.outflow.finance.feature.onboarding.OnboardingSetupData
import com.outflow.finance.feature.permissions.PermissionSetupResult
import com.outflow.finance.feature.permissions.PermissionsSetupScreen
import com.outflow.finance.feature.review.ReviewQueueScreen
import com.outflow.finance.feature.settings.SettingsScreen
import com.outflow.finance.feature.splash.WelcomeScreen
import com.outflow.finance.feature.subscriptions.SubscriptionsScreen
import com.outflow.finance.feature.transactions.AddExpenseScreen
import com.outflow.finance.feature.transactions.PaymentDetailScreen
import com.outflow.finance.feature.transactions.TransactionsScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

object OutflowRoutes {
    const val WELCOME = "welcome"
    const val ONBOARDING = "onboarding"
    const val PERMISSIONS = "permissions"
    const val HOME = "home"
    const val TRANSACTIONS = "transactions"
    const val TRANSACTIONS_PATTERN = "transactions?categoryId={categoryId}"
    const val ANALYTICS = "analytics"
    const val BUDGETS = "budgets"
    const val ADD_EXPENSE = "add_expense"
    const val ADD_EXPENSE_PATTERN = "add_expense?txId={txId}"
    const val PAYMENT_DETAIL = "payment_detail"
    const val PAYMENT_DETAIL_PATTERN = "payment_detail/{txId}"
    const val SAFE_TO_SPEND = "safe_to_spend"
    const val ACCOUNTS = "accounts"
    const val SUBSCRIPTIONS = "subscriptions"
    const val GOALS = "goals"
    const val INSIGHTS = "insights"
    const val ASSISTANT_CHAT = "assistant_chat"
    const val ASSISTANT_CHAT_PATTERN = "assistant_chat?prompt={prompt}"
    const val REVIEW_QUEUE = "review_queue"
    const val SETTINGS = "settings"
    const val EXPORT = "export"

    fun transactions(categoryId: String? = null): String =
        if (categoryId.isNullOrBlank()) TRANSACTIONS else "$TRANSACTIONS?categoryId=$categoryId"

    fun addExpense(txId: String? = null): String =
        if (txId.isNullOrBlank()) ADD_EXPENSE else "$ADD_EXPENSE?txId=$txId"

    fun paymentDetail(txId: String): String = "$PAYMENT_DETAIL/$txId"

    fun assistantChat(prompt: String? = null): String =
        if (prompt.isNullOrBlank()) ASSISTANT_CHAT else "$ASSISTANT_CHAT?prompt=${Uri.encode(prompt)}"
}

data class ShellUiState(
    val preferences: UserPreferences = UserPreferences(),
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val transactions: List<Transaction> = emptyList(),
    val totalBalancePaise: Long = 0L,
    val safeToSpend: SafeToSpendResult = SafeToSpendResult(0L, 0L, 0L, 1, 0L, 0L, 0),
    val currentMonthLabel: String = ""
)

@HiltViewModel
class OutflowShellViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val databaseSeeder: DatabaseSeeder,
    private val preferencesRepository: UserPreferencesRepository,
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetRepository: BudgetRepository,
    private val clockProvider: ClockProvider
) : ViewModel() {

    private val safeToSpendCalculator = SafeToSpendCalculator(clockProvider)

    init {
        viewModelScope.launch {
            databaseSeeder.seedIfEmpty()
        }
    }

    val uiState: StateFlow<ShellUiState> = combine(
        preferencesRepository.preferences,
        accountRepository.observeActive(),
        categoryRepository.observeActive(),
        transactionRepository.observeAll(),
        budgetRepository.observeAll()
    ) { prefs, accounts, categories, transactions, budgets ->
        val nowMs = clockProvider.nowMillis()
        val today = clockProvider.today()
        val ym = YearMonth.from(today)
        val monthLabel = "${ym.atDay(1).format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))} – ${ym.atEndOfMonth().format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))}"

        val totalBalance = accounts.filter { it.includedInTotals && !it.isArchived }.sumOf { acc ->
            AnalyticsCalculator.computeAccountSummary(acc, transactions).effectiveBalancePaise
        }

        val overallBudgetLimit = budgets
            .filter { it.categoryId == null && nowMs in it.periodStartEpochMs..it.periodEndEpochMs }
            .maxByOrNull { it.updatedAtEpochMs }
            ?.limitPaise
            ?: budgets.filter { it.categoryId == null }.maxByOrNull { it.updatedAtEpochMs }?.limitPaise
            ?: 0L

        val safeToSpend = safeToSpendCalculator.calculateForCurrentMonth(
            monthlyBudgetPaise = overallBudgetLimit,
            transactions = transactions,
            asOfDate = today
        )

        ShellUiState(
            preferences = prefs,
            accounts = accounts,
            categories = categories,
            transactions = transactions,
            totalBalancePaise = totalBalance,
            safeToSpend = safeToSpend,
            currentMonthLabel = monthLabel
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ShellUiState())

    fun saveOnboarding(data: OnboardingSetupData) {
        viewModelScope.launch {
            databaseSeeder.seedIfEmpty()
            if (data.userName.isNotBlank()) {
                preferencesRepository.setUserName(data.userName)
            }
            if (data.openingBalancePaise > 0L) {
                val primary = accountRepository.getById(DatabaseSeeder.DEFAULT_BANK_ACCOUNT_ID)
                if (primary != null) {
                    accountRepository.upsert(primary.copy(openingBalancePaise = data.openingBalancePaise))
                }
            }
            if (data.monthlyBudgetPaise > 0L) {
                val today = clockProvider.today()
                val zone = clockProvider.zoneId()
                val ym = YearMonth.from(today)
                val startMs = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val endMs = ym.atEndOfMonth().atTime(23, 59, 59).atZone(zone).toInstant().toEpochMilli()
                val now = clockProvider.nowMillis()
                budgetRepository.upsert(
                    Budget(
                        id = "budget_overall_${ym.year}_${ym.monthValue}",
                        categoryId = null,
                        periodStartEpochMs = startMs,
                        periodEndEpochMs = endMs,
                        limitPaise = data.monthlyBudgetPaise,
                        createdAtEpochMs = now,
                        updatedAtEpochMs = now
                    )
                )
            }
            preferencesRepository.setOnboardingCompleted(true)
        }
    }

    fun skipOnboarding() {
        viewModelScope.launch {
            databaseSeeder.seedIfEmpty()
            preferencesRepository.setOnboardingCompleted(true)
        }
    }

    fun savePermissions(result: PermissionSetupResult) {
        viewModelScope.launch {
            preferencesRepository.setSmsTrackingEnabled(result.smsEnabled)
            preferencesRepository.setNotificationTrackingEnabled(result.notificationListenerEnabled)
            preferencesRepository.setBiometricEnabled(result.biometricEnabled)
        }
    }

    fun upsertTransaction(tx: Transaction) {
        viewModelScope.launch {
            transactionRepository.upsert(tx)
            if (tx.direction == TransactionDirection.EXPENSE && uiState.value.preferences.budgetAlertsEnabled) {
                WorkManager.getInstance(appContext).enqueueUniqueWork(
                    BudgetAlertWorker.UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<BudgetAlertWorker>().build()
                )
            }
        }
    }

    fun deleteTransaction(txId: String) {
        viewModelScope.launch {
            transactionRepository.deleteById(txId)
        }
    }
}

@Composable
fun OutflowNavHost(
    onboardingCompleted: Boolean,
    navController: NavHostController = rememberNavController(),
    shellViewModel: OutflowShellViewModel = hiltViewModel()
) {
    val shellState by shellViewModel.uiState.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val scope = rememberCoroutineScope()

    val startDestination = remember {
        if (onboardingCompleted) OutflowRoutes.HOME else OutflowRoutes.WELCOME
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { OutflowTab.entries.size })
    var transactionsFilterCategoryId by remember { mutableStateOf<String?>(null) }

    val isMainTabsRoute = currentRoute == OutflowRoutes.HOME
    val selectedTab: OutflowTab? = if (isMainTabsRoute) {
        OutflowTab.entries.getOrElse(pagerState.currentPage) { OutflowTab.HOME }
    } else {
        null
    }

    val reducedMotion = shellState.preferences.reducedMotion

    // Plasma velvety fluid spring specs across the entire app navigation graph
    val iosPushOffsetSpring = remember {
        spring<IntOffset>(dampingRatio = 0.92f, stiffness = 215f)
    }
    val iosPushScaleSpring = remember {
        spring<Float>(dampingRatio = 0.92f, stiffness = 215f)
    }
    val iosModalOffsetSpring = remember {
        spring<IntOffset>(dampingRatio = 0.88f, stiffness = 225f)
    }
    val iosModalScaleSpring = remember {
        spring<Float>(dampingRatio = 0.88f, stiffness = 225f)
    }
    val iosTabSpring = remember { OutflowMotionSpecs.tabSpring }

    fun navigateToTab(tab: OutflowTab, categoryFilterId: String? = null) {
        if (tab == OutflowTab.TRANSACTIONS) {
            transactionsFilterCategoryId = categoryFilterId
        }
        if (currentRoute != OutflowRoutes.HOME) {
            navController.popBackStack(OutflowRoutes.HOME, inclusive = false)
        }
        scope.launch {
            if (reducedMotion) {
                pagerState.scrollToPage(tab.ordinal)
            } else {
                pagerState.animateScrollToPage(
                    page = tab.ordinal,
                    animationSpec = iosTabSpring
                )
            }
        }
    }

    val bgColor = OutflowTheme.colors.background

    CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                if (reducedMotion) {
                    fadeIn(tween(140))
                } else {
                    val targetRoute = targetState.destination.route
                    when {
                        // Plasma-tuned iOS Modal Card Sheet slide-up for Add Expense
                        targetRoute?.startsWith(OutflowRoutes.ADD_EXPENSE) == true ->
                            slideInVertically(iosModalOffsetSpring) { it } +
                                scaleIn(iosModalScaleSpring, initialScale = 0.96f) +
                                fadeIn(tween(200))
                        // Plasma-tuned fluid spring push from right with subtle bloom
                        else ->
                            slideInHorizontally(iosPushOffsetSpring) { it } +
                                scaleIn(iosPushScaleSpring, initialScale = 0.96f) +
                                fadeIn(tween(200))
                    }
                }
            },
            exitTransition = {
                if (reducedMotion) {
                    fadeOut(tween(140))
                } else {
                    val targetRoute = targetState.destination.route
                    when {
                        // iOS modal background recess: scale down to 0.92x + dim
                        targetRoute?.startsWith(OutflowRoutes.ADD_EXPENSE) == true ->
                            scaleOut(iosModalScaleSpring, targetScale = 0.92f) +
                                fadeOut(tween(240), targetAlpha = 0.72f)
                        // iOS UINavigationController 30% parallax push-back + subtle depth scale
                        else ->
                            slideOutHorizontally(iosPushOffsetSpring) { -(it * 0.30f).toInt() } +
                                scaleOut(iosPushScaleSpring, targetScale = 0.96f) +
                                fadeOut(tween(240), targetAlpha = 0.84f)
                    }
                }
            },
            popEnterTransition = {
                if (reducedMotion) {
                    fadeIn(tween(140))
                } else {
                    val fromRoute = initialState.destination.route
                    when {
                        fromRoute?.startsWith(OutflowRoutes.ADD_EXPENSE) == true ->
                            scaleIn(iosModalScaleSpring, initialScale = 0.92f) +
                                fadeIn(tween(240), initialAlpha = 0.72f)
                        else ->
                            slideInHorizontally(iosPushOffsetSpring) { -(it * 0.30f).toInt() } +
                                scaleIn(iosPushScaleSpring, initialScale = 0.96f) +
                                fadeIn(tween(220), initialAlpha = 0.84f)
                    }
                }
            },
            popExitTransition = {
                if (reducedMotion) {
                    fadeOut(tween(140))
                } else {
                    val fromRoute = initialState.destination.route
                    when {
                        fromRoute?.startsWith(OutflowRoutes.ADD_EXPENSE) == true ->
                            slideOutVertically(iosModalOffsetSpring) { it } + fadeOut(tween(180))
                        else ->
                            slideOutHorizontally(iosPushOffsetSpring) { it } + fadeOut(tween(180))
                    }
                }
            }
        ) {
            composable(OutflowRoutes.WELCOME) {
                WelcomeScreen(
                    onGetStarted = {
                        navController.navigate(OutflowRoutes.ONBOARDING) {
                            popUpTo(OutflowRoutes.WELCOME) { inclusive = true }
                        }
                    }
                )
            }

            composable(OutflowRoutes.ONBOARDING) {
                OnboardingScreen(
                    onComplete = { setupData ->
                        shellViewModel.saveOnboarding(setupData)
                        navController.navigate(OutflowRoutes.PERMISSIONS) {
                            popUpTo(OutflowRoutes.ONBOARDING) { inclusive = true }
                        }
                    },
                    onSkip = {
                        shellViewModel.skipOnboarding()
                        navController.navigate(OutflowRoutes.HOME) {
                            popUpTo(OutflowRoutes.ONBOARDING) { inclusive = true }
                        }
                    }
                )
            }

            composable(OutflowRoutes.PERMISSIONS) {
                PermissionsSetupScreen(
                    onFinish = { result ->
                        shellViewModel.savePermissions(result)
                        navController.navigate(OutflowRoutes.HOME) {
                            popUpTo(OutflowRoutes.PERMISSIONS) { inclusive = true }
                        }
                    },
                    onContinueManualMode = {
                        navController.navigate(OutflowRoutes.HOME) {
                            popUpTo(OutflowRoutes.PERMISSIONS) { inclusive = true }
                        }
                    }
                )
            }

            composable(OutflowRoutes.HOME) {
                // Multi-plane Plasma-style HorizontalPager:
                // Each tab receives a zero-recomposition LocalTabPageOffset lambda so its hero card
                // sweeps in 3D while lower sections follow with staggered parallax.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgColor)
                ) {
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 2,
                        userScrollEnabled = !reducedMotion,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        CompositionLocalProvider(
                            LocalReducedMotion provides reducedMotion,
                            LocalTabPageOffset provides {
                                (page - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                            }
                        ) {
                            when (OutflowTab.entries[page]) {
                                OutflowTab.HOME -> HomeScreen(
                                    onAddExpense = { navController.navigate(OutflowRoutes.addExpense()) },
                                    onOpenAnalytics = { navigateToTab(OutflowTab.ANALYTICS) },
                                    onOpenSafeToSpend = { navController.navigate(OutflowRoutes.SAFE_TO_SPEND) },
                                    onOpenTransactions = { navigateToTab(OutflowTab.TRANSACTIONS) },
                                    onOpenTransactionDetail = { id -> navController.navigate(OutflowRoutes.paymentDetail(id)) },
                                    onOpenAccounts = { navController.navigate(OutflowRoutes.ACCOUNTS) },
                                    onOpenInsights = { navController.navigate(OutflowRoutes.INSIGHTS) },
                                    onOpenSettings = { navController.navigate(OutflowRoutes.SETTINGS) }
                                )
                                OutflowTab.TRANSACTIONS -> TransactionsScreen(
                                    onAddExpense = { navController.navigate(OutflowRoutes.addExpense()) },
                                    onOpenTransactionDetail = { id -> navController.navigate(OutflowRoutes.paymentDetail(id)) },
                                    initialCategoryId = transactionsFilterCategoryId
                                )
                                OutflowTab.ANALYTICS -> AnalyticsScreen(
                                    onOpenCategoryTransactions = { catId ->
                                        navigateToTab(OutflowTab.TRANSACTIONS, categoryFilterId = catId)
                                    }
                                )
                                OutflowTab.BUDGETS -> BudgetsScreen(
                                    onOpenSafeToSpend = { navController.navigate(OutflowRoutes.SAFE_TO_SPEND) }
                                )
                            }
                        }
                    }
                }
            }

            composable(
                route = OutflowRoutes.ADD_EXPENSE_PATTERN,
                arguments = listOf(
                    navArgument("txId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { entry ->
                val txId = entry.arguments?.getString("txId")
                val editing = txId?.let { id -> shellState.transactions.firstOrNull { it.id == id } }
                val budgetRemaining = shellState.safeToSpend.takeIf { it.monthlyBudgetPaise > 0L }?.remainingBudgetPaise
                AddExpenseScreen(
                    categories = shellState.categories,
                    accounts = shellState.accounts,
                    currentTotalBalancePaise = shellState.totalBalancePaise,
                    monthlyBudgetRemainingPaise = budgetRemaining,
                    editingTransaction = editing,
                    onSave = { tx ->
                        shellViewModel.upsertTransaction(tx)
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = OutflowRoutes.PAYMENT_DETAIL_PATTERN,
                arguments = listOf(navArgument("txId") { type = NavType.StringType })
            ) { entry ->
                val txId = entry.arguments?.getString("txId").orEmpty()
                val tx = shellState.transactions.firstOrNull { it.id == txId }
                if (tx == null) {
                    LaunchedEffect(txId) { navController.popBackStack() }
                } else {
                    val cat = shellState.categories.firstOrNull { it.id == tx.categoryId }
                    val acc = shellState.accounts.firstOrNull { it.id == tx.accountId }
                    val budgetRemaining = shellState.safeToSpend.takeIf { it.monthlyBudgetPaise > 0L }?.remainingBudgetPaise
                    PaymentDetailScreen(
                        transaction = tx,
                        category = cat,
                        account = acc,
                        monthlyBudgetRemainingPaise = budgetRemaining,
                        privateMode = shellState.preferences.privateMode,
                        onEdit = { navController.navigate(OutflowRoutes.addExpense(tx.id)) },
                        onDelete = {
                            shellViewModel.deleteTransaction(tx.id)
                            navController.popBackStack()
                        },
                        onDone = { navController.popBackStack() }
                    )
                }
            }

            composable(OutflowRoutes.SAFE_TO_SPEND) {
                SafeToSpendScreen(
                    safeToSpend = shellState.safeToSpend,
                    periodLabel = shellState.currentMonthLabel,
                    privateMode = shellState.preferences.privateMode,
                    onBack = { navController.popBackStack() },
                    onViewBudgets = {
                        navController.popBackStack()
                        navigateToTab(OutflowTab.BUDGETS)
                    }
                )
            }

            composable(OutflowRoutes.ACCOUNTS) {
                AccountsScreen(onBack = { navController.popBackStack() })
            }

            composable(OutflowRoutes.SUBSCRIPTIONS) {
                SubscriptionsScreen(onBack = { navController.popBackStack() })
            }

            composable(OutflowRoutes.GOALS) {
                SavingsGoalsScreen(onBack = { navController.popBackStack() })
            }

            composable(OutflowRoutes.INSIGHTS) {
                InsightsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenAssistantChat = { prompt ->
                        navController.navigate(OutflowRoutes.assistantChat(prompt))
                    }
                )
            }

            composable(
                route = OutflowRoutes.ASSISTANT_CHAT_PATTERN,
                arguments = listOf(
                    navArgument("prompt") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { entry ->
                val initialPrompt = entry.arguments?.getString("prompt")
                AssistantChatScreen(
                    initialPrompt = initialPrompt,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(OutflowRoutes.REVIEW_QUEUE) {
                ReviewQueueScreen(onBack = { navController.popBackStack() })
            }

            composable(OutflowRoutes.SETTINGS) {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenAccounts = { navController.navigate(OutflowRoutes.ACCOUNTS) },
                    onOpenSubscriptions = { navController.navigate(OutflowRoutes.SUBSCRIPTIONS) },
                    onOpenGoals = { navController.navigate(OutflowRoutes.GOALS) },
                    onOpenInsights = { navController.navigate(OutflowRoutes.INSIGHTS) },
                    onOpenReviewQueue = { navController.navigate(OutflowRoutes.REVIEW_QUEUE) },
                    onOpenPermissions = { navController.navigate(OutflowRoutes.PERMISSIONS) },
                    onOpenExport = { navController.navigate(OutflowRoutes.EXPORT) }
                )
            }

            composable(OutflowRoutes.EXPORT) {
                ExportScreen(onBack = { navController.popBackStack() })
            }
        }

        AnimatedVisibility(
            visible = selectedTab != null,
            enter = if (reducedMotion) {
                fadeIn(tween(140))
            } else {
                slideInVertically(
                    spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
                ) { it } + fadeIn(tween(180))
            },
            exit = if (reducedMotion) {
                fadeOut(tween(140))
            } else {
                slideOutVertically(
                    spring(dampingRatio = 0.94f, stiffness = Spring.StiffnessMedium)
                ) { it } + fadeOut(tween(150))
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            if (selectedTab != null) {
                FloatingPillNavBar(
                    selectedTab = selectedTab,
                    pageProgressProvider = {
                        pagerState.currentPage + pagerState.currentPageOffsetFraction
                    },
                    onScrubProgress = { rawProgress ->
                        // Live-scrub the HorizontalPager 1:1 continuously across all 4 pages (offset always in -0.5..0.5)
                        val clamped = rawProgress.coerceIn(0f, OutflowTab.entries.lastIndex.toFloat())
                        val pageIdx = clamped.roundToInt().coerceIn(0, OutflowTab.entries.lastIndex)
                        val offset = (clamped - pageIdx).coerceIn(-0.5f, 0.5f)
                        scope.launch {
                            pagerState.scrollToPage(pageIdx, offset)
                        }
                    },
                    onSelectTab = { tab -> navigateToTab(tab) }
                )
            }
        }
    }
    }
}
