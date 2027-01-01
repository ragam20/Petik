package com.ra.petik.common.views

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ra.petik.R
import com.ra.petik.core.designsystem.theme.Space

@Composable
fun MicrophonePrompt(access: MicrophoneAccess, onPermission: () -> Unit) {
    val message = when (access) {
        MicrophoneAccess.Request -> R.string.access_message
        MicrophoneAccess.Settings, MicrophoneAccess.Denied -> R.string.mic_off
        MicrophoneAccess.Missing -> R.string.no_device
        MicrophoneAccess.Failed -> R.string.input_error
        MicrophoneAccess.Granted -> return
    }
    Column(
        Modifier.widthIn(max = 400.dp).fillMaxWidth().padding(vertical = Space.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Text(stringResource(message), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (access != MicrophoneAccess.Missing) {
            Button(onPermission, Modifier.heightIn(min = Space.touch), shape = MaterialTheme.shapes.large) {
                Icon(painterResource(R.drawable.ic_mic), null, Modifier.size(20.dp))
                Spacer(Modifier.width(Space.sm))
                Text(stringResource(when (access) {
                    MicrophoneAccess.Settings -> R.string.mic_settings
                    MicrophoneAccess.Failed, MicrophoneAccess.Denied -> R.string.retry
                    else -> R.string.allow_mic
                }))
            }
        }
    }
}
