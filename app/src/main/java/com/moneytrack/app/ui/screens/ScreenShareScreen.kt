package com.moneytrack.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.moneytrack.app.account.DevicePair

/**
 * Screen-viewing setup. A phone can be paired to be *viewed* (host) or to *view* the
 * other phone (viewer). Pairing uses a one-time code, so consent is explicit and the two
 * accounts stay separate. The viewed phone always shows a visible badge while watched.
 */
@Composable
fun ScreenShareScreen(
    pairs: List<DevicePair>,
    pad: PaddingValues,
    onRefresh: () -> Unit,
    onShowCode: (label: String, onResult: (code: String?, error: String?) -> Unit) -> Unit,
    onEnterCode: (code: String, label: String, onResult: (ok: Boolean, error: String?) -> Unit) -> Unit,
    onViewScreen: (roomId: String) -> Unit,
    onEnableSharing: (roomId: String) -> Unit,
    onUnpair: (roomId: String) -> Unit,
) {
    LaunchedEffect(Unit) { onRefresh() }

    var code by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var enterCodeOpen by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Screen viewing", style = MaterialTheme.typography.titleLarge)
        Text(
            "Link two phones with a one-time code. Whenever a screen is being viewed, that phone " +
                "shows a clear on-screen badge the whole time.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Let the other phone view this one", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Show a code here, then enter it on the other phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                code?.let {
                    Text(it, style = MaterialTheme.typography.displaySmall)
                    Text("Enter this on the other phone within 10 minutes.",
                        style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true; message = null
                        onShowCode("This phone") { c, err ->
                            busy = false; code = c; if (err != null) message = err
                        }
                    },
                ) { Text(if (code == null) "Show pairing code" else "Show a new code") }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("View the other phone", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Enter the code shown on the phone you want to view.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { enterCodeOpen = true }) { Text("Enter a pairing code") }
            }
        }

        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        if (pairs.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("Paired devices", style = MaterialTheme.typography.titleMedium)
            pairs.forEach { p ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(p.peerLabel.ifBlank { "Paired phone" }, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (p.isViewer) "You can view this phone's screen."
                            else "This phone can be viewed by \"${p.peerLabel}\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (p.isViewer) {
                                Button(onClick = { onViewScreen(p.roomId) }) {
                                    Icon(Icons.Default.Visibility, null)
                                    Text("  View screen")
                                }
                            } else {
                                Button(onClick = { onEnableSharing(p.roomId) }) { Text("Allow viewing") }
                            }
                            TextButton(onClick = { onUnpair(p.roomId) }) { Text("Unpair") }
                        }
                    }
                }
            }
        }
    }

    if (enterCodeOpen) {
        var entered by remember { mutableStateOf("") }
        var claiming by remember { mutableStateOf(false) }
        var err by remember { mutableStateOf<String?>(null) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!claiming) enterCodeOpen = false },
            title = { Text("Enter pairing code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = entered,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) entered = it },
                        label = { Text("6-digit code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = entered.length == 6 && !claiming,
                    onClick = {
                        claiming = true; err = null
                        onEnterCode(entered, "My phone") { ok, e ->
                            claiming = false
                            if (ok) enterCodeOpen = false else err = e ?: "Pairing failed"
                        }
                    },
                ) { Text("Pair") }
            },
            dismissButton = { TextButton(enabled = !claiming, onClick = { enterCodeOpen = false }) { Text("Cancel") } },
        )
    }
}
