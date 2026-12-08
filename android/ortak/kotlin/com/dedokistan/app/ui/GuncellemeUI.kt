package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.Platform
import com.dedokistan.app.Guncelleme
import com.dedokistan.app.YeniSurum
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/** Uygulamanın her yerinden erişilen güncelleme durumu. */
object GuncellemeDurumu {
    var yeni by mutableStateOf<YeniSurum?>(null)
    var gizlendi by mutableStateOf(false)
    var ilerleme by mutableStateOf<Float?>(null)   // indirme sürüyorsa 0..1
    var hata by mutableStateOf<String?>(null)
    var inen by mutableStateOf<File?>(null)
    var izinBekleniyor by mutableStateOf(false)

    /** true: yeni sürüm var, false: güncel, null: kontrol edilemedi */
    suspend fun kontrolEt(): Boolean? = try {
        yeni = Guncelleme.kontrol(); hata = null; yeni != null
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    }
}

/** Uygulama açılınca ve her 30 dakikada bir güncelleme arar; varsa alttan kart çıkarır. */
@Composable
fun GuncellemeDenetleyici() {
    val kapsam = rememberCoroutineScope()
    val d = GuncellemeDurumu
    val uygula = rememberGuncellemeUygulayici()
    GuncellemeKancasi()
    LaunchedEffect(Unit) {
        while (true) { d.kontrolEt(); delay(30 * 60_000L) }
    }

    fun guncelle() {
        val s = d.yeni ?: return
        if (d.ilerleme != null) return
        d.hata = null
        kapsam.launch {
            d.ilerleme = 0f
            try {
                uygula(s)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                d.hata = "İndirilemedi: ${e.message}"
            } finally { d.ilerleme = null }
        }
    }

    val goster = d.yeni != null && !d.gizlendi
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            goster,
            enter = slideInVertically(spring(.75f, Spring.StiffnessMediumLow)) { it / 2 } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(220, easing = VurguluCikis)) { it / 2 } + fadeOut(tween(160)),
        ) {
            val s = d.yeni
            Column(
                Modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 80.dp).widthIn(max = 480.dp).fillMaxWidth()
                    .shadow(24.dp, RoundedCornerShape(22.dp), ambientColor = androidx.compose.ui.graphics.Color.Black, spotColor = androidx.compose.ui.graphics.Color.Black)
                    .clip(RoundedCornerShape(22.dp)).background(Yuzey2).border(1.dp, Cizgi, RoundedCornerShape(22.dp)).padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IkonKutusu({ Icon(Icons.Rounded.SystemUpdate, null, Modifier.size(20.dp), tint = Pembe) }, renk = Pembe.copy(alpha = .14f))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Güncelleme hazır", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text("${Platform.SURUM_ADI} → ${s?.ad ?: ""}", fontSize = 13.sp, color = Soluk, style = Rakam)
                    }
                }
                if (!s?.notlar.isNullOrBlank()) Text(s!!.notlar.dropWhile { !it.isLetterOrDigit() }.trim(), fontSize = 13.sp, color = Soluk, modifier = Modifier.padding(top = 10.dp), maxLines = 3)
                d.hata?.let { Text(it, fontSize = 13.sp, color = Kirmizi, modifier = Modifier.padding(top = 8.dp)) }
                Spacer(Modifier.height(14.dp))
                val p = d.ilerleme
                AnimatedContent(p != null, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "g") { indiriyor ->
                    if (indiriyor) Column {
                        val anim by animateFloatAsState(d.ilerleme ?: 1f, label = "p")
                        LinearProgressIndicator({ anim }, Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = Metin, trackColor = Yuzey3, drawStopIndicator = {})
                        Text("İndiriliyor · %${((d.ilerleme ?: 1f) * 100).toInt()}", fontSize = 12.sp, color = Soluk, style = Rakam, modifier = Modifier.padding(top = 8.dp))
                    } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ d.gizlendi = true }, shape = CircleShape) { Text("Sonra", color = Metin) }
                        Button(::guncelle, Modifier.weight(1f), shape = CircleShape) {
                            Text(if (d.izinBekleniyor) "İzni ver ve kur" else "Şimdi güncelle", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
