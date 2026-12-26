// Mudal fork: new file in Mudal (Warm Editorial Ledger UI) - see NOTICE.
package com.mudal.tracker.ui.components.cards

import android.app.Activity
import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.mudal.tracker.R
import com.mudal.tracker.data.database.entity.AccountBalanceEntity
import com.mudal.tracker.data.database.entity.ProfileEntity
import com.mudal.tracker.ui.components.ProfileFilterDropdown
import com.mudal.tracker.ui.components.profileFilterIcon
import com.mudal.tracker.ui.components.spotlightTarget
import com.mudal.tracker.ui.theme.Dimensions
import com.mudal.tracker.ui.theme.LocalIsDarkTheme
import com.mudal.tracker.ui.theme.MudalText
import com.mudal.tracker.ui.theme.MudalTheme
import com.mudal.tracker.ui.theme.Spacing
import com.mudal.tracker.ui.theme.expense_dark
import com.mudal.tracker.ui.theme.expense_light
import com.mudal.tracker.ui.theme.income_dark
import com.mudal.tracker.ui.theme.income_light
import com.mudal.tracker.ui.theme.mudal_green
import com.mudal.tracker.ui.theme.mudal_green_strong
import com.mudal.tracker.ui.theme.mudal_mint
import com.mudal.tracker.ui.theme.mudal_passbook_dark
import com.mudal.tracker.utils.CurrencyFormatter
import com.mudal.tracker.utils.formatBalance
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class PassbookSecondaryMetric {
    TOTAL_BALANCE,
    NET_CASH_FLOW
}

internal fun resolveSecondaryMetric(hasAccounts: Boolean): PassbookSecondaryMetric =
    if (hasAccounts) PassbookSecondaryMetric.TOTAL_BALANCE else PassbookSecondaryMetric.NET_CASH_FLOW

internal fun formatPassbookAmount(formatted: String, isHidden: Boolean): String =
    if (isHidden) "••••••" else formatted

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PassbookHomeHeader(
    profiles: List<ProfileEntity>,
    selectedProfileId: Long?,
    onProfileSelected: (Long?) -> Unit,
    onMenuClick: () -> Unit,
    cycleEnd: LocalDate?,
    totalBalance: BigDecimal,
    monthlyChange: BigDecimal,
    monthlyChangePercent: Int,
    currency: String,
    currentMonthIncome: BigDecimal,
    currentMonthExpenses: BigDecimal,
    currentMonthLent: BigDecimal,
    currentMonthTotal: BigDecimal,
    spendingHistory: List<BigDecimal>,
    lastMonthSpendingHistory: List<BigDecimal>,
    availableCurrencies: List<String>,
    isUnifiedMode: Boolean,
    isApproximate: Boolean,
    isBalanceHidden: Boolean,
    onToggleBalanceVisibility: () -> Unit,
    onCurrencyClick: () -> Unit,
    onShowBreakdown: () -> Unit,
    accountBalances: List<AccountBalanceEntity>,
    creditCards: List<AccountBalanceEntity>,
    onAccountClick: (String, String) -> Unit,
    isScanning: Boolean,
    scanRotation: Float,
    showNewUserSyncHint: Boolean,
    onScanSms: () -> Unit,
    onLongPressScanSms: () -> Unit,
    onScanButtonPositioned: (Rect) -> Unit,
    @Suppress("UNUSED_PARAMETER") onAddClick: () -> Unit = {}, // Quick-add lives in the floating pill dock
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val view = LocalView.current
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    var showProfileFilterMenu by remember { mutableStateOf(false) }

    // Keep status-bar icons light over the dark forest-green slim header band in light mode.
    if (!view.isInEditMode) {
        DisposableEffect(isDark, view) {
            val window = (view.context as? Activity)?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            controller?.isAppearanceLightStatusBars = false
            onDispose {
                controller?.isAppearanceLightStatusBars = !isDark
            }
        }
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(Dimensions.Animation.medium),
        label = "passbookChevron"
    )

    val headerContainerColor = if (isDark) mudal_passbook_dark else mudal_green_strong
    val onHeaderPrimary = Color.White
    val chipFill = Color.White.copy(alpha = 0.12f)

    val cardOnPrimary = MaterialTheme.colorScheme.onSurface
    val cardOnMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val cardHairline = MaterialTheme.colorScheme.outlineVariant.copy(
        alpha = ledgerCardBorderAlpha(isDark)
    )
    val incomeColor = if (isDark) mudal_mint else mudal_green
    val expenseColor = if (isDark) expense_dark else expense_light
    val accentFill = if (isDark) mudal_mint.copy(alpha = 0.12f) else mudal_green.copy(alpha = 0.10f)
    val accentText = if (isDark) mudal_mint else mudal_green_strong

    val today = LocalDate.now()
    val (daysLeft, hour) = remember(today, cycleEnd) {
        val lastDay = cycleEnd ?: today.withDayOfMonth(today.lengthOfMonth())
        ChronoUnit.DAYS.between(today, lastDay).toInt() to LocalTime.now().hour
    }
    val monthName = today.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault())
    val greetingSubtitle = when {
        daysLeft == 0 -> stringResource(R.string.greeting_last_day_of_month, monthName)
        daysLeft in 1..7 -> pluralStringResource(R.plurals.greeting_days_left_in_month, daysLeft, daysLeft, monthName)
        else -> stringResource(
            when (hour) {
                in 5..11 -> R.string.greeting_good_morning
                in 12..16 -> R.string.greeting_good_afternoon
                in 17..21 -> R.string.greeting_good_evening
                else -> R.string.greeting_good_night
            }
        )
    }

    val isMoreSpending = monthlyChange >= BigDecimal.ZERO
    val absPercent = kotlin.math.abs(monthlyChangePercent)
    val changeText = if (isMoreSpending) {
        stringResource(R.string.balance_card_change_more, absPercent)
    } else {
        stringResource(R.string.balance_card_change_less, absPercent)
    }

    val secondaryMetric = resolveSecondaryMetric(hasAccounts = accountBalances.isNotEmpty())
    val secondaryLabel = when (secondaryMetric) {
        PassbookSecondaryMetric.TOTAL_BALANCE -> stringResource(R.string.balance_card_total)
        PassbookSecondaryMetric.NET_CASH_FLOW -> "Net"
    }
    val secondaryRaw = when (secondaryMetric) {
        PassbookSecondaryMetric.TOTAL_BALANCE ->
            "${CurrencyFormatter.formatCurrency(totalBalance, currency)}${if (isApproximate) "*" else ""}"
        PassbookSecondaryMetric.NET_CASH_FLOW ->
            CurrencyFormatter.formatCurrency(currentMonthTotal, currency)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.smd)
    ) {
        // ── Slim Forest-Green Header Band ─────────────────────────────────
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(
                bottomStart = Dimensions.CornerRadius.passbookBottom,
                bottomEnd = Dimensions.CornerRadius.passbookBottom
            ),
            color = headerContainerColor,
            border = if (isDark) {
                BorderStroke(
                    width = Dimensions.Component.hairlineBorder,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = ledgerCardBorderAlpha(isDark = true))
                )
            } else null
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(
                        start = Dimensions.Padding.content,
                        end = Spacing.sm,
                        top = Spacing.sm,
                        bottom = Spacing.smd
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = greetingSubtitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = onHeaderPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    // Sync SMS moved into top toolbar to keep the hero cards calm;
                    // preserves spotlight target and long-press full resync.
                    Box(
                        modifier = Modifier
                            .spotlightTarget(onScanButtonPositioned)
                            .defaultMinSize(
                                minWidth = Dimensions.Component.minTouchTarget,
                                minHeight = Dimensions.Component.minTouchTarget
                            )
                            .clip(CircleShape)
                            .combinedClickable(
                                role = Role.Button,
                                onClick = onScanSms,
                                onLongClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    onLongPressScanSms()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(Dimensions.Component.iconButton)
                                .clip(CircleShape)
                                .background(chipFill),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = stringResource(R.string.home_fab_sync),
                                tint = onHeaderPrimary,
                                modifier = Modifier
                                    .size(Dimensions.Icon.inline)
                                    .then(if (isScanning) Modifier.rotate(scanRotation) else Modifier)
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showProfileFilterMenu = true },
                            modifier = Modifier.defaultMinSize(
                                minWidth = Dimensions.Component.minTouchTarget,
                                minHeight = Dimensions.Component.minTouchTarget
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(Dimensions.Component.iconButton)
                                    .clip(CircleShape)
                                    .background(chipFill),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = profileFilterIcon(profiles, selectedProfileId),
                                    contentDescription = stringResource(R.string.home_profile_filter),
                                    tint = onHeaderPrimary,
                                    modifier = Modifier.size(Dimensions.Icon.inline)
                                )
                            }
                        }
                        ProfileFilterDropdown(
                            expanded = showProfileFilterMenu,
                            profiles = profiles,
                            selectedProfileId = selectedProfileId,
                            onProfileSelected = onProfileSelected,
                            onDismiss = { showProfileFilterMenu = false }
                        )
                    }

                    IconButton(
                        onClick = onMenuClick,
                        modifier = Modifier.defaultMinSize(
                            minWidth = Dimensions.Component.minTouchTarget,
                            minHeight = Dimensions.Component.minTouchTarget
                        )
                    ) {
                        Box(
                            modifier = Modifier
                                .size(Dimensions.Component.iconButton)
                                .clip(CircleShape)
                                .background(chipFill),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreHoriz,
                                contentDescription = stringResource(R.string.home_more_options),
                                tint = onHeaderPrimary,
                                modifier = Modifier.size(Dimensions.Icon.medium)
                            )
                        }
                    }
                }
            }
        }

        // ── Paper Summary Cards (Option 3) ────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimensions.Padding.content),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            if (showNewUserSyncHint) {
                Text(
                    text = stringResource(R.string.home_fab_sync_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = cardOnMuted,
                    modifier = Modifier.padding(horizontal = Spacing.xs)
                )
            }

            // Hero Spending Paper Card (tap to expand breakdown)
            MudalCardV2(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = tween(Dimensions.Animation.medium)),
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    isExpanded = !isExpanded
                },
                contentPadding = Dimensions.Padding.card
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Text(
                            text = stringResource(R.string.balance_card_this_month).uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cardOnMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (availableCurrencies.size > 1 || isUnifiedMode) {
                            Surface(
                                onClick = onCurrencyClick,
                                shape = CircleShape,
                                color = accentFill
                            ) {
                                Text(
                                    text = if (isUnifiedMode) "$currency ≈" else currency,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentText,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xxs)
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onToggleBalanceVisibility()
                            },
                            modifier = Modifier.size(Dimensions.Icon.large)
                        ) {
                            Icon(
                                imageVector = if (isBalanceHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = stringResource(
                                    if (isBalanceHidden) R.string.balance_show else R.string.balance_hide
                                ),
                                tint = cardOnMuted,
                                modifier = Modifier.size(Dimensions.Icon.inline)
                            )
                        }
                        Spacer(modifier = Modifier.width(Spacing.xxs))
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = cardOnMuted,
                            modifier = Modifier
                                .size(Dimensions.Icon.inline)
                                .rotate(chevronRotation)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(Spacing.xs))

                val heroFormatted = formatPassbookAmount(
                    formatted = CurrencyFormatter.formatCurrency(currentMonthExpenses, currency),
                    isHidden = isBalanceHidden
                )
                val heroStyle = MudalText.heroAmount.copy(color = cardOnPrimary)
                BasicText(
                    text = heroFormatted,
                    style = heroStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = MudalText.autoSizeFloor,
                        maxFontSize = heroStyle.fontSize
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isBalanceHidden) {
                    Spacer(modifier = Modifier.height(Spacing.xs))
                    Surface(
                        shape = CircleShape,
                        color = if (isMoreSpending) {
                            expenseColor.copy(alpha = 0.12f)
                        } else {
                            accentFill
                        }
                    ) {
                        Text(
                            text = changeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isMoreSpending) expenseColor else accentText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs)
                        )
                    }
                }

                // ── Expanded Breakdown ────────────────────────────────────
                if (isExpanded) {
                    Spacer(modifier = Modifier.height(Spacing.md))

                    if (spendingHistory.size >= 2) {
                        BalanceSparkline(
                            data = spendingHistory,
                            lineColor = incomeColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                            currency = currency,
                            isBalanceHidden = isBalanceHidden,
                            comparisonData = lastMonthSpendingHistory.takeIf { it.size >= 2 },
                            comparisonLineColor = cardOnMuted.copy(alpha = 0.4f),
                            labelColor = cardOnMuted
                        )
                        Spacer(modifier = Modifier.height(Spacing.sm))
                    }

                    HorizontalDivider(color = cardHairline)
                    Spacer(modifier = Modifier.height(Spacing.sm))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        PassbookExpandedStat(
                            label = "Income",
                            value = formatPassbookAmount(CurrencyFormatter.formatCurrency(currentMonthIncome, currency), isBalanceHidden),
                            accentColor = if (isDark) income_dark else income_light,
                            labelColor = cardOnMuted,
                            valueColor = cardOnPrimary
                        )
                        PassbookExpandedStat(
                            label = "Expenses",
                            value = formatPassbookAmount(CurrencyFormatter.formatCurrency(currentMonthExpenses, currency), isBalanceHidden),
                            accentColor = expenseColor,
                            labelColor = cardOnMuted,
                            valueColor = cardOnPrimary
                        )
                        if (currentMonthLent > BigDecimal.ZERO) {
                            PassbookExpandedStat(
                                label = "Lent",
                                value = formatPassbookAmount(CurrencyFormatter.formatCurrency(currentMonthLent, currency), isBalanceHidden),
                                accentColor = Color(0xFFFFB68E),
                                labelColor = cardOnMuted,
                                valueColor = cardOnPrimary
                            )
                        }
                        PassbookExpandedStat(
                            label = "Saved",
                            value = formatPassbookAmount(CurrencyFormatter.formatCurrency(currentMonthTotal, currency), isBalanceHidden),
                            accentColor = incomeColor,
                            labelColor = cardOnMuted,
                            valueColor = cardOnPrimary
                        )
                    }

                    if (accountBalances.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(Spacing.sm))
                        HorizontalDivider(color = cardHairline)
                        Spacer(modifier = Modifier.height(Spacing.sm))

                        Text(
                            text = stringResource(R.string.balance_card_accounts),
                            style = MaterialTheme.typography.labelMedium,
                            color = cardOnMuted
                        )
                        Spacer(modifier = Modifier.height(Spacing.xs))

                        accountBalances.forEach { account ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onAccountClick(account.bankName, account.accountLast4) }
                                    .padding(vertical = Spacing.xs),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (account.accountLast4 == AccountBalanceEntity.WALLET_ACCOUNT_MARKER) {
                                        account.bankName
                                    } else {
                                        "${account.bankName} •• ${account.accountLast4}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cardOnPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(Spacing.sm))
                                Text(
                                    text = formatPassbookAmount(account.formatBalance(), isBalanceHidden),
                                    style = MudalText.amountRow,
                                    color = cardOnPrimary
                                )
                            }
                        }

                        if (creditCards.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(Spacing.xs))
                            Text(
                                text = stringResource(R.string.balance_card_credit_cards),
                                style = MaterialTheme.typography.labelMedium,
                                color = cardOnMuted
                            )
                            creditCards.forEach { card ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onAccountClick(card.bankName, card.accountLast4) }
                                        .padding(vertical = Spacing.xs),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${card.bankName} •• ${card.accountLast4}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cardOnPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(Spacing.sm))
                                    Text(
                                        text = formatPassbookAmount(
                                            CurrencyFormatter.formatCurrency(card.balance, card.currency),
                                            isBalanceHidden
                                        ),
                                        style = MudalText.amountRow,
                                        color = cardOnPrimary
                                    )
                                }
                            }
                        }

                        if (isApproximate) {
                            Spacer(modifier = Modifier.height(Spacing.xs))
                            Text(
                                text = stringResource(R.string.balance_card_approximate_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = expenseColor
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(Spacing.sm))
                    Surface(
                        onClick = onShowBreakdown,
                        shape = CircleShape,
                        color = accentFill
                    ) {
                        Text(
                            text = "View breakdown",
                            style = MaterialTheme.typography.labelMedium,
                            color = accentText,
                            modifier = Modifier.padding(horizontal = Spacing.smd, vertical = Spacing.xs)
                        )
                    }
                }
            }

            // Side-by-side Income | Total (or Net) paper tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                val incomeAmountStyle = MudalText.amountRow.copy(color = incomeColor)
                val secondaryAmountStyle = MudalText.amountRow.copy(color = cardOnPrimary)

                MudalCardV2(
                    modifier = Modifier.weight(1f),
                    contentPadding = Dimensions.Padding.cardCompact
                ) {
                    Text(
                        text = "Income",
                        style = MaterialTheme.typography.labelSmall,
                        color = cardOnMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(Spacing.xxs))
                    BasicText(
                        text = formatPassbookAmount(
                            CurrencyFormatter.formatCurrency(currentMonthIncome, currency),
                            isBalanceHidden
                        ),
                        style = incomeAmountStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = MudalText.autoSizeFloor,
                            maxFontSize = incomeAmountStyle.fontSize
                        )
                    )
                }

                MudalCardV2(
                    modifier = Modifier.weight(1f),
                    contentPadding = Dimensions.Padding.cardCompact
                ) {
                    Text(
                        text = secondaryLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = cardOnMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(Spacing.xxs))
                    BasicText(
                        text = formatPassbookAmount(secondaryRaw, isBalanceHidden),
                        style = secondaryAmountStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = MudalText.autoSizeFloor,
                            maxFontSize = secondaryAmountStyle.fontSize
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun PassbookExpandedStat(
    label: String,
    value: String,
    accentColor: Color,
    labelColor: Color,
    valueColor: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Box(
                modifier = Modifier
                    .size(Spacing.sm)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor
            )
        }
        Text(
            text = value,
            style = MudalText.amountRow,
            color = valueColor
        )
    }
}

@Composable
fun PassbookHomeHeaderSkeleton(modifier: Modifier = Modifier) {
    val isDark = LocalIsDarkTheme.current
    val headerColor = if (isDark) mudal_passbook_dark else mudal_green_strong
    val headerShimmer = Color.White.copy(alpha = 0.14f)
    val cardShimmer = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.smd)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(
                bottomStart = Dimensions.CornerRadius.passbookBottom,
                bottomEnd = Dimensions.CornerRadius.passbookBottom
            ),
            color = headerColor
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = Dimensions.Padding.content, vertical = Spacing.smd),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(148.dp)
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(headerShimmer)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(Dimensions.Component.iconButton)
                                .clip(CircleShape)
                                .background(headerShimmer)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimensions.Padding.content),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            MudalCardV2(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = Dimensions.Padding.card
            ) {
                Box(
                    modifier = Modifier
                        .width(104.dp)
                        .height(12.dp)
                        .clip(CircleShape)
                        .background(cardShimmer)
                )
                Spacer(modifier = Modifier.height(Spacing.sm))
                Box(
                    modifier = Modifier
                        .width(180.dp)
                        .height(30.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(cardShimmer)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                repeat(2) {
                    MudalCardV2(
                        modifier = Modifier.weight(1f),
                        contentPadding = Dimensions.Padding.cardCompact
                    ) {
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(cardShimmer)
                        )
                        Spacer(modifier = Modifier.height(Spacing.xs))
                        Box(
                            modifier = Modifier
                                .width(92.dp)
                                .height(18.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(cardShimmer)
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Passbook Header Light")
@Preview(name = "Passbook Header Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassbookHomeHeaderPreview() {
    MudalTheme {
        PassbookHomeHeader(
            profiles = emptyList(),
            selectedProfileId = null,
            onProfileSelected = {},
            onMenuClick = {},
            cycleEnd = null,
            totalBalance = BigDecimal("185420.50"),
            monthlyChange = BigDecimal("-4200"),
            monthlyChangePercent = -12,
            currency = "LKR",
            currentMonthIncome = BigDecimal("240000"),
            currentMonthExpenses = BigDecimal("64280"),
            currentMonthLent = BigDecimal.ZERO,
            currentMonthTotal = BigDecimal("175720"),
            spendingHistory = emptyList(),
            lastMonthSpendingHistory = emptyList(),
            availableCurrencies = listOf("LKR", "USD"),
            isUnifiedMode = false,
            isApproximate = false,
            isBalanceHidden = false,
            onToggleBalanceVisibility = {},
            onCurrencyClick = {},
            onShowBreakdown = {},
            accountBalances = emptyList(),
            creditCards = emptyList(),
            onAccountClick = { _, _ -> },
            isScanning = false,
            scanRotation = 0f,
            showNewUserSyncHint = false,
            onScanSms = {},
            onLongPressScanSms = {},
            onScanButtonPositioned = {}
        )
    }
}
