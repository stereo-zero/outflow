package com.outflow.finance.feature.onboarding

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import com.outflow.finance.core.designsystem.LocalTabPageOffset
import com.outflow.finance.core.designsystem.plasmaHeroCardMotion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowPrimaryButton
import com.outflow.finance.core.designsystem.OutflowTheme
import kotlinx.coroutines.launch

data class OnboardingSetupData(
    val userName: String,
    val openingBalancePaise: Long,
    val monthlyBudgetPaise: Long
)

private data class OnboardingSlide(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val highlight: String
)

private val slides = listOf(
    OnboardingSlide(
        icon = Icons.Rounded.AutoAwesome,
        title = "Automatic expense tracking",
        subtitle = "Detect Indian bank SMS and UPI payment notifications automatically, or log cash spends in seconds.",
        highlight = "Works with SBI, HDFC, ICICI, Axis, GPay, PhonePe & Paytm"
    ),
    OnboardingSlide(
        icon = Icons.Rounded.BarChart,
        title = "Clear spending insights",
        subtitle = "See where every rupee goes with category breakdowns, daily trends, and spending heatmaps.",
        highlight = "Real math in integer paise — zero rounding drift"
    ),
    OnboardingSlide(
        icon = Icons.Rounded.AccountBalanceWallet,
        title = "Safe to Spend every day",
        subtitle = "Set a monthly budget and instantly know how much you can comfortably spend today.",
        highlight = "Adapts automatically as days and expenses move"
    ),
    OnboardingSlide(
        icon = Icons.Rounded.Lock,
        title = "100% local & encrypted",
        subtitle = "Your financial data never leaves your phone. Encrypted on-device with SQLCipher & Android Keystore.",
        highlight = "Zero servers, zero ads, zero tracking"
    )
)

@Composable
fun OnboardingScreen(
    onComplete: (OnboardingSetupData) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OutflowTheme.colors
    val pageCount = slides.size + 1 // 4 feature slides + 1 profile/setup slide
    val pagerState = rememberPagerState(pageCount = { pageCount })
    val scope = rememberCoroutineScope()

    var userName by remember { mutableStateOf("") }
    var openingBalanceText by remember { mutableStateOf("") }
    var monthlyBudgetText by remember { mutableStateOf("25000") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = OutflowDimens.ScreenHorizontal, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onSkip) {
                Text(
                    text = "Skip",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.inkSecondary
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { page ->
            CompositionLocalProvider(
                LocalTabPageOffset provides {
                    (page - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                }
            ) {
                Box(modifier = Modifier.fillMaxSize().plasmaHeroCardMotion()) {
                    if (page < slides.size) {
                        SlideContent(slide = slides[page])
                    } else {
                        SetupFormContent(
                            userName = userName,
                            onUserNameChange = { userName = it },
                            openingBalanceText = openingBalanceText,
                            onOpeningBalanceChange = { openingBalanceText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            monthlyBudgetText = monthlyBudgetText,
                            onMonthlyBudgetChange = { monthlyBudgetText = it.filter { ch -> ch.isDigit() || ch == '.' } }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Page indicator dots (fluid spring width)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(pageCount) { idx ->
                val active = pagerState.currentPage == idx
                val dotWidth by animateDpAsState(
                    targetValue = if (active) 24.dp else 7.dp,
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 240f),
                    label = "onboardingDotWidth"
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(dotWidth)
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(if (active) colors.accentPrimary else colors.divider)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        val isLastPage = pagerState.currentPage == pageCount - 1
        OutflowPrimaryButton(
            text = if (isLastPage) "Continue to permissions" else "Next",
            trailingIcon = Icons.AutoMirrored.Rounded.ArrowForward,
            onClick = {
                if (!isLastPage) {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                } else {
                    val balancePaise = parseRupeesToPaise(openingBalanceText)
                    val budgetPaise = parseRupeesToPaise(monthlyBudgetText)
                    onComplete(
                        OnboardingSetupData(
                            userName = userName.trim().ifBlank { "Friend" },
                            openingBalancePaise = balancePaise,
                            monthlyBudgetPaise = budgetPaise
                        )
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SlideContent(slide: OnboardingSlide) {
    val colors = OutflowTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = slide.icon,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(44.dp)
            )
        }
        Spacer(modifier = Modifier.height(32.dp))
        Text(
            text = slide.title,
            style = MaterialTheme.typography.headlineMedium,
            color = colors.inkPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = slide.subtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(colors.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = slide.highlight,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.accentPrimary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun SetupFormContent(
    userName: String,
    onUserNameChange: (String) -> Unit,
    openingBalanceText: String,
    onOpeningBalanceChange: (String) -> Unit,
    monthlyBudgetText: String,
    onMonthlyBudgetChange: (String) -> Unit
) {
    val colors = OutflowTheme.colors
    val fieldColors = OutflowTextFieldColors()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Personalize Outflow",
            style = MaterialTheme.typography.headlineMedium,
            color = colors.inkPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "You can change these anytime in Settings or Budgets.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary
        )
        Spacer(modifier = Modifier.height(22.dp))

        OutflowCard {
            Text(
                text = "Your name",
                style = MaterialTheme.typography.labelLarge,
                color = colors.inkPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = userName,
                onValueChange = onUserNameChange,
                placeholder = { Text("e.g., Arjun") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(OutflowDimens.InputRadius),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Current bank balance (optional)",
                style = MaterialTheme.typography.labelLarge,
                color = colors.inkPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = openingBalanceText,
                onValueChange = onOpeningBalanceChange,
                prefix = { Text("₹ ") },
                placeholder = { Text("0") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(OutflowDimens.InputRadius),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Monthly spending budget",
                style = MaterialTheme.typography.labelLarge,
                color = colors.inkPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = monthlyBudgetText,
                onValueChange = onMonthlyBudgetChange,
                prefix = { Text("₹ ") },
                placeholder = { Text("25000") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(OutflowDimens.InputRadius),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun OutflowTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = OutflowTheme.colors.accentPrimary,
    unfocusedBorderColor = OutflowTheme.colors.divider,
    focusedTextColor = OutflowTheme.colors.inkPrimary,
    unfocusedTextColor = OutflowTheme.colors.inkPrimary,
    cursorColor = OutflowTheme.colors.accentPrimary
)

private fun parseRupeesToPaise(input: String): Long {
    val clean = input.trim()
    if (clean.isEmpty()) return 0L
    val parts = clean.split(".")
    val rupees = parts.getOrNull(0)?.toLongOrNull() ?: 0L
    val paiseStr = parts.getOrNull(1)?.take(2)?.padEnd(2, '0') ?: "00"
    val paise = paiseStr.toLongOrNull() ?: 0L
    return (rupees * 100L + paise).coerceAtLeast(0L)
}
