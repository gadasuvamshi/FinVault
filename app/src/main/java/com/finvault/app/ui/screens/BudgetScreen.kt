package com.finvault.app.ui.screens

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.finvault.app.ui.FinanceViewModel
import com.finvault.app.ui.components.EmptyState
import com.finvault.app.ui.components.ProgressBar
import com.finvault.app.ui.components.SectionHeader
import com.finvault.app.ui.theme.GreenUp
import com.finvault.app.ui.theme.RedDown
import com.finvault.app.util.Format

@Composable
fun BudgetScreen(vm: FinanceViewModel, showAdd: Boolean, onAddHandled: () -> Unit) {
    val rows by vm.budgetRows.collectAsState()
    val suggestions by vm.suggestions.collectAsState()

    LaunchedEffect(Unit) { vm.loadSuggestions() }

    if (showAdd) {
        SetBudgetDialog(
            initialCategory = Categories.FOOD,
            initialLimit = "",
            onDismiss = onAddHandled,
            onSave = { cat, limit -> vm.setBudget(cat, limit); onAddHandled() }
        )
    }

    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        item { Spacer(Modifier.height(8.dp)); SectionHeader("Your monthly budgets") }

        if (rows.isEmpty()) {
            item {
                EmptyState(
                    "No budgets set",
                    "Tap + to set a limit, or apply a suggestion below based on your past spending."
                )
            }
        } else {
            items(rows, key = { it.category }) { row ->
                BudgetRowCard(
                    category = row.category,
                    spent = row.spent,
                    limit = row.limit,
                    onRemove = { vm.removeBudget(row.category) }
                )
                Spacer(Modifier.height(10.dp))
            }
        }

        if (suggestions.isNotEmpty()) {
            item { Spacer(Modifier.height(8.dp)); SectionHeader("Suggested from your last 3 months") }
            items(suggestions, key = { "sug_" + it.category }) { sug ->
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(sug.category, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                "Avg spend ≈ ${Format.money(sug.suggested)}/mo" +
                                    (sug.currentLimit?.let { " · limit ${Format.money(it)}" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { vm.setBudget(sug.category, sug.suggested) }) {
                            Text(if (sug.currentLimit == null) "Set" else "Update")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun BudgetRowCard(category: String, spent: Double, limit: Double, onRemove: () -> Unit) {
    val fraction = if (limit > 0) (spent / limit).toFloat() else 0f
    val over = spent > limit && limit > 0
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(category, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "${Format.money(spent)} / ${Format.money(limit)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (over) RedDown else MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(8.dp))
            ProgressBar(fraction = fraction, overBudget = over)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                val remaining = limit - spent
                Text(
                    if (remaining >= 0) "${Format.money(remaining)} left" else "${Format.money(-remaining)} over",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (remaining >= 0) GreenUp else RedDown
                )
                TextButton(onClick = onRemove) { Text("Remove") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetBudgetDialog(
    initialCategory: String,
    initialLimit: String,
    onDismiss: () -> Unit,
    onSave: (category: String, limit: Double) -> Unit
) {
    var category by remember { mutableStateOf(initialCategory) }
    var limit by remember { mutableStateOf(initialLimit) }
    var expanded by remember { mutableStateOf(false) }
    val limitVal = limit.toDoubleOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set a monthly budget") },
        text = {
            Column {
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = category, onValueChange = {}, readOnly = true, label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        Categories.spending.forEach { c ->
                            DropdownMenuItem(text = { Text(c) }, onClick = { category = c; expanded = false })
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = limit, onValueChange = { limit = it.filter(Char::isDigit) },
                    label = { Text("Monthly limit (₹)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(enabled = limitVal != null && limitVal > 0, onClick = { onSave(category, limitVal!!) }) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
