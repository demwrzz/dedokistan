package com.dedokistan.app.ui

import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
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
            Modifier.widthIn(max = 520.dp).fillMaxWidth(.94f).fillMaxHeight(.85f).clip(RoundedCornerShape(24.dp)).background(Yuzey)
                .border(1.dp, Cizgi, RoundedCornerShape(24.dp)).padding(top = 20.dp, start = 20.dp, end = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Yenilikler", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("Kullandığın sürüm: ${Platform.SURUM_ADI}", color = Soluk, fontSize = 13.sp)
                }
                IconButton(kapat) { Icon(Icons.Rounded.Close, "Kapat", tint = Soluk) }
            }
            Spacer(Modifier.height(12.dp))
            DurumGoster(d, tekrar, iskelet = { YukleniyorListe(4, 90) }) { j: JSONObject ->
                val liste = j.optJSONArray("degisiklikler")?.harita { it }.orEmpty()
                // Zaman çizelgesi: solda nokta ve dikey çizgi
                LazyColumn(contentPadding = PaddingValues(end = 8.dp, bottom = 20.dp)) {
                    itemsIndexed(liste) { i, g ->
                        Row(Modifier.height(IntrinsicSize.Min).belir(i)) {
                            Column(Modifier.width(20.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.padding(top = 5.dp).size(9.dp).clip(CircleShape).background(if (i == 0) Pembe else Yuzey3))
                                if (i < liste.lastIndex) Box(Modifier.padding(top = 4.dp).width(1.dp).weight(1f).background(Cizgi))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f).padding(bottom = 20.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(g.str("tarih"), color = Soluk2, fontSize = 12.sp, style = Rakam)
                                    if (i == 0) { Spacer(Modifier.width(8.dp)); Rozet("En yeni", Pembe) }
                                }
                                Text(g.str("baslik").dropWhile { !it.isLetterOrDigit() }.trim(), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
                                g.optJSONArray("maddeler")?.let { m ->
                                    for (k in 0 until m.length()) Row(Modifier.padding(top = 5.dp)) {
                                        Text("–", color = Soluk2, fontSize = 14.sp, modifier = Modifier.width(14.dp))
                                        Text(m.getString(k), fontSize = 14.sp, color = Soluk, lineHeight = 19.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
