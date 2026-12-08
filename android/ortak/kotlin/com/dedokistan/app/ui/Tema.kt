package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.ApiHata
import com.dedokistan.app.Platform
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

// ================================ renkler ================================ //
// Nötr, koyu bir zemin; tek marka rengi (turuncu) yalnızca küçük vurgularda.
val Arka = Color(0xFF09090B)
val Yuzey = Color(0xFF131316)
val Yuzey2 = Color(0xFF1B1B20)
val Yuzey3 = Color(0xFF26262D)
val Cizgi = Color(0x14FFFFFF)
val Metin = Color(0xFFF4F4F5)
val Soluk = Color(0xFF8C8C96)
val Soluk2 = Color(0xFF5C5C66)

/** Ana eylem rengi: kırık beyaz (butonlar, seçili durumlar). */
val Mor = Color(0xFFF4F4F5)
/** Marka rengi. */
val Pembe = Color(0xFFFF6A3D)
val Marka = Pembe
val Mavi = Color(0xFF5AA9FF)
val Yesil = Color(0xFF3DD68C)
val Kirmizi = Color(0xFFFF5C5C)
val Sari = Color(0xFFFFC53D)
val AnaGradyan = Brush.linearGradient(listOf(Color(0xFFFF7A4D), Color(0xFFFF5A2E)))

/** Hareket eğrisi: hızlı başlayıp yumuşakça oturan (Material "emphasized"). */
val Vurgulu = CubicBezierEasing(.2f, 0f, 0f, 1f)
val VurguluCikis = CubicBezierEasing(.3f, 0f, .8f, .15f)

/** Rakamları sabit genişlikli metin stili (bakiyeler, fiyatlar titremesin). */
val Rakam = TextStyle(fontFamily = Platform.yaziTipi, fontFeatureSettings = "tnum")

@Composable
fun DedokistanTema(icerik: @Composable () -> Unit) {
    val f = Platform.yaziTipi
    val t = Typography()
    fun TextStyle.y(ls: TextUnit = letterSpacing) = copy(fontFamily = f, letterSpacing = ls)
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Mor, onPrimary = Color(0xFF0A0A0B), primaryContainer = Yuzey3, onPrimaryContainer = Metin,
            secondary = Pembe, onSecondary = Color.White, secondaryContainer = Yuzey3, onSecondaryContainer = Metin,
            tertiary = Mavi, background = Arka, surface = Yuzey, surfaceVariant = Yuzey2,
            onBackground = Metin, onSurface = Metin, onSurfaceVariant = Soluk,
            surfaceContainerLowest = Arka, surfaceContainerLow = Yuzey, surfaceContainer = Yuzey,
            surfaceContainerHigh = Yuzey2, surfaceContainerHighest = Yuzey3,
            outline = Color(0x33FFFFFF), outlineVariant = Cizgi, error = Kirmizi,
            inverseSurface = Metin, inverseOnSurface = Arka,
        ),
        typography = Typography(
            displayLarge = t.displayLarge.y((-1.5).sp), displayMedium = t.displayMedium.y((-1).sp), displaySmall = t.displaySmall.y((-.8).sp),
            headlineLarge = t.headlineLarge.y((-.6).sp), headlineMedium = t.headlineMedium.y((-.5).sp), headlineSmall = t.headlineSmall.y((-.4).sp),
            titleLarge = t.titleLarge.y((-.3).sp), titleMedium = t.titleMedium.y((-.1).sp), titleSmall = t.titleSmall.y(),
            bodyLarge = t.bodyLarge.y(0.sp), bodyMedium = t.bodyMedium.y(0.sp), bodySmall = t.bodySmall.y(0.sp),
            labelLarge = t.labelLarge.y(0.sp), labelMedium = t.labelMedium.y(0.sp), labelSmall = t.labelSmall.y(.2.sp),
        ),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(28.dp),
        ),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides Metin,
            LocalTextStyle provides MaterialTheme.typography.bodyLarge,
            content = icerik,
        )
    }
}

/**
 * Sabit arka plan: düz koyu zemin ve üstte çok hafif bir ışık.
 * Animasyon yok: her karede tüm ekranı yeniden çizmez, pil ve akıcılık için.
 */
@Composable
fun CanliArkaPlan(modifier: Modifier = Modifier, icerik: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .fillMaxSize()
            .background(Arka)
            .drawBehind {
                val w = size.width
                drawRect(Brush.radialGradient(listOf(Color(0x0DFFFFFF), Color.Transparent), Offset(w * .5f, 0f), w * .9f))
            },
        content = icerik,
    )
}

// ================================ hareket ================================ //

/**
 * Basılınca hafifçe içe göçen, bırakınca yay gibi geri gelen tıklama.
 * Ölçek graphicsLayer'da uygulanır: yalnızca çizim yenilenir, yerleşim değil.
 */
fun Modifier.basilabilir(
    olcek: Float = .965f,
    etkin: Boolean = true,
    titresim: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val kaynak = remember { MutableInteractionSource() }
    val basili by kaynak.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (basili) olcek else 1f,
        if (basili) spring(stiffness = Spring.StiffnessHigh) else spring(.55f, Spring.StiffnessMediumLow),
        label = "bas",
    )
    val h = LocalHapticFeedback.current
    this
        .graphicsLayer { scaleX = s; scaleY = s }
        .clickable(kaynak, null, enabled = etkin) {
            if (titresim) h.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

/** Dalga efekti olmayan sade tıklama. */
fun Modifier.clickableSade(onClick: () -> Unit): Modifier = composed {
    clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
}

/**
 * Liste öğelerinin ilk açılışta sırayla, aşağıdan süzülerek belirmesi.
 * Yalnızca ilk görünüşte oynar; kaydırırken tekrar etmez.
 */
fun Modifier.belir(sira: Int = 0, gecikme: Int = 35): Modifier = composed {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay((sira.coerceAtMost(10) * gecikme).toLong())
        a.animateTo(1f, tween(420, easing = Vurgulu))
    }
    graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 14.dp.toPx()
    }
}

/** Rakamları tek tek, kayarak değişen metin (bakiye, fiyat, sayaç). */
@Composable
fun KayanMetin(metin: String, modifier: Modifier = Modifier, style: TextStyle = TextStyle.Default, color: Color = Color.Unspecified) {
    val st = LocalTextStyle.current.merge(style).merge(Rakam)
    var onceki by remember { mutableStateOf(metin) }
    val artiyor = remember(metin) { metin.filter(Char::isDigit).toBigIntegerOrNull()?.let { y -> onceki.filter(Char::isDigit).toBigIntegerOrNull()?.let { y >= it } } ?: true }
    SideEffect { onceki = metin }
    Row(modifier) {
        metin.forEachIndexed { i, ch ->
            if (!ch.isDigit()) Text(ch.toString(), style = st, color = color)
            else AnimatedContent(
                ch,
                transitionSpec = {
                    val yon = if (artiyor) 1 else -1
                    (slideInVertically(tween(280, easing = Vurgulu)) { it * yon } + fadeIn(tween(200))) togetherWith
                        (slideOutVertically(tween(220, easing = Vurgulu)) { -it * yon } + fadeOut(tween(160))) using SizeTransform(clip = true)
                },
                label = "r$i",
            ) { c -> Text(c.toString(), style = st, color = color) }
        }
    }
}

// ================================ bileşenler ================================ //

@Composable
fun Kart(
    modifier: Modifier = Modifier,
    renk: Color = Yuzey,
    sekil: Shape = RoundedCornerShape(20.dp),
    ic: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    icerik: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .then(if (onClick != null) Modifier.basilabilir(onClick = onClick) else Modifier)
            .clip(sekil).background(renk).border(1.dp, Cizgi, sekil).padding(ic),
        content = icerik,
    )
}

/** Bölüm başlığı (ör. "Piyasa", "Hızlı erişim"). */
@Composable
fun BolumBasligi(metin: String, modifier: Modifier = Modifier, sag: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 24.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(metin, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Metin)
        sag?.invoke()
    }
}

/** Küçük etiket: "DISCORD", "YENİ" gibi. */
@Composable
fun Rozet(metin: String, renk: Color = Soluk, modifier: Modifier = Modifier) {
    Text(
        metin.uppercase(), modifier.clip(RoundedCornerShape(6.dp)).background(renk.copy(alpha = .14f)).padding(horizontal = 6.dp, vertical = 2.dp),
        color = renk, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .4.sp,
    )
}

/** Yuvarlak ikon kutusu. */
@Composable
fun IkonKutusu(icerik: @Composable BoxScope.() -> Unit, modifier: Modifier = Modifier, boyut: Dp = 40.dp, renk: Color = Yuzey3) {
    Box(modifier.size(boyut).clip(CircleShape).background(renk), contentAlignment = Alignment.Center, content = icerik)
}

/** Yükleniyor iskeleti: yavaşça geçen, belli belirsiz bir parıltı. */
@Composable
fun Parilti(modifier: Modifier = Modifier, sekil: Shape = RoundedCornerShape(16.dp)) {
    val t = rememberInfiniteTransition(label = "parilti")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "x")
    Box(
        modifier.clip(sekil).background(Yuzey).drawBehind {
            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color(0x0AFFFFFF), Color.Transparent), Offset(size.width * x - size.width, 0f), Offset(size.width * x, size.height)))
        }
    )
}

@Composable
fun YukleniyorListe(adet: Int = 6, yukseklik: Int = 64) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(adet) { Parilti(Modifier.fillMaxWidth().height(yukseklik.dp).graphicsLayer { alpha = 1f - it * .12f }) }
    }
}

@Composable
fun HataKutusu(mesaj: String, tekrar: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IkonKutusu({ Icon(Icons.Rounded.CloudOff, null, tint = Soluk) }, boyut = 56.dp)
        Spacer(Modifier.height(14.dp))
        Text("Yüklenemedi", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Spacer(Modifier.height(4.dp))
        Text(mesaj, textAlign = TextAlign.Center, color = Soluk, fontSize = 14.sp)
        Spacer(Modifier.height(18.dp))
        OutlinedButton(onClick = tekrar, shape = CircleShape) {
            Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Tekrar dene")
        }
    }
}

/** Boş durum: ikon + başlık + açıklama. */
@Composable
fun BosDurum(ikon: androidx.compose.ui.graphics.vector.ImageVector, baslik: String, aciklama: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IkonKutusu({ Icon(ikon, null, tint = Soluk) }, boyut = 56.dp)
        Spacer(Modifier.height(14.dp))
        Text(baslik, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, textAlign = TextAlign.Center)
        if (aciklama != null) {
            Spacer(Modifier.height(4.dp))
            Text(aciklama, color = Soluk, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
    }
}

/** Ekran başlığı: büyük, sıkı harf aralıklı. */
@Composable
fun Baslik(metin: String, alt: String? = null) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)) {
        Text(metin, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        if (alt != null) Text(alt, color = Soluk, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

/** Seçmeli hap (kategori, aralık). Seçili olan beyaz dolgulu. */
@Composable
fun Hap(secili: Boolean, metin: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val arka by animateColorAsState(if (secili) Mor else Yuzey2, tween(220), label = "hap")
    val yazi by animateColorAsState(if (secili) Arka else Soluk, tween(220), label = "hapy")
    Box(
        modifier.basilabilir(.94f, onClick = onClick).clip(CircleShape).background(arka)
            .then(if (secili) Modifier else Modifier.border(1.dp, Cizgi, CircleShape))
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) { Text(metin, color = yazi, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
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
    AnimatedContent(
        targetState = durum,
        transitionSpec = { fadeIn(tween(260, delayMillis = 40)) togetherWith fadeOut(tween(140)) },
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
        x == 0.0 -> "0.00"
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

fun yuzde(x: Double?): String = if (x == null) "—" else (if (x >= 0) "+" else "−") + DecimalFormat("0.00", tr).format(abs(x)) + "%"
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
