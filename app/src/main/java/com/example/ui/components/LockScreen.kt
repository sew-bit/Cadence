package com.example.ui.components

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

@Composable
fun LockScreen(
  biometricEnabled: Boolean,
  onVerifyPin: (String, (Boolean) -> Unit) -> Unit,
  onBiometricSuccess: () -> Unit,
) {
  val context = LocalContext.current
  var enteredPin by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  fun launchBiometric() {
    val activity = context as? FragmentActivity ?: return
    val manager = BiometricManager.from(context)
    val canAuth = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
    if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) return

    val prompt = BiometricPrompt(
      activity,
      ContextCompat.getMainExecutor(context),
      object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
          onBiometricSuccess()
        }
      },
    )
    val info = BiometricPrompt.PromptInfo.Builder()
      .setTitle("Unlock Cadence")
      .setSubtitle("Verify your identity to continue")
      .setNegativeButtonText("Use PIN")
      .build()
    prompt.authenticate(info)
  }

  LaunchedEffect(biometricEnabled) {
    if (biometricEnabled) launchBiometric()
  }

  Surface(
    modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    color = MaterialTheme.colorScheme.background,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Spacer(Modifier.height(24.dp))

      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
          modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = "Locked",
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
        Spacer(Modifier.height(16.dp))
        Text("Cadence", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text(
          "Enter your PIN to open",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          repeat(6) { idx ->
            val filled = idx < enteredPin.length
            Box(
              modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(
                  if (filled) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.surfaceVariant
                ),
            )
          }
        }
        if (errorText != null) {
          Spacer(Modifier.height(12.dp))
          Text(
            text = errorText!!,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.widthIn(max = 320.dp),
      ) {
        val rows = listOf(
          listOf("1", "2", "3"),
          listOf("4", "5", "6"),
          listOf("7", "8", "9"),
        )
        rows.forEach { row ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            row.forEach { digit ->
              PinKeyButton(label = digit) {
                if (enteredPin.length < 6) {
                  enteredPin += digit
                  errorText = null
                  if (enteredPin.length >= 4) {
                    val candidate = enteredPin
                    onVerifyPin(candidate) { ok ->
                      if (!ok && candidate.length == 6) {
                        enteredPin = ""
                        errorText = "Incorrect PIN"
                      }
                    }
                  }
                }
              }
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (biometricEnabled) {
            IconButton(
              onClick = { launchBiometric() },
              modifier = Modifier.size(64.dp).testTag("biometric_button"),
            ) {
              Icon(Icons.Default.Fingerprint, contentDescription = "Biometric unlock")
            }
          } else {
            Spacer(Modifier.size(64.dp))
          }

          PinKeyButton(label = "0") {
            if (enteredPin.length < 6) {
              enteredPin += "0"
              errorText = null
              if (enteredPin.length >= 4) {
                val candidate = enteredPin
                onVerifyPin(candidate) { ok ->
                  if (!ok && candidate.length == 6) {
                    enteredPin = ""
                    errorText = "Incorrect PIN"
                  }
                }
              }
            }
          }

          IconButton(
            onClick = {
              if (enteredPin.isNotEmpty()) {
                enteredPin = enteredPin.dropLast(1)
                errorText = null
              }
            },
            modifier = Modifier.size(64.dp).testTag("pin_backspace_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Delete digit")
          }
        }

        if (enteredPin.length in 4..5) {
          Button(
            onClick = {
              onVerifyPin(enteredPin) { ok ->
                if (!ok) {
                  enteredPin = ""
                  errorText = "Incorrect PIN"
                }
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("pin_unlock_button"),
          ) {
            Text("Unlock")
          }
        }
      }
      Spacer(Modifier.height(12.dp))
    }
  }
}

@Composable
private fun PinKeyButton(label: String, onClick: () -> Unit) {
  FilledTonalButton(
    onClick = onClick,
    shape = CircleShape,
    modifier = Modifier.size(64.dp).testTag("pin_key_$label"),
    contentPadding = PaddingValues(0.dp),
  ) {
    Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
  }
}
