package com.outflow.finance.feature.insights

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.intelligence.LocalFinancialQueryEngine
import com.outflow.domain.model.Account
import com.outflow.domain.model.Category
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.SavingsGoal
import com.outflow.domain.model.Subscription
import com.outflow.domain.model.Transaction
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.iosPressScale
import com.outflow.finance.core.designsystem.plasmaScreenReveal
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.data.repository.AccountRepository
import com.outflow.finance.data.repository.BudgetRepository
import com.outflow.finance.data.repository.CategoryRepository
import com.outflow.finance.data.repository.SavingsGoalRepository
import com.outflow.finance.data.repository.SubscriptionRepository
import com.outflow.finance.data.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

data class AssistantChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isFromUser: Boolean,
    val text: String,
    val timestampEpochMs: Long,
    val highlightedAmountPaise: Long? = null,
    val isSensitiveFinancialData: Boolean = false
)

data class AssistantChatUiState(
    val messages: List<AssistantChatMessage> = emptyList(),
    val suggestedPrompts: List<String> = DEFAULT_PROMPTS,
    val privateMode: Boolean = false,
    val isReady: Boolean = false
) {
    companion object {
        val DEFAULT_PROMPTS = listOf(
            "What is my Safe to Spend today?",
            "Where did most of my money go?",
            "What is my current balance?",
            "Compare this month vs last month",
            "How does Safe to Spend work?"
        )
    }
}

@HiltViewModel
class AssistantChatViewModel @Inject constructor(
    transactionRepository: TransactionRepository,
    accountRepository: AccountRepository,
    budgetRepository: BudgetRepository,
    subscriptionRepository: SubscriptionRepository,
    categoryRepository: CategoryRepository,
    savingsGoalRepository: SavingsGoalRepository,
    preferencesRepository: UserPreferencesRepository,
    private val clockProvider: ClockProvider
) : ViewModel() {

    private val queryEngine = LocalFinancialQueryEngine(clockProvider)

    private data class FinancialSnapshot(
        val transactions: List<Transaction> = emptyList(),
        val accounts: List<Account> = emptyList(),
        val categories: List<Category> = emptyList(),
        val subscriptions: List<Subscription> = emptyList(),
        val savingsGoals: List<SavingsGoal> = emptyList(),
        val monthlyBudgetPaise: Long? = null,
        val userName: String = "",
        val privateMode: Boolean = false,
        val loaded: Boolean = false
    )

    private val snapshotFlow: StateFlow<FinancialSnapshot> = combine(
        combine(
            transactionRepository.observeAll(),
            accountRepository.observeActive(),
            categoryRepository.observeAll(),
            budgetRepository.observeAll()
        ) { txs, accs, cats, budgets -> Quad(txs, accs, cats, budgets) },
        subscriptionRepository.observeAll(),
        savingsGoalRepository.observeAll(),
        preferencesRepository.preferences
    ) { quad, subs, goals, prefs ->
        val nowMs = clockProvider.nowMillis()
        val overallBudget = quad.budgets
            .filter { it.categoryId == null && nowMs in it.periodStartEpochMs..it.periodEndEpochMs }
            .maxByOrNull { it.updatedAtEpochMs }
            ?.limitPaise
            ?: quad.budgets.filter { it.categoryId == null }.maxByOrNull { it.updatedAtEpochMs }?.limitPaise

        FinancialSnapshot(
            transactions = quad.txs,
            accounts = quad.accs,
            categories = quad.cats,
            subscriptions = subs,
            savingsGoals = goals,
            monthlyBudgetPaise = overallBudget,
            userName = prefs.userName,
            privateMode = prefs.privateMode,
            loaded = true
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FinancialSnapshot())

    private val chatMessages = MutableStateFlow<List<AssistantChatMessage>>(emptyList())
    private val followUpPrompts = MutableStateFlow(AssistantChatUiState.DEFAULT_PROMPTS)

    val uiState: StateFlow<AssistantChatUiState> = combine(
        snapshotFlow,
        chatMessages,
        followUpPrompts
    ) { snap, msgs, prompts ->
        val displayedMessages = if (msgs.isEmpty()) {
            listOf(buildWelcomeMessage(snap.userName))
        } else {
            msgs
        }
        AssistantChatUiState(
            messages = displayedMessages,
            suggestedPrompts = prompts,
            privateMode = snap.privateMode,
            isReady = snap.loaded
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssistantChatUiState())

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isBlank()) return

        val snap = snapshotFlow.value
        val now = clockProvider.nowMillis()

        val answer = queryEngine.answer(
            question = text,
            transactions = snap.transactions,
            subscriptions = snap.subscriptions,
            categories = snap.categories,
            monthlyBudgetPaise = snap.monthlyBudgetPaise,
            accounts = snap.accounts,
            savingsGoals = snap.savingsGoals,
            userName = snap.userName
        )

        val userBubble = AssistantChatMessage(
            isFromUser = true,
            text = text,
            timestampEpochMs = now
        )
        val assistantBubble = AssistantChatMessage(
            isFromUser = false,
            text = answer.answerText,
            timestampEpochMs = now + 1L,
            highlightedAmountPaise = answer.matchedAmountPaise,
            isSensitiveFinancialData = answer.isSensitiveFinancialData
        )

        chatMessages.update { existing ->
            val base = if (existing.isEmpty()) listOf(buildWelcomeMessage(snap.userName)) else existing
            base + userBubble + assistantBubble
        }
        if (answer.followUpPrompts.isNotEmpty()) {
            followUpPrompts.value = answer.followUpPrompts
        }
    }

    fun clearChat() {
        chatMessages.value = emptyList()
        followUpPrompts.value = AssistantChatUiState.DEFAULT_PROMPTS
    }

    private fun buildWelcomeMessage(userName: String): AssistantChatMessage {
        val greeting = if (userName.isNotBlank()) "Hi ${userName.trim()}!" else "Hi there!"
        return AssistantChatMessage(
            id = "assistant_welcome",
            isFromUser = false,
            text = "$greeting I'm your private, 100% on-device Financial Assistant.\n\nAsk me anything about your spending, balance, Safe to Spend limit, merchants, subscriptions, savings goals, or any doubts about how Outflow works.",
            timestampEpochMs = clockProvider.nowMillis(),
            isSensitiveFinancialData = false
        )
    }

    private data class Quad<A, B, C, D>(val txs: A, val accs: B, val cats: C, val budgets: D)
}

@Composable
fun AssistantChatScreen(
    initialPrompt: String? = null,
    onBack: () -> Unit,
    viewModel: AssistantChatViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = OutflowTheme.colors
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    var draft by rememberSaveable { mutableStateOf("") }
    var consumedInitialPrompt by rememberSaveable { mutableStateOf(false) }

    val timeFormatter = remember { DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH) }
    val zone = remember { java.time.ZoneId.systemDefault() }

    // If user tapped a quick prompt on Insights, send it automatically once DB snapshot is ready
    LaunchedEffect(state.isReady, initialPrompt) {
        if (state.isReady && !consumedInitialPrompt && !initialPrompt.isNullOrBlank()) {
            consumedInitialPrompt = true
            viewModel.sendMessage(initialPrompt)
        }
    }

    // Smoothly auto-scroll to newest bubble whenever a message arrives
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    fun submitDraft() {
        val text = draft.trim()
        if (text.isBlank()) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        viewModel.sendMessage(text)
        draft = ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.inkPrimary
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(colors.accentPrimary, colors.accentSecondary))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Financial Assistant",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = colors.income,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "100% on-device • Private",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkSecondary
                    )
                }
            }
            if (state.messages.size > 1) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.clearChat()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "Clear chat",
                        tint = colors.inkSecondary
                    )
                }
            }
        }

        // Message list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.messages, key = { it.id }) { msg ->
                val timeLabel = remember(msg.timestampEpochMs) {
                    Instant.ofEpochMilli(msg.timestampEpochMs).atZone(zone).toLocalTime().format(timeFormatter)
                }
                ChatBubbleItem(
                    message = msg,
                    timeLabel = timeLabel,
                    privateMode = state.privateMode,
                    modifier = Modifier.plasmaScreenReveal(order = 0)
                )
            }
        }

        // Contextual follow-up chips
        if (state.suggestedPrompts.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.suggestedPrompts, key = { it }) { prompt ->
                    val chipInteraction = remember { MutableInteractionSource() }
                    Surface(
                        modifier = Modifier
                            .iosPressScale(pressedScale = 0.95f, interactionSource = chipInteraction)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(
                                interactionSource = chipInteraction,
                                indication = null
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.sendMessage(prompt)
                            },
                        shape = RoundedCornerShape(20.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.divider)
                    ) {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }

        // Bottom composer bar
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            shape = RoundedCornerShape(26.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.divider),
            shadowElevation = if (colors.isDark) 0.dp else 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            text = "Ask anything about your money...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkMuted
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.inkPrimary),
                        cursorBrush = SolidColor(colors.accentPrimary),
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(onSend = { submitDraft() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                val canSend = draft.isNotBlank()
                val sendInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .iosPressScale(enabled = canSend, pressedScale = 0.90f, interactionSource = sendInteraction)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (canSend) {
                                Brush.linearGradient(listOf(colors.accentPrimary, colors.accentSecondary))
                            } else {
                                Brush.linearGradient(listOf(colors.divider, colors.divider))
                            }
                        )
                        .clickable(
                            interactionSource = sendInteraction,
                            indication = null,
                            enabled = canSend,
                            onClick = { submitDraft() }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send message",
                        tint = if (canSend) Color.White else colors.inkMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(
    message: AssistantChatMessage,
    timeLabel: String,
    privateMode: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = OutflowTheme.colors

    if (message.isFromUser) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.widthIn(max = 290.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(
                            RoundedCornerShape(
                                topStart = 20.dp,
                                topEnd = 6.dp,
                                bottomEnd = 20.dp,
                                bottomStart = 20.dp
                            )
                        )
                        .background(
                            Brush.linearGradient(listOf(colors.accentPrimary, colors.accentSecondary))
                        )
                        .padding(horizontal = 16.dp, vertical = 11.dp)
                ) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
        }
    } else {
        val masked = privateMode && message.isSensitiveFinancialData
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(colors.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.widthIn(max = 305.dp)) {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 6.dp,
                        topEnd = 20.dp,
                        bottomEnd = 20.dp,
                        bottomStart = 20.dp
                    ),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.divider.copy(alpha = if (colors.isDark) 0.7f else 0.85f)),
                    shadowElevation = if (colors.isDark) 0.dp else 1.dp
                ) {
                    Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
                        if (message.highlightedAmountPaise != null && !masked) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.accentSoft)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = IndianRupeeFormatter.formatPaise(message.highlightedAmountPaise),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.accentPrimary
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Text(
                            text = if (masked) {
                                "Private Mode is active — disable it on the Home screen to view financial answers here. You can still ask general questions about how Outflow works."
                            } else {
                                message.text
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }
    }
}
