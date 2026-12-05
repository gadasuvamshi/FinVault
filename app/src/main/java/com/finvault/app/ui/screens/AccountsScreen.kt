package com.finvault.app.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.finvault.app.data.entities.AccountEntity
import com.finvault.app.data.entities.AccountKind
import com.finvault.app.ui.FinanceViewModel
import com.finvault.app.ui.theme.Amber
import com.finvault.app.ui.theme.GreenUp
import com.finvault.app.ui.theme.RedDown
import com.finvault.app.util.Format

@Composable
fun AccountsScreen(vm: FinanceViewModel) {
    val banks by vm.bankViews.collectAsState()
    val cards by vm.creditCards.collectAsState()

    var addingBank by remember { mutableStateOf(false) }
    var editingBank by remember { mutableStateOf<FinanceViewModel.BankView?>(null) }
    var addingCard by remember { mutableStateOf(false) }
    var editingCard by remember { mutableStateOf<AccountEntity?>(null) }

    if (addingBank) {
        BankDialog(existing = null, prefillBalance = null, onDismiss = { addingBank = false },
            onSave = { vm.saveAccount(it); addingBank = false }, onDelete = null)
    }
    editingBank?.let { bv ->
        BankDialog(existing = bv.account, prefillBalance = bv.account.balance, onDismiss = { editingBank = null },
            onSave = { vm.updateAccount(it); editingBank = null },
            onDelete = { vm.deleteAccount(bv.account); editingBank = null })
    }
    if (addingCard) {
        CardDialog(existing = null, onDismiss = { addingCard = false },
            onSave = { vm.saveAccount(it); addingCard = false }, onDelete = null)
    }
    editingCard?.let { c ->
        CardDialog(existing = c, onDismiss = { editingCard = null },
            onSave = { vm.updateAccount(it); editingCard = null },
            onDelete = { vm.deleteAccount(c); editingCard = null })
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // ---------- Banks ----------
        val totalBank = banks.sumOf { it.balance }
        SectionTitle(Icons.Filled.AccountBalance, "Your banks", Format.money(totalBank))
        Spacer(Modifier.height(8.dp))
        if (banks.isEmpty()) {
            Text(
                "Add the banks you use (HDFC, Axis…), your current balance, and the account's " +
                    "last 4 digits (you'll see them in your SMS). FinVault then keeps that balance " +
                    "updated from your messages — only the banks you add, nothing invented. Your " +
                    "numbers stay on this phone, so the app is safe to share with anyone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
        } else {
            banks.forEach { bv ->
                val b = bv.account
                val balanceColor = if (bv.balance >= 0) GreenUp else RedDown
                Card(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { editingBank = bv },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(b.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            val sub = buildString {
                                if (!b.last4.isNullOrBlank()) append("••${b.last4}")
                                else append("add last 4 digits to auto-update")
                                if (bv.fromSms != 0.0) {
                                    append(" · " + (if (bv.fromSms >= 0) "+" else "−") +
                                        Format.money(kotlin.math.abs(bv.fromSms)) + " since set")
                                }
                            }
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(Format.money(bv.balance), style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold, color = balanceColor)
                    }
                }
            }
        }
        OutlinedButton(onClick = { addingBank = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text("  Add bank")
        }

        Spacer(Modifier.height(24.dp))

        // ---------- Credit ----------
        val totalAvail = cards.sumOf { it.available }
        val totalOwed = cards.sumOf { it.spent }
        SectionTitle(Icons.Filled.CreditCard, "Credit", "")
        if (cards.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                CreditTotal("Total to pay", Format.money(totalOwed), RedDown)
                CreditTotal("Available", Format.money(totalAvail), GreenUp)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (cards.isEmpty()) {
            Text(
                "Add your credit cards and credit lines (e.g. HDFC credit card, Slice). " +
                    "Enter your total credit and how much you've spent, and FinVault tracks what's left.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
        } else {
            cards.forEach { c -> CreditCardItem(c) { editingCard = c } }
        }
        OutlinedButton(onClick = { addingCard = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text("  Add credit card")
        }

        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun CreditTotal(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
private fun SectionTitle(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, trailing: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("  $title", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        if (trailing.isNotBlank()) {
            Text(trailing, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun CreditCardItem(c: AccountEntity, onClick: () -> Unit) {
    val fraction = if (c.creditLimit > 0) (c.spent / c.creditLimit).toFloat().coerceIn(0f, 1f) else 0f
    val barColor = when {
        fraction >= 0.9f -> RedDown
        fraction >= 0.6f -> Amber
        else -> GreenUp
    }
    Card(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(c.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(Format.money(c.available) + " left", style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold, color = barColor)
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
                color = barColor,
                trackColor = MaterialTheme.colorScheme.surface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Spent ${Format.money(c.spent)} of ${Format.money(c.creditLimit)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Add or edit one of your banks: name, current balance, and account last-4. */
@Composable
private fun BankDialog(
    existing: AccountEntity?,
    prefillBalance: Double?,
    onDismiss: () -> Unit,
    onSave: (AccountEntity) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var balance by remember { mutableStateOf(prefillBalance?.let { trimAmount(it) } ?: "") }
    var last4 by remember { mutableStateOf(existing?.last4 ?: "") }
    val amount = balance.toDoubleOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add bank" else "Edit bank") },
        text = {
            Column {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Bank name (e.g. HDFC, Axis)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = balance,
                    onValueChange = { balance = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Current balance (₹)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = last4,
                    onValueChange = { last4 = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text("Account last 4 digits") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "The last 4 digits are how FinVault links your SMS to this account (you'll find " +
                        "them in any bank SMS, e.g. \"A/c XX1181\"). Enter the balance you have right " +
                        "now — every matching SMS after this keeps it updated, so you set it just once.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && amount != null,
                onClick = {
                    onSave(
                        (existing ?: AccountEntity(name = "", kind = AccountKind.BANK)).copy(
                            name = name.trim(), kind = AccountKind.BANK, balance = amount ?: 0.0,
                            last4 = last4.ifBlank { null }, balanceAsOf = System.currentTimeMillis()
                        )
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete", color = RedDown) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
private fun CardDialog(
    existing: AccountEntity?,
    onDismiss: () -> Unit,
    onSave: (AccountEntity) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var limit by remember { mutableStateOf(existing?.creditLimit?.let { trimAmount(it) } ?: "") }
    var spent by remember { mutableStateOf(existing?.spent?.let { trimAmount(it) } ?: "") }
    val limitVal = limit.toDoubleOrNull()
    val spentVal = spent.toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add credit card" else "Edit credit card") },
        text = {
            Column {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Name (e.g. HDFC credit card, Slice)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = limit,
                    onValueChange = { limit = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Total credit limit (₹)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = spent,
                    onValueChange = { spent = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Spent so far (₹)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (limitVal != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Available: ${Format.money((limitVal - spentVal).coerceAtLeast(0.0))}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && limitVal != null,
                onClick = {
                    onSave(
                        (existing ?: AccountEntity(name = "", kind = AccountKind.CREDIT)).copy(
                            name = name.trim(), kind = AccountKind.CREDIT,
                            creditLimit = limitVal ?: 0.0, spent = spentVal
                        )
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete", color = RedDown) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

/** Show a whole number without a trailing .0, otherwise two decimals. */
private fun trimAmount(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
