package com.dedokistan.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dedokistan.app.Api
import com.dedokistan.app.Guncelleme
import com.dedokistan.app.Platform
import com.dedokistan.app.harita
import com.dedokistan.app.str
import org.json.JSONObject

/** Güncelleme sonrası bir kere "Yenilikler" penceresini açar. */
@Composable
fun YeniliklerKancasi() {
    var goster by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val son = Api.depo.sayi("son_gorulen_surum")
        if (son != 0L && son < Platform.SURUM_KODU) goster = true
        Api.depo.sayiKoy("son_gorulen_surum", Platform.SURUM_KODU.toLong())
    }
    if (goster) YeniliklerDiyalogu { goster = false }
}

@Composable
fun YeniliklerDiyalogu(kapat: () -> Unit) {
    val (d, tekrar) = rememberYukleyici { Guncelleme.json("${Guncelleme.DEPO}/degisiklikler.json") }
    Dialog(kapat, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(.94f).fillMaxHeight(.85f).clip(RoundedCornerShape(24.dp)).background(Arka).padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("📝 Yenilikler", fontSize = 24.sp, fontWeight = FontWeight.Black)
                    Text("Şu an kullandığın: ${Platform.SURUM_ADI}", color = Soluk, fontSize = 12.sp)
                }
                TextButton(kapat) { Text("Kapat") }
            }
            Spacer(Modifier.height(8.dp))
            DurumGoster(d, tekrar, iskelet = { YukleniyorListe(4, 90) }) { j: JSONObject ->
                val liste = j.optJSONArray("degisiklikler")?.harita { it }.orEmpty()
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(liste) { i, g ->
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(if (i == 0) Mor.copy(alpha = .25f) else Yuzey.copy(alpha = .9f)).padding(14.dp)
                        ) {
                            if (i == 0) Text("EN YENİ", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Sari)
                            Text(g.str("baslik"), fontWeight = FontWeight.Bold)
                            Text(g.str("tarih"), color = Soluk, fontSize = 11.sp)
                            g.optJSONArray("maddeler")?.let { m ->
                                for (k in 0 until m.length()) Text("• ${m.getString(k)}", fontSize = 13.sp, color = Soluk, modifier = Modifier.padding(top = 3.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
