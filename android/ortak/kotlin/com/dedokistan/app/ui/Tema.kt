package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.ApiHata
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

val Mor = Color(0xFF8E54FF)
val Pembe = Color(0xFFE0407B)
val Mavi = Color(0xFF3FA9F5)
val Yesil = Color(0xFF2ECC71)
val Kirmizi = Color(0xFFFF5263)
val Sari = Color(0xFFFFD54F)
val Arka = Color(0xFF0E0B1A)
val Yuzey = Color(0xFF1A1530)
val Yuzey2 = Color(0xFF241D40)
val Soluk = Color(0xFFA59EC4)
val AnaGradyan = Brush.linearGradient(listOf(Mor, Pembe))

@Composable
fun DedokistanTema(icerik: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Mor, secondary = Pembe, tertiary = Mavi,
            background = Arka, surface = Yuzey, surfaceVariant = Yuzey2,
            onPrimary = Color.White, onBackground = Color.White, onSurface = Color.White, onSurfaceVariant = Soluk,
            surfaceContainer = Yuzey, surfaceContainerHigh = Yuzey2, error = Kirmizi,
        ),
    ) {
        // Varsayılan yazı rengi beyaz (yoksa Surface dışındaki yazılar siyah çıkıyor)
        CompositionLocalProvider(LocalContentColor provides Color.White, content = icerik)
    }
}

/** Yavaşça dalgalanan, renkli ışık kümeleri olan animasyonlu arka plan. */
@Composable
fun CanliArkaPlan(modifier: Modifier = Modifier, icerik: @Composable BoxScope.() -> Unit) {
    val t = rememberInfiniteTransition(label = "arka")
    val a by t.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val b by t.animateFloat(0f, 1f, infiniteRepeatable(tween(13000, easing = LinearEasing), RepeatMode.Reverse), label = "b")
    Box(
        modifier
            .fillMaxSize()
            .background(Arka)
            .drawBehind {
                val w = size.width; val h = size.height
                drawCircle(Brush.radialGradient(listOf(Mor.copy(alpha = .35f), Color.Transparent), Offset(w * (.1f + .6f * a), h * .15f), w * .7f), w * .7f, Offset(w * (.1f + .6f * a), h * .15f))
                drawCircle(Brush.radialGradient(listOf(Pembe.copy(alpha = .22f), Color.Transparent), Offset(w * (.9f - .5f * b), h * .75f), w * .65f), w * .65f, Offset(w * (.9f - .5f * b), h * .75f))
                drawCircle(Brush.radialGradient(listOf(Mavi.copy(alpha = .15f), Color.Transparent), Offset(w * .5f, h * (.4f + .3f * a * b)), w * .5f), w * .5f, Offset(w * .5f, h * (.4f + .3f * a * b)))
            },
        content = icerik,
    )
}

@Composable
fun Kart(modifier: Modifier = Modifier, renk: Color = Yuzey.copy(alpha = .85f), icerik: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(renk).padding(16.dp),
        content = icerik,
    )
}

/** Yükleniyor iskeleti: parıldayan kutular. */
@Composable
fun Parilti(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "parilti")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "x")
    Box(
        modifier.clip(RoundedCornerShape(16.dp)).drawBehind {
            drawRect(Brush.linearGradient(listOf(Yuzey, Yuzey2, Yuzey), Offset(size.width * x - size.width, 0f), Offset(size.width * x, size.height)))
        }
    )
}

@Composable
fun YukleniyorListe(adet: Int = 6, yukseklik: Int = 72) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(adet) { Parilti(Modifier.fillMaxWidth().height(yukseklik.dp)) }
    }
}

@Composable
fun HataKutusu(mesaj: String, tekrar: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("😵", fontSize = 48.sp)
        Spacer(Modifier.height(8.dp))
        Text(mesaj, textAlign = TextAlign.Center, color = Soluk)
        Spacer(Modifier.height(16.dp))
        FilledTonalButton(onClick = tekrar) {
            Icon(Icons.Rounded.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Tekrar dene")
        }
    }
}

@Composable
fun Baslik(metin: String, alt: String? = null) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(metin, fontSize = 26.sp, fontWeight = FontWeight.Black)
        if (alt != null) Text(alt, color = Soluk, fontSize = 14.sp)
    }
}

/** Basit veri yükleyici durum makinesi. */
sealed interface Durum<out T> {
    data object Yukleniyor : Durum<Nothing>
    data class Tamam<T>(val veri: T) : Durum<T>
    data class Hata(val mesaj: String) : Durum<Nothing>
}

@Composable
fun <T> rememberYukleyici(vararg anahtar: Any?, yukle: suspend () -> T): Pair<Durum<T>, () -> Unit> {
    var durum by remember(*anahtar) { mutableStateOf<Durum<T>>(Durum.Yukleniyor) }
    var deneme by remember(*anahtar) { mutableIntStateOf(0) }
    LaunchedEffect(*anahtar, deneme) {
        durum = Durum.Yukleniyor
        durum = try { Durum.Tamam(yukle()) } catch (e: ApiHata) { Durum.Hata(e.message ?: "Hata") } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Durum.Hata("Bir şeyler ters gitti: ${e.message}")
        }
    }
    return durum to { deneme++ }
}

@Composable
fun <T> DurumGoster(durum: Durum<T>, tekrar: () -> Unit, iskelet: @Composable () -> Unit = { YukleniyorListe() }, icerik: @Composable (T) -> Unit) {
    androidx.compose.animation.AnimatedContent(
        targetState = durum,
        transitionSpec = { androidx.compose.animation.fadeIn(tween(300)) togetherWith androidx.compose.animation.fadeOut(tween(200)) },
        contentKey = { it::class },
        label = "durum",
    ) { d ->
        when (d) {
            is Durum.Yukleniyor -> iskelet()
            is Durum.Hata -> HataKutusu(d.mesaj, tekrar)
            is Durum.Tamam -> icerik(d.veri)
        }
    }
}

// ------------------------------- biçimlendirme ------------------------------- //
private val tr = DecimalFormatSymbols(Locale("tr", "TR"))

fun para(x: Double?, simge: String = "$"): String {
    if (x == null) return "—"
    val desen = when {
        abs(x) >= 1000 -> "#,##0.00"
        abs(x) >= 1 -> "#,##0.00##"
        abs(x) >= 0.01 -> "0.0000##"
        else -> "0.00000000"
    }
    return if (simge == "₺") DecimalFormat(desen, tr).format(x) + " ₺" else simge + DecimalFormat(desen, tr).format(x)
}

fun kisa(x: Double?): String {
    if (x == null) return "—"
    val a = abs(x)
    val f = DecimalFormat("0.##", tr)
    return when {
        a >= 1e12 -> f.format(x / 1e12) + " Tn"
        a >= 1e9 -> f.format(x / 1e9) + " Mr"
        a >= 1e6 -> f.format(x / 1e6) + " Mn"
        a >= 1e3 -> f.format(x / 1e3) + " B"
        else -> f.format(x)
    }
}

fun hexRenk(s: String): Color? = s.removePrefix("#").toLongOrNull(16)?.let { Color((0xFF000000 or it).toInt()) }

fun yuzde(x: Double?): String = if (x == null) "—" else (if (x >= 0) "▲ " else "▼ ") + DecimalFormat("0.00", tr).format(abs(x)) + "%"
fun yuzdeRenk(x: Double?): Color = when { x == null -> Soluk; x >= 0 -> Yesil; else -> Kirmizi }

fun once(saniye: Long): String {
    val f = System.currentTimeMillis() / 1000 - saniye
    return when {
        f < 60 -> "az önce"
        f < 3600 -> "${f / 60} dk önce"
        f < 86400 -> "${f / 3600} sa önce"
        else -> "${f / 86400} gün önce"
    }
}
