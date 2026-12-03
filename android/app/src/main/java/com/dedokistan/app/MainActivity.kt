package com.dedokistan.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.dedokistan.app.ui.DedokistanTema
import com.dedokistan.app.ui.Uygulama

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Platform.baslat(applicationContext)
        Bildirim.kanallariKur(this)
        niyetiIsle(intent)
        enableEdgeToEdge()
        setContent { DedokistanTema { Uygulama() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        niyetiIsle(intent)
    }

    private fun niyetiIsle(i: Intent?) {
        i?.getStringExtra("sekme")?.let { Gezinti.istenenSekme = it }
    }
}
