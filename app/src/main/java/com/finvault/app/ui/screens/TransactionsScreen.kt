package com.finvault.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.finvault.app.data.Categories
import com.finvault.app.data.Direction
import com.finvault.app.data.entities.TransactionEntity
import com.finvault.app.ui.FinanceViewModel
import com.finvault.app.ui.components.EmptyState
import com.finvault.app.ui.theme.GreenUp
import com.finvault.app.ui.theme.RedDown
import com.finvault.app.util.Format

@Composable
fun TransactionsScreen(vm: FinanceViewModel, showAdd: Boolean, onAddHandled: () -> Unit) {
    val transactions by vm.monthTransactions.collectAsState()
    val label by vm.monthLabel.collectAsState()
    var deleting by remember { mutableStateOf<TransactionEntity?>(null) }

    if (showAdd) {
        AddTransactionDialog(
            onDismiss = onAddHandled,
            onSave = { amount, dir, cat, merchant, note ->
                vm.addTransaction(amount, dir, cat, merchant, note, System.currentTimeMillis())
                onAddHandled()
            }
        )
    }

    deleting?.let { tx ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this transaction?") },
            text = { Text("${tx.merchant ?: tx.category} · ${Format.money(tx.amount)}") },
            confirmButton = {
                TextButton(onClick = { vm.deleteTransaction(tx); deleting = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }

    if (transactions.isEmpty()) {
        EmptyState(
            "No transactions in $label",
            "Tap + to add one, or import your bank SMS from Settings."
        )
        return
    }

    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        item { Spacer(Modifier.height(8.dp)) }
        items(transactions, key = { it.id }) { tx ->
            TransactionRow(tx, onLongPress = { deleting = tx })
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun TransactionRow(tx: TransactionEntity, onLongPress: () -> Unit) {
    val isDebit = tx.direction == Direction.DEBIT
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onLongPress() }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (isDebit) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
            contentDescription = null,
            tint = if (isDebit) RedDown else GreenUp
        )
        Spacer(Modifier.height(0.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                tx.merchant?.takeIf { it.isNotBlank() } ?: tx.category,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            val sub = buildString {
                append(tx.category)
                append(" · ")
                append(Format.dateTime(tx.timestamp))
                if (tx.source == "SMS") append(" · auto")
            }
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            tx.note?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            (if (isDebit) "- " else "+ ") + Format.money(tx.amount),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (isDebit) RedDown else GreenUp
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTransactionDialog(
    onDismiss: () -> Unit,
    onSave: (amount: Double, direction: String, category: String, merchant: String?, note: String?) -> Unit
) {
    var amount by remember { mutableStateOf("") }
    var direction by remember { mutableStateOf(Direction.DEBIT) }
    var category by remember { mutableStateOf(Categories.OTHER) }
    var merchant by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var catExpanded by remember { mutableStateOf(false) }

    val amountValue = amount.toDoubleOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add transaction") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = direction == Direction.DEBIT,
                        onClick = { direction = Direction.DEBIT },
                        label = { Text("Spent") }
                    )
                    FilterChip(
                        selected = direction == Direction.CREDIT,
                        onClick = { direction = Direction.CREDIT },
                        label = { Text("Received") }
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Amount (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        Categories.all.forEach { c ->
                            DropdownMenuItem(text = { Text(c) }, onClick = { category = c; catExpanded = false })
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("Paid to / From (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = amountValue != null && amountValue > 0,
                onClick = {
                    onSave(
                        amountValue!!,
                        direction,
                        category,
                        merchant.ifBlank { null },
                        note.ifBlank { null }
                    )
                }
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
