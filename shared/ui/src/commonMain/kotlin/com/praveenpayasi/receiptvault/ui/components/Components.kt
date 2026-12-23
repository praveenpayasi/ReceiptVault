package com.praveenpayasi.receiptvault.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.model.Expense
import com.praveenpayasi.receiptvault.domain.model.SyncState
import com.praveenpayasi.receiptvault.domain.money.MoneyFormatter
import com.praveenpayasi.receiptvault.domain.money.MoneyParseError
import com.praveenpayasi.receiptvault.domain.rules.ExpenseError
import com.praveenpayasi.receiptvault.domain.rules.ExpenseRules
import com.praveenpayasi.receiptvault.ui.dashboard.SyncBadge
import com.praveenpayasi.receiptvault.ui.format.DisplayFormats
import com.praveenpayasi.receiptvault.ui.resources.Res
import com.praveenpayasi.receiptvault.ui.resources.category_bills
import com.praveenpayasi.receiptvault.ui.resources.category_entertainment
import com.praveenpayasi.receiptvault.ui.resources.category_food
import com.praveenpayasi.receiptvault.ui.resources.category_groceries
import com.praveenpayasi.receiptvault.ui.resources.category_health
import com.praveenpayasi.receiptvault.ui.resources.category_other
import com.praveenpayasi.receiptvault.ui.resources.category_shopping
import com.praveenpayasi.receiptvault.ui.resources.category_transport
import com.praveenpayasi.receiptvault.ui.resources.category_travel
import com.praveenpayasi.receiptvault.ui.resources.error_amount_decimals
import com.praveenpayasi.receiptvault.ui.resources.error_amount_empty
import com.praveenpayasi.receiptvault.ui.resources.error_amount_invalid
import com.praveenpayasi.receiptvault.ui.resources.error_amount_negative
import com.praveenpayasi.receiptvault.ui.resources.error_amount_not_positive
import com.praveenpayasi.receiptvault.ui.resources.error_amount_too_large
import com.praveenpayasi.receiptvault.ui.resources.error_category_required
import com.praveenpayasi.receiptvault.ui.resources.error_date_future
import com.praveenpayasi.receiptvault.ui.resources.error_date_old
import com.praveenpayasi.receiptvault.ui.resources.error_note_too_long
import com.praveenpayasi.receiptvault.ui.resources.error_title_required
import com.praveenpayasi.receiptvault.ui.resources.error_title_too_long
import com.praveenpayasi.receiptvault.ui.resources.expense_has_receipt
import com.praveenpayasi.receiptvault.ui.resources.expense_sync_pending
import com.praveenpayasi.receiptvault.ui.resources.sync_error
import com.praveenpayasi.receiptvault.ui.resources.sync_offline
import com.praveenpayasi.receiptvault.ui.resources.sync_offline_pending
import com.praveenpayasi.receiptvault.ui.resources.sync_pending
import com.praveenpayasi.receiptvault.ui.resources.sync_synced
import com.praveenpayasi.receiptvault.ui.resources.sync_syncing
import com.praveenpayasi.receiptvault.ui.theme.AmountTextStyle
import com.praveenpayasi.receiptvault.ui.theme.LocalExtendedColors
import com.praveenpayasi.receiptvault.ui.theme.style
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun categoryLabel(category: Category): String =
    stringResource(
        when (category) {
            Category.FOOD -> Res.string.category_food
            Category.GROCERIES -> Res.string.category_groceries
            Category.TRANSPORT -> Res.string.category_transport
            Category.SHOPPING -> Res.string.category_shopping
            Category.BILLS -> Res.string.category_bills
            Category.TRAVEL -> Res.string.category_travel
            Category.HEALTH -> Res.string.category_health
            Category.ENTERTAINMENT -> Res.string.category_entertainment
            Category.OTHER -> Res.string.category_other
        },
    )

@Composable
fun expenseErrorText(
    error: ExpenseError,
    currencyCode: String,
): String =
    when (error) {
        ExpenseError.TitleRequired -> {
            stringResource(Res.string.error_title_required)
        }

        ExpenseError.TitleTooLong -> {
            stringResource(Res.string.error_title_too_long, ExpenseRules.TITLE_MAX_LENGTH)
        }

        ExpenseError.AmountNotPositive -> {
            stringResource(Res.string.error_amount_not_positive)
        }

        ExpenseError.AmountTooLarge -> {
            stringResource(Res.string.error_amount_too_large)
        }

        ExpenseError.CategoryRequired -> {
            stringResource(Res.string.error_category_required)
        }

        ExpenseError.DateInFuture -> {
            stringResource(Res.string.error_date_future)
        }

        ExpenseError.DateTooOld -> {
            stringResource(Res.string.error_date_old)
        }

        ExpenseError.NoteTooLong -> {
            stringResource(Res.string.error_note_too_long, ExpenseRules.NOTE_MAX_LENGTH)
        }

        is ExpenseError.AmountUnreadable -> {
            when (error.reason) {
                MoneyParseError.EMPTY -> stringResource(Res.string.error_amount_empty)
                MoneyParseError.TOO_MANY_DECIMALS -> stringResource(Res.string.error_amount_decimals, currencyCode)
                MoneyParseError.NEGATIVE -> stringResource(Res.string.error_amount_negative)
                MoneyParseError.TOO_LARGE -> stringResource(Res.string.error_amount_too_large)
                MoneyParseError.INVALID_FORMAT -> stringResource(Res.string.error_amount_invalid)
            }
        }
    }

@Composable
fun CategoryAvatar(
    category: Category,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    val style = category.style
    Box(
        modifier =
            modifier
                .size(size)
                .clip(RoundedCornerShape(size / 3))
                .background(style.color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = style.emoji, fontSize = (size.value * 0.45f).sp)
    }
}

@Composable
fun ExpenseRow(
    expense: Expense,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pendingLabel = stringResource(Res.string.expense_sync_pending)
    val receiptLabel = stringResource(Res.string.expense_has_receipt)
    ListItem(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().testTag("expense_row"),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        leadingContent = { CategoryAvatar(expense.category) },
        supportingContent = {
            val details = "${categoryLabel(expense.category)} · ${DisplayFormats.expenseDate(expense.spentOn, today)}"
            val hasReceipt = expense.receiptFileName != null
            Text(
                text = if (hasReceipt) "$details · 🧾" else details,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // A content description replaces the text for screen readers, so it repeats the details.
                modifier = if (hasReceipt) Modifier.semantics { contentDescription = "$details, $receiptLabel" } else Modifier,
            )
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(MoneyFormatter.format(expense.amount), style = AmountTextStyle.merge(MaterialTheme.typography.titleMedium))
                if (expense.syncState == SyncState.PENDING) {
                    Text(pendingLabel, style = MaterialTheme.typography.labelSmall, color = LocalExtendedColors.current.warning)
                }
            }
        },
    ) {
        Text(expense.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SyncStatusChip(
    badge: SyncBadge,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = LocalExtendedColors.current
    val (label, tint) =
        when {
            badge.isSyncing -> {
                stringResource(Res.string.sync_syncing) to MaterialTheme.colorScheme.primary
            }

            badge.isOffline && badge.pendingChanges > 0 -> {
                pluralStringResource(Res.plurals.sync_offline_pending, badge.pendingChanges, badge.pendingChanges) to extended.warning
            }

            badge.isOffline -> {
                stringResource(Res.string.sync_offline) to extended.warning
            }

            badge.hasError -> {
                stringResource(Res.string.sync_error) to MaterialTheme.colorScheme.error
            }

            badge.pendingChanges > 0 -> {
                pluralStringResource(Res.plurals.sync_pending, badge.pendingChanges, badge.pendingChanges) to extended.warning
            }

            else -> {
                stringResource(Res.string.sync_synced) to extended.success
            }
        }
    AssistChip(
        onClick = onClick,
        modifier = modifier.testTag("sync_chip"),
        label = { Text(label) },
        leadingIcon = {
            if (badge.isSyncing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    imageVector =
                        when {
                            badge.isOffline || badge.hasError -> AppIcons.CloudOff
                            badge.pendingChanges > 0 -> AppIcons.CloudUpload
                            else -> AppIcons.CloudDone
                        },
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(AssistChipDefaults.IconSize),
                )
            }
        },
    )
}

@Composable
fun EmptyState(
    emoji: String,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(emoji, fontSize = 44.sp)
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
