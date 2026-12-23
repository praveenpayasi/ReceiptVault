package com.praveenpayasi.receiptvault.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.money.MoneyFormatter
import com.praveenpayasi.receiptvault.ui.components.EmptyState
import com.praveenpayasi.receiptvault.ui.components.ExpenseRow
import com.praveenpayasi.receiptvault.ui.components.categoryLabel
import com.praveenpayasi.receiptvault.ui.resources.Res
import com.praveenpayasi.receiptvault.ui.resources.action_back
import com.praveenpayasi.receiptvault.ui.resources.action_clear_filters
import com.praveenpayasi.receiptvault.ui.resources.action_clear_search
import com.praveenpayasi.receiptvault.ui.resources.range_30_days
import com.praveenpayasi.receiptvault.ui.resources.range_all_time
import com.praveenpayasi.receiptvault.ui.resources.range_this_month
import com.praveenpayasi.receiptvault.ui.resources.range_this_year
import com.praveenpayasi.receiptvault.ui.resources.search_empty_body
import com.praveenpayasi.receiptvault.ui.resources.search_empty_title
import com.praveenpayasi.receiptvault.ui.resources.search_placeholder
import com.praveenpayasi.receiptvault.ui.resources.search_results
import com.praveenpayasi.receiptvault.ui.theme.style
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SearchRoute(
    onBack: () -> Unit,
    onOpenExpense: (String) -> Unit,
    viewModel: SearchViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SearchScreen(
        state = state,
        onBack = onBack,
        onQueryChange = viewModel::onQueryChange,
        onToggleCategory = viewModel::toggleCategory,
        onRangeChange = viewModel::onRangeChange,
        onClearFilters = viewModel::clearFilters,
        onOpenExpense = onOpenExpense,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    state: SearchUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleCategory: (Category) -> Unit,
    onRangeChange: (DateRangeFilter) -> Unit,
    onClearFilters: () -> Unit,
    onOpenExpense: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("action_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.action_back))
                    }
                },
                title = {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        placeholder = {
                            Text(stringResource(Res.string.search_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }) {
                                    Icon(Icons.Filled.Clear, contentDescription = stringResource(Res.string.action_clear_search))
                                }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.extraLarge,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(end = 12.dp)
                                .focusRequester(focusRequester)
                                .testTag("search_field"),
                    )
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(Category.entries) { category ->
                    FilterChip(
                        selected = category in state.categories,
                        onClick = { onToggleCategory(category) },
                        label = { Text("${category.style.emoji}  ${categoryLabel(category)}") },
                        modifier = Modifier.testTag("filter_${category.name}"),
                    )
                }
            }
            val ranges = DateRangeFilter.entries
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                ranges.forEachIndexed { index, range ->
                    SegmentedButton(
                        selected = state.range == range,
                        onClick = { onRangeChange(range) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = ranges.size),
                        modifier = Modifier.testTag("range_${range.name}"),
                    ) { Text(rangeLabel(range), maxLines = 1) }
                }
            }

            val results = state.results
            if (results == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
                return@Column
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text =
                        buildString {
                            append(pluralStringResource(Res.plurals.search_results, results.size, results.size))
                            if (state.totals.isNotEmpty()) {
                                append(" · ")
                                    .append(state.totals.joinToString(" + ") { MoneyFormatter.format(it) })
                            }
                        },
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f).testTag("search_summary"),
                )
                if (state.hasActiveFilters) {
                    TextButton(onClick = onClearFilters) { Text(stringResource(Res.string.action_clear_filters)) }
                }
            }
            HorizontalDivider()
            if (results.isEmpty()) {
                EmptyState(
                    emoji = "🔎",
                    title = stringResource(Res.string.search_empty_title),
                    body = stringResource(Res.string.search_empty_body),
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 16.dp)) {
                    items(results, key = { it.id.value }) { expense ->
                        ExpenseRow(expense = expense, today = state.today, onClick = { onOpenExpense(expense.id.value) })
                    }
                }
            }
        }
    }
}

@Composable
private fun rangeLabel(range: DateRangeFilter): String =
    stringResource(
        when (range) {
            DateRangeFilter.THIS_MONTH -> Res.string.range_this_month
            DateRangeFilter.LAST_30_DAYS -> Res.string.range_30_days
            DateRangeFilter.THIS_YEAR -> Res.string.range_this_year
            DateRangeFilter.ALL_TIME -> Res.string.range_all_time
        },
    )
