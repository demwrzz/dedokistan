package com.dedokistan.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.Api
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Yılbaşı teması: kar yağışı, ara sıra geçen Noel Baba kızağı, ışıklar ve profil kapakları. */
object KisTemasi {
    var acik by mutableStateOf(runCatching { Api.depo.mantik("kis_temasi", true) }.getOrDefault(true))
        private set

    fun ayarla(v: Boolean) {
        acik = v
        runCatching { Api.depo.mantikKoy("kis_temasi", v) }
    }
}

// ================================ kar ================================ //

private class Tane(r: Random) {
    val x = r.nextFloat()
    val y = r.nextFloat()
    val hiz = .025f + r.nextFloat() * .05f        // ekran yüksekliği / sn
    val boy = .9f + r.nextFloat() * 2.4f           // dp
    val salinim = 6f + r.nextFloat() * 22f         // dp
    val frekans = .3f + r.nextFloat() * .8f
    val faz = r.nextFloat() * 6.28f
    val alfa = .35f + r.nextFloat() * .55f
}

/** Ekranın üstüne binen kar yağışı. Dokunmaları engellemez; yalnızca çizim yenilenir. */
@Composable
fun KarYagisi(modifier: Modifier = Modifier, adet: Int = 70, tohum: Int = 7, hizCarpani: Float = 1f) {
    val taneler = remember(adet, tohum) { Random(tohum).let { r -> List(adet) { Tane(r) } } }
    val zaman = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val bas = withFrameNanos { it }
        while (true) withFrameNanos { zaman.floatValue = (it - bas) / 1e9f }
    }
    val yogunluk = LocalDensity.current.density
    Canvas(modifier.fillMaxSize()) {
        val t = zaman.floatValue
        val w = size.width; val h = size.height
        for (k in taneler) {
            val yy = ((k.y + t * k.hiz * hizCarpani) % 1.1f) * h - h * .05f
            val xx = k.x * w + sin(t * k.frekans + k.faz) * k.salinim * yogunluk
            val r = k.boy * yogunluk
            drawCircle(Color.White.copy(alpha = k.alfa * .35f), r * 1.9f, Offset(xx, yy))
            drawCircle(Color.White.copy(alpha = k.alfa), r, Offset(xx, yy))
        }
    }
}

// ============================= Noel kızağı ============================= //

/** Arada bir ekranın üstünden Noel Baba'nın kızağı süzülerek geçer. */
@Composable
fun NoelKizagi(modifier: Modifier = Modifier) {
    val ilerleme = remember { Animatable(0f) }
    var gorunur by remember { mutableStateOf(false) }
    var yukseklik by remember { mutableFloatStateOf(.12f) }
    LaunchedEffect(Unit) {
        delay(5_000)
        while (true) {
            yukseklik = .08f + Random.nextFloat() * .22f
            ilerleme.snapTo(0f); gorunur = true
            ilerleme.animateTo(1f, tween(9_000, easing = LinearEasing))
            gorunur = false
            delay(25_000L + Random.nextLong(30_000))
        }
    }
    if (!gorunur) return
    BoxWithConstraints(modifier.fillMaxSize()) {
        val g = constraints.maxWidth.toFloat()
        val y = constraints.maxHeight * yukseklik
        val kizakGenislik = with(LocalDensity.current) { 220.dp.toPx() }
        // Sağdan sola, hafif bir yay çizerek
        val p = ilerleme.value
        val x = g + 40f - p * (g + kizakGenislik + 80f)
        val yay = -sin(p * PI).toFloat() * with(LocalDensity.current) { 46.dp.toPx() }
        val salla = sin(p * 40f) * 3f
        // Arkada kalan yıldız tozu
        Canvas(Modifier.fillMaxSize()) {
            for (i in 1..14) {
                val q = p - i * .012f
                if (q < 0f) continue
                val tx = g + 40f - q * (g + kizakGenislik + 80f) + kizakGenislik * .92f
                val ty = y - sin(q * PI).toFloat() * 46.dp.toPx() + 24.dp.toPx() + sin(i * 1.7f) * 6f
                drawCircle(Color(0xFFFFE08A).copy(alpha = (1f - i / 15f) * .8f), (3.2f - i * .18f).dp.toPx(), Offset(tx, ty))
            }
        }
        Row(
            Modifier.graphicsLayer { translationX = x; translationY = y + yay + salla },
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text("🦌", fontSize = 28.sp, modifier = Modifier.graphicsLayer { translationY = sin(p * 60f + 1f) * 3f })
            Text("🦌", fontSize = 28.sp, modifier = Modifier.graphicsLayer { translationY = sin(p * 60f) * 3f })
            Spacer(Modifier.width(4.dp))
            Box {
                Text("🛷", fontSize = 38.sp)
                Text("🎅", fontSize = 26.sp, modifier = Modifier.offset(x = 10.dp, y = (-14).dp))
                Text("🎁", fontSize = 15.sp, modifier = Modifier.offset(x = 32.dp, y = (-6).dp))
            }
        }
    }
}

/** Uygulamanın tamamını saran kış katmanı. */
@Composable
fun KisKatmani() {
    if (!KisTemasi.acik) return
    Box(Modifier.fillMaxSize()) {
        KarYagisi(adet = 60)
        NoelKizagi()
    }
}

// =============================== ışıklar =============================== //

private val ISIK_RENKLERI = listOf(Color(0xFFFF4D4D), Color(0xFFFFD34D), Color(0xFF4DE38A), Color(0xFF4DB8FF), Color(0xFFFF7AE0))

/** Kartın üstüne asılı, sırayla yanıp sönen yılbaşı ışıkları. */
fun Modifier.yilbasiIsiklari(t: Float): Modifier = drawWithContent {
    drawContent()
    val adet = (size.width / 26.dp.toPx()).toInt().coerceAtLeast(6)
    val ara = size.width / adet
    val tel = Path().apply {
        moveTo(0f, 6.dp.toPx())
        for (i in 0 until adet) quadraticTo(ara * i + ara / 2, 14.dp.toPx(), ara * (i + 1), 6.dp.toPx())
    }
    drawPath(tel, Color(0x55FFFFFF), style = Stroke(1.dp.toPx()))
    for (i in 0 until adet) {
        val c = ISIK_RENKLERI[i % ISIK_RENKLERI.size]
        val parlak = .45f + .55f * ((sin(t * 2.4f + i * 1.3f) + 1f) / 2f)
        val o = Offset(ara * i + ara / 2, 13.dp.toPx())
        drawCircle(c.copy(alpha = parlak * .35f), 7.dp.toPx(), o)
        drawCircle(c.copy(alpha = .4f + parlak * .6f), 3.dp.toPx(), o)
    }
}

// =============================== kapaklar =============================== //

class Kapak(val anahtar: String, val ad: String, val renkler: List<Color>)

val KAPAKLAR = listOf(
    Kapak("kar", "Karlı gece", listOf(Color(0xFF0B1E3F), Color(0xFF24497F))),
    Kapak("noel", "Noel", listOf(Color(0xFF8C1022), Color(0xFF0F4D2E))),
    Kapak("ayaz", "Ayaz", listOf(Color(0xFF9ED8F5), Color(0xFF3C7FB8))),
    Kapak("kuzey", "Kuzey ışıkları", listOf(Color(0xFF04131F), Color(0xFF0B2A3A))),
    Kapak("somine", "Şömine", listOf(Color(0xFF2A0D06), Color(0xFF9A3A12))),
    Kapak("gece", "Yıldızlı gece", listOf(Color(0xFF05060F), Color(0xFF1A1440))),
    Kapak("gunbatimi", "Kış akşamı", listOf(Color(0xFFFF8A5B), Color(0xFF5B2A86))),
    Kapak("orman", "Çam ormanı", listOf(Color(0xFF0D2A20), Color(0xFF2B6B4C))),
)

fun kapakBul(anahtar: String) = KAPAKLAR.firstOrNull { it.anahtar == anahtar } ?: KAPAKLAR[0]

private fun DrawScope.cam(x: Float, taban: Float, boy: Float, renk: Color, karli: Boolean) {
    val katlar = 3
    for (k in 0 until katlar) {
        val ust = taban - boy + k * boy * .26f
        val gen = boy * (.32f + k * .14f)
        val alt = ust + boy * .42f
        val p = Path().apply { moveTo(x, ust); lineTo(x - gen / 2, alt); lineTo(x + gen / 2, alt); close() }
        drawPath(p, renk)
        if (karli) {
            val k2 = Path().apply { moveTo(x, ust); lineTo(x - gen * .18f, ust + boy * .12f); lineTo(x + gen * .18f, ust + boy * .12f); close() }
            drawPath(k2, Color.White.copy(alpha = .85f))
        }
    }
    drawRect(renk, Offset(x - boy * .035f, taban - boy * .02f), Size(boy * .07f, boy * .1f))
}

private fun DrawScope.tepeler(renk: Color, seviye: Float, dalga: Float) {
    val w = size.width; val h = size.height
    val p = Path().apply {
        moveTo(0f, h * seviye)
        quadraticTo(w * .25f, h * (seviye - dalga), w * .5f, h * seviye)
        quadraticTo(w * .75f, h * (seviye + dalga), w, h * (seviye - dalga * .5f))
        lineTo(w, h); lineTo(0f, h); close()
    }
    drawPath(p, renk)
}

private fun DrawScope.yildizlar(adet: Int, tohum: Int, t: Float, ust: Float = .7f) {
    val r = Random(tohum)
    repeat(adet) {
        val x = r.nextFloat() * size.width; val y = r.nextFloat() * size.height * ust
        val faz = r.nextFloat() * 6f
        val a = .35f + .55f * ((sin(t * 1.6f + faz) + 1f) / 2f)
        drawCircle(Color.White.copy(alpha = a), (.6f + r.nextFloat() * 1.1f).dp.toPx(), Offset(x, y))
    }
}

/** Profil kapağı: seçilen temaya göre çizilir, içinde hafif kar yağar. */
@Composable
fun KapakCizimi(anahtar: String, modifier: Modifier = Modifier, kar: Boolean = true) {
    val k = kapakBul(anahtar)
    val sonsuz = rememberInfiniteTransition(label = "kapak")
    val t by sonsuz.animateFloat(0f, 100f, infiniteRepeatable(tween(100_000, easing = LinearEasing)), label = "t")
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            drawRect(Brush.verticalGradient(k.renkler))
            when (k.anahtar) {
                "kar" -> {
                    yildizlar(40, 3, t)
                    drawCircle(Color(0xFFFFF6D8), h * .11f, Offset(w * .8f, h * .24f))
                    drawCircle(Color(0x33FFF6D8), h * .2f, Offset(w * .8f, h * .24f))
                    tepeler(Color(0xFFB9D3F0), .74f, .08f)
                    tepeler(Color(0xFFEAF3FF), .86f, .05f)
                    cam(w * .16f, h * .88f, h * .42f, Color(0xFF16324F), true)
                    cam(w * .27f, h * .9f, h * .3f, Color(0xFF16324F), true)
                }
                "noel" -> {
                    // çelenk ışıkları
                    for (i in 0..14) {
                        val x = w * i / 14f
                        val y = h * .12f + sin(i * .9f) * h * .03f
                        val c = ISIK_RENKLERI[i % ISIK_RENKLERI.size]
                        val a = .5f + .5f * ((sin(t * 3f + i) + 1) / 2)
                        drawCircle(c.copy(alpha = a * .35f), 9.dp.toPx(), Offset(x, y))
                        drawCircle(c.copy(alpha = a), 3.5.dp.toPx(), Offset(x, y))
                    }
                    tepeler(Color(0xFFF3F7F3), .84f, .04f)
                    for (i in 0..5) cam(w * (.08f + i * .18f), h * .9f, h * (.36f + (i % 2) * .14f), Color(0xFF0A3A22), true)
                    // tepede yıldız
                    drawCircle(Color(0xFFFFD34D), 4.dp.toPx(), Offset(w * .44f, h * .38f))
                }
                "ayaz" -> {
                    for (i in 0..22) {
                        val x = w * i / 22f
                        val boy = h * (.08f + ((i * 37) % 11) / 60f)
                        val p = Path().apply { moveTo(x - 6.dp.toPx(), 0f); lineTo(x + 6.dp.toPx(), 0f); lineTo(x, boy); close() }
                        drawPath(p, Color.White.copy(alpha = .75f))
                    }
                    tepeler(Color(0xFFE6F6FF), .8f, .06f)
                }
                "kuzey" -> {
                    yildizlar(50, 9, t)
                    val kay = sin(t * .5f) * w * .06f
                    drawOval(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x8840F2A0), Color(0x667A5CFF), Color.Transparent)),
                        Offset(-w * .2f + kay, h * .12f), Size(w * 1.4f, h * .32f))
                    drawOval(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x5540F2C8), Color.Transparent)),
                        Offset(-w * .1f - kay, h * .3f), Size(w * 1.2f, h * .18f))
                    tepeler(Color(0xFF0E2433), .82f, .05f)
                    for (i in 0..7) cam(w * (.05f + i * .13f), h * .92f, h * (.26f + (i % 3) * .08f), Color(0xFF061018), false)
                }
                "somine" -> {
                    val r = Random(5)
                    repeat(14) {
                        val x = r.nextFloat() * w; val y = h * (.3f + r.nextFloat() * .6f)
                        val a = .12f + .18f * ((sin(t * 2f + it) + 1) / 2)
                        drawCircle(Color(0xFFFFB347).copy(alpha = a), (14 + r.nextInt(26)).dp.toPx(), Offset(x, y))
                    }
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x66FF6A1A)), startY = h * .5f))
                }
                "gece" -> {
                    yildizlar(80, 21, t, .9f)
                    drawCircle(Color(0xFFF3EBC8), h * .13f, Offset(w * .78f, h * .3f))
                    drawCircle(k.renkler[0], h * .12f, Offset(w * .74f, h * .26f))
                }
                "gunbatimi" -> {
                    drawCircle(Color(0x66FFE0A0), h * .32f, Offset(w * .3f, h * .72f))
                    drawCircle(Color(0xFFFFD27A), h * .16f, Offset(w * .3f, h * .72f))
                    tepeler(Color(0xFF3B1E5E), .78f, .07f)
                    tepeler(Color(0xFFF5E9FF), .9f, .03f)
                }
                "orman" -> {
                    for (s in 0..2) for (i in 0..9) {
                        val ton = listOf(Color(0xFF1B4A37), Color(0xFF123628), Color(0xFF0A2219))[s]
                        cam(w * (i / 9f) + s * 14.dp.toPx(), h * (.8f + s * .1f), h * (.32f + s * .1f + (i % 3) * .05f), ton, true)
                    }
                }
            }
        }
        if (kar) KarYagisi(Modifier.matchParentSize(), adet = 26, tohum = anahtar.hashCode(), hizCarpani = 1.6f)
    }
}
