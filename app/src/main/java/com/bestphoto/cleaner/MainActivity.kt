package com.bestphoto.cleaner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.bestphoto.cleaner.ui.BestPhotoCleanerTheme
import com.bestphoto.cleaner.ui.PhotoCleanerApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BestPhotoCleanerTheme {
                PhotoCleanerApp()
            }
        }
    }
}
