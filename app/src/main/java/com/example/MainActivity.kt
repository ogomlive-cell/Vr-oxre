package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.VisionScreen
import com.example.ui.VisionViewModel
import com.example.ui.theme.SKVisionTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SKVisionTheme {
                val vm: VisionViewModel = viewModel()
                VisionScreen(viewModel = vm)
            }
        }
    }
}
