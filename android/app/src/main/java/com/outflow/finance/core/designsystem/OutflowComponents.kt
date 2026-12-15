package com.outflow.finance.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddCard
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class OutflowTab(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
) {
    HOME("Home", Icons.Outlined.Home, Icons.Rounded.Home),
    TRANSACTIONS("Transactions", Icons.Outlined.ReceiptLong, Icons.Rounded.ReceiptLong),
    ANALYTICS("Analytics", Icons.Outlined.BarChart, Icons.Rounded.BarChart),
    BUDGETS("Budgets", Icons.Outlined.AccountBalanceWallet, Icons.Rounded.AccountBalanceWallet)
}

/**
 * 0ms tactile iOS spring press-down feedback (WWDC "Designing Fluid Interfaces").
 */
fun Modifier.iosPressScale(
    enabled: Boolean = true,
    pressedScale: Float = 0.965f,
    interactionSource: MutableInteractionSource? = null
): Modifier = composed {
    if (!enabled) return@composed this
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "iosPressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun OutflowPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isWarning: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null
) {
    val colors = OutflowTheme.colors
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(OutflowDimens.ButtonRadius)

    // Plasma-style smooth color morph between disabled gray, Outflow orange, and warning red
    val startColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.divider
            isWarning -> colors.expense
            else -> colors.accentPrimary
        },
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 320f),
        label = "primaryBtnStartColor"
    )
    val endColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.divider
            isWarning -> colors.expense.copy(alpha = 0.88f)
            else -> colors.accentSecondary
        },
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 320f),
        label = "primaryBtnEndColor"
    )
    val brush = Brush.horizontalGradient(listOf(startColor, endColor))

    Box(
        modifier = modifier
            .iosPressScale(enabled = enabled, pressedScale = 0.96f, interactionSource = interactionSource)
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(brush)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (enabled) Color.White else colors.inkMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) Color.White else colors.inkMuted,
                maxLines = 1
            )
            if (trailingIcon != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = if (enabled) Color.White else colors.inkMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun OutflowSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = OutflowTheme.colors
    val shape = RoundedCornerShape(OutflowDimens.ButtonRadius)
    Surface(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        shape = shape,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.divider)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 13.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) colors.inkPrimary else colors.inkMuted
            )
        }
    }
}

@Composable
fun OutflowCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(OutflowDimens.CardPadding),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = OutflowTheme.colors
    val shape = RoundedCornerShape(OutflowDimens.CardRadius)
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .iosPressScale(pressedScale = 0.978f, interactionSource = interactionSource)
                        .clip(shape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClick
                        )
                } else {
                    Modifier
                }
            ),
        shape = shape,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.divider.copy(alpha = if (colors.isDark) 0.7f else 0.85f)),
        shadowElevation = if (colors.isDark) 0.dp else 2.dp
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun FloatingPillNavBar(
    selectedTab: OutflowTab,
    onSelectTab: (OutflowTab) -> Unit,
    modifier: Modifier = Modifier,
    pageProgressProvider: (() -> Float)? = null,
    onScrubProgress: ((Float) -> Unit)? = null
) {
    val colors = OutflowTheme.colors
    val haptic = LocalHapticFeedback.current
    val tabCount = OutflowTab.entries.size
    val selectedIndex = OutflowTab.entries.indexOf(selectedTab).coerceAtLeast(0)

    var barWidthPx by remember { mutableFloatStateOf(0f) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    var dragVelocity by remember { mutableFloatStateOf(0f) }
    var lastHapticTab by remember { mutableIntStateOf(selectedIndex) }

    // Smooth spring fallback when not driven by live pager provider or finger scrub
    val springProgress by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = OutflowMotionSpecs.segmentSpring,
        label = "pillSpringProgress"
    )

    // Liquid droplet lift when finger is actively scrubbing across the nav bar
    val scrubLiftScale by animateFloatAsState(
        targetValue = if (isScrubbing) 1.09f else 1f,
        animationSpec = spring(
            dampingRatio = 0.62f,
            stiffness = 460f
        ),
        label = "pillLiftScale"
    )
    val smoothVelocityStretch by animateFloatAsState(
        targetValue = if (isScrubbing) (abs(dragVelocity) * 0.008f).coerceIn(0f, 0.22f) else 0f,
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = 420f
        ),
        label = "pillVelocityStretch"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (colors.isDark) 12.dp else 16.dp,
                    shape = RoundedCornerShape(999.dp),
                    ambientColor = Color.Black.copy(alpha = 0.16f),
                    spotColor = Color.Black.copy(alpha = 0.16f)
                ),
            shape = RoundedCornerShape(999.dp),
            color = if (colors.isDark) colors.surfaceElevated.copy(alpha = 0.96f) else Color.White.copy(alpha = 0.96f),
            border = BorderStroke(
                width = 1.dp,
                color = if (isScrubbing) colors.accentPrimary.copy(alpha = 0.35f) else colors.divider
            )
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .onSizeChanged { barWidthPx = it.width.toFloat() }
                    .pointerInput(tabCount) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                if (barWidthPx <= 0f) return@detectHorizontalDragGestures
                                isScrubbing = true
                                val tabW = barWidthPx / tabCount
                                val raw = ((offset.x / tabW) - 0.5f).coerceIn(0f, (tabCount - 1).toFloat())
                                scrubProgress = raw
                                dragVelocity = 0f
                                lastHapticTab = raw.roundToInt().coerceIn(0, tabCount - 1)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onScrubProgress?.invoke(raw)
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                if (barWidthPx <= 0f) return@detectHorizontalDragGestures
                                val tabW = barWidthPx / tabCount
                                val deltaProgress = dragAmount / tabW
                                // Soft iOS rubber-band resistance at left/right edges
                                val next = scrubProgress + deltaProgress
                                scrubProgress = when {
                                    next < 0f -> next * 0.25f
                                    next > (tabCount - 1).toFloat() ->
                                        (tabCount - 1).toFloat() + (next - (tabCount - 1).toFloat()) * 0.25f
                                    else -> next
                                }.coerceIn(-0.18f, (tabCount - 1).toFloat() + 0.18f)
                                dragVelocity = dragAmount
                                val hovered = scrubProgress.roundToInt().coerceIn(0, tabCount - 1)
                                if (hovered != lastHapticTab) {
                                    lastHapticTab = hovered
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onScrubProgress?.invoke(scrubProgress.coerceIn(0f, (tabCount - 1).toFloat()))
                            },
                            onDragEnd = {
                                val targetIdx = scrubProgress.roundToInt().coerceIn(0, tabCount - 1)
                                isScrubbing = false
                                dragVelocity = 0f
                                onSelectTab(OutflowTab.entries[targetIdx])
                            },
                            onDragCancel = {
                                val targetIdx = scrubProgress.roundToInt().coerceIn(0, tabCount - 1)
                                isScrubbing = false
                                dragVelocity = 0f
                                onSelectTab(OutflowTab.entries[targetIdx])
                            }
                        )
                    }
            ) {
                val tabWidth = maxWidth / tabCount

                // 120fps GPU-only liquid glass pill — zero recompositions per frame while swiping
                Box(
                    modifier = Modifier
                        .width(tabWidth)
                        .height(50.dp)
                        .graphicsLayer {
                            val tabWidthPx = size.width
                            val liveProgress = when {
                                isScrubbing -> scrubProgress
                                pageProgressProvider != null -> pageProgressProvider()
                                else -> springProgress
                            }
                            translationX = liveProgress * tabWidthPx

                            // Organic liquid droplet stretch & volume-preserving squish
                            val clamped = liveProgress.coerceIn(0f, (tabCount - 1).toFloat())
                            val frac = abs(clamped - clamped.toInt())
                            val travelStretch = (if (frac > 0.5f) 1f - frac else frac) * 0.22f
                            val totalStretch = travelStretch + smoothVelocityStretch
                            scaleX = scrubLiftScale + totalStretch
                            scaleY = scrubLiftScale - (totalStretch * 0.35f)
                        }
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    colors.accentSoft,
                                    colors.accentPrimary.copy(alpha = if (colors.isDark) 0.26f else 0.16f)
                                )
                            )
                        )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeVisualIndex = if (isScrubbing) lastHapticTab else selectedIndex
                    OutflowTab.entries.forEachIndexed { idx, tab ->
                        val isSelected = idx == activeVisualIndex
                        val tabInteraction = remember { MutableInteractionSource() }
                        val tint by animateColorAsState(
                            targetValue = if (isSelected) colors.accentPrimary else colors.inkMuted,
                            animationSpec = tween(durationMillis = 150),
                            label = "tabTint"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = when {
                                isSelected && isScrubbing -> 1.16f
                                isSelected -> 1.08f
                                else -> 1f
                            },
                            animationSpec = spring(
                                dampingRatio = 0.58f,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "tabScale"
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .iosPressScale(pressedScale = 0.92f, interactionSource = tabInteraction)
                                .heightIn(min = 50.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .semantics {
                                    selected = isSelected
                                    contentDescription = tab.label
                                }
                                .clickable(
                                    interactionSource = tabInteraction,
                                    indication = null,
                                    role = Role.Tab
                                ) {
                                    if (idx != selectedIndex) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelectTab(tab)
                                }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) tab.selectedIcon else tab.icon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier
                                    .size(22.dp)
                                    .scale(iconScale)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BalanceHeroCard(
    totalBalanceFormatted: String,
    subtitle: String?,
    privateMode: Boolean,
    onTogglePrivateMode: () -> Unit,
    modifier: Modifier = Modifier,
    totalBalancePaise: Long? = null,
    onClick: (() -> Unit)? = null
) {
    val colors = OutflowTheme.colors
    val shape = RoundedCornerShape(OutflowDimens.BalanceCardRadius)
    val glowAlpha by animateFloatAsState(
        targetValue = if (privateMode) 0.24f else 0.48f,
        animationSpec = OutflowMotionSpecs.tabSpring,
        label = "balanceGlowAlpha"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(colors.balanceCardStart, colors.balanceCardEnd)
                )
            )
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.balanceCardGlow.copy(alpha = glowAlpha),
                            colors.balanceCardGlow.copy(alpha = glowAlpha * 0.34f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.90f, size.height * 0.95f),
                        radius = size.width * 0.68f
                    ),
                    radius = size.width * 0.68f,
                    center = Offset(size.width * 0.90f, size.height * 0.95f)
                )
            }
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(22.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Total Balance",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f)
                )
                val eyeHaptic = LocalHapticFeedback.current
                IconButton(
                    onClick = {
                        eyeHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTogglePrivateMode()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                ) {
                    Icon(
                        imageVector = if (privateMode) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (privateMode) "Show amounts" else "Hide amounts",
                        tint = Color.White.copy(alpha = 0.90f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            if (totalBalancePaise != null) {
                PlasmaRollingBalanceText(
                    amountPaise = totalBalancePaise,
                    privateMode = privateMode,
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            } else {
                Text(
                    text = if (privateMode) "₹ ••••••" else totalBalanceFormatted,
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.68f)
                )
            }
        }
    }
}

@Composable
fun IncomeExpenseRow(
    incomeFormatted: String,
    expenseFormatted: String,
    modifier: Modifier = Modifier,
    onIncomeClick: (() -> Unit)? = null,
    onExpenseClick: (() -> Unit)? = null
) {
    val colors = OutflowTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SummaryStatCard(
            label = "Income",
            amount = incomeFormatted,
            icon = Icons.Rounded.ArrowDownward,
            pillBg = colors.incomeSoft,
            pillTint = colors.income,
            onClick = onIncomeClick,
            modifier = Modifier.weight(1f)
        )
        SummaryStatCard(
            label = "Expenses",
            amount = expenseFormatted,
            icon = Icons.Rounded.ArrowUpward,
            pillBg = colors.expenseSoft,
            pillTint = colors.expense,
            onClick = onExpenseClick,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    amount: String,
    icon: ImageVector,
    pillBg: Color,
    pillTint: Color,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = OutflowTheme.colors
    OutflowCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(pillBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = pillTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = amount,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

fun categoryIconForKey(iconKey: String): ImageVector = when (iconKey) {
    "restaurant" -> Icons.Rounded.Restaurant
    "directions_car" -> Icons.Rounded.DirectionsCar
    "shopping_bag" -> Icons.Rounded.ShoppingBag
    "play_circle" -> Icons.Rounded.PlayCircle
    "receipt_long" -> Icons.AutoMirrored.Rounded.ReceiptLong
    "school" -> Icons.Rounded.School
    "local_hospital" -> Icons.Rounded.LocalHospital
    "flight" -> Icons.Rounded.Flight
    "local_grocery_store" -> Icons.Rounded.LocalGroceryStore
    "autorenew" -> Icons.Rounded.Autorenew
    "spa" -> Icons.Rounded.Spa
    "family_restroom" -> Icons.Rounded.FamilyRestroom
    "trending_up" -> Icons.AutoMirrored.Rounded.TrendingUp
    "swap_horiz" -> Icons.Rounded.SwapHoriz
    "payments" -> Icons.Rounded.Payments
    "work" -> Icons.Rounded.Work
    "replay" -> Icons.Rounded.Replay
    "account_balance" -> Icons.Rounded.AccountBalance
    "add_card" -> Icons.Rounded.AddCard
    "savings" -> Icons.Rounded.Savings
    else -> Icons.Rounded.Category
}

@Composable
fun CategoryIconBadge(
    iconKey: String,
    colorHex: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val tint = parseHexColor(colorHex, OutflowTheme.colors.accentPrimary)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(tint.copy(alpha = if (OutflowTheme.colors.isDark) 0.22f else 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = categoryIconForKey(iconKey),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.50f)
        )
    }
}

@Composable
fun TransactionRowItem(
    merchantName: String,
    subtitle: String,
    amountFormatted: String,
    isExpense: Boolean,
    categoryIconKey: String,
    categoryColorHex: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null
) {
    val colors = OutflowTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryIconBadge(
            iconKey = categoryIconKey,
            colorHex = categoryColorHex,
            size = 44.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = merchantName,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!badgeText.isNullOrBlank()) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accentPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.accentSoft)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = amountFormatted,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = if (isExpense) colors.inkPrimary else colors.income,
            maxLines = 1
        )
    }
}

@Composable
fun SegmentedPeriodSelector(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OutflowTheme.colors
    val haptic = LocalHapticFeedback.current
    if (options.isEmpty()) return

    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.coerceIn(0, options.lastIndex).toFloat(),
        animationSpec = OutflowMotionSpecs.segmentSpring,
        label = "segmentedPillOffset"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(colors.backgroundSecondary)
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / options.size

        // Plasma-style elevated white sliding capsule
        Surface(
            modifier = Modifier
                .width(segmentWidth)
                .height(40.dp)
                .graphicsLayer {
                    translationX = animatedIndex * size.width
                },
            shape = RoundedCornerShape(999.dp),
            color = colors.surface,
            shadowElevation = if (colors.isDark) 0.dp else 3.dp
        ) {}

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { index, label ->
                val isSelected = index == selectedIndex
                val interaction = remember { MutableInteractionSource() }
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) colors.inkPrimary else colors.inkSecondary,
                    animationSpec = tween(180),
                    label = "segmentTextColor"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .semantics { selected = isSelected }
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab
                        ) {
                            if (!isSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelect(index)
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = textColor
                    )
                }
            }
        }
    }
}

@Composable
fun AmountKeypad(
    onDigit: (String) -> Unit,
    onDecimal: () -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OutflowTheme.colors
    val haptics = LocalHapticFeedback.current
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf(".", "0", "⌫")
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { key ->
                    val keyInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .iosPressScale(pressedScale = 0.88f, interactionSource = keyInteraction)
                            .height(54.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.backgroundSecondary)
                            .clickable(
                                interactionSource = keyInteraction,
                                indication = null
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                when (key) {
                                    "." -> onDecimal()
                                    "⌫" -> onBackspace()
                                    else -> onDigit(key)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (key == "⌫") {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                contentDescription = "Backspace",
                                tint = colors.inkPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Text(
                                text = key,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.inkPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    icon: ImageVector = Icons.Rounded.AccountBalanceWallet
) {
    val colors = OutflowTheme.colors
    OutflowCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary,
                textAlign = TextAlign.Center
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                OutflowPrimaryButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

@Composable
fun OutflowTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = OutflowTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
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
        } else {
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        actions()
    }
}
