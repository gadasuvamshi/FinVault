package com.finvault.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.finvault.app.backup.BackupManager
import com.finvault.app.notifications.ReminderScheduler
import com.finvault.app.security.AppLock
import com.finvault.app.security.BiometricAuth
import com.finvault.app.ui.FinanceViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun SettingsScreen(vm: FinanceViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var lockEnabled by remember { mutableStateOf(AppLock.isLockEnabled(context)) }
    var biometricEnabled by remember { mutableStateOf(AppLock.isBiometricEnabled(context)) }
    var remindersEnabled by remember { mutableStateOf(ReminderScheduler.remindersEnabled(context)) }
    var showPinDialog by remember { mutableStateOf(false) }

    var pendingExportPassword by remember { mutableStateOf("") }
    var showExportPw by remember { mutableStateOf(false) }
    var showImportPw by remember { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        val n = vm.exportBackup(context, pendingExportPassword, out)
                        vm.postMessage("Encrypted backup saved ($n records).")
                    }
                } catch (e: Exception) {
                    vm.postMessage("Backup failed: ${e.message}")
                } finally {
                    pendingExportPassword = ""
                }
            }
        }
    }

    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
            showImportPw = true
        }
    }

    val smsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result[Manifest.permission.READ_SMS] == true) {
            vm.importSms(context, 0)
        } else {
            vm.postMessage("SMS permission is needed to import transactions.")
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    // ---- dialogs ----
    if (showPinDialog) {
        SetPinDialog(
            onDismiss = { showPinDialog = false },
            onSave = { pin ->
                AppLock.setPin(context, pin)
                lockEnabled = true
                showPinDialog = false
                vm.postMessage("App lock enabled.")
            }
        )
    }

    if (showExportPw) {
        PasswordDialog(
            title = "Set a backup password",
            subtitle = "You'll need this exact password to restore on another phone. It is not stored anywhere — don't forget it.",
            confirmLabel = "Choose file",
            requireConfirm = true,
            onDismiss = { showExportPw = false },
            onConfirm = { pw ->
                showExportPw = false
                pendingExportPassword = pw
                val fileName = "finvault-backup-${LocalDate.now()}.fvault"
                exportLauncher.launch(fileName)
            }
        )
    }

    if (showImportPw) {
        PasswordDialog(
            title = "Enter backup password",
            subtitle = "The password you set when creating this backup file.",
            confirmLabel = "Restore",
            requireConfirm = false,
            onDismiss = { showImportPw = false; pendingImportUri = null },
            onConfirm = { pw ->
                val uri = pendingImportUri
                showImportPw = false
                pendingImportUri = null
                if (uri != null) {
                    scope.launch {
                        try {
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                when (val r = vm.importBackup(context, pw, input)) {
                                    is BackupManager.ImportResult.Success ->
                                        vm.postMessage("Restored ${r.transactions} transactions, ${r.obligations} bills, ${r.budgets} budgets.")
                                    is BackupManager.ImportResult.Failure ->
                                        vm.postMessage(r.message)
                                }
                            }
                        } catch (e: Exception) {
                            vm.postMessage("Restore failed: ${e.message}")
                        }
                    }
                }
            }
        )
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SettingsSection(icon = Icons.Filled.Lock, title = "App lock") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (lockEnabled) "PIN lock is on" else "PIN lock is off", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = lockEnabled,
                    onCheckedChange = { want ->
                        if (want) showPinDialog = true
                        else { AppLock.disableLock(context); lockEnabled = false; biometricEnabled = false }
                    }
                )
            }
            if (lockEnabled) {
                TextButton(onClick = { showPinDialog = true }) { Text("Change PIN") }
                if (BiometricAuth.canAuthenticate(context)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Unlock with fingerprint", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = biometricEnabled,
                            onCheckedChange = { AppLock.setBiometricEnabled(context, it); biometricEnabled = it }
                        )
                    }
                } else {
                    Text("No fingerprint enrolled on this device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SettingsSection(icon = Icons.Filled.Sms, title = "Transaction capture") {
            Text(
                "New bank/UPI SMS are captured automatically once you allow SMS access. Use this to also import your past messages.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    try {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
                        if (granted) vm.importSms(context, 0)
                        else smsPermLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
                    } catch (e: Exception) {
                        vm.postMessage("Couldn't start import: ${e.message ?: e.javaClass.simpleName}")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Import all past SMS") }
        }

        Spacer(Modifier.height(12.dp))
        SettingsSection(icon = Icons.Filled.Notifications, title = "Reminders") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Bill & EMI reminders", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = remindersEnabled,
                    onCheckedChange = { want ->
                        remindersEnabled = want
                        ReminderScheduler.setRemindersEnabled(context, want)
                        if (want && android.os.Build.VERSION.SDK_INT >= 33) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )
            }
            Text(
                "Get a heads-up a few days before rent, EMIs and loans are due.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingsSection(icon = Icons.Filled.Backup, title = "Backup & restore") {
            Text(
                "Export a single encrypted file protected by a password only you know. Move it to your new phone and restore. Nothing is uploaded anywhere.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { showExportPw = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Backup, contentDescription = null)
                Text("  Export encrypted backup")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { openLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Restore, contentDescription = null)
                Text("  Restore from backup")
            }
        }

        Spacer(Modifier.height(12.dp))
        SettingsSection(icon = Icons.Filled.Lock, title = "Security") {
            Text(
                "• This app has no internet permission — it physically cannot send your data anywhere.\n" +
                    "• Your database is encrypted on disk (AES / SQLCipher) with a key kept in the hardware Keystore.\n" +
                    "• No other app can read FinVault's files.\n" +
                    "• Data only leaves the app as a password-encrypted backup you create yourself.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun SettingsSection(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(0.dp))
                Text("  $title", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SetPinDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val valid = pin.length in 4..12 && pin == confirm

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set a PIN") },
        text = {
            Column {
                OutlinedTextField(
                    value = pin, onValueChange = { if (it.length <= 12 && it.all(Char::isDigit)) pin = it },
                    label = { Text("New PIN (4–12 digits)") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = confirm, onValueChange = { if (it.length <= 12 && it.all(Char::isDigit)) confirm = it },
                    label = { Text("Confirm PIN") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                if (confirm.isNotEmpty() && pin != confirm) {
                    Text("PINs don't match", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onSave(pin) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PasswordDialog(
    title: String,
    subtitle: String,
    confirmLabel: String,
    requireConfirm: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    val valid = pw.length >= 6 && (!requireConfirm || pw == pw2)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = pw, onValueChange = { pw = it },
                    label = { Text("Backup password (min 6)") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (requireConfirm) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pw2, onValueChange = { pw2 = it },
                        label = { Text("Confirm password") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pw2.isNotEmpty() && pw != pw2) {
                        Text("Passwords don't match", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onConfirm(pw) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
