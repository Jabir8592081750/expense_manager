package com.moneytrack.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A simple in-app command console. Commands run through `/system/bin/sh -c` as the app's
 * own (unprivileged) Linux user — the same sandbox the app runs in, not root.
 */
@Composable
fun TerminalScreen(
    pad: PaddingValues,
    onScreenCommand: ((args: List<String>, print: (String) -> Unit) -> Boolean)? = null,
) {
    var command by remember { mutableStateOf("") }
    var output by remember {
        mutableStateOf(
            "Money Tracker terminal\n" +
                "Runs shell as the app user (not root). Try: id, getprop ro.product.model\n" +
                "App commands: type 'screen help' to set up screen viewing.\n"
        )
    }
    var running by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

    fun append(msg: String) { output += if (msg.endsWith("\n")) msg else "$msg\n" }

    fun run() {
        val cmd = command.trim()
        if (cmd.isEmpty() || running) return
        command = ""
        output += "\n$ $cmd\n"
        val tokens = cmd.split(Regex("\\s+"))
        // App commands (e.g. "screen ...") are handled natively, not by the shell.
        if (onScreenCommand != null && onScreenCommand(tokens, ::append)) return
        running = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { runShell(cmd) }
            output += res
            running = false
        }
    }

    LaunchedEffect(output) { scroll.scrollTo(scroll.maxValue) }

    Column(Modifier.fillMaxSize().padding(pad).padding(12.dp)) {
        Text(
            output,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
        )
        Spacer(Modifier.width(0.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("command") },
                enabled = !running,
                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { run() }),
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { run() }, enabled = !running && command.isNotBlank()) {
                Text(if (running) "…" else "Run")
            }
        }
    }
}

private fun runShell(cmd: String): String = try {
    val p = ProcessBuilder("/system/bin/sh", "-c", cmd).redirectErrorStream(true).start()
    val out = p.inputStream.bufferedReader().readText()
    p.waitFor()
    when {
        out.isBlank() -> "(no output)\n"
        out.endsWith("\n") -> out
        else -> "$out\n"
    }
} catch (e: Exception) {
    "error: ${e.message}\n"
}
