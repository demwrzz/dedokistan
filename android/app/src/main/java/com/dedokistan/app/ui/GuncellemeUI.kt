package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dedokistan.app.BuildConfig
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
    val ctx = LocalContext.current
    val kapsam = rememberCoroutineScope()
    val d = GuncellemeDurumu
    LaunchedEffect(Unit) {
        while (true) { d.kontrolEt(); delay(30 * 60_000L) }
    }
    // "Bilinmeyen kaynaklar" ayarından dönünce kuruluma devam et
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val f = d.inen
        if (d.izinBekleniyor && f != null && Guncelleme.kurulumIzniVar(ctx)) {
            d.izinBekleniyor = false
            Guncelleme.kur(ctx, f)
        }
    }

    fun guncelle() {
        val s = d.yeni ?: return
        if (d.ilerleme != null) return
        d.hata = null
        kapsam.launch {
            d.ilerleme = 0f
            try {
                val f = d.inen?.takeIf { it.exists() && it.name.contains("${s.kod}") } ?: Guncelleme.indir(ctx, s) { d.ilerleme = it }
                d.inen = f
                if (Guncelleme.kurulumIzniVar(ctx)) Guncelleme.kur(ctx, f)
                else { d.izinBekleniyor = true; Guncelleme.izinAyarlariniAc(ctx) }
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
            enter = slideInVertically(spring(Spring.DampingRatioMediumBouncy)) { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            val s = d.yeni
            val t = rememberInfiniteTransition(label = "gunc")
            val aci by t.animateFloat(-12f, 12f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "aci")
            Column(
                Modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 88.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp)).background(AnaGradyan).padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SystemUpdate, null, Modifier.size(34.dp).rotate(if (d.ilerleme == null) aci else 0f))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Yeni güncelleme var! 🎉", fontWeight = FontWeight.Black, fontSize = 17.sp)
                        Text("${BuildConfig.VERSION_NAME} → ${s?.ad ?: ""}", fontSize = 13.sp)
                    }
                }
                if (!s?.notlar.isNullOrBlank()) Text(s!!.notlar, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp), maxLines = 3)
                d.hata?.let { Text("⚠️ $it", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                Spacer(Modifier.height(12.dp))
                val p = d.ilerleme
                if (p != null) {
                    val anim by animateFloatAsState(p, label = "p")
                    LinearProgressIndicator({ anim }, Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)), color = Arka, trackColor = Arka.copy(alpha = .25f))
                    Text("İndiriliyor… %${(p * 100).toInt()}", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton({ d.gizlendi = true }, colors = ButtonDefaults.textButtonColors(contentColor = androidx.compose.ui.graphics.Color.White)) { Text("Sonra") }
                        Button(
                            ::guncelle, Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Arka, contentColor = androidx.compose.ui.graphics.Color.White),
                            shape = RoundedCornerShape(14.dp),
                        ) { Text(if (d.izinBekleniyor) "İzni ver ve kur" else "Şimdi güncelle", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}
