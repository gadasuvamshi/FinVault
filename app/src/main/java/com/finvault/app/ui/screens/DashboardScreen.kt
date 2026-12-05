package com.finvault.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.finvault.app.ui.FinanceViewModel
import com.finvault.app.ui.components.CategoryRow
import com.finvault.app.ui.components.EmptyState
import com.finvault.app.ui.components.SectionHeader
import com.finvault.app.ui.components.SegmentedSpendBar
import com.finvault.app.ui.components.StatCard
import com.finvault.app.ui.theme.GreenUp
import com.finvault.app.ui.theme.RedDown
import com.finvault.app.util.Format

@Composable
fun DashboardScreen(vm: FinanceViewModel) {
    val label by vm.monthLabel.collectAsState()
    val isCurrent by vm.isCurrentMonth.collectAsState()
    val summary by vm.summary.collectAsState()
    val obligations by vm.obligationStatuses.collectAsState()
    val cards by vm.creditCards.collectAsState()

    val unpaid = obligations.filter { !it.paidThisMonth }
    val unpaidTotal = unpaid.sumOf { it.obligation.amount }
    val creditOwed = cards.sumOf { it.spent }
    val maxCat = summary.byCategory.firstOrNull()?.amount ?: 1.0

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { vm.prevMonth() }) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous month")
                }
                Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                IconButton(onClick = { vm.nextMonth() }, enabled = !isCurrent) {
                    Icon(Icons.Filled.ChevronRight, contentDescription = "Next month")
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Spent", Format.money(summary.expense), RedDown, Modifier.weight(1f))
                StatCard("Received", Format.money(summary.income), GreenUp, Modifier.weight(1f))
            }
        }
        item {
            StatCard(
                label = if (summary.net >= 0) "Saved this month" else "Overspent this month",
                value = Format.money(kotlin.math.abs(summary.net)),
                accent = if (summary.net >= 0) GreenUp else RedDown,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (unpaidTotal > 0 || creditOwed > 0) {
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            "What you owe",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Total outstanding ${Format.money(unpaidTotal + creditOwed)}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "To pay this month ${Format.money(unpaidTotal)}  ·  Credit used ${Format.money(creditOwed)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        if (unpaid.isNotEmpty()) {
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            "${unpaid.size} bill(s) still due — ${Format.money(unpaidTotal)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        val next = unpaid.minByOrNull { it.daysUntilDue }
                        if (next != null) {
                            val txt = when {
                                next.overdue -> "${next.obligation.name} is overdue"
                                next.daysUntilDue == 0 -> "${next.obligation.name} is due today"
                                else -> "${next.obligation.name} due in ${next.daysUntilDue} day(s)"
                            }
                            Text(txt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
            }
        }

        item { SectionHeader("Where your money went") }

        if (summary.byCategory.isEmpty()) {
            item {
                EmptyState(
                    "No spending recorded yet",
                    "Add a transaction, or import your bank SMS from Settings to see your breakdown here."
                )
            }
        } else {
            item { SegmentedSpendBar(summary.byCategory.map { it.category to it.amount }) }
            item { Spacer(Modifier.height(4.dp)) }
            itemsIndexed(summary.byCategory) { i, c ->
                CategoryRow(
                    index = i,
                    category = c.category,
                    amount = Format.money(c.amount),
                    fraction = (c.amount / maxCat).toFloat()
                )
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}
