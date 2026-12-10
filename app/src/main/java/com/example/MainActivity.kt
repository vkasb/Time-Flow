package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.alarm.ActiveAlertStore
import com.example.ui.CadenceApp
import com.example.viewmodel.CadenceViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ActiveAlertStore.restoreActiveAlertIfNeeded(this, launchScreen = true)
        setContent {
            val routineViewModel: CadenceViewModel = viewModel()
            CadenceApp(viewModel = routineViewModel)
        }
    }

    override fun onResume() {
        super.onResume()
        ActiveAlertStore.restoreActiveAlertIfNeeded(this, launchScreen = true)
    }
}
