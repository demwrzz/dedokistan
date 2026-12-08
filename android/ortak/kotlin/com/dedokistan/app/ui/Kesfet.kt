package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlin.math.roundToInt
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.dedokistan.app.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class KesfetOgesi(
    val ad: String, val emoji: String, val renk: Color, val aciklama: String,
    val ikon: androidx.compose.ui.graphics.vector.ImageVector, val logoAd: String? = null,
) {
    Kripto("Kripto", "🪙", Sari, "Canlı fiyatlar ve grafikler", Icons.Rounded.CurrencyBitcoin),
    Doviz("Döviz", "💵", Yesil, "Dolar, euro, altın", Icons.Rounded.CurrencyExchange),
    Hava("Hava", "🌤️", Mavi, "5 günlük tahmin", Icons.Rounded.WbSunny),
    Deprem("Deprem", "🌍", Kirmizi, "Son depremler", Icons.Rounded.Public),
    Haber("Haber", "📰", Color(0xFFB4B4BE), "Gündem", Icons.Rounded.Newspaper),
    Roblox("Roblox", "🎮", Color(0xFF4FD18B), "Limitedlar, avatarda dene, oyunlar", Icons.Rounded.SportsEsports, logoAd = "roblox"),
    Valorant("Valorant", "🔫", Color(0xFFFF5A64), "Skin fiyatları ve videolar", Icons.Rounded.SportsEsports, logoAd = "valorant");

    val logo: androidx.compose.ui.graphics.vector.ImageVector?
        get() = when (logoAd) { "roblox" -> RobloxLogo; "valorant" -> ValorantLogo; else -> null }
}

@Composable
fun KesfetEkrani(detay: KesfetOgesi?, sec: (KesfetOgesi?) -> Unit) {
    AnimatedContent(
        detay,
        // İleri: yeni ekran sağdan hafifçe kayar; geri: tersi (paylaşılan eksen)
        transitionSpec = {
            val ileri = targetState != null
            (slideInHorizontally(tween(320, easing = Vurgulu)) { if (ileri) it / 6 else -it / 6 } + fadeIn(tween(220, 60))) togetherWith
                (slideOutHorizontally(tween(260, easing = Vurgulu)) { if (ileri) -it / 8 else it / 8 } + fadeOut(tween(120)))
        },
        label = "kesfet",
    ) { d ->
        if (d == null) KesfetIzgara(sec)
        else Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ sec(null) }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri") }
                Text(d.ad, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                KesfetIkon(d, 32.dp)
            }
            when (d) {
                KesfetOgesi.Kripto -> KriptoEkrani()
                KesfetOgesi.Doviz -> DovizEkrani()
                KesfetOgesi.Hava -> HavaEkrani()
                KesfetOgesi.Deprem -> DepremEkrani()
                KesfetOgesi.Haber -> HaberEkrani()
                KesfetOgesi.Roblox -> RobloxEkrani()
                KesfetOgesi.Valorant -> ValorantEkrani()
            }
        }
    }
}

@Composable
private fun KesfetIzgara(sec: (KesfetOgesi) -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Baslik("Keşfet", "Botun her özelliği, tek dokunuşta")
        LazyVerticalGrid(GridCells.Adaptive(160.dp), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(KesfetOgesi.entries) { i, o ->
                Column(
                    Modifier.belir(i).basilabilir { sec(o) }.fillMaxWidth().height(128.dp).clip(RoundedCornerShape(20.dp))
                        .background(Yuzey).border(1.dp, Cizgi, RoundedCornerShape(20.dp))
                        .drawBehind {
                            // Köşede, ögenin renginde belli belirsiz bir ışık
                            drawCircle(Brush.radialGradient(listOf(o.renk.copy(alpha = .07f), Color.Transparent), Offset(size.width, 0f), size.width * .8f), size.width * .8f, Offset(size.width, 0f))
                        }
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    KesfetIkon(o, 40.dp)
                    Column {
                        Text(o.ad, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(o.aciklama, color = Soluk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
internal fun AramaKutusu(ilk: String, ipucu: String, ara: (String) -> Unit) {
    var m by remember { mutableStateOf(ilk) }
    OutlinedTextField(
        m, { m = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        placeholder = { Text(ipucu) }, singleLine = true, shape = CircleShape, colors = alanRenkleri(),
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { if (m.isNotBlank()) ara(m.trim()) }),
        trailingIcon = { TextButton({ if (m.isNotBlank()) ara(m.trim()) }) { Text("Ara", color = Metin) } },
    )
}

@Composable
private fun Satir(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, icerik: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.basilabilir(.98f, titresim = false, onClick = onClick) else Modifier)
            .clip(RoundedCornerShape(16.dp)).background(Yuzey).border(1.dp, Cizgi, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, content = icerik,
    )
}

// ================================= KRİPTO ================================= //
private val KRIPTO_KATEGORILER = listOf(
    "" to "Tümü", "meme" to "Meme", "ai" to "Yapay zeka", "defi" to "DeFi",
    "layer1" to "Layer 1", "solana" to "Solana", "oyun" to "Oyun", "stabil" to "Stabil",
)

/** Seçilen coin: CoinGecko kimliği (varsa) + sembol. Kimlik, aynı sembollü coinleri karıştırmaz. */
private data class SeciliCoin(val id: String, val sembol: String)

@Composable
fun KriptoEkrani() {
    var secili by remember { mutableStateOf<SeciliCoin?>(null) }
    var arama by remember { mutableStateOf("") }
    var kategori by remember { mutableStateOf("") }
    GeriTusu(secili != null) { secili = null }
    AnimatedContent(secili, label = "kripto") { s ->
        if (s != null) KriptoDetay(s.sembol, s.id)
        else Column {
            OutlinedTextField(
                arama, { arama = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Coin ara: ltc, pepe, bonk, wif…") }, singleLine = true, shape = CircleShape, colors = alanRenkleri(),
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (arama.isNotEmpty()) IconButton({ arama = "" }) { Icon(Icons.Rounded.Close, "Temizle") } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
            val sec: (JSONObject) -> Unit = { c -> secili = SeciliCoin(c.str("id"), c.str("symbol").lowercase()) }
            if (arama.trim().length >= 2) KriptoArama(arama.trim(), sec)
            else {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(KRIPTO_KATEGORILER) { (k, ad) -> Hap(kategori == k, ad) { kategori = k } }
                }
                KriptoListe(kategori, sec)
            }
        }
    }
}

@Composable
private fun CoinSatiri(c: JSONObject, onClick: () -> Unit) {
    Satir(onClick = onClick) {
        Text(c.optInt("rank").takeIf { it > 0 }?.toString() ?: "–", color = Soluk2, fontSize = 12.sp, maxLines = 1, style = Rakam, modifier = Modifier.width(30.dp))
        ResimVeyaEmoji(c.str("image"), "🪙", Modifier.size(34.dp).clip(CircleShape))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(c.str("name"), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(c.str("symbol").uppercase(), color = Soluk, fontSize = 12.sp, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(c.dbl("usd")?.let { para(it) } ?: "—", fontWeight = FontWeight.Medium, style = Rakam)
            c.dbl("ch")?.let { DegisimHapi(it) }
        }
    }
}

/** Yüzde değişim: renkli zemin üzerinde küçük bir hap. */
@Composable
fun DegisimHapi(x: Double?) {
    val r = yuzdeRenk(x)
    Text(yuzde(x), Modifier.padding(top = 3.dp).clip(RoundedCornerShape(6.dp)).background(r.copy(alpha = .12f)).padding(horizontal = 6.dp, vertical = 1.dp),
        color = r, fontSize = 12.sp, fontWeight = FontWeight.Medium, style = Rakam)
}

/** Piyasa değerine göre tüm coinler; aşağı kaydırdıkça 50'şer yüklenir. */
@Composable
private fun KriptoListe(kategori: String, sec: (JSONObject) -> Unit) {
    val coinler = remember(kategori) { mutableStateListOf<JSONObject>() }
    var sayfa by remember(kategori) { mutableIntStateOf(0) }
    var devam by remember(kategori) { mutableStateOf(true) }
    var yukleniyor by remember(kategori) { mutableStateOf(false) }
    var hata by remember(kategori) { mutableStateOf<String?>(null) }
    val kapsam = rememberCoroutineScope()
    fun dahaFazla() {
        if (yukleniyor || !devam) return
        yukleniyor = true; hata = null
        kapsam.launch {
            try {
                val d = Api.get("/api/kripto/top?adet=50&sayfa=${sayfa + 1}" + if (kategori.isNotEmpty()) "&kategori=$kategori" else "")
                val yeni = d.getJSONArray("coinler").harita { it }
                val gorulen = coinler.map { it.str("id") + it.str("symbol") }.toSet()
                coinler.addAll(yeni.filter { (it.str("id") + it.str("symbol")) !in gorulen })
                sayfa++
                devam = d.optBoolean("devam") && yeni.isNotEmpty()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                hata = e.message ?: "Yüklenemedi"
            } finally { yukleniyor = false }
        }
    }
    LaunchedEffect(kategori) { dahaFazla() }
    if (coinler.isEmpty()) {
        if (hata != null) HataKutusu(hata!!) { dahaFazla() } else YukleniyorListe()
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(coinler, key = { i, c -> "$i-${c.str("id")}" }) { i, c ->
            if (i >= coinler.size - 8) LaunchedEffect(coinler.size) { dahaFazla() }
            Box(Modifier.belir(i % 50)) { CoinSatiri(c) { sec(c) } }
        }
        item {
            Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                when {
                    yukleniyor -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Soluk)
                    hata != null -> TextButton({ dahaFazla() }) { Text("$hata • Tekrar dene") }
                    devam -> TextButton({ dahaFazla() }) { Text("Daha fazla yükle") }
                    else -> Text("Hepsi bu kadar • ${coinler.size} coin", color = Soluk, fontSize = 12.sp)
                }
            }
        }
    }
}

/** Yazarken arar (meme coinler dahil CoinGecko'daki tüm coinler). */
@Composable
private fun KriptoArama(sorgu: String, sec: (JSONObject) -> Unit) {
    var gecikmeli by remember { mutableStateOf(sorgu) }
    LaunchedEffect(sorgu) { delay(450); gecikmeli = sorgu }
    val (d, tekrar) = rememberYukleyici(gecikmeli) { Api.get("/api/kripto/ara?q=${Api.q(gecikmeli)}").getJSONArray("coinler").harita { it } }
    DurumGoster(d, tekrar) { liste ->
        if (liste.isEmpty()) BosDurum(Icons.Rounded.SearchOff, "Sonuç yok", "\"$gecikmeli\" diye bir coin bulunamadı.")
        else LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(liste) { i, c -> Box(Modifier.belir(i)) { CoinSatiri(c) { sec(c) } } }
        }
    }
}


@Composable
private fun KriptoDetay(sorgu: String, id: String = "") {
    val idParam = if (id.isNotBlank()) "&id=${Api.q(id)}" else ""
    val (d, tekrar) = rememberYukleyici(sorgu, id) { Api.get("/api/kripto?q=${Api.q(sorgu)}$idParam") }
    DurumGoster(d, tekrar) { c ->
        var aralik by remember { mutableStateOf("7G") }
        LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (c.str("image").isNotBlank()) AsyncImage(c.str("image"), null, Modifier.size(44.dp).clip(CircleShape))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(c.str("name"), fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                        Text(c.str("symbol").uppercase() + (c.dbl("rank")?.let { " · #${it.toInt()}" } ?: ""), color = Soluk, fontSize = 13.sp)
                    }
                }
            }
            item {
                Kart(Modifier.fillMaxWidth()) {
                    KayanMetin(para(c.dbl("usd")), style = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(para(c.dbl("try_"), "₺"), color = Soluk, style = Rakam, fontSize = 14.sp)
                        Spacer(Modifier.width(8.dp)); DegisimHapi(c.dbl("ch24h"))
                        Text(" 24s", color = Soluk2, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("24S", "7G", "30G", "1Y").forEach { a ->
                            Hap(aralik == a, a) { aralik = a }
                        }
                    }
                    val (g, gt) = rememberYukleyici(sorgu, aralik) {
                        val arr = Api.get("/api/kripto/grafik?q=${Api.q(sorgu)}&aralik=$aralik$idParam").getJSONArray("noktalar")
                        (0 until arr.length()).map { arr.getJSONArray(it).getDouble(1).toFloat() }
                    }
                    DurumGoster(g, gt, iskelet = { Parilti(Modifier.fillMaxWidth().height(200.dp)) }) { Grafik(it, Modifier.fillMaxWidth().height(210.dp)) }
                }
            }
            item {
                Kart(Modifier.fillMaxWidth()) {
                    listOf(
                        "1 saat" to yuzde(c.dbl("ch1h")), "7 gün" to yuzde(c.dbl("ch7d")), "30 gün" to yuzde(c.dbl("ch30d")),
                        "Piyasa değeri" to "$" + kisa(c.dbl("mcap")), "24s hacim" to "$" + kisa(c.dbl("vol")),
                        "24s en yüksek" to para(c.dbl("high24")), "24s en düşük" to para(c.dbl("low24")),
                        "Arz" to kisa(c.dbl("supply")), "Maks. arz" to kisa(c.dbl("max_supply")),
                        "Zirve (ATH)" to para(c.dbl("ath")),
                    ).forEachIndexed { i, (k, v) ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Cizgi))
                        Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(k, color = Soluk, fontSize = 14.sp, modifier = Modifier.weight(1f)); Text(v, fontWeight = FontWeight.Medium, fontSize = 14.sp, style = Rakam)
                        }
                    }
                }
            }
            if (c.str("desc").isNotBlank()) item { Kart(Modifier.fillMaxWidth()) { Text(c.str("desc"), color = Soluk, fontSize = 13.sp) } }
        }
    }
}

/** Kendini çizerek beliren fiyat grafiği. */
@Composable
fun Grafik(veri: List<Float>, modifier: Modifier, bicim: (Float) -> String = { para(it.toDouble()) }) {
    if (veri.size < 2) { Text("Grafik verisi yok", color = Soluk); return }
    val renk = if (veri.last() >= veri.first()) Yesil else Kirmizi
    val ilerleme = remember(veri) { Animatable(0f) }
    LaunchedEffect(veri) { ilerleme.animateTo(1f, tween(900, easing = Vurgulu)) }
    val mn = veri.min(); val mx = veri.max(); val ar = (mx - mn).takeIf { it > 0 } ?: 1f
    // Parmakla gezinme: dokunulan noktanın fiyatı
    var secili by remember(veri) { mutableStateOf<Int?>(null) }
    val h = androidx.compose.ui.platform.LocalHapticFeedback.current
    Column(modifier) {
        Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(20.dp)) {
            secili?.let { i ->
                val d = (veri[i] - veri.first()) / veri.first() * 100
                Text("${bicim(veri[i])}  ${yuzde(d.toDouble())}", color = Soluk, fontSize = 13.sp, style = Rakam)
            }
        }
        Canvas(
            Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp)
                .pointerInput(veri) {
                    fun sec(x: Float) {
                        val i = (x / size.width * (veri.size - 1)).roundToInt().coerceIn(0, veri.lastIndex)
                        if (i != secili) { secili = i; h.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) }
                    }
                    awaitEachGesture {
                        val ilk = awaitFirstDown()
                        sec(ilk.position.x)
                        do {
                            val e = awaitPointerEvent()
                            e.changes.firstOrNull()?.let { if (it.pressed) { sec(it.position.x); it.consume() } }
                        } while (e.changes.any { it.pressed })
                        secili = null
                    }
                }
        ) {
            val n = (veri.size * ilerleme.value).toInt().coerceIn(2, veri.size)
            val dx = size.width / (veri.size - 1)
            fun y(v: Float) = size.height - (v - mn) / ar * size.height * .88f - size.height * .06f
            val cizgi = Path(); val alan = Path()
            for (i in 0 until n) {
                val p = Offset(i * dx, y(veri[i]))
                if (i == 0) { cizgi.moveTo(p.x, p.y); alan.moveTo(p.x, size.height); alan.lineTo(p.x, p.y) } else { cizgi.lineTo(p.x, p.y); alan.lineTo(p.x, p.y) }
            }
            alan.lineTo((n - 1) * dx, size.height); alan.close()
            // Başlangıç fiyatı: kesikli yatay çizgi
            drawLine(Color(0x22FFFFFF), Offset(0f, y(veri.first())), Offset(size.width, y(veri.first())), 1.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
            drawPath(alan, Brush.verticalGradient(listOf(renk.copy(alpha = .18f), Color.Transparent)))
            drawPath(cizgi, renk, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            val s = secili
            if (s != null) {
                val p = Offset(s * dx, y(veri[s]))
                drawLine(Color(0x55FFFFFF), Offset(p.x, 0f), Offset(p.x, size.height), 1.dp.toPx())
                drawCircle(Arka, 6.dp.toPx(), p); drawCircle(renk, 4.dp.toPx(), p)
            } else {
                val p = Offset((n - 1) * dx, y(veri[n - 1]))
                drawCircle(renk.copy(alpha = .25f), 7.dp.toPx(), p); drawCircle(renk, 3.5.dp.toPx(), p)
            }
        }
    }
}

// ================================= DÖVİZ ================================= //
@Composable
fun DovizEkrani() {
    val (d, tekrar) = rememberYukleyici { Api.get("/api/doviz") }
    DurumGoster(d, tekrar) { r ->
        LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            r.optJSONObject("altin")?.let { a ->
                item {
                    Kart(Modifier.fillMaxWidth(), renk = Sari.copy(alpha = .18f)) {
                        Text("🥇 Altın", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                        Spacer(Modifier.height(8.dp))
                        Row { Text("Gram", color = Soluk, modifier = Modifier.weight(1f)); Text(para(a.dbl("gram_tl"), "₺"), fontWeight = FontWeight.SemiBold) }
                        Row { Text("Çeyrek (yaklaşık)", color = Soluk, modifier = Modifier.weight(1f)); Text(para(a.dbl("ceyrek_tl"), "₺"), fontWeight = FontWeight.SemiBold) }
                        Row { Text("Ons", color = Soluk, modifier = Modifier.weight(1f)); Text(para(a.dbl("ons_usd")), fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
            items(r.getJSONArray("kurlar").harita { it }) { k ->
                Satir {
                    ResimVeyaEmoji(k.str("bayrak_url"), k.str("bayrak"), Modifier.width(42.dp).height(30.dp).clip(RoundedCornerShape(6.dp)), 26, ContentScale.Crop)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text(k.str("kod"), fontWeight = FontWeight.SemiBold); Text(k.str("ad"), color = Soluk, fontSize = 12.sp) }
                    Text(para(k.dbl("tl"), "₺"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                }
            }
        }
    }
}

// ================================= HAVA ================================= //
@Composable
fun HavaEkrani() {
    var sehir by remember { mutableStateOf("İstanbul") }
    Column {
        AramaKutusu("", "Şehir ara: Ankara, İzmir, Berlin…") { sehir = it }
        val (d, tekrar) = rememberYukleyici(sehir) { Api.get("/api/hava?sehir=${Api.q(sehir)}") }
        DurumGoster(d, tekrar) { h ->
            val t = rememberInfiniteTransition(label = "hava")
            val y by t.animateFloat(-6f, 6f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y")
            LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Kart(Modifier.fillMaxWidth(), renk = Mavi.copy(alpha = .2f)) {
                        Text(h.str("yer"), color = Soluk)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ResimVeyaEmoji(h.str("ikon_url"), h.str("ikon"), Modifier.size(100.dp).offset(y = y.dp), 64)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("${h.optDouble("sicaklik").toInt()}°", fontSize = 52.sp, fontWeight = FontWeight.SemiBold)
                                Text(h.str("durum"), fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Text("Hissedilen ${h.optDouble("hissedilen").toInt()}° • Nem %${h.optInt("nem")} • Rüzgar ${h.optDouble("ruzgar").toInt()} km/s", color = Soluk, fontSize = 13.sp)
                    }
                }
                items(h.getJSONArray("gunler").harita { it }) { g ->
                    val tarih = try { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(g.str("tarih")) } catch (_: Exception) { null }
                    Satir {
                        Text(tarih?.let { SimpleDateFormat("EEEE", Locale("tr")).format(it) } ?: g.str("tarih"), modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        ResimVeyaEmoji(g.str("ikon_url"), g.str("ikon"), Modifier.size(40.dp), 22); Spacer(Modifier.width(4.dp))
                        Text("💧%${g.optInt("yagis")}", color = Mavi, fontSize = 12.sp, modifier = Modifier.width(56.dp))
                        Text("${g.optDouble("min").toInt()}° / ${g.optDouble("max").toInt()}°", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

// ================================= DEPREM ================================= //
@Composable
fun DepremEkrani() {
    val (d, tekrar) = rememberYukleyici { Api.get("/api/deprem") }
    val uri = LocalUriHandler.current
    DurumGoster(d, tekrar) { r ->
        LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text("Kaynak: ${r.str("kaynak")} • son 30 deprem", color = Soluk, fontSize = 12.sp) }
            items(r.getJSONArray("depremler").harita { it }) { q ->
                val b = q.optDouble("buyukluk")
                val renk = when { b >= 5 -> Kirmizi; b >= 4 -> Color(0xFFFF8A3D); b >= 3 -> Sari; else -> Yesil }
                Satir(onClick = { uri.openUri("https://maps.google.com/?q=${q.optDouble("enlem")},${q.optDouble("boylam")}") }) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(renk.copy(alpha = .25f)), contentAlignment = Alignment.Center) {
                        Text("%.1f".format(b), fontWeight = FontWeight.SemiBold, color = renk, fontSize = 18.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(q.str("yer"), fontWeight = FontWeight.SemiBold, maxLines = 2)
                        Text("${once(q.optLong("zaman"))} • ${q.optDouble("derinlik")} km derinlik", color = Soluk, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

// ================================= HABER ================================= //
@Composable
fun HaberEkrani() {
    var konu by remember { mutableStateOf("") }
    val uri = LocalUriHandler.current
    Column {
        AramaKutusu("", "Konu ara (boş = gündem)") { konu = it }
        val (d, tekrar) = rememberYukleyici(konu) { Api.get("/api/haber" + if (konu.isNotBlank()) "?q=${Api.q(konu)}" else "").getJSONArray("haberler").harita { it } }
        DurumGoster(d, tekrar) { liste ->
            LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(liste) { h ->
                    Satir(onClick = { runCatching { uri.openUri(h.str("link")) } }) {
                        Column {
                            Text(h.str("baslik"), fontWeight = FontWeight.SemiBold)
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                ResimVeyaEmoji(h.str("logo"), "📰", Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)), 12)
                                Spacer(Modifier.width(6.dp))
                                Text(h.str("kaynak"), color = Mavi, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ================================= ROBLOX ================================= //
@Composable
fun RobloxEkrani() {
    var sekme by remember { mutableIntStateOf(0) }
    Column {
        TabRow(sekme, containerColor = Color.Transparent, contentColor = Color.White, modifier = Modifier.padding(horizontal = 16.dp)) {
            listOf("Limitedlar", "Popüler oyunlar", "Kullanıcı ara").forEachIndexed { i, t ->
                Tab(sekme == i, { sekme = i }, text = { Text(t, fontWeight = FontWeight.SemiBold) })
            }
        }
        Spacer(Modifier.height(8.dp))
        when (sekme) { 0 -> RobloxLimitedlar(); 1 -> RobloxPopuler(); else -> RobloxKullaniciAra() }
    }
}

@Composable
private fun RobloxKullaniciAra() {
    var sorgu by remember { mutableStateOf<String?>(null) }
    val uri = LocalUriHandler.current
    Column {
        key(sorgu) { AramaKutusu(sorgu ?: "", "Roblox kullanıcı adı yaz…") { sorgu = it } }
        val q = sorgu
        if (q == null) {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.foundation.Image(RobloxLogo, null, Modifier.size(72.dp))
                Spacer(Modifier.height(12.dp))
                Text("Bir kullanıcı adı yaz; profilini, avatarını ve takipçilerini göstereyim.", color = Soluk)
            }
            return@Column
        }
        val (d, tekrar) = rememberYukleyici(q) { Api.get("/api/roblox/kullanici?q=${Api.q(q)}") }
        DurumGoster(d, tekrar) { r ->
            val k = r.optJSONObject("kullanici")
            val benzer = r.optJSONArray("sonuclar")?.harita { it }.orEmpty()
            LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (k != null) item {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF00B06F).copy(alpha = .35f), Yuzey.copy(alpha = .95f)))).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ResimVeyaEmoji(k.str("avatar"), "🧍", Modifier.size(200.dp), 80)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(k.str("gorunen"), fontWeight = FontWeight.SemiBold, fontSize = 22.sp)
                            if (k.optBoolean("dogrulanmis")) Text(" ✔️", color = Mavi)
                        }
                        Text("@${k.str("ad")} • ID ${k.optLong("id")}", color = Soluk, fontSize = 13.sp)
                        if (k.optBoolean("banli")) Text("Bu hesap banlı", color = Kirmizi, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            listOf("Arkadaş" to "arkadas", "Takipçi" to "takipci", "Takip" to "takip").forEach { (ad, a) ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(if (k.isNull(a)) "—" else kisa(k.optDouble(a)), fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                                    Text(ad, color = Soluk, fontSize = 12.sp)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("📅 Katılım: ${k.str("katilim")}", color = Soluk, fontSize = 13.sp)
                        if (k.str("aciklama").isNotBlank()) Text(k.str("aciklama"), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp), maxLines = 6)
                        Spacer(Modifier.height(12.dp))
                        Button({ runCatching { uri.openUri(k.str("link")) } }, shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B06F))) { Text("Roblox'ta profili aç", fontWeight = FontWeight.SemiBold) }
                    }
                }
                if (k == null && benzer.isEmpty()) item { Text("Kullanıcı bulunamadı. 🤷", color = Soluk, modifier = Modifier.padding(16.dp)) }
                if (benzer.isNotEmpty()) item { Text(if (k == null) "Bunu mu demek istedin?" else "Benzer kullanıcılar", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp)) }
                items(benzer) { b ->
                    Satir(onClick = { sorgu = b.str("ad") }) {
                        ResimVeyaEmoji(b.str("kafa"), "🧍", Modifier.size(44.dp).clip(CircleShape).background(Yuzey2), 22)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(b.str("gorunen") + if (b.optBoolean("dogrulanmis")) " ✔️" else "", fontWeight = FontWeight.SemiBold)
                            Text("@${b.str("ad")}", color = Soluk, fontSize = 12.sp)
                        }
                        Text("›", fontSize = 22.sp, color = Soluk)
                    }
                }
            }
        }
    }
}

@Composable
private fun RobloxPopuler() {
    val (d, tekrar) = rememberYukleyici { Api.get("/api/roblox/top").getJSONArray("oyunlar").harita { it } }
    val uri = LocalUriHandler.current
    DurumGoster(d, tekrar, iskelet = { YukleniyorListe(4, 180) }) { liste ->
        LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(liste) { i, o ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Yuzey.copy(alpha = .9f)).clickable { runCatching { uri.openUri(o.str("link")) } }) {
                    Box {
                        AsyncImage(o.str("kapak"), o.str("ad"), Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentScale = ContentScale.Crop)
                        Text(
                            "#${i + 1}", Modifier.padding(10.dp).clip(RoundedCornerShape(10.dp)).background(Arka.copy(alpha = .75f)).padding(horizontal = 10.dp, vertical = 4.dp),
                            fontWeight = FontWeight.SemiBold, color = Sari,
                        )
                    }
                    Column(Modifier.padding(14.dp)) {
                        Text(o.str("ad"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("👤 ${o.str("yapimci")}", color = Soluk, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("${kisa(o.optDouble("aktif"))} aktif", fontWeight = FontWeight.SemiBold, color = Yesil, fontSize = 13.sp)
                            Text("${kisa(o.optDouble("ziyaret"))}", color = Soluk, fontSize = 13.sp)
                            Text("${kisa(o.optDouble("favori"))}", color = Soluk, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

// ================================= VALORANT ================================= //
@Composable
fun ValorantEkrani() {
    var sorgu by remember { mutableStateOf<String?>(null) }
    var oynatilan by remember { mutableStateOf<Pair<String, String>?>(null) }
    oynatilan?.let { (baslik, url) -> VideoDiyalogu(baslik, url) { oynatilan = null } }
    Column {
        AramaKutusu("", "Skin ara: reaver vandal, asil 3.0…") { sorgu = it }
        val s = sorgu
        if (s == null) {
            Text("Bir skin adı yaz, VP fiyatını ve görselini göstereyim.", color = Soluk, modifier = Modifier.padding(24.dp))
        } else {
            val (d, tekrar) = rememberYukleyici(s) { Api.get("/api/valorant?q=${Api.q(s)}").getJSONArray("skinler").harita { it } }
            DurumGoster(d, tekrar, iskelet = { YukleniyorListe(3, 160) }) { liste ->
                if (liste.isEmpty()) Text("Skin bulunamadı. 🤷", color = Soluk, modifier = Modifier.padding(24.dp))
                LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(liste) { k ->
                        val renk = hexRenk(k.str("renk")) ?: Mor
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                                .background(Brush.linearGradient(listOf(renk.copy(alpha = .35f), Yuzey.copy(alpha = .95f)))).padding(16.dp)
                        ) {
                            AsyncImage(k.str("resim"), k.str("ad"), Modifier.fillMaxWidth().height(110.dp), contentScale = ContentScale.Fit)
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    if (k.optBoolean("yeni")) {
                                        Text("🆕 YENİ", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Sari,
                                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Sari.copy(alpha = .2f)).padding(horizontal = 6.dp, vertical = 1.dp))
                                    }
                                    Text(k.str("ad"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                                    Text(k.str("silah") + (k.str("seviye").takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""), color = Soluk, fontSize = 12.sp)
                                }
                                if (k.str("seviye_ikon").isNotBlank()) AsyncImage(k.str("seviye_ikon"), null, Modifier.size(28.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (k.isNull("vp")) "—" else (if (k.optBoolean("yaklasik")) "~" else "") + "${k.optInt("vp")} VP",
                                    fontWeight = FontWeight.SemiBold, color = Sari, fontSize = 18.sp,
                                )
                            }
                            if (k.str("not").isNotBlank()) Text(k.str("not"), color = Soluk, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                            val videolar = k.optJSONArray("videolar")?.harita { it }.orEmpty()
                            if (videolar.isNotEmpty()) {
                                Text("Oyun içi videolar", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(videolar) { v ->
                                        AssistChip(
                                            onClick = { oynatilan = "${k.str("ad")} • ${v.str("ad")}" to v.str("url") },
                                            label = { Text("▶ ${v.str("ad")}", fontSize = 12.sp) },
                                            colors = AssistChipDefaults.assistChipColors(containerColor = Arka.copy(alpha = .55f), labelColor = Color.White),
                                        )
                                    }
                                }
                            }
                            val varyant = k.optJSONArray("varyantlar")
                            if (varyant != null && varyant.length() > 1) {
                                LazyRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items((0 until varyant.length()).map { varyant.getString(it) }) { url ->
                                        AsyncImage(url, null, Modifier.width(110.dp).height(48.dp).clip(RoundedCornerShape(10.dp)).background(Arka.copy(alpha = .5f)).padding(4.dp), contentScale = ContentScale.Fit)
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
