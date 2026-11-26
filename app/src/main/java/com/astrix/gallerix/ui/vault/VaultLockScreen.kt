@file:Suppress("DEPRECATION")

package com.astrix.gallerix.ui.vault

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.components.findActivity

private val AUTH = BIOMETRIC_STRONG or DEVICE_CREDENTIAL

@Composable
fun VaultLockScreen(vault: VaultViewModel) {
    var mode by remember { mutableStateOf(vault.lock.mode) }
    when (mode) {
        null -> ChooseLock { chosen ->
            vault.lock.mode = chosen
            mode = chosen
        }
        "device" -> DeviceLock(vault)
        else -> PinLock(vault)
    }
}

@Composable
private fun LockLayout(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Filled.Lock, null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )
        Text(title, style = MaterialTheme.typography.headlineSmall)
        content()
    }
}

@Composable
private fun ChooseLock(onChosen: (String) -> Unit) {
    LockLayout("Protect your Vault") {
        Text(
            "Choose how you want to unlock it. You can change this later in Settings.",
            textAlign = TextAlign.Center
        )
        Button(onClick = { onChosen("device") }, modifier = Modifier.fillMaxWidth()) {
            Text("Phone lock (fingerprint, face, PIN or pattern)")
        }
        OutlinedButton(onClick = { onChosen("pin") }, modifier = Modifier.fillMaxWidth()) {
            Text("Gallerix PIN")
        }
    }
}

@Composable
private fun DeviceLock(vault: VaultViewModel) {
    val context = LocalContext.current
    val activity = context.findActivity() as? FragmentActivity
    var message by remember { mutableStateOf<String?>(null) }
    val canAuth = remember {
        BiometricManager.from(context).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun prompt() {
        if (activity == null) return
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                vault.unlock()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                message = errString.toString()
            }
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Vault")
            .setAllowedAuthenticators(AUTH)   // fingerprint, face, or the phone's PIN/pattern/password
            .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(context), callback).authenticate(info)
    }

    LaunchedEffect(canAuth) { if (canAuth) prompt() }

    LockLayout("Vault is locked") {
        if (canAuth) {
            Button(onClick = { prompt() }) { Text("Unlock") }
        } else {
            Text(
                "Your phone has no screen lock yet. Set a PIN, pattern or fingerprint in the phone's " +
                        "Settings, then come back.",
                textAlign = TextAlign.Center
            )
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
    }
}

@Composable
private fun PinLock(vault: VaultViewModel) {
    val lock = vault.lock
    val creating = !lock.hasPin
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var failures by remember { mutableIntStateOf(0) }
    var blockedUntil by remember { mutableLongStateOf(0L) }

    LockLayout(if (creating) "Create a PIN" else "Enter your PIN") {
        val keys = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pin = it },
            label = { Text("PIN (4 to 8 digits)") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = keys, singleLine = true
        )
        if (creating) {
            OutlinedTextField(
                value = confirm,
                onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) confirm = it },
                label = { Text("Repeat PIN") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = keys, singleLine = true
            )
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = {
            val now = System.currentTimeMillis()
            when {
                creating && pin.length < 4 -> error = "Use at least 4 digits"
                creating && pin != confirm -> error = "The two PINs do not match"
                creating -> { lock.setPin(pin); vault.unlock() }
                now < blockedUntil -> error = "Too many tries. Wait ${(blockedUntil - now) / 1000 + 1} seconds"
                lock.checkPin(pin) -> vault.unlock()
                else -> {
                    failures++
                    pin = ""
                    error = "Wrong PIN"
                    if (failures >= 5) { blockedUntil = now + 30_000; failures = 0 }
                }
            }
        }) { Text(if (creating) "Save PIN" else "Unlock") }
    }
}