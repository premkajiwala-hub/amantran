package com.amantran.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.amantran.app.ui.AmantranApp
import com.amantran.app.ui.theme.AmantranTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AmantranTheme {
                AmantranApp()
            }
        }
    }
}
