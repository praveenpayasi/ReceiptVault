package com.praveenpayasi.receiptvault.ui.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.praveenpayasi.receiptvault.ui.app.AppLockState
import com.praveenpayasi.receiptvault.ui.resources.Res
import com.praveenpayasi.receiptvault.ui.resources.action_unlock
import com.praveenpayasi.receiptvault.ui.resources.lock_body
import com.praveenpayasi.receiptvault.ui.resources.lock_title
import org.jetbrains.compose.resources.stringResource

/** Opaque gate drawn above the app while it is locked; the system prompt is triggered automatically once. */
@Composable
fun LockScreen(
    state: AppLockState,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnUnlock by rememberUpdatedState(onUnlock)
    LaunchedEffect(Unit) { currentOnUnlock() }
    Surface(modifier = modifier.fillMaxSize().testTag("lock_screen"), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
            Text(stringResource(Res.string.lock_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(
                stringResource(Res.string.lock_body, state.methodName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
            Button(
                onClick = onUnlock,
                enabled = !state.isAuthenticating,
                modifier = Modifier.heightIn(min = 48.dp).testTag("action_unlock"),
            ) {
                if (state.isAuthenticating) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(Res.string.action_unlock))
                }
            }
        }
    }
}
