@file:Suppress("DEPRECATION")

package com.astrix.gallerix.ui.vault

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.ui.platform.LocalContext
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.components.EmblemCard
import com.astrix.gallerix.ui.components.GradientButton
import com.astrix.gallerix.ui.components.ScreenHeader
import com.astrix.gallerix.ui.components.SoftButton
import com.astrix.gallerix.ui.components.TabBarClearance
import com.astrix.gallerix.ui.components.findActivity
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.gallerix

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

/** The Vault header plus one centered card. */
@Composable
private fun LockLayout(
    title: String,
    subtitle: String?,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Vault")
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = TabBarClearance)
        ) {
            EmblemCard(Icons.Outlined.Lock, title, subtitle, content = content)
        }
    }
}

@Composable
private fun ChooseLock(onChosen: (String) -> Unit) {
    LockLayout(
        "Protect your Vault",
        "Choose how you want to unlock it. You can change this later in Settings."
    ) {
        Spacer(Modifier.height(20.dp))
        GradientButton(
            "Phone lock (fingerprint, face, PIN or pattern)",
            onClick = { onChosen("device") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        SoftButton("Gallerix PIN", onClick = { onChosen("pin") }, modifier = Modifier.fillMaxWidth())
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

    LockLayout(
        "Vault is locked",
        if (canAuth) "Unlock to view your hidden photos and videos" else null
    ) {
        Spacer(Modifier.height(18.dp))
        if (canAuth) {
            GradientButton("Unlock", onClick = { prompt() })
        } else {
            Text(
                "Your phone has no screen lock yet. Set a PIN, pattern or fingerprint in the phone's " +
                        "Settings, then come back.",
                textAlign = TextAlign.Center,
                fontSize = 13.sp
            )
        }
        message?.let {
            Text(
                it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center,
                fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}

@Composable
private fun PinLock(vault: VaultViewModel) {
    val lock = vault.lock
    val creating = !lock.hasPin
    var pin by remember { mutableStateOf("") }
    var firstPin by remember { mutableStateOf<String?>(null) }   // creating: what was typed the first time
    var error by remember { mutableStateOf<String?>(null) }
    var failures by remember { mutableIntStateOf(0) }
    var blockedUntil by remember { mutableLongStateOf(0L) }

    val title = when {
        !creating -> "Enter your PIN"
        firstPin == null -> "Create a PIN"
        else -> "Repeat your PIN"
    }
    val subtitle = if (creating) "Choose 4 to 8 digits" else "Enter your PIN to view hidden media"

    fun submit() {
        val now = System.currentTimeMillis()
        when {
            creating && pin.length < 4 -> error = "Use at least 4 digits"
            creating && firstPin == null -> { firstPin = pin; pin = ""; error = null }
            creating && pin != firstPin -> { error = "The two PINs do not match"; firstPin = null; pin = "" }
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
    }

    LockLayout(title, subtitle) {
        PinDots(filled = pin.length, total = maxOf(4, pin.length))
        error?.let {
            Text(
                it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp,
                textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 12.dp)
            )
        }
        Keypad(
            onDigit = { if (pin.length < 8) { pin += it; error = null } },
            onBackspace = { pin = pin.dropLast(1) },
            onSubmit = { submit() }
        )
    }
}

@Composable
private fun PinDots(filled: Int, total: Int) {
    Row(
        Modifier.padding(top = 18.dp, bottom = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(total) { i ->
            Box(
                Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(if (i < filled) PillCyan else androidx.compose.ui.graphics.Color.Transparent)
                    .border(2.dp, PillCyan, CircleShape)
            )
        }
    }
}

@Composable
private fun Keypad(onDigit: (Char) -> Unit, onBackspace: () -> Unit, onSubmit: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        listOf("123", "456", "789").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { digit ->
                    KeyButton(onClick = { onDigit(digit) }) {
                        Text(digit.toString(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KeyButton(onClick = onBackspace) {
                Icon(Icons.AutoMirrored.Outlined.Backspace, "Delete", modifier = Modifier.size(22.dp))
            }
            KeyButton(onClick = { onDigit('0') }) {
                Text("0", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            KeyButton(onClick = onSubmit) {
                Icon(Icons.Filled.Check, "Confirm", tint = PillCyan, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun KeyButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(62.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.gallerix.border, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}
