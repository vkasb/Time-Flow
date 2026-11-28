package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.CadenceApp
import com.example.viewmodel.CadenceViewModel
import com.example.viewmodel.LedgerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val routineViewModel: CadenceViewModel = viewModel()
            val ledgerViewModel: LedgerViewModel = viewModel()
            CadenceApp(
                viewModel = routineViewModel,
                ledgerViewModel = ledgerViewModel
            )
        }
    }
}
