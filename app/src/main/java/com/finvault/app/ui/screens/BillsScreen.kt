package com.finvault.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.finvault.app.data.Categories
import com.finvault.app.data.ObligationKind
import com.finvault.app.data.entities.ObligationEntity
import com.finvault.app.data.model.ObligationStatus
import com.finvault.app.ui.FinanceViewModel
import com.finvault.app.ui.components.EmptyState
import com.finvault.app.ui.theme.Amber
import com.finvault.app.ui.theme.GreenUp
import com.finvault.app.ui.theme.RedDown
import com.finvault.app.util.Format

@Composable
fun BillsScreen(vm: FinanceViewModel, showAdd: Boolean, onAddHandled: () -> Unit) {
    val statuses by vm.obligationStatuses.collectAsState()
    var editing by remember { mutableStateOf<ObligationEntity?>(null) }

    if (showAdd) {
        ObligationDialog(
            initial = null,
            onDismiss = onAddHandled,
            onSave = { vm.saveObligation(it); onAddHandled() },
            onDelete = null
        )
    }

    editing?.let { o ->
        ObligationDialog(
            initial = o,
            onDismiss = { editing = null },
            onSave = { vm.saveObligation(it); editing = null },
            onDelete = { vm.deleteObligation(o); editing = null }
        )
    }

    if (statuses.isEmpty()) {
        EmptyState(
            "No recurring bills yet",
            "Add your rent, EMIs, loans and subscriptions. FinVault will remind you before each due date."
        )
        return
    }

    val monthlyTotal = statuses.sumOf { it.obligation.amount }
    val unpaidTotal = statuses.filter { !it.paidThisMonth }.sumOf { it.obligation.amount }

    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        item {
            Card(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Monthly commitment", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Format.money(monthlyTotal), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Still due", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Format.money(unpaidTotal), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (unpaidTotal > 0) Amber else GreenUp)
                    }
                }
            }
        }
        items(statuses, key = { it.obligation.id }) { s ->
            ObligationCard(s, onMarkPaid = { vm.markPaid(s.obligation) }, onEdit = { editing = s.obligation })
            Spacer(Modifier.height(10.dp))
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun ObligationCard(s: ObligationStatus, onMarkPaid: () -> Unit, onEdit: () -> Unit) {
    val o = s.obligation
    val (statusText, statusColor) = when {
        s.paidThisMonth -> "Paid this month" to GreenUp
        s.overdue -> "Overdue (was due day ${o.dueDayOfMonth})" to RedDown
        s.daysUntilDue == 0 -> "Due today" to Amber
        s.daysUntilDue == 1 -> "Due tomorrow" to Amber
        else -> "Due in ${s.daysUntilDue} days" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(
        Modifier.fillMaxWidth().clickable { onEdit() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(o.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("${o.kind.lowercase().replaceFirstChar { it.uppercase() }} · day ${o.dueDayOfMonth}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(Format.money(o.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (o.principalRemaining != null) {
                Spacer(Modifier.height(4.dp))
                val inst = if (o.totalInstallments != null) " · ${o.paidInstallments ?: 0}/${o.totalInstallments} paid" else ""
                Text("Outstanding ${Format.money(o.principalRemaining)}$inst", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                AssistChip(onClick = { }, label = { Text(statusText, color = statusColor) })
                if (!s.paidThisMonth) {
                    Button(onClick = onMarkPaid) { Text("Mark paid") }
                } else {
                    OutlinedButton(onClick = onEdit) { Text("Edit") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ObligationDialog(
    initial: ObligationEntity?,
    onDismiss: () -> Unit,
    onSave: (ObligationEntity) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var kind by remember { mutableStateOf(initial?.kind ?: ObligationKind.RENT) }
    var amount by remember { mutableStateOf(initial?.amount?.let { it.toLong().toString() } ?: "") }
    var dueDay by remember { mutableStateOf((initial?.dueDayOfMonth ?: 5).toString()) }
    var reminder by remember { mutableStateOf((initial?.reminderDaysBefore ?: 2).toString()) }
    var outstanding by remember { mutableStateOf(initial?.principalRemaining?.let { it.toLong().toString() } ?: "") }
    var totalInst by remember { mutableStateOf(initial?.totalInstallments?.toString() ?: "") }
    var kindExpanded by remember { mutableStateOf(false) }

    fun defaultCategory(k: String) = when (k) {
        ObligationKind.RENT -> Categories.RENT
        ObligationKind.EMI, ObligationKind.LOAN -> Categories.EMI_LOAN
        ObligationKind.SUBSCRIPTION -> Categories.ENTERTAINMENT
        else -> Categories.BILLS
    }

    val amountVal = amount.toDoubleOrNull()
    val dueVal = dueDay.toIntOrNull()
    val showLoanFields = kind == ObligationKind.EMI || kind == ObligationKind.LOAN

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add bill / EMI" else "Edit bill") },
        text = {
            Column {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Name (e.g. Home Rent)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                ExposedDropdownMenuBox(expanded = kindExpanded, onExpandedChange = { kindExpanded = it }) {
                    OutlinedTextField(
                        value = kind.lowercase().replaceFirstChar { it.uppercase() },
                        onValueChange = {}, readOnly = true, label = { Text("Type") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = kindExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = kindExpanded, onDismissRequest = { kindExpanded = false }) {
                        ObligationKind.all.forEach { k ->
                            DropdownMenuItem(
                                text = { Text(k.lowercase().replaceFirstChar { it.uppercase() }) },
                                onClick = { kind = k; kindExpanded = false }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amount, onValueChange = { amount = it.filter(Char::isDigit) },
                        label = { Text("Amount (₹)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueDay, onValueChange = { dueDay = it.filter(Char::isDigit).take(2) },
                        label = { Text("Due day") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = reminder, onValueChange = { reminder = it.filter(Char::isDigit).take(2) },
                    label = { Text("Remind me (days before)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                if (showLoanFields) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = outstanding, onValueChange = { outstanding = it.filter(Char::isDigit) },
                            label = { Text("Outstanding (₹)") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = totalInst, onValueChange = { totalInst = it.filter(Char::isDigit).take(3) },
                            label = { Text("Total EMIs") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && amountVal != null && amountVal > 0 && dueVal != null && dueVal in 1..31,
                onClick = {
                    val entity = (initial ?: ObligationEntity(
                        name = "", kind = kind, amount = 0.0, dueDayOfMonth = 1, category = defaultCategory(kind)
                    )).copy(
                        name = name.trim(),
                        kind = kind,
                        amount = amountVal!!,
                        dueDayOfMonth = dueVal!!.coerceIn(1, 31),
                        category = defaultCategory(kind),
                        reminderDaysBefore = reminder.toIntOrNull()?.coerceIn(0, 31) ?: 2,
                        principalRemaining = if (showLoanFields) outstanding.toDoubleOrNull() else null,
                        totalInstallments = if (showLoanFields) totalInst.toIntOrNull() else null,
                        paidInstallments = initial?.paidInstallments ?: (if (showLoanFields) 0 else null)
                    )
                    onSave(entity)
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
