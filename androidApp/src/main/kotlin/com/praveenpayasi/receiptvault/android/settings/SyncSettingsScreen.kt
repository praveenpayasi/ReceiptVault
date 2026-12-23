package com.praveenpayasi.receiptvault.android.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.praveenpayasi.receiptvault.android.R
import com.praveenpayasi.receiptvault.android.platform.ALLOWED_AUTHENTICATORS
import com.praveenpayasi.receiptvault.ui.components.AppIcons
import com.praveenpayasi.receiptvault.ui.components.SectionHeader
import com.praveenpayasi.receiptvault.ui.settings.StatusTone
import com.praveenpayasi.receiptvault.ui.settings.SyncSettingsUiState
import com.praveenpayasi.receiptvault.ui.settings.SyncSettingsViewModel
import com.praveenpayasi.receiptvault.ui.theme.LocalExtendedColors
import org.koin.compose.viewmodel.koinViewModel

data class SettingsActions(
    val onBack: () -> Unit,
    val onSyncNow: () -> Unit,
    val onSaveServerUrl: (String) -> Unit,
    val onBackgroundSyncChange: (Boolean) -> Unit,
    val onBiometricLockChange: (Boolean) -> Unit,
    val onSetUpScreenLock: () -> Unit,
    val onHomeCurrencyChange: (String) -> Unit,
    val onClearActivity: () -> Unit,
    val onMessageShown: () -> Unit,
)

/**
 * Native Android Sync & Settings screen. It shares its ViewModel and state with iOS's SwiftUI screen,
 * but uses Android-only APIs directly (biometric enrollment intent, WorkManager scheduling info).
 */
@Composable
fun SyncSettingsRoute(
    onBack: () -> Unit,
    viewModel: SyncSettingsViewModel = koinViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Returning from system settings (e.g. after enrolling a fingerprint) re-reads capabilities.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    SyncSettingsScreen(
        state = state,
        actions =
            SettingsActions(
                onBack = onBack,
                onSyncNow = viewModel::syncNow,
                onSaveServerUrl = viewModel::updateServerUrl,
                onBackgroundSyncChange = viewModel::setBackgroundSync,
                onBiometricLockChange = viewModel::setBiometricLock,
                onSetUpScreenLock = {
                    val securitySettings = Intent(Settings.ACTION_SECURITY_SETTINGS)
                    val enroll =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            Intent(Settings.ACTION_BIOMETRIC_ENROLL)
                                .putExtra(Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, ALLOWED_AUTHENTICATORS)
                        } else {
                            securitySettings
                        }
                    // Some vendors ship without the enrollment screen.
                    try {
                        context.startActivity(enroll)
                    } catch (_: ActivityNotFoundException) {
                        context.startActivity(securitySettings)
                    }
                },
                onHomeCurrencyChange = viewModel::setHomeCurrency,
                onClearActivity = viewModel::clearActivity,
                onMessageShown = viewModel::consumeMessage,
            ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncSettingsScreen(
    state: SyncSettingsUiState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        actions.onMessageShown()
        snackbar.showSnackbar(message)
    }
    Scaffold(
        modifier = modifier.testTag("settings_screen"),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack, modifier = Modifier.testTag("action_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
        ) {
            item { StatusCard(state, actions.onSyncNow) }
            item { Section(stringResource(R.string.settings_section_sync)) }
            item { ServerUrlEditor(state.serverUrl, actions.onSaveServerUrl) }
            item {
                ListItem(supportingContent = { Text(state.deviceId) }) { Text(stringResource(R.string.settings_device)) }
            }

            item { Section(stringResource(R.string.settings_section_background)) }
            item {
                ListItem(
                    supportingContent = { Text(state.backgroundSyncDetail) },
                    trailingContent = {
                        Switch(
                            checked = state.backgroundSyncEnabled,
                            onCheckedChange = actions.onBackgroundSyncChange,
                            enabled = state.backgroundSyncAvailable,
                            modifier = Modifier.testTag("switch_background_sync"),
                        )
                    },
                ) { Text(stringResource(R.string.settings_background_title)) }
            }

            item { Section(stringResource(R.string.settings_section_security)) }
            item {
                ListItem(
                    supportingContent = { state.biometricDetail?.let { Text(it) } },
                    trailingContent = {
                        Switch(
                            checked = state.biometricLockEnabled,
                            onCheckedChange = actions.onBiometricLockChange,
                            enabled = state.biometricAvailable || state.biometricLockEnabled,
                            modifier = Modifier.testTag("switch_biometric_lock"),
                        )
                    },
                ) { Text(stringResource(R.string.settings_lock_title, state.biometricMethod.lowercase())) }
            }
            if (!state.biometricAvailable) {
                item {
                    TextButton(onClick = actions.onSetUpScreenLock, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(stringResource(R.string.settings_lock_setup))
                    }
                }
            }

            item { Section(stringResource(R.string.settings_section_preferences)) }
            item { CurrencyPicker(state, actions.onHomeCurrencyChange) }

            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Section(stringResource(R.string.settings_section_activity), Modifier.weight(1f))
                    if (state.activity.isNotEmpty()) {
                        TextButton(onClick = actions.onClearActivity) { Text(stringResource(R.string.settings_activity_clear)) }
                    }
                }
            }
            if (state.activity.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.settings_activity_empty),
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.activity, key = { it.id }) { item ->
                ListItem(
                    leadingContent = { Box(Modifier.size(10.dp).background(toneColor(item.tone), CircleShape)) },
                    supportingContent = { Text(item.timeLabel) },
                ) { Text(item.message, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun StatusCard(
    state: SyncSettingsUiState,
    onSyncNow: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector =
                        when (state.statusTone) {
                            StatusTone.OK -> AppIcons.CloudDone
                            StatusTone.BUSY, StatusTone.WARNING -> AppIcons.CloudUpload
                            StatusTone.ERROR -> AppIcons.CloudOff
                        },
                    contentDescription = null,
                    tint = toneColor(state.statusTone),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(state.statusTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("sync_status_title"))
                    Text(
                        state.statusDetail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${stringResource(R.string.settings_pending)}: ${state.pendingChanges}",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = onSyncNow, enabled = !state.isSyncing, modifier = Modifier.testTag("action_sync_now")) {
                    if (state.isSyncing) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.settings_sync_now))
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerUrlEditor(
    current: String,
    onSave: (String) -> Unit,
) {
    var draft by rememberSaveable(current) { mutableStateOf(current) }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text(stringResource(R.string.settings_server)) },
            supportingText = { Text(stringResource(R.string.settings_server_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSave(draft) }),
            modifier = Modifier.fillMaxWidth().testTag("field_server_url"),
        )
        if (draft.trim() != current) {
            OutlinedButton(onClick = { onSave(draft) }) { Text(stringResource(R.string.settings_server_save)) }
        }
    }
}

@Composable
private fun CurrencyPicker(
    state: SyncSettingsUiState,
    onChange: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = state.currencyOptions.firstOrNull { it.code == state.homeCurrencyCode }
    ListItem(
        trailingContent = {
            Box {
                OutlinedButton(onClick = { expanded = true }) {
                    Text(selected?.label ?: state.homeCurrencyCode)
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    state.currencyOptions.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = {
                                expanded = false
                                onChange(option.code)
                            },
                        )
                    }
                }
            }
        },
    ) { Text(stringResource(R.string.settings_home_currency)) }
}

@Composable
private fun Section(
    title: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        HorizontalDivider(Modifier.padding(top = 8.dp))
        SectionHeader(title, Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun toneColor(tone: StatusTone): Color =
    when (tone) {
        StatusTone.OK -> LocalExtendedColors.current.success
        StatusTone.BUSY -> MaterialTheme.colorScheme.primary
        StatusTone.WARNING -> LocalExtendedColors.current.warning
        StatusTone.ERROR -> MaterialTheme.colorScheme.error
    }
