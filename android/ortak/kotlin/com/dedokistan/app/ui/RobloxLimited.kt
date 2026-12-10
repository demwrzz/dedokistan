package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.dedokistan.app.*
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val RobloxYesil = Color(0xFF00B06F)

/** 460000 → "460.000" */
internal fun robux(n: Long): String = DecimalFormat("#,###", DecimalFormatSymbols(Locale("tr"))).format(n)

/** Robux'u simgeleyen küçük altıgen. */
@Composable
private fun RobuxIkon(boyut: Dp = 14.dp, renk: Color = RobloxYesil) {
    Canvas(Modifier.size(boyut)) {
        val r = size.minDimension / 2 * .92f
        val m = Offset(size.width / 2, size.height / 2)
        val p = Path()
        for (i in 0..5) {
            val a = Math.toRadians(60.0 * i - 90).toFloat()
            val n = Offset(m.x + r * cos(a), m.y + r * sin(a))
            if (i == 0) p.moveTo(n.x, n.y) else p.lineTo(n.x, n.y)
        }
        p.close()
        drawPath(p, renk, style = Stroke(size.minDimension * .16f))
        drawRect(renk, Offset(m.x - r * .28f, m.y - r * .28f), Size(r * .56f, r * .56f))
    }
}

@Composable
private fun RobuxYazi(n: Long, boyut: Int = 15, renk: Color = Metin, kisaltilmis: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RobuxIkon((boyut * .9f).dp)
        Spacer(Modifier.width(4.dp))
        Text(if (n <= 0) "—" else if (kisaltilmis) kisa(n.toDouble()) else robux(n), fontSize = boyut.sp, fontWeight = FontWeight.SemiBold, style = Rakam, color = renk, maxLines = 1)
    }
}

// ================================ deneme dolabı ================================ //
/** Avatarda denenen limitedlar ve avatar bilgisi (ekranlar arasında korunur). */
object RobloxDolap {
    class Sinir(val sol: Float, val sag: Float, val ust: Float, val alt: Float, val boyun: Float, val kafaG: Float, val kafaX: Float) {
        companion object {
            fun oku(o: JSONObject?): Sinir? = o?.let {
                Sinir(it.optDouble("sol", .25).toFloat(), it.optDouble("sag", .75).toFloat(), it.optDouble("ust", .1).toFloat(),
                    it.optDouble("alt", .9).toFloat(), it.optDouble("boyun", .3).toFloat(), it.optDouble("kafa_g", .16).toFloat(),
                    it.optDouble("kafa_x", .5).toFloat())
            }
        }
    }

    class Esya(val id: Long, val ad: String, val resim: String, val tur: Int, val sinir: Sinir?, val deger: Long) {
        var dx by mutableFloatStateOf(0f)
        var dy by mutableFloatStateOf(0f)
        var olcek by mutableFloatStateOf(1f)
        val arkada get() = tur == 46   // sırt aksesuarı avatarın arkasında durur
    }

    class Avatar(val ad: String, val gorunen: String, val resim: String, val sinir: Sinir?)

    val esyalar = mutableStateListOf<Esya>()
    /** Uygulama içinde açık Roblox sayfası (gerçek 3D deneme). */
    var tarayici by mutableStateOf<String?>(null)
    /** Açmadan önce bir kez gösterilen açıklama. */
    var ipucu by mutableStateOf<String?>(null)

    fun robloxtaAc(url: String) {
        val goruldu = runCatching { Api.depo.mantik("roblox_ipucu", false) }.getOrDefault(false)
        if (goruldu) tarayici = url else ipucu = url
    }
    var avatar by mutableStateOf<Avatar?>(null)
    var secili by mutableStateOf<Long?>(null)

    /** Sunucuda ayarlı "Deneme Odası" Roblox yerinin ID'si (null: henüz kurulmadı). */
    var yer by mutableStateOf<Long?>(null)
    private var yerSorgulandi = false
    suspend fun yerGetir() {
        if (yerSorgulandi) return
        runCatching { Api.get("/api/roblox/ayar", arkaPlan = true) }.onSuccess { r ->
            yerSorgulandi = true
            yer = r.optLong("yer").takeIf { it > 0 }
        }
    }

    /** Roblox'u Deneme Odası'nda açan link: seçilen eşyalar launchData ile oyuna gider, oyun da avatara giydirir. */
    fun yuruLinki(ids: List<Long>): String? {
        val y = yer ?: return null
        val veri = ids.distinct().take(12).joinToString(",")
        return "https://www.roblox.com/games/start?placeId=$y" + if (veri.isEmpty()) "" else "&launchData=" + Api.q(veri)
    }

    var kayitliAd: String
        get() = runCatching { Api.depo.yazi("roblox_ad") }.getOrNull().orEmpty()
        set(v) { runCatching { Api.depo.yaziKoy("roblox_ad", v) } }

    fun ekle(d: JSONObject) {
        val id = d.optLong("id")
        if (esyalar.any { it.id == id }) { secili = id; return }
        esyalar += Esya(id, d.str("ad"), d.str("resim"), d.optInt("tur"), Sinir.oku(d.optJSONObject("sinir")), d.optLong("deger"))
        secili = id
    }

    /**
     * Eşyanın avatar resmi üzerindeki yeri (resim genişliğine göre 0-1): sol, üst, kenar.
     * Kafa kutusu (üst → boyun) ve eşya türüne göre: şapka kafanın üstüne, gözlük yüze, sırt çantası arkaya…
     */
    fun yer(e: Esya, a: Sinir): Triple<Float, Float, Float> {
        val es = e.sinir ?: Sinir(.15f, .85f, .15f, .85f, .5f, .7f, .5f)
        val hh = (a.boyun - a.ust).coerceAtLeast(.05f)
        val kg = a.kafaG.coerceAtLeast(.05f)
        // genişlik çarpanı, hizalama (0: alttan, 1: üstten, 2: ortadan), dikey konum (kafa boyu), yatay kayma (kafa genişliği)
        data class K(val g: Float, val kip: Int, val y: Float, val x: Float)
        val k = when (e.tur) {
            8 -> K(1.5f, 0, .58f, 0f)           // şapka
            41 -> K(1.35f, 1, -.05f, 0f)        // saç
            42 -> K(.95f, 2, .55f, 0f)          // yüz aksesuarı (gözlük, maske)
            18 -> K(.6f, 2, .6f, 0f)            // yüz
            43 -> K(1.1f, 2, 1.05f, 0f)         // boyun
            44 -> K(.9f, 0, 1.1f, -1.1f)        // omuz
            45 -> K(1.4f, 2, 1.6f, 0f)          // ön
            46 -> K(2.4f, 2, 1.6f, 0f)          // sırt
            47 -> K(1.6f, 2, 2.6f, 0f)          // bel
            19 -> K(1.4f, 2, 2.4f, 1.5f)        // gear (elde)
            else -> K(1.3f, 2, .5f, 0f)
        }
        val ew = (es.sag - es.sol).coerceAtLeast(.05f)
        val eh = (es.alt - es.ust).coerceAtLeast(.05f)
        val gorunen = kg * k.g * e.olcek
        val olcek = gorunen / ew
        val yRef = a.ust + hh * k.y
        val vh = eh * olcek
        val vUst = when (k.kip) { 0 -> yRef - vh; 1 -> yRef; else -> yRef - vh / 2 }
        val vSol = a.kafaX + kg * k.x - gorunen / 2
        return Triple(vSol - es.sol * olcek + e.dx, vUst - es.ust * olcek + e.dy, olcek)
    }
}

// ================================ ana akış ================================ //
@Composable
fun RobloxLimitedlar() {
    var ekran by remember { mutableIntStateOf(0) }   // 0 liste • 1 detay • 2 avatarda dene
    var secili by remember { mutableStateOf<Long?>(null) }
    var oncekiEkran by remember { mutableIntStateOf(0) }
    RobloxDolap.tarayici?.let { u -> RobloxTarayici(u) { RobloxDolap.tarayici = null } }
    RobloxDolap.ipucu?.let { u -> RobloxIpucu(u) }
    LaunchedEffect(Unit) { RobloxDolap.yerGetir() }
    GeriTusu(ekran != 0) { ekran = if (ekran == 2 && secili != null && oncekiEkran == 1) 1 else 0 }
    AnimatedContent(
        ekran,
        transitionSpec = {
            val ileri = targetState > initialState
            (slideInHorizontally(tween(320, easing = Vurgulu)) { if (ileri) it / 5 else -it / 5 } + fadeIn(tween(220))) togetherWith
                (slideOutHorizontally(tween(260, easing = Vurgulu)) { if (ileri) -it / 6 else it / 6 } + fadeOut(tween(160)))
        },
        label = "limited",
    ) { e ->
        when (e) {
            0 -> LimitedListesi { id -> secili = id; ekran = 1 }
            1 -> secili?.let { id -> LimitedDetay(id, geri = { ekran = 0 }) { oncekiEkran = 1; ekran = 2 } }
            else -> AvatardaDene(geri = { ekran = if (oncekiEkran == 1 && secili != null) 1 else 0 }) { oncekiEkran = 0; ekran = 0 }
        }
    }
}

// ================================ liste ================================ //
private class LimitedSayfa {
    val liste = mutableStateListOf<JSONObject>()
    var toplam by mutableIntStateOf(0)
    var sayfa by mutableIntStateOf(-1)
    var devam by mutableStateOf(true)
    var yukleniyor by mutableStateOf(false)
    var hata by mutableStateOf<String?>(null)
}

@Composable
private fun LimitedListesi(ac: (Long) -> Unit) {
    var sorgu by rememberSaveable { mutableStateOf("") }
    var sirala by rememberSaveable { mutableStateOf("deger") }
    var filtre by rememberSaveable { mutableStateOf("") }
    val s = remember(sorgu, sirala, filtre) { LimitedSayfa() }
    val kapsam = rememberCoroutineScope()
    val grid = rememberLazyGridState()

    fun yukle() {
        if (s.yukleniyor || !s.devam) return
        s.yukleniyor = true; s.hata = null
        kapsam.launch {
            try {
                val r = Api.get("/api/roblox/limitedlar?q=${Api.q(sorgu)}&sirala=$sirala&filtre=$filtre&sayfa=${s.sayfa + 1}")
                s.liste += r.getJSONArray("limitedlar").harita { it }
                s.sayfa += 1; s.toplam = r.optInt("toplam"); s.devam = r.optBoolean("devam")
            } catch (e: Exception) { s.hata = e.message ?: "Yüklenemedi." }
            s.yukleniyor = false
        }
    }
    LaunchedEffect(s) { yukle() }
    // Sona yaklaşınca sonraki sayfa
    LaunchedEffect(grid, s) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { son ->
            if (son >= s.liste.size - 6) yukle()
        }
    }

    Column {
        key(sorgu) { AramaKutusu(sorgu, "Limited ara: dominus, valk, fedora…") { sorgu = it } }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (sorgu.isNotEmpty()) item { Hap(true, "✕  \"$sorgu\"") { sorgu = "" } }
            items(listOf("deger" to "En değerli", "rap" to "RAP", "talep" to "Talep", "ucuz" to "En ucuz", "ad" to "A-Z")) { (k, ad) ->
                Hap(sirala == k, ad) { sirala = k }
            }
            items(listOf("nadir" to "Nadir", "hyped" to "Hyped", "projected" to "Projected")) { (k, ad) ->
                Hap(filtre == k, ad) { filtre = if (filtre == k) "" else k }
            }
        }
        Row(Modifier.padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (s.sayfa >= 0) "${robux(s.toplam.toLong())} limited" else "Yükleniyor…", color = Soluk, fontSize = 12.sp, modifier = Modifier.weight(1f))
            if (RobloxDolap.esyalar.isNotEmpty()) Text("Denenen: ${RobloxDolap.esyalar.size}", color = RobloxYesil, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        if (s.sayfa < 0 && s.hata == null) { YukleniyorListe(5, 120); return@Column }
        if (s.liste.isEmpty() && s.hata != null) { HataKutusu(s.hata!!) { s.devam = true; yukle() }; return@Column }
        if (s.liste.isEmpty()) { BosDurum(Icons.Rounded.SearchOff, "Limited bulunamadı", "Başka bir isim ya da kısaltma dene."); return@Column }
        LazyVerticalGrid(
            GridCells.Adaptive(156.dp), state = grid,
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(s.liste, key = { _, o -> o.optLong("id") }) { i, o ->
                Box(Modifier.belir(i % 12)) { LimitedKarti(o) { ac(o.optLong("id")) } }
            }
            if (s.yukleniyor && s.liste.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) }
            }
        }
    }
}

@Composable
private fun LimitedKarti(o: JSONObject, tikla: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().basilabilir(.97f, onClick = tikla).clip(RoundedCornerShape(18.dp)).background(Yuzey)
            .border(1.dp, Cizgi, RoundedCornerShape(18.dp)),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).background(Brush.radialGradient(listOf(Yuzey3, Yuzey))),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(o.str("resim"), o.str("ad"), Modifier.fillMaxSize().padding(10.dp), contentScale = ContentScale.Fit)
            Row(Modifier.align(Alignment.TopStart).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (o.optBoolean("nadir")) Rozet("Nadir", Mavi)
                if (o.optBoolean("hyped")) Rozet("Hyped", Pembe)
                if (o.optBoolean("projected")) Rozet("Proj", Kirmizi)
            }
            o.str("kisa").takeIf { it.isNotBlank() }?.let {
                Text(it, Modifier.align(Alignment.TopEnd).padding(8.dp), color = Soluk2, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(o.str("ad"), fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            RobuxYazi(o.optLong("deger"), 15)
            Text("RAP " + robux(o.optLong("rap")) + (o.str("talep").takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                color = Soluk, fontSize = 11.sp, maxLines = 1, style = Rakam)
        }
    }
}

// ================================ detay ================================ //
@Composable
private fun LimitedDetay(id: Long, geri: () -> Unit, dene: () -> Unit) {
    val uri = LocalUriHandler.current
    val (d, tekrar) = rememberYukleyici(id) { Api.get("/api/roblox/limited/$id") }
    Column {
        Row(Modifier.padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(geri) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri") }
            Text("Limited", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
        DurumGoster(d, tekrar, iskelet = { YukleniyorListe(3, 160) }) { o ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
                // görsel
                Box(
                    Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(24.dp))
                        .background(Brush.radialGradient(listOf(RobloxYesil.copy(alpha = .22f), Yuzey, Arka), radius = 700f)),
                    contentAlignment = Alignment.Center,
                ) {
                    val nefes = rememberInfiniteTransition(label = "n")
                    val y by nefes.animateFloat(-4f, 4f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y")
                    AsyncImage(o.str("resim"), o.str("ad"), Modifier.size(210.dp).graphicsLayer { translationY = y * density }, contentScale = ContentScale.Fit)
                    Row(Modifier.align(Alignment.TopStart).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Rozet(o.str("tur_ad"), Soluk)
                        if (o.optBoolean("nadir")) Rozet("Nadir", Mavi)
                        if (o.optBoolean("hyped")) Rozet("Hyped", Pembe)
                        if (o.optBoolean("projected")) Rozet("Projected", Kirmizi)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(o.str("ad"), fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.4).sp)
                if (o.str("kisa").isNotBlank()) Text(o.str("kisa"), color = Soluk, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(if (o.optBoolean("degerli")) "Değer" else "Değer (RAP)", color = Soluk, fontSize = 12.sp)
                        RobuxYazi(o.optLong("deger"), 26)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("RAP", color = Soluk, fontSize = 12.sp)
                        RobuxYazi(o.optLong("rap"), 17, Soluk)
                    }
                }
                Spacer(Modifier.height(16.dp))
                YuruButonu(listOf(id) + RobloxDolap.esyalar.map { it.id }.filter { it != id }, tek = true)
                Spacer(Modifier.height(8.dp))
                OutlinedButton({ RobloxDolap.robloxtaAc(o.str("link")) }, Modifier.fillMaxWidth().height(48.dp), shape = CircleShape) {
                    Icon(Icons.Rounded.ViewInAr, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                    Text("Roblox'un 3D \"Try On\"unda bak")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton({ RobloxDolap.ekle(o); dene() }, Modifier.fillMaxWidth().height(48.dp), shape = CircleShape) {
                    Icon(Icons.Rounded.Checkroom, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                    Text("Hızlı önizleme · kombin yap")
                }
                Spacer(Modifier.height(16.dp))
                // bilgi ızgarası
                val bilgiler = listOfNotNull(
                    "Talep" to (o.str("talep").ifBlank { "—" }),
                    "Eğilim" to (o.str("egilim").ifBlank { "—" }),
                    o.optLong("orijinal").takeIf { it > 0 }?.let { "Çıkış fiyatı" to "R$ " + robux(it) },
                    o.optLong("ort_fiyat").takeIf { it > 0 }?.let { "Son ort. satış" to "R$ " + robux(it) },
                    o.optLong("satis").takeIf { it > 0 }?.let { "Toplam satış" to robux(it) },
                    o.optLong("stok").takeIf { it > 0 }?.let { "Stok" to robux(it) },
                    o.optLong("kalan").takeIf { it > 0 }?.let { "Kalan" to robux(it) },
                    o.str("olusturma").takeIf { it.isNotBlank() }?.let { "Çıkış tarihi" to it.split("-").reversed().joinToString(".") },
                )
                bilgiler.chunked(2).forEach { satir ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        satir.forEach { (a, b) ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Yuzey).padding(12.dp)) {
                                Text(a, color = Soluk, fontSize = 12.sp)
                                Text(b, fontWeight = FontWeight.SemiBold, style = Rakam, maxLines = 1)
                            }
                        }
                        if (satir.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                // fiyat geçmişi
                val gecmis = o.optJSONArray("gecmis")?.harita { it.optDouble("f").toFloat() }.orEmpty()
                if (gecmis.size >= 2) {
                    BolumBasligi("Satış fiyatı geçmişi", Modifier.padding(start = 0.dp))
                    Kart(Modifier.fillMaxWidth()) {
                        val g = o.getJSONArray("gecmis")
                        Text("${g.getJSONObject(0).str("t")} → ${g.getJSONObject(g.length() - 1).str("t")}", color = Soluk2, fontSize = 11.sp)
                        Grafik(gecmis, Modifier.fillMaxWidth().height(190.dp)) { "R$ " + robux(it.toLong()) }
                    }
                }
                if (o.str("aciklama").isNotBlank()) {
                    BolumBasligi("Açıklama", Modifier.padding(start = 0.dp))
                    Text(o.str("aciklama"), color = Soluk, fontSize = 13.sp)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ runCatching { uri.openUri(o.str("link")) } }, Modifier.weight(1f), shape = CircleShape) {
                        Text("Roblox'ta aç"); Spacer(Modifier.width(4.dp)); Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp))
                    }
                    OutlinedButton({ runCatching { uri.openUri(o.str("rolimons")) } }, Modifier.weight(1f), shape = CircleShape) {
                        Text("Rolimons"); Spacer(Modifier.width(4.dp)); Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp))
                    }
                }
                Text("Değer ve talep: Rolimons • RAP ve satışlar: Roblox", color = Soluk2, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}

// ================================ roblox'ta yürü ================================ //
/** Deneme Odası'na giren büyük buton: Roblox açılır, gerçek avatarın bu eşyalarla doğar, istediğin gibi gezersin. */
@Composable
private fun YuruButonu(ids: List<Long>, tek: Boolean) {
    val uri = LocalUriHandler.current
    val link = RobloxDolap.yuruLinki(ids)
    val hazir = link != null && ids.isNotEmpty()
    val parilti = rememberInfiniteTransition(label = "p")
    val kay by parilti.animateFloat(-1f, 2f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "k")
    Box(
        Modifier.fillMaxWidth().height(64.dp).clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(RobloxYesil, Color(0xFF00A2FF))))
            .drawWithContent {
                drawContent()
                if (hazir) drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .22f), Color.Transparent),
                    start = Offset(size.width * kay - 120f, 0f), end = Offset(size.width * kay + 120f, size.height)))
            }
            .graphicsLayer { alpha = if (hazir) 1f else .55f }
            .basilabilir(.97f) { if (hazir) runCatching { uri.openUri(link!!) } },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, null, tint = Color.White, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(if (tek) "Giy ve kuleye tırman" else "Hepsini giy ve kuleye tırman",
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    when {
                        link == null -> "Deneme odası henüz kurulmadı · Discord'da .robloxyer"
                        ids.isEmpty() -> "Önce birkaç limited ekle"
                        else -> "Dedokistan Kulesi · gerçek avatarınla · ${ids.distinct().take(12).size} eşya"
                    },
                    color = Color.White.copy(alpha = .85f), fontSize = 11.sp,
                )
            }
        }
    }
}

// ================================ avatarda dene ================================ //
@Composable
private fun AvatardaDene(geri: () -> Unit, limitedEkle: () -> Unit) {
    val kapsam = rememberCoroutineScope()
    var ad by remember { mutableStateOf(RobloxDolap.avatar?.ad ?: RobloxDolap.kayitliAd) }
    var yukleniyor by remember { mutableStateOf(false) }
    var hata by remember { mutableStateOf<String?>(null) }

    fun getir(q: String) {
        if (q.isBlank() || yukleniyor) return
        yukleniyor = true; hata = null
        kapsam.launch {
            try {
                val r = Api.get("/api/roblox/avatar?q=${Api.q(q.trim())}")
                if (r.str("resim").isBlank()) throw ApiHata("Bu kullanıcının avatar resmi alınamadı.")
                RobloxDolap.avatar = RobloxDolap.Avatar(r.str("ad"), r.str("gorunen"), r.str("resim"), RobloxDolap.Sinir.oku(r.optJSONObject("sinir")))
                RobloxDolap.kayitliAd = r.str("ad"); ad = r.str("ad")
            } catch (e: Exception) { hata = e.message ?: "Avatar alınamadı." }
            yukleniyor = false
        }
    }
    LaunchedEffect(Unit) { if (RobloxDolap.avatar == null && ad.isNotBlank()) getir(ad) }

    Column {
        Row(Modifier.padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(geri) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri") }
            Text("Avatarda dene", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            val toplam = RobloxDolap.esyalar.sumOf { it.deger }
            if (toplam > 0) RobuxYazi(toplam, 14, kisaltilmis = true)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            OutlinedTextField(
                ad, { ad = it.trim(); hata = null }, Modifier.fillMaxWidth(),
                placeholder = { Text("Roblox kullanıcı adın") }, singleLine = true, shape = CircleShape, colors = alanRenkleri(),
                leadingIcon = { Icon(Icons.Rounded.Person, null) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { getir(ad) }),
                trailingIcon = {
                    if (yukleniyor) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else TextButton({ getir(ad) }) { Text(if (RobloxDolap.avatar?.ad.equals(ad, true)) "Yenile" else "Getir", color = Metin) }
                },
            )
            hata?.let { Text(it, color = Kirmizi, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, start = 8.dp)) }
            Spacer(Modifier.height(12.dp))
            YuruButonu(RobloxDolap.esyalar.map { it.id }, tek = false)
            TextButton({
                val e = RobloxDolap.esyalar.firstOrNull { it.id == RobloxDolap.secili }
                RobloxDolap.robloxtaAc(if (e != null) "https://www.roblox.com/catalog/${e.id}" else "https://www.roblox.com/my/avatar")
            }, Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.ViewInAr, null, Modifier.size(16.dp), tint = Soluk); Spacer(Modifier.width(6.dp))
                Text("Seçili eşyaya Roblox'un 3D Try On'unda bak", color = Soluk, fontSize = 13.sp)
            }
            Spacer(Modifier.height(12.dp))
            Sahne()
            Spacer(Modifier.height(12.dp))

            // takılı eşyalar
            Text("Takılanlar", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(RobloxDolap.esyalar, key = { it.id }) { e ->
                    val sec = RobloxDolap.secili == e.id
                    Box(
                        Modifier.animateItem().size(76.dp).basilabilir(.94f) { RobloxDolap.secili = e.id }.clip(RoundedCornerShape(16.dp))
                            .background(if (sec) RobloxYesil.copy(alpha = .14f) else Yuzey)
                            .border(1.5.dp, if (sec) RobloxYesil else Cizgi, RoundedCornerShape(16.dp)),
                    ) {
                        AsyncImage(e.resim, e.ad, Modifier.fillMaxSize().padding(8.dp), contentScale = ContentScale.Fit)
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp).clip(CircleShape).background(Arka.copy(alpha = .8f))
                                .basilabilir(.9f) { RobloxDolap.esyalar.remove(e); if (RobloxDolap.secili == e.id) RobloxDolap.secili = RobloxDolap.esyalar.lastOrNull()?.id },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Close, "Çıkar", Modifier.size(12.dp), tint = Metin) }
                    }
                }
                item {
                    Column(
                        Modifier.size(76.dp).basilabilir(.94f, onClick = limitedEkle).clip(RoundedCornerShape(16.dp))
                            .border(1.5.dp, Cizgi, RoundedCornerShape(16.dp)),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = Soluk)
                        Text("Limited ekle", color = Soluk, fontSize = 10.sp)
                    }
                }
            }
            val e = RobloxDolap.esyalar.firstOrNull { it.id == RobloxDolap.secili }
            if (e != null) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.ad, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Sürükleyerek taşı", color = Soluk, fontSize = 12.sp)
                    }
                    IconButton({ e.olcek = (e.olcek / 1.1f).coerceAtLeast(.3f) }) { Icon(Icons.Rounded.Remove, "Küçült") }
                    IconButton({ e.olcek = (e.olcek * 1.1f).coerceAtMost(3f) }) { Icon(Icons.Rounded.Add, "Büyüt") }
                    IconButton({ e.dx = 0f; e.dy = 0f; e.olcek = 1f }) { Icon(Icons.Rounded.RestartAlt, "Sıfırla") }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Yuzey).padding(12.dp)) {
                Icon(Icons.Rounded.Info, null, Modifier.size(16.dp).padding(top = 1.dp), tint = Soluk)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Eşyalar, avatarının Roblox'taki gerçek görüntüsüne kafa ve gövde konumuna göre otomatik yerleştirilir. " +
                        "Tam yerine oturmazsa sürükleyip büyütüp küçültebilirsin. Avatarındaki mevcut şapka altta görünebilir.",
                    color = Soluk, fontSize = 12.sp,
                )
            }
        }
    }
}

/** Avatar + üstüne takılan eşyalar. Seçili eşya sürüklenerek taşınır. */
@Composable
private fun Sahne() {
    val av = RobloxDolap.avatar
    BoxWithConstraints(
        Modifier.fillMaxWidth().widthIn(max = 460.dp).aspectRatio(1f).clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF1F2A26), Yuzey, Color(0xFF101013)))),
        contentAlignment = Alignment.Center,
    ) {
        val genislik = maxWidth
        val gPx = with(LocalDensity.current) { genislik.toPx() }
        // zemin gölgesi
        Canvas(Modifier.fillMaxSize()) {
            drawOval(Brush.radialGradient(listOf(Color(0x66000000), Color.Transparent), center = Offset(size.width / 2, size.height * .84f), radius = size.width * .3f),
                Offset(size.width * .2f, size.height * .78f), Size(size.width * .6f, size.height * .12f))
        }
        if (av == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Icon(Icons.Rounded.Checkroom, null, Modifier.size(48.dp), tint = Soluk2)
                Spacer(Modifier.height(8.dp))
                Text("Roblox kullanıcı adını yaz, avatarın gelsin; limitedları üstünde dene.", color = Soluk, textAlign = TextAlign.Center, fontSize = 13.sp)
            }
            return@BoxWithConstraints
        }
        val sinir = av.sinir ?: RobloxDolap.Sinir(.3f, .7f, .12f, .85f, .33f, .15f, .5f)

        @Composable
        fun EsyaKatmani(e: RobloxDolap.Esya) {
            val (x, y, k) = RobloxDolap.yer(e, sinir)
            val sec = RobloxDolap.secili == e.id
            val canli by animateFloatAsState(k, spring(.7f, 400f), label = "k")
            Box(
                Modifier.align(Alignment.TopStart)
                    .offset(genislik * x, genislik * y).size(genislik * canli)
                    .then(if (sec) Modifier.border(1.dp, RobloxYesil.copy(alpha = .5f), RoundedCornerShape(8.dp)) else Modifier),
            ) { AsyncImage(e.resim, e.ad, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        }

        RobloxDolap.esyalar.filter { it.arkada }.forEach { key(it.id) { EsyaKatmani(it) } }
        AsyncImage(av.resim, av.ad, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        RobloxDolap.esyalar.filterNot { it.arkada }.forEach { key(it.id) { EsyaKatmani(it) } }

        // sürükleme katmanı: seçili eşyayı taşır
        Box(Modifier.fillMaxSize().pointerInput(gPx) {
            detectDragGestures { c, d ->
                c.consume()
                RobloxDolap.esyalar.firstOrNull { it.id == RobloxDolap.secili }?.let { e -> e.dx += d.x / gPx; e.dy += d.y / gPx }
            }
        })
        Text("@" + av.ad, Modifier.align(Alignment.BottomStart).padding(12.dp), color = Soluk, fontSize = 12.sp)
    }
}

/** Roblox sayfası açılmadan önce bir kez: ne olacağını ve girişin güvenliğini anlatır. */
@Composable
private fun RobloxIpucu(url: String) {
    AlertDialog(
        onDismissRequest = { RobloxDolap.ipucu = null },
        icon = { Icon(Icons.Rounded.ViewInAr, null, tint = RobloxYesil) },
        title = { Text("Roblox'ta gerçek avatarınla dene") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "1" to "Roblox'un kendi sayfası açılır. İlk seferde Roblox hesabınla giriş yap; sonra hep girişli kalır.",
                    "2" to "Eşyanın resminin altındaki \"Try On\" düğmesine bas: eşya, Roblox'taki avatarının üstünde birebir görünür.",
                    "3" to "\"3D\"ye geçip parmağınla döndür, yakınlaştır. Tıpkı oyundaki avatar editörü gibi.",
                ).forEach { (n, t) ->
                    Row {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(RobloxYesil.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
                            Text(n, color = RobloxYesil, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(t, fontSize = 14.sp)
                    }
                }
                Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Yuzey2).padding(10.dp)) {
                    Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp), tint = Soluk)
                    Spacer(Modifier.width(8.dp))
                    Text("Giriş doğrudan roblox.com'a yapılır. Dedokistan şifreni ya da Roblox oturumunu görmez, kaydetmez.", color = Soluk, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button({
                runCatching { Api.depo.mantikKoy("roblox_ipucu", true) }
                RobloxDolap.ipucu = null; RobloxDolap.tarayici = url
            }, colors = ButtonDefaults.buttonColors(containerColor = RobloxYesil, contentColor = Color.White)) { Text("Roblox'u aç") }
        },
        dismissButton = { TextButton({ RobloxDolap.ipucu = null }) { Text("Vazgeç") } },
        containerColor = Yuzey,
    )
}
