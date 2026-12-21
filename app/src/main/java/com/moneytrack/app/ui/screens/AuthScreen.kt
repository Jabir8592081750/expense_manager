package com.moneytrack.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private val AuthBg = Brush.verticalGradient(listOf(Color(0xFF2B2B2B), Color(0xFF0D0D0D), Color(0xFF000000)))

@Composable
private fun AuthScaffold(title: String, subtitle: String, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(AuthBg)) {
        Box(
            Modifier.align(Alignment.TopEnd).size(320.dp)
                .background(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent)), CircleShape),
        )
        Column(
            Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(36.dp))
            Box(
                Modifier.size(64.dp).background(Color.White, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) { Text("💳", style = MaterialTheme.typography.headlineMedium) }
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.headlineLarge, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = Color(0xFFB0B0B0))
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun authFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = Color.White,
    unfocusedBorderColor = Color(0xFF555555),
    focusedLabelColor = Color.White,
    unfocusedLabelColor = Color(0xFF9E9E9E),
    cursorColor = Color.White,
    focusedContainerColor = Color.White.copy(alpha = 0.04f),
    unfocusedContainerColor = Color.White.copy(alpha = 0.04f),
    focusedTrailingIconColor = Color.White,
    unfocusedTrailingIconColor = Color(0xFF9E9E9E),
)

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String, imeAction: ImeAction = ImeAction.Next) {
    var visible by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (visible) "Hide" else "Show")
            }
        },
        colors = authFieldColors(),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.White, contentColor = Color.Black,
            disabledContainerColor = Color(0xFF3A3A3A), disabledContentColor = Color(0xFF8A8A8A),
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().height(56.dp),
    ) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
fun SetupAccountScreen(biometricAvailable: Boolean, onCreate: (name: String, email: String, password: String, biometric: Boolean) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var pw by rememberSaveable { mutableStateOf("") }
    var pw2 by rememberSaveable { mutableStateOf("") }
    var bio by rememberSaveable { mutableStateOf(biometricAvailable) }
    val emailOk = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(email.trim())
    val error = when {
        email.isNotEmpty() && !emailOk -> "Enter a valid email"
        pw.isNotEmpty() && pw.length < 6 -> "Password needs at least 6 characters"
        pw2.isNotEmpty() && pw != pw2 -> "Passwords don't match"
        else -> null
    }
    AuthScaffold("Create your account", "Your account and data stay on this phone only.") {
        OutlinedTextField(
            name, { name = it.take(40) }, label = { Text("Your name") }, singleLine = true,
            colors = authFieldColors(), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            email, { email = it.trim() }, label = { Text("Email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            colors = authFieldColors(), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
        )
        PasswordField(pw, { pw = it }, "Password")
        PasswordField(pw2, { pw2 = it }, "Confirm password", ImeAction.Done)
        if (biometricAvailable) {
            Row(
                Modifier.fillMaxWidth().border(1.dp, Color(0xFF3A3A3A), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Fingerprint, null, tint = Color.White)
                Spacer(Modifier.size(12.dp))
                Text("Unlock with fingerprint", Modifier.weight(1f), color = Color.White)
                Switch(
                    checked = bio, onCheckedChange = { bio = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Color.White),
                )
            }
        }
        if (error != null) Text(error, color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))
        PrimaryButton("Create account", enabled = name.isNotBlank() && emailOk && pw.length >= 6 && pw == pw2) {
            onCreate(name, email, pw, bio && biometricAvailable)
        }
    }
}

@Composable
fun LoginScreen(
    savedEmail: String,
    biometricEnabled: Boolean,
    onLogin: (email: String, password: String, onResult: (ok: Boolean, error: String?) -> Unit) -> Unit,
    onBiometric: () -> Unit,
) {
    var email by rememberSaveable { mutableStateOf(savedEmail) }
    var pw by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (biometricEnabled) onBiometric() }
    AuthScaffold("Welcome back", "Sign in to see your money.") {
        OutlinedTextField(
            email, { email = it.trim(); error = null }, label = { Text("Email") }, singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            colors = authFieldColors(), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
        )
        PasswordField(pw, { pw = it; error = null }, "Password", ImeAction.Done)
        if (error != null) Text(error!!, color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))
        PrimaryButton(if (busy) "Signing in…" else "Sign in", enabled = !busy && email.isNotBlank() && pw.isNotEmpty()) {
            busy = true; error = null
            onLogin(email, pw) { ok, err ->
                busy = false
                if (!ok) { error = err ?: "Wrong email or password"; pw = "" }
            }
        }
        if (biometricEnabled) {
            OutlinedButton(
                onClick = onBiometric,
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF555555)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Icon(Icons.Default.Fingerprint, null)
                Spacer(Modifier.size(8.dp))
                Text("Use fingerprint")
            }
        }
        Text(
            "Forgot your password? Unlock with fingerprint, then change it in Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF8A8A8A),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}
