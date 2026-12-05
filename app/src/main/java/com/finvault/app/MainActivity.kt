package com.finvault.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.finvault.app.ui.FinanceViewModel
import com.finvault.app.ui.FinanceViewModelFactory
import com.finvault.app.ui.RootApp
import com.finvault.app.ui.theme.FinVaultTheme

/**
 * FragmentActivity (not ComponentActivity) so the biometric prompt can attach.
 */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = (application as FinVaultApp).repository

        setContent {
            FinVaultTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val vm: FinanceViewModel = viewModel(factory = FinanceViewModelFactory(repository))
                    RootApp(vm)
                }
            }
        }
    }
}
