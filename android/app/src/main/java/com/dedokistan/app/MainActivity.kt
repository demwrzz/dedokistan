package com.dedokistan.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.dedokistan.app.ui.DedokistanTema
import com.dedokistan.app.ui.Uygulama

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Api.baslat(applicationContext)
        enableEdgeToEdge()
        setContent { DedokistanTema { Uygulama() } }
    }
}
