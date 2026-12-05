package com.finvault.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.finvault.app.security.AppLock
import com.finvault.app.ui.screens.AccountsScreen
import com.finvault.app.ui.screens.BillsScreen
import com.finvault.app.ui.screens.BudgetScreen
import com.finvault.app.ui.screens.DashboardScreen
import com.finvault.app.ui.screens.LockScreen
import com.finvault.app.ui.screens.SettingsScreen
import com.finvault.app.ui.screens.TransactionsScreen

private data class Tab(val label: String, val icon: ImageVector, val canAdd: Boolean)

private val tabs = listOf(
    Tab("Home", Icons.Filled.Dashboard, false),
    Tab("Spends", Icons.Filled.ReceiptLong, true),
    Tab("Banks", Icons.Filled.AccountBalanceWallet, false),
    Tab("Bills", Icons.Filled.CalendarMonth, true),
    Tab("Budget", Icons.Filled.Savings, true),
    Tab("Settings", Icons.Filled.Settings, false)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RootApp(vm: FinanceViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var unlocked by remember { mutableStateOf(!AppLock.isLockEnabled(context)) }

    // Re-lock whenever the app goes to the background.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && AppLock.isLockEnabled(context)) {
                unlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!unlocked) {
        LockScreen(onUnlocked = { unlocked = true })
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var addRequested by remember { mutableStateOf(false) }
    val snackbarHost = remember { SnackbarHostState() }

    val message by vm.message.collectAsState()
    LaunchedEffect(message) {
        message?.let {
            snackbarHost.showSnackbar(it)
            vm.clearMessage()
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(tabs[selectedTab].label.let { if (it == "Home") "FinVault" else it }) }) },
        snackbarHost = { SnackbarHost(snackbarHost) },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, tab ->
                    NavigationBarItem(
                        selected = selectedTab == i,
                        onClick = { selectedTab = i; addRequested = false },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        },
        floatingActionButton = {
            if (tabs[selectedTab].canAdd) {
                FloatingActionButton(onClick = { addRequested = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "Add")
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (selectedTab) {
                0 -> DashboardScreen(vm)
                1 -> TransactionsScreen(vm, showAdd = addRequested, onAddHandled = { addRequested = false })
                2 -> AccountsScreen(vm)
                3 -> BillsScreen(vm, showAdd = addRequested, onAddHandled = { addRequested = false })
                4 -> BudgetScreen(vm, showAdd = addRequested, onAddHandled = { addRequested = false })
                5 -> SettingsScreen(vm)
            }
        }
    }
}
