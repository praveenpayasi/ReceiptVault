package com.praveenpayasi.receiptvault.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.praveenpayasi.receiptvault.domain.insights.CategoryShare
import com.praveenpayasi.receiptvault.domain.insights.MonthlySummary
import com.praveenpayasi.receiptvault.domain.money.MoneyFormatter
import com.praveenpayasi.receiptvault.ui.components.CategoryAvatar
import com.praveenpayasi.receiptvault.ui.components.EmptyState
import com.praveenpayasi.receiptvault.ui.components.ExpenseRow
import com.praveenpayasi.receiptvault.ui.components.SectionHeader
import com.praveenpayasi.receiptvault.ui.components.SyncStatusChip
import com.praveenpayasi.receiptvault.ui.components.categoryLabel
import com.praveenpayasi.receiptvault.ui.format.DisplayFormats
import com.praveenpayasi.receiptvault.ui.resources.Res
import com.praveenpayasi.receiptvault.ui.resources.action_add_expense
import com.praveenpayasi.receiptvault.ui.resources.action_next_month
import com.praveenpayasi.receiptvault.ui.resources.action_previous_month
import com.praveenpayasi.receiptvault.ui.resources.action_search
import com.praveenpayasi.receiptvault.ui.resources.action_settings
import com.praveenpayasi.receiptvault.ui.resources.app_name
import com.praveenpayasi.receiptvault.ui.resources.dashboard_by_category
import com.praveenpayasi.receiptvault.ui.resources.dashboard_empty_body
import com.praveenpayasi.receiptvault.ui.resources.dashboard_empty_title
import com.praveenpayasi.receiptvault.ui.resources.dashboard_expense_count
import com.praveenpayasi.receiptvault.ui.resources.dashboard_expenses_header
import com.praveenpayasi.receiptvault.ui.resources.dashboard_other_currencies
import com.praveenpayasi.receiptvault.ui.resources.dashboard_spent_in
import com.praveenpayasi.receiptvault.ui.theme.AmountTextStyle
import com.praveenpayasi.receiptvault.ui.theme.style
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun DashboardRoute(
    onAddExpense: () -> Unit,
    onOpenExpense: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: DashboardViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DashboardScreen(
        state = state,
        onPreviousMonth = viewModel::showPreviousMonth,
        onNextMonth = viewModel::showNextMonth,
        onAddExpense = onAddExpense,
        onOpenExpense = onOpenExpense,
        onSearch = onSearch,
        onOpenSettings = onOpenSettings,
        onSyncNow = viewModel::syncNow,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenExpense: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.app_name)) },
                actions = {
                    IconButton(onClick = onSearch, modifier = Modifier.testTag("action_search")) {
                        Icon(Icons.Filled.Search, contentDescription = stringResource(Res.string.action_search))
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("action_settings")) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(Res.string.action_settings))
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddExpense,
                modifier = Modifier.testTag("action_add_expense"),
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(Res.string.action_add_expense)) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 96.dp),
        ) {
            item {
                MonthSwitcher(
                    title = DisplayFormats.month(state.month),
                    canGoForward = state.canShowNextMonth,
                    onPrevious = onPreviousMonth,
                    onNext = onNextMonth,
                )
            }
            item { SummaryCard(state, onSyncNow) }
            val shares = state.summary?.categoryShares.orEmpty()
            if (shares.isNotEmpty()) {
                item { CategoryBreakdownCard(shares) }
            }
            item { SectionHeader(stringResource(Res.string.dashboard_expenses_header), Modifier.semantics { heading() }) }
            if (state.isLoading) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
            } else if (state.expenses.isEmpty()) {
                item {
                    EmptyState(
                        emoji = "🧾",
                        title = stringResource(Res.string.dashboard_empty_title),
                        body = stringResource(Res.string.dashboard_empty_body),
                    )
                }
            } else {
                items(state.expenses, key = { it.id.value }) { expense ->
                    ExpenseRow(expense = expense, today = state.today, onClick = { onOpenExpense(expense.id.value) })
                }
            }
        }
    }
}

@Composable
private fun MonthSwitcher(
    title: String,
    canGoForward: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPrevious) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(Res.string.action_previous_month))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).testTag("month_title"),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        IconButton(onClick = onNext, enabled = canGoForward) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(Res.string.action_next_month))
        }
    }
}

@Composable
private fun SummaryCard(
    state: DashboardUiState,
    onSyncNow: () -> Unit,
) {
    val summary: MonthlySummary? = state.summary
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(Res.string.dashboard_spent_in, DisplayFormats.month(state.month)),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                SyncStatusChip(badge = state.sync, onClick = onSyncNow)
            }
            Text(
                text = summary?.let { MoneyFormatter.format(it.total) } ?: "—",
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.testTag("month_total"),
            )
            if (summary != null) {
                Text(
                    text = pluralStringResource(Res.plurals.dashboard_expense_count, summary.expenseCount, summary.expenseCount),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (summary.otherCurrencyTotals.isNotEmpty()) {
                    Text(
                        text =
                            stringResource(
                                Res.string.dashboard_other_currencies,
                                summary.otherCurrencyTotals.joinToString(" · ") { MoneyFormatter.format(it) },
                            ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryBreakdownCard(shares: List<CategoryShare>) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.dashboard_by_category), style = MaterialTheme.typography.titleSmall)
            // Stacked bar: one segment per category, widths proportional to the (exact) percentages.
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp)),
            ) {
                shares.filter { it.percent > 0 }.forEach { share ->
                    Box(
                        Modifier
                            .weight(share.percent.toFloat())
                            .height(12.dp)
                            .background(share.category.style.color),
                    )
                }
            }
            shares.forEach { share ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(share.category.style.color))
                    Spacer(Modifier.width(10.dp))
                    CategoryAvatar(share.category, size = 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = categoryLabel(share.category),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(MoneyFormatter.format(share.total), style = AmountTextStyle.merge(MaterialTheme.typography.bodyMedium))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "${share.percent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(40.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    )
                }
            }
        }
    }
}
