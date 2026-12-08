package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.cuzdan.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface CEkran {
    data object Portfoy : CEkran
    data class Detay(val v: Varlik) : CEkran
    data class Al(val v: Varlik) : CEkran
    data class Gonder(val v: Varlik) : CEkran
    data class Bekleyen(val v: Varlik, val txid: String) : CEkran
    data class Sec(val gonder: Boolean) : CEkran
    data object Ayarlar : CEkran
    data object TokenEkle : CEkran
    data object Yedekle : CEkran
}

// --------------------------------- biçim --------------------------------- //
private val TR = DecimalFormatSymbols(Locale("tr", "TR"))

fun miktarYazi(x: BigDecimal, en: Int = 8): String =
    DecimalFormat("#,##0." + "#".repeat(en), TR).apply { roundingMode = RoundingMode.DOWN }.format(x)

private fun fiat(x: Double?): String = when {
    Cuzdan.gizli -> "••••"
    x == 0.0 -> if (Cuzdan.tl) "0,00 ₺" else "$0,00"
    Cuzdan.tl -> para(x, "₺")
    else -> para(x)
}
private fun kisaAdres(a: String) = if (a.length > 16) a.take(8) + "…" + a.takeLast(6) else a

/** Ekrandan girilen tutarı ("0,5" / "1.25") en küçük birime çevirir. */
fun tutarCoz(s: String, ondalik: Int): BigInteger? {
    val t = s.trim().replace(" ", "").replace(',', '.')
    if (t.isEmpty() || t.count { it == '.' } > 1) return null
    val d = t.toBigDecimalOrNull() ?: return null
    if (d.signum() <= 0 || d.stripTrailingZeros().scale() > ondalik) return null
    return d.taban(ondalik)
}

// --------------------------------- kök --------------------------------- //
@Composable
fun CuzdanEkrani(kapat: () -> Unit) {
    CanliArkaPlan {
        if (Cuzdan.hesap == null) { CuzdanKurulum(kapat); return@CanliArkaPlan }
        val yigin = remember { mutableStateListOf<CEkran>(CEkran.Portfoy) }
        var ileri by remember { mutableStateOf(true) }
        val git: (CEkran) -> Unit = { ileri = true; yigin.add(it) }
        val geri: () -> Unit = { ileri = false; if (yigin.size > 1) yigin.removeAt(yigin.lastIndex) else kapat() }
        GeriTusu(true, geri)

        // Açıkken bakiyeleri düzenli yenile
        LaunchedEffect(Cuzdan.hesap) { while (true) { runCatching { Cuzdan.yenile() }; delay(60_000) } }

        AnimatedContent(
            yigin.last(),
            transitionSpec = {
                val y = if (ileri) 1 else -1
                (slideInHorizontally(tween(340, easing = Vurgulu)) { y * it / 5 } + fadeIn(tween(220, 60))) togetherWith
                    (slideOutHorizontally(tween(280, easing = Vurgulu)) { -y * it / 10 } + fadeOut(tween(120)))
            },
            label = "cuzdan",
        ) { e ->
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                when (e) {
                    CEkran.Portfoy -> Portfoy(git, kapat)
                    is CEkran.Detay -> Detay(e.v, git, geri)
                    is CEkran.Al -> Al(e.v, geri)
                    is CEkran.Gonder -> Gonder(e.v, geri) { h -> yigin.removeAt(yigin.lastIndex); git(CEkran.Bekleyen(e.v, h)) }
                    is CEkran.Bekleyen -> BekleyenIslem(e.v, e.txid, geri)
                    is CEkran.Sec -> VarlikSec(e.gonder, geri) { v -> yigin.removeAt(yigin.lastIndex); git(if (e.gonder) CEkran.Gonder(v) else CEkran.Al(v)) }
                    CEkran.Ayarlar -> Ayarlar(git, geri)
                    CEkran.TokenEkle -> TokenEkle(geri)
                    CEkran.Yedekle -> YedekleEkrani(geri)
                }
            }
        }
    }
}

// ------------------------------ varlık simgesi ------------------------------ //
@Composable
fun VarlikLogo(v: Varlik, boyut: Dp = 42.dp) {
    Box(Modifier.size(boyut)) {
        ResimVeyaEmoji(v.logo.ifBlank { null }, "🪙", Modifier.size(boyut).clip(CircleShape).background(Yuzey3), emojiBoyut = (boyut.value / 2).toInt())
        // Ağ rozeti: tokenlerde ve L2'lerdeki ETH'de hangi ağda olduğunu gösterir
        if (!v.yerel || v.zincir == Zincir.BASE || v.zincir == Zincir.ARBITRUM || v.zincir == Zincir.OPTIMISM) {
            ResimVeyaEmoji(
                v.zincir.logo, "", Modifier.size(boyut * .42f).align(Alignment.BottomEnd).clip(CircleShape)
                    .border(2.dp, Arka, CircleShape).background(Color.White),
            )
        }
    }
}

private fun agEtiketi(v: Varlik) = if (v.yerel && v.zincir !in setOf(Zincir.BASE, Zincir.ARBITRUM, Zincir.OPTIMISM)) v.ad else "${v.sembol} · ${v.zincir.ad}"

// --------------------------------- portföy --------------------------------- //
@Composable
private fun Portfoy(git: (CEkran) -> Unit, kapat: () -> Unit) {
    val kapsam = rememberCoroutineScope()
    var sifirGizle by remember { mutableStateOf(false) }
    UstCubuk("Cüzdan", sag = {
        IconButton({ Cuzdan.gizli = !Cuzdan.gizli }) { Icon(if (Cuzdan.gizli) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Gizle") }
        IconButton({ git(CEkran.Ayarlar) }) { Icon(Icons.Rounded.Settings, "Ayarlar") }
    }, geri = kapat)

    // Yedeklenmemiş cüzdan: ara ara (6 saatte bir) açılır uyarı
    var hatirlat by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(800); if (Cuzdan.hatirlatmaZamani()) { hatirlat = true; Cuzdan.hatirlatildi() } }
    if (hatirlat) {
        AlertDialog(
            onDismissRequest = { hatirlat = false },
            icon = { Icon(Icons.Rounded.Key, null, tint = Sari) },
            title = { Text("Cüzdanını yedekle", textAlign = TextAlign.Center) },
            text = {
                Text(
                    "12 kurtarma kelimeni henüz yedeklemedin. Telefonun kaybolur, bozulur ya da uygulama silinirse " +
                        "cüzdandaki her şey kaybolur. 2 dakikanı alır.",
                    textAlign = TextAlign.Center,
                )
            },
            confirmButton = { Button({ hatirlat = false; git(CEkran.Yedekle) }) { Text("Şimdi yedekle") } },
            dismissButton = { TextButton({ hatirlat = false }) { Text("Sonra hatırlat") } },
        )
    }

    val liste = Cuzdan.varliklar
        .filter { !sifirGizle || Cuzdan.miktar(it).signum() > 0 }
        .sortedWith(compareByDescending<Varlik> { Cuzdan.deger(it) }.thenByDescending { Cuzdan.miktar(it).signum() })

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp).belir(0)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Toplam bakiye", color = Soluk, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    // ₺ / $ seçici: kayan hap
                    Box(Modifier.width(76.dp).height(30.dp).clip(CircleShape).background(Yuzey2).padding(3.dp)) {
                        val x by animateDpAsState(if (Cuzdan.tl) 0.dp else 35.dp, spring(.8f, Spring.StiffnessMedium), label = "pb")
                        Box(Modifier.offset(x = x).width(35.dp).fillMaxHeight().clip(CircleShape).background(Yuzey3))
                        Row(Modifier.fillMaxSize()) {
                            listOf(true to "₺", false to "$").forEach { (t, sim) ->
                                Box(Modifier.weight(1f).fillMaxHeight().clickableSade { Cuzdan.tl = t }, contentAlignment = Alignment.Center) {
                                    Text(sim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (Cuzdan.tl == t) Metin else Soluk2)
                                }
                            }
                        }
                    }
                }
                KayanMetin(fiat(Cuzdan.toplam), Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1.2).sp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(24.dp)) {
                    val dg = Cuzdan.toplamDegisim
                    if (!Cuzdan.gizli && dg != null) { DegisimHapi(dg); Text("  son 24 saat", color = Soluk2, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp)) }
                    Spacer(Modifier.weight(1f))
                    AnimatedVisibility(Cuzdan.yukleniyor, enter = fadeIn(), exit = fadeOut()) { CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 1.5.dp, color = Soluk) }
                }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).belir(1), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EylemDugmesi(Icons.Rounded.ArrowUpward, "Gönder", Modifier.weight(1f), ana = true) { git(CEkran.Sec(true)) }
                EylemDugmesi(Icons.Rounded.ArrowDownward, "Al", Modifier.weight(1f)) { git(CEkran.Sec(false)) }
                EylemDugmesi(Icons.Rounded.Refresh, "Yenile", Modifier.weight(1f)) { kapsam.launch { Cuzdan.yenile() } }
                EylemDugmesi(Icons.Rounded.Add, "Token", Modifier.weight(1f)) { git(CEkran.TokenEkle) }
            }
        }
        if (Cuzdan.hesap?.eksik == true) item { YeniAglarSeridi() }
        if (!Cuzdan.yedeklendi) item { YedekSeridi { git(CEkran.Yedekle) } }
        Cuzdan.hata?.let { h -> item { Text(h, color = Sari, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) } }
        if (Cuzdan.bekleyenler.isNotEmpty()) {
            item { BolumBasligi("Bekleyen işlemler") }
            items(Cuzdan.bekleyenler, key = { "b-" + it.txid }) { b ->
                Box(Modifier.animateItem()) { BekleyenSatiri(b) { git(CEkran.Bekleyen(b.varlik, b.txid)) } }
            }
        }
        item {
            BolumBasligi("Varlıklar") { Hap(sifirGizle, "Sıfırları gizle") { sifirGizle = !sifirGizle } }
        }
        itemsIndexed(liste, key = { _, v -> v.id }) { i, v -> Box(Modifier.animateItem().belir(i + 2)) { VarlikSatiri(v) { git(CEkran.Detay(v)) } } }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp), horizontalArrangement = Arrangement.Center) {
                Icon(Icons.Rounded.Lock, null, Modifier.padding(top = 1.dp).size(13.dp), tint = Soluk2)
                Spacer(Modifier.width(6.dp))
                Text(
                    "Anahtarların yalnızca bu cihazda, şifreyle kilitli. Kelimelerini isteyen herkes dolandırıcıdır.",
                    color = Soluk2, fontSize = 12.sp, lineHeight = 16.sp,
                )
            }
        }
    }
}

@Composable
private fun EylemDugmesi(ikon: androidx.compose.ui.graphics.vector.ImageVector, ad: String, modifier: Modifier = Modifier, ana: Boolean = false, tikla: () -> Unit) {
    Column(
        modifier.basilabilir(.94f, onClick = tikla).clip(RoundedCornerShape(16.dp)).background(if (ana) Mor else Yuzey)
            .then(if (ana) Modifier else Modifier.border(1.dp, Cizgi, RoundedCornerShape(16.dp))).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(ikon, ad, Modifier.size(20.dp), tint = if (ana) Arka else Metin)
        Text(ad, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (ana) Arka else Metin, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun VarlikSatiri(v: Varlik, tikla: () -> Unit) {
    val m = Cuzdan.miktar(v)
    val f = Cuzdan.fiyatlar[v.id]
    Row(
        Modifier.fillMaxWidth().basilabilir(.98f, titresim = false, onClick = tikla).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VarlikLogo(v, 40.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(agEtiketi(v), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(fiat(Cuzdan.fiyat(v)), color = Soluk, fontSize = 13.sp, style = Rakam)
                if (f?.degisim != null) Text("  " + yuzde(f.degisim), color = yuzdeRenk(f.degisim), fontSize = 13.sp, style = Rakam)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(if (Cuzdan.gizli) "••••" else fiat(Cuzdan.deger(v)).takeIf { f != null && m.signum() > 0 } ?: (miktarYazi(m, 6) + " " + v.sembol),
                fontWeight = FontWeight.Medium, color = if (m.signum() > 0) Metin else Soluk2, maxLines = 1, style = Rakam)
            if (f != null && m.signum() > 0 && !Cuzdan.gizli) Text(miktarYazi(m, 6) + " " + v.sembol, color = Soluk, fontSize = 13.sp, style = Rakam, maxLines = 1)
        }
    }
}

@Composable
private fun BekleyenSatiri(b: Cuzdan.Bekleyen, tikla: () -> Unit) {
    val v = b.varlik
    val nabiz = rememberInfiniteTransition(label = "nabiz")
    val a by nabiz.animateFloat(.35f, 1f, infiniteRepeatable(tween(900, easing = Vurgulu), RepeatMode.Reverse), label = "a")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).basilabilir(.98f, onClick = tikla)
            .clip(RoundedCornerShape(18.dp)).background(Yuzey).border(1.dp, Sari.copy(alpha = .30f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            VarlikLogo(v, 38.dp)
            Box(Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape).background(Arka).padding(2.dp).clip(CircleShape).background(Sari.copy(alpha = a)))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                when (b.tur) { "iptal" -> "Geri çekiliyor"; "hizlandir" -> "Hızlandırıldı · bekliyor"; else -> "Gönderiliyor" },
                fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            Text(
                (if (b.tur == "iptal") "Kendi adresine" else "Kime: " + kisaAdres(b.alici)) + " · " + tarih(b.zaman),
                color = Soluk, fontSize = 12.sp, maxLines = 1,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(if (Cuzdan.gizli) "••••" else miktarYazi(BigInteger.valueOf(b.miktar).birim(8), 8) + " " + v.sembol,
                fontWeight = FontWeight.SemiBold, style = Rakam, maxLines = 1, color = if (b.tur == "iptal") Metin else Kirmizi)
            if (b.tur != "iptal") Text("Dokun: geri çek / hızlandır", color = Sari, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun VarlikSec(gonder: Boolean, geri: () -> Unit, sec: (Varlik) -> Unit) {
    UstCubuk(if (gonder) "Ne göndereceksin?" else "Ne alacaksın?", geri = geri)
    var ara by remember { mutableStateOf("") }
    OutlinedTextField(ara, { ara = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Ara: BTC, USDT, Base…") },
        leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, shape = CircleShape, colors = alanRenkleri())
    val l = Cuzdan.varliklar.filter {
        val q = ara.trim().lowercase()
        q.isEmpty() || it.sembol.lowercase().contains(q) || it.ad.lowercase().contains(q) || it.zincir.ad.lowercase().contains(q)
    }.let { if (gonder) it.sortedByDescending { v -> Cuzdan.miktar(v).signum() } else it }
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) { itemsIndexed(l, key = { _, v -> v.id }) { i, v -> Box(Modifier.animateItem().belir(i)) { VarlikSatiri(v) { sec(v) } } } }
}

// --------------------------------- detay --------------------------------- //
@Composable
private fun Detay(v: Varlik, git: (CEkran) -> Unit, geri: () -> Unit) {
    val uri = LocalUriHandler.current
    val adres = Cuzdan.adres(v)
    UstCubuk(agEtiketi(v), geri = geri)
    val (d, tekrar) = rememberYukleyici(v.id) { Cuzdan.gecmis(v) }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                VarlikLogo(v, 72.dp)
                Spacer(Modifier.height(12.dp))
                KayanMetin(if (Cuzdan.gizli) "••••" else miktarYazi(Cuzdan.miktar(v)) + " " + v.sembol, style = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.8).sp))
                Text(fiat(Cuzdan.deger(v)), color = Soluk, style = Rakam)
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EylemDugmesi(Icons.Rounded.ArrowUpward, "Gönder", Modifier.weight(1f), ana = true) { git(CEkran.Gonder(v)) }
                    EylemDugmesi(Icons.Rounded.ArrowDownward, "Al", Modifier.weight(1f)) { git(CEkran.Al(v)) }
                }
                Spacer(Modifier.height(10.dp))
                Kart(Modifier.fillMaxWidth()) {
                    Bilgi("Ağ", v.zincir.ad)
                    Cuzdan.fiyat(v)?.let { Bilgi("Fiyat", fiat(it) + "  " + yuzde(Cuzdan.fiyatlar[v.id]?.degisim)) }
                    v.sozlesme?.let { Bilgi("Sözleşme", kisaAdres(it)) }
                    Bilgi("Adresin", kisaAdres(adres))
                }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("İşlem geçmişi", fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                TextButton({ uri.openUri(v.zincir.adresLinki(if (v.yerel) adres else "$adres")) }) {
                    Text("Gezginde aç"); Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp))
                }
            }
        }
        item {
            DurumGoster(d, tekrar, iskelet = { YukleniyorListe(3, 60) }) { l ->
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        l == null -> Text("Bu ağın geçmişi uygulamada gösterilemiyor. \"Gezginde aç\" ile bakabilirsin.", color = Soluk, fontSize = 13.sp)
                        l.isEmpty() -> Text("Henüz işlem yok. \"Al\" ile adresini paylaş ve ilk kriptonu al!", color = Soluk, fontSize = 13.sp)
                        else -> l.take(30).forEach { i ->
                            val yonet = if (i.hizlandirilabilir) ({ git(CEkran.Bekleyen(v, i.hash)) }) else null
                            IslemSatiri(v, i, hizlandir = yonet) { yonet?.invoke() ?: uri.openUri(v.zincir.islemLinki(i.hash)) }
                        }
                    }
                }
            }
        }
        if (v.ozel) item {
            TextButton({ Cuzdan.tokenSil(v); geri() }, Modifier.padding(16.dp)) { Text("Bu tokeni listeden kaldır", color = Kirmizi) }
        }
    }
}

@Composable
private fun Bilgi(a: String, b: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(a, color = Soluk, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(b, fontWeight = FontWeight.Medium, fontSize = 14.sp, textAlign = TextAlign.End, style = Rakam)
    }
}

@Composable
private fun IslemSatiri(v: Varlik, i: Islem, hizlandir: (() -> Unit)? = null, tikla: () -> Unit) {
    val giden = i.miktar.signum() < 0
    Column(
        Modifier.fillMaxWidth().basilabilir(.98f, titresim = false, onClick = tikla).clip(RoundedCornerShape(16.dp)).background(Yuzey)
            .border(1.dp, if (hizlandir != null) Sari.copy(alpha = .35f) else Cizgi, RoundedCornerShape(16.dp)).padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Yuzey3), contentAlignment = Alignment.Center) {
                Icon(if (giden) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, null, Modifier.size(18.dp), tint = if (giden) Soluk else Yesil)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text((if (giden) "Gönderildi" else "Alındı") + if (!i.onayli) " · ⏳ bekliyor" else if (!i.basarili) " · ❌ başarısız" else "", fontWeight = FontWeight.SemiBold)
                Text((if (i.karsi.isBlank()) "" else (if (giden) "Kime: " else "Kimden: ") + kisaAdres(i.karsi) + " · ") + tarih(i.zaman), color = Soluk, fontSize = 12.sp, maxLines = 1)
            }
            Text(
                if (Cuzdan.gizli) "••••" else (if (giden) "-" else "+") + miktarYazi(i.miktar.abs().birim(v.ondalik), 6),
                color = if (giden) Kirmizi else Yesil, fontWeight = FontWeight.SemiBold,
            )
        }
        if (hizlandir != null) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Geri çekebilir ya da hızlandırabilirsin.", color = Soluk, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Row(
                    Modifier.basilabilir(.94f, onClick = hizlandir).clip(CircleShape).background(Sari.copy(alpha = .14f))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, null, Modifier.size(16.dp), tint = Sari)
                    Spacer(Modifier.width(4.dp))
                    Text("RBF", color = Sari, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ------------------------------ ücret seçici ------------------------------ //
/** 0,165 → "0,165" • 3.0 → "3" */
internal fun oranYazi(d: Double): String =
    BigDecimal.valueOf(d).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',')

private fun oranBirimi(v: Varlik) = if (v.zincir == Zincir.LTC) "lit/vB" else "sat/vB"

/** Hız seçenekleri + "Özel" oran girişi. Seçilen oranı (ya da geçersizse null) döner. */
@Composable
private fun HizSecici(
    v: Varlik, secenekler: List<Pair<String, Double?>>, secili: Int, sec: (Int) -> Unit,
    ozel: String, ozelDegis: (String) -> Unit, taban: Double,
) {
    val birim = oranBirimi(v)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Yuzey).border(1.dp, Cizgi, RoundedCornerShape(16.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        (secenekler.map { it.first to it.second?.let(::oranYazi) } + ("Özel" to "✎")).forEachIndexed { i, (ad, deger) ->
            val aktif = secili == i
            val arka by animateColorAsState(if (aktif) Yuzey3 else Color.Transparent, tween(220, easing = Vurgulu), label = "hiz")
            Column(
                Modifier.weight(1f).basilabilir(.95f) { sec(i) }.clip(RoundedCornerShape(12.dp)).background(arka).padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(ad, fontSize = 12.sp, fontWeight = if (aktif) FontWeight.SemiBold else FontWeight.Medium, color = if (aktif) Metin else Soluk, maxLines = 1)
                Text(deger ?: "…", fontSize = 13.sp, style = Rakam, fontWeight = FontWeight.SemiBold, color = if (aktif) Metin else Soluk2, maxLines = 1)
            }
        }
    }
    Text(birim + " · ne kadar yüksekse o kadar hızlı onaylanır", color = Soluk2, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
    AnimatedVisibility(secili == secenekler.size, enter = expandVertically(tween(260, easing = Vurgulu)) + fadeIn(), exit = shrinkVertically(tween(200)) + fadeOut()) {
        val d = ozel.replace(',', '.').toDoubleOrNull()
        OutlinedTextField(
            ozel, { t -> ozelDegis(t.filter { it.isDigit() || it == ',' || it == '.' }.take(8)) }, Modifier.fillMaxWidth().padding(top = 8.dp),
            label = { Text("Özel oran ($birim)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            isError = ozel.isNotBlank() && (d == null || d < taban),
            supportingText = { if (ozel.isNotBlank() && (d == null || d < taban)) Text("En az ${oranYazi(taban)} $birim") },
            singleLine = true, shape = RoundedCornerShape(16.dp),
        )
    }
}

/** Seçici durumundan oran: hazır seçenek ya da geçerli özel değer. */
private fun seciliOran(secenekler: List<Pair<String, Double?>>, secili: Int, ozel: String, taban: Double): Double? =
    if (secili < secenekler.size) secenekler[secili].second
    else ozel.replace(',', '.').toDoubleOrNull()?.takeIf { it >= taban }

private fun tarih(s: Long) = if (s <= 0) "" else SimpleDateFormat("d MMM HH:mm", Locale("tr")).format(Date(s * 1000))

// ---------------------------------- al ---------------------------------- //
@Composable
private fun Al(v: Varlik, geri: () -> Unit) {
    val adres = Cuzdan.adres(v)
    val pano = LocalClipboardManager.current
    var kopyalandi by remember { mutableStateOf(false) }
    LaunchedEffect(kopyalandi) { if (kopyalandi) { delay(2000); kopyalandi = false } }
    UstCubuk("${v.sembol} al", geri = geri)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!Cuzdan.yedeklendi) Text(
            "Para almadan önce kurtarma kelimelerini yedeklemeni öneririz (Cüzdanım → Şimdi yedekle).",
            color = Kirmizi, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 12.dp),
        )
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Sari.copy(alpha = .15f)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("⚠️", fontSize = 20.sp); Spacer(Modifier.width(8.dp))
            Text(
                when {
                    v.zincir.tur == Tur.UTXO -> "Bu adrese sadece ${v.zincir.ad} (${v.sembol}) gönder."
                    v.zincir == Zincir.SOL -> "Bu adrese sadece Solana ağından SOL ve Solana tokenleri gönder. Başka ağdan gönderilen para kaybolabilir."
                    else -> "Bu adrese sadece ${v.zincir.ad} ağı üzerinden ${v.sembol} gönder. Başka ağdan gönderilen para kaybolabilir."
                },
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(20.dp))
        Box(Modifier.clip(RoundedCornerShape(24.dp)).background(Color.White).padding(16.dp)) {
            QrKod(if (v.zincir.tur == Tur.UTXO) "${UtxoAgi.icin(v.zincir).uri}:$adres" else adres, Modifier.size(220.dp))
            Box(Modifier.align(Alignment.Center).clip(CircleShape).background(Color.White).padding(4.dp)) { VarlikLogo(v, 44.dp) }
        }
        Spacer(Modifier.height(18.dp))
        Text("${v.zincir.ad} adresin", color = Soluk, fontSize = 13.sp)
        SelectionContainer {
            Text(adres, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center, fontSize = 15.sp, modifier = Modifier.padding(vertical = 6.dp))
        }
        Spacer(Modifier.height(10.dp))
        Button({ pano.setText(AnnotatedString(adres)); kopyalandi = true }, Modifier.fillMaxWidth().height(52.dp), shape = CircleShape) {
            Icon(if (kopyalandi) Icons.Rounded.Check else Icons.Rounded.ContentCopy, null); Spacer(Modifier.width(8.dp))
            Text(if (kopyalandi) "Kopyalandı!" else "Adresi kopyala", fontWeight = FontWeight.SemiBold)
        }
        if (v.zincir.evm) Text(
            "İpucu: Bu adres Ethereum, BNB Chain, Polygon, Base, Arbitrum, Optimism ve Avalanche'ta aynıdır.",
            color = Soluk, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp),
        )
        if (v.zincir == Zincir.SOL) Text(
            "İpucu: SOL ve tüm Solana tokenleri (BONK, WIF, USDC…) bu adrese gelir; gelen tokenler cüzdanda kendiliğinden görünür.",
            color = Soluk, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp),
        )
    }
}

@Composable
fun QrKod(metin: String, modifier: Modifier) {
    val m = remember(metin) {
        QRCodeWriter().encode(metin, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.H))
    }
    Canvas(modifier) {
        val h = size.minDimension / m.width
        for (y in 0 until m.height) for (x in 0 until m.width) {
            if (m.get(x, y)) drawRect(Color.Black, Offset(x * h, y * h), Size(h + .5f, h + .5f))
        }
    }
}

// -------------------------------- gönder -------------------------------- //
@Composable
private fun Gonder(v: Varlik, geri: () -> Unit, bekleyeneGit: (String) -> Unit) {
    val pano = LocalClipboardManager.current
    val uri = LocalUriHandler.current
    val kapsam = rememberCoroutineScope()
    var alici by remember { mutableStateOf("") }
    var tutar by remember { mutableStateOf("") }
    var max by remember { mutableStateOf(false) }
    var hiz by remember { mutableIntStateOf(2) }
    var ozelOran by remember { mutableStateOf("") }
    var ucretler by remember { mutableStateOf<UtxoKaynak.Ucretler?>(null) }
    var taslak by remember { mutableStateOf<Cuzdan.Taslak?>(null) }
    var sifre by remember { mutableStateOf("") }
    var calisiyor by remember { mutableStateOf(false) }
    var hata by remember { mutableStateOf<String?>(null) }
    var sonuc by remember { mutableStateOf<String?>(null) }
    val bakiye = Cuzdan.miktar(v)

    if (v.zincir.tur == Tur.UTXO) LaunchedEffect(Unit) { ucretler = runCatching { UtxoKaynak.icin(v.zincir).ucretler() }.getOrNull() }

    UstCubuk(if (sonuc != null) "Gönderildi" else if (taslak != null) "Onayla" else "${v.sembol} gönder", geri = {
        if (taslak != null && sonuc == null && !calisiyor) { taslak = null; sifre = ""; hata = null } else geri()
    })

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        // ---------- 3) sonuç ----------
        sonuc?.let { hash ->
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🚀", fontSize = 64.sp)
                Text("İşlem ağa gönderildi!", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("Onaylanması ağa göre birkaç saniye ile birkaç dakika sürebilir.", color = Soluk, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
                SelectionContainer { Text(hash, fontFamily = FontFamily.Monospace, fontSize = 12.sp, textAlign = TextAlign.Center, color = Soluk) }
                Spacer(Modifier.height(18.dp))
                Button({ uri.openUri(v.zincir.islemLinki(hash)) }, Modifier.fillMaxWidth().height(52.dp), shape = CircleShape) {
                    Text("İşlemi gezginde gör"); Spacer(Modifier.width(6.dp)); Icon(Icons.AutoMirrored.Rounded.OpenInNew, null)
                }
                if (Cuzdan.bekleyen(hash) != null) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton({ bekleyeneGit(hash) }, Modifier.fillMaxWidth().height(52.dp), shape = CircleShape) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Onaylanmadan geri çek / hızlandır")
                    }
                    Text("İşlem onaylanana kadar Cüzdan → Bekleyen işlemler'de durur.", color = Soluk, fontSize = 12.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                }
                TextButton(geri, Modifier.padding(top = 8.dp)) { Text("Tamam") }
            }
            return@Column
        }

        // ---------- 2) onay ----------
        taslak?.let { t ->
            val ucretVarlik = VARSAYILAN_VARLIKLAR.first { it.zincir == v.zincir && it.yerel }
            val ucret = t.ucret.birim(t.ucretOndalik)
            val ucretFiat = (Cuzdan.fiyat(ucretVarlik) ?: 0.0) * ucret.toDouble()
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                VarlikLogo(v, 64.dp)
                Spacer(Modifier.height(10.dp))
                Text("-" + miktarYazi(t.gonderilen.birim(v.ondalik)) + " " + v.sembol, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                Cuzdan.fiyat(v)?.let { Text(fiat(it * t.gonderilen.birim(v.ondalik).toDouble()), color = Soluk) }
            }
            Spacer(Modifier.height(16.dp))
            Kart(Modifier.fillMaxWidth()) {
                Bilgi("Ağ", v.zincir.ad)
                Text("Alıcı", color = Soluk, modifier = Modifier.padding(top = 4.dp))
                Text(t.alici, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Bilgi("Ağ ücreti", "≈ " + miktarYazi(ucret, 8) + " " + ucretVarlik.sembol)
                (t as? Cuzdan.Taslak.Utxo)?.plan?.takeIf { it.vboyut > 0 && v.zincir != Zincir.DOGE }?.let { Bilgi("Ücret oranı", oranYazi(it.oran) + " " + oranBirimi(v)) }
                if (ucretFiat > 0) Bilgi("", "≈ " + (if (Cuzdan.tl) para(ucretFiat, "₺") else para(ucretFiat)))
                t.not?.let { Text("ℹ️ $it", color = Soluk, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
            }
            Text(
                "Kripto işlemleri geri alınamaz. Adresi ve ağı son kez kontrol et.",
                color = Sari, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp),
            )
            SifreAlani(sifre, { sifre = it; hata = null }, "Cüzdan şifren")
            hata?.let { Text(it, color = Kirmizi, modifier = Modifier.padding(top = 10.dp)) }
            Spacer(Modifier.height(18.dp))
            Button(
                {
                    kapsam.launch {
                        calisiyor = true; hata = null
                        try { sonuc = Cuzdan.gonder(t, sifre); sifre = "" } catch (e: Exception) { hata = e.message ?: "Gönderilemedi." }
                        calisiyor = false
                    }
                },
                Modifier.fillMaxWidth().height(54.dp), enabled = sifre.isNotEmpty() && !calisiyor, shape = CircleShape,
            ) {
                if (calisiyor) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Soluk); Spacer(Modifier.width(10.dp)); Text("İmzalanıyor ve gönderiliyor…") }
                else { Icon(Icons.AutoMirrored.Rounded.Send, null); Spacer(Modifier.width(8.dp)); Text("Onayla ve gönder", fontWeight = FontWeight.SemiBold) }
            }
            return@Column
        }

        // ---------- 1) form ----------
        Row(verticalAlignment = Alignment.CenterVertically) {
            VarlikLogo(v, 36.dp); Spacer(Modifier.width(10.dp))
            Column {
                Text(agEtiketi(v), fontWeight = FontWeight.SemiBold)
                Text("Bakiye: " + miktarYazi(bakiye) + " " + v.sembol, color = Soluk, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            alici, { alici = it.trim(); hata = null }, Modifier.fillMaxWidth(),
            label = { Text("Alıcı adresi") },
            placeholder = { Text(Cuzdan.adresOrnegi(v.zincir)) },
            trailingIcon = { IconButton({ pano.getText()?.text?.let { alici = it.trim().substringAfter(':').substringBefore('?') } }) { Icon(Icons.Rounded.ContentPaste, "Yapıştır") } },
            isError = alici.isNotEmpty() && !Cuzdan.adresGecerli(v, alici),
            supportingText = {
                if (alici.isNotEmpty() && !Cuzdan.adresGecerli(v, alici)) Text("Geçerli bir ${v.zincir.ad} adresi değil")
                else if (alici.equals(Cuzdan.adres(v), true)) Text("Bu senin kendi adresin")
            },
            singleLine = true, textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 14.sp), shape = RoundedCornerShape(16.dp),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            if (max) "MAX" else tutar, { tutar = it; max = false; hata = null }, Modifier.fillMaxWidth(),
            label = { Text("Tutar (${v.sembol})") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            trailingIcon = { TextButton({ max = true }) { Text("MAX", fontWeight = FontWeight.SemiBold) } },
            supportingText = {
                val d = tutarCoz(tutar, v.ondalik)?.birim(v.ondalik)
                when {
                    max -> Text("Ağ ücreti düşülerek tüm bakiye gönderilir")
                    tutar.isNotBlank() && d == null -> Text("Geçersiz tutar")
                    d != null && d > bakiye -> Text("Bakiyeden fazla", color = Kirmizi)
                    d != null && Cuzdan.fiyat(v) != null -> Text("≈ " + fiat(Cuzdan.fiyat(v)!! * d.toDouble()))
                }
            },
            singleLine = true, shape = RoundedCornerShape(16.dp),
        )
        val u = ucretler
        val secenekler = listOf("En düşük" to u?.enDusuk, "Yavaş" to u?.yavas, "Normal" to u?.normal, "Hızlı" to u?.hizli)
        val taban = if (v.zincir == Zincir.BTC) Bitcoin.EN_DUSUK_ORAN else 1.0
        if (v.zincir.tur == Tur.UTXO && v.zincir != Zincir.DOGE) {
            Text("İşlem hızı", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
            HizSecici(v, secenekler, hiz, { hiz = it; hata = null }, ozelOran, { ozelOran = it }, taban)
            val oranSimdi = seciliOran(secenekler, hiz, ozelOran, taban)
            AnimatedVisibility(hiz == 0 || (oranSimdi != null && u != null && oranSimdi < u.yavas)) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp)).background(Sari.copy(alpha = .10f)).padding(12.dp),
                ) {
                    Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp), tint = Sari)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "En düşük ücretle onay saatler, yoğun günlerde günler sürebilir. Onaylanana kadar " +
                            "Bekleyen işlemler'den parayı geri çekebilir ya da hızlandırabilirsin (RBF).",
                        fontSize = 12.sp, color = Metin,
                    )
                }
            }
        } else if (!v.yerel) {
            Text("Ağ ücreti ${v.zincir.ad} ağının kendi parasıyla (${v.ucretSembol}) ödenir.", color = Soluk, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }
        hata?.let { Text(it, color = Kirmizi, modifier = Modifier.padding(top = 12.dp)) }
        Spacer(Modifier.height(20.dp))
        val miktar = if (max) null else tutarCoz(tutar, v.ondalik)
        Button(
            {
                kapsam.launch {
                    calisiyor = true; hata = null
                    try {
                        val oran = if (v.zincir.tur == Tur.UTXO && v.zincir != Zincir.DOGE)
                            seciliOran(secenekler, hiz, ozelOran, taban) ?: throw CuzdanHata(if (hiz == 4) "Geçerli bir ücret oranı gir." else "Ücretler yüklenemedi.")
                        else 0.0
                        taslak = Cuzdan.taslak(v, alici, miktar, oran)
                    } catch (e: Exception) { hata = e.message ?: "Hazırlanamadı." }
                    calisiyor = false
                }
            },
            Modifier.fillMaxWidth().height(54.dp),
            enabled = !calisiyor && Cuzdan.adresGecerli(v, alici) && (max || miktar != null),
            shape = CircleShape,
        ) {
            if (calisiyor) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Soluk); Spacer(Modifier.width(10.dp)); Text("Ücret hesaplanıyor…") }
            else Text("Devam", fontWeight = FontWeight.SemiBold)
        }
    }
}

// ------------------------------ bekleyen işlem (RBF) ------------------------------ //
/**
 * Onaylanmamış giden işlem: RBF ile
 *  • Geri çek: aynı girişleri daha yüksek ücretle kendi adresine gönderir → ilk gönderim iptal olur.
 *  • Hızlandır: aynı ödemeyi daha yüksek ücretle yeniden gönderir.
 */
@Composable
private fun BekleyenIslem(v: Varlik, txid: String, geri: () -> Unit) {
    val uri = LocalUriHandler.current
    val kapsam = rememberCoroutineScope()
    val (d, tekrar) = rememberYukleyici(txid) {
        Cuzdan.bekleyenIslem(v, txid) to runCatching { UtxoKaynak.icin(v.zincir).ucretler() }.getOrNull()
    }
    var iptal by remember { mutableStateOf(true) }
    var hiz by remember { mutableIntStateOf(1) }
    var ozel by remember { mutableStateOf("") }
    var taslak by remember { mutableStateOf<Cuzdan.Taslak.Utxo?>(null) }
    var sifre by remember { mutableStateOf("") }
    var calisiyor by remember { mutableStateOf(false) }
    var hata by remember { mutableStateOf<String?>(null) }
    var sonuc by remember { mutableStateOf<String?>(null) }
    val ucretVarlik = VARSAYILAN_VARLIKLAR.first { it.zincir == v.zincir && it.yerel }
    val birim = oranBirimi(v)
    val kayit = Cuzdan.bekleyen(txid)
    fun btc(x: Long) = miktarYazi(BigInteger.valueOf(x).birim(8), 8) + " " + ucretVarlik.sembol
    fun fiatYaz(x: Long) = ((Cuzdan.fiyat(ucretVarlik) ?: 0.0) * BigInteger.valueOf(x).birim(8).toDouble()).takeIf { it > 0 }
        ?.let { if (Cuzdan.tl) para(it, "₺") else para(it) }

    UstCubuk(
        when { sonuc != null -> if (taslak?.iptal == true) "Geri çekiliyor" else "Hızlandırıldı"; taslak != null -> "Onayla"; else -> "Bekleyen işlem" },
        geri = { if (taslak != null && sonuc == null && !calisiyor) { taslak = null; sifre = ""; hata = null } else geri() },
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        sonuc?.let { hash ->
            val ip = taslak?.iptal == true
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(72.dp).clip(CircleShape).background((if (ip) Yesil else Sari).copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                    Icon(if (ip) Icons.AutoMirrored.Rounded.Undo else Icons.Rounded.Bolt, null, Modifier.size(36.dp), tint = if (ip) Yesil else Sari)
                }
                Spacer(Modifier.height(14.dp))
                Text(if (ip) "Geri çekme gönderildi" else "Yeni ücretle gönderildi", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (ip) "Para kendi adresine dönen yeni işlemle değiştirildi. Bu işlem onaylanınca ilk gönderim tamamen geçersiz olur."
                    else "Eski işlem ağda bu işlemle değiştirildi. İşlem kimliği değişti.",
                    color = Soluk, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp),
                )
                SelectionContainer { Text(hash, fontFamily = FontFamily.Monospace, fontSize = 12.sp, textAlign = TextAlign.Center, color = Soluk) }
                Spacer(Modifier.height(18.dp))
                Button({ uri.openUri(v.zincir.islemLinki(hash)) }, Modifier.fillMaxWidth().height(52.dp), shape = CircleShape) {
                    Text("İşlemi gezginde gör"); Spacer(Modifier.width(6.dp)); Icon(Icons.AutoMirrored.Rounded.OpenInNew, null)
                }
                TextButton(geri, Modifier.padding(top = 8.dp)) { Text("Tamam") }
            }
            return@Column
        }

        DurumGoster(d, tekrar, iskelet = { YukleniyorListe(3, 70) }) { (eski, u) ->
            Column {
                // ---------- onay ----------
                taslak?.let { t ->
                    val p = t.plan
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (t.iptal) "Cüzdanına geri dönecek" else "Alıcıya gidecek", color = Soluk, fontSize = 13.sp)
                        Text(miktarYazi(t.gonderilen.birim(8), 8) + " " + v.sembol, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, style = Rakam)
                        Cuzdan.fiyat(v)?.let { Text(fiat(it * t.gonderilen.birim(8).toDouble()), color = Soluk) }
                    }
                    Spacer(Modifier.height(14.dp))
                    Kart(Modifier.fillMaxWidth()) {
                        Bilgi(if (t.iptal) "Gideceği adres" else "Alıcı", kisaAdres(t.alici) + if (t.iptal) " (sen)" else "")
                        HorizontalDivider(color = Cizgi, modifier = Modifier.padding(vertical = 6.dp))
                        Bilgi("Eski ücret", btc(p.eskiUcret) + " · " + oranYazi(eski.oran) + " " + birim)
                        Bilgi("Yeni ücret", btc(p.ucret) + " · " + oranYazi(p.oran) + " " + birim)
                        fiatYaz(p.ucret)?.let { Bilgi("", "≈ $it") }
                    }
                    if (p.alicidanDusuldu) Text(
                        "Cüzdanda ek ücreti karşılayacak bakiye yok; ek ücret alıcıya giden tutardan düşülecek.",
                        color = Sari, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp),
                    )
                    Text(
                        if (t.iptal) "İlk işlemle aynı girişler, daha yüksek ücretle kendi adresine gönderilir. Madenciler yüksek ücretliyi seçer; " +
                            "ilk işlem bu arada onaylanırsa geri çekme geçersiz olur."
                        else "Aynı ödeme daha yüksek ücretle yeniden imzalanır ve eskisinin yerine geçer.",
                        color = Soluk, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp),
                    )
                    SifreAlani(sifre, { sifre = it; hata = null }, "Cüzdan şifren")
                    hata?.let { Text(it, color = Kirmizi, modifier = Modifier.padding(top = 10.dp)) }
                    Spacer(Modifier.height(18.dp))
                    Button(
                        {
                            kapsam.launch {
                                calisiyor = true; hata = null
                                try { sonuc = Cuzdan.gonder(t, sifre); sifre = "" } catch (e: Exception) { hata = e.message ?: "Gönderilemedi." }
                                calisiyor = false
                            }
                        },
                        Modifier.fillMaxWidth().height(54.dp), enabled = sifre.isNotEmpty() && !calisiyor, shape = CircleShape,
                    ) {
                        if (calisiyor) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Soluk); Spacer(Modifier.width(10.dp)); Text("İmzalanıyor…") }
                        else {
                            Icon(if (t.iptal) Icons.AutoMirrored.Rounded.Undo else Icons.Rounded.Bolt, null); Spacer(Modifier.width(8.dp))
                            Text(if (t.iptal) "Onayla ve geri çek" else "Onayla ve hızlandır", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    return@Column
                }

                if (eski.onayli) {
                    BosDurum(Icons.Rounded.CheckCircle, "Bu işlem onaylandı", "Onaylanan işlem artık geri çekilemez ya da değiştirilemez.")
                    return@Column
                }

                // ---------- işlem özeti ----------
                Kart(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(Sari))
                        Spacer(Modifier.width(8.dp))
                        Text("Onay bekliyor", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("Gezgin", color = Soluk, fontSize = 13.sp, modifier = Modifier.basilabilir(.95f) { uri.openUri(v.zincir.islemLinki(txid)) })
                    }
                    Spacer(Modifier.height(4.dp))
                    kayit?.let {
                        Bilgi("Tutar", miktarYazi(BigInteger.valueOf(it.miktar).birim(8), 8) + " " + v.sembol)
                        Bilgi("Kime", kisaAdres(it.alici))
                    }
                    Bilgi("Şu anki ücret", btc(eski.ucret) + " · " + oranYazi(eski.oran) + " " + birim)
                    u?.let { Bilgi("Ağda şu an hızlı", oranYazi(it.hizli) + " " + birim) }
                }

                // ---------- ne yapılsın ----------
                Text("Ne yapmak istiyorsun?", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
                SecenekKarti(iptal, Icons.AutoMirrored.Rounded.Undo, Yesil, "Geri çek (iptal et)",
                    "Parayı kendi adresine geri gönderir. Yalnızca ağ ücreti ödersin.") { iptal = true; hata = null }
                Spacer(Modifier.height(8.dp))
                SecenekKarti(!iptal, Icons.Rounded.Bolt, Sari, "Hızlandır",
                    "Aynı ödemeyi daha yüksek ücretle yeniden gönderir; alıcıya giden tutar değişmez.") { iptal = false; hata = null }

                val enAz = Bitcoin.rbfEnDusukOran(eski)
                val secenekler = listOf(
                    "En az" to enAz,
                    "Normal" to yukari(maxOf(enAz * 1.25, u?.normal ?: 0.0)),
                    "Hızlı" to yukari(maxOf(enAz * 2, u?.hizli ?: 0.0)),
                )
                Text("Yeni ücret", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
                HizSecici(v, secenekler, hiz, { hiz = it; hata = null }, ozel, { ozel = it }, enAz)
                Text(
                    "Ağ kuralı gereği yeni ücret eskisinden en az ${oranYazi(Bitcoin.RBF_ARTIS)} $birim fazla olmalı. " +
                        if (iptal) "Geri çekmenin tutması için \"Normal\" ya da \"Hızlı\" önerilir; ilk işlemden önce onaylanmalı."
                        else "Ek ücret para üstünden ödenir.",
                    color = Soluk, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp),
                )
                hata?.let { Text(it, color = Kirmizi, modifier = Modifier.padding(top = 12.dp)) }
                Spacer(Modifier.height(20.dp))
                Button(
                    {
                        kapsam.launch {
                            calisiyor = true; hata = null
                            try {
                                val oran = seciliOran(secenekler, hiz, ozel, enAz) ?: throw CuzdanHata("Geçerli bir ücret oranı gir.")
                                taslak = if (iptal) Cuzdan.iptalTaslak(v, txid, oran) else Cuzdan.hizlandirTaslak(v, txid, oran)
                            } catch (e: Exception) { hata = e.message ?: "Hazırlanamadı." }
                            calisiyor = false
                        }
                    },
                    Modifier.fillMaxWidth().height(54.dp), enabled = !calisiyor, shape = CircleShape,
                ) {
                    if (calisiyor) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Soluk); Spacer(Modifier.width(10.dp)); Text("Hesaplanıyor…") }
                    else Text(if (iptal) "RBF ile geri çek" else "RBF ile hızlandır", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Bir ondalık basamağa yukarı yuvarla (5,26 → 5,3). */
private fun yukari(d: Double) = kotlin.math.ceil(d * 10 - 1e-9) / 10

@Composable
private fun SecenekKarti(secili: Boolean, ikon: androidx.compose.ui.graphics.vector.ImageVector, renk: Color, baslik: String, aciklama: String, tikla: () -> Unit) {
    val kenar by animateColorAsState(if (secili) renk.copy(alpha = .6f) else Cizgi, tween(220, easing = Vurgulu), label = "k")
    Row(
        Modifier.fillMaxWidth().basilabilir(.98f, onClick = tikla).clip(RoundedCornerShape(18.dp)).background(if (secili) renk.copy(alpha = .07f) else Yuzey)
            .border(1.5.dp, kenar, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(renk.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            Icon(ikon, null, Modifier.size(20.dp), tint = renk)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(baslik, fontWeight = FontWeight.SemiBold)
            Text(aciklama, color = Soluk, fontSize = 12.sp)
        }
        RadioButton(secili, tikla, colors = RadioButtonDefaults.colors(selectedColor = renk))
    }
}

// -------------------------------- ayarlar -------------------------------- //
@Composable
private fun Ayarlar(git: (CEkran) -> Unit, geri: () -> Unit) {
    val kapsam = rememberCoroutineScope()
    var diyalog by remember { mutableStateOf(0) }  // 1: kelimeler 2: şifre değiştir 3: sil
    var kelimeler by remember { mutableStateOf<String?>(null) }
    UstCubuk("Cüzdan ayarları", geri = geri)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Kart(Modifier.fillMaxWidth()) {
            Text("Adreslerin", fontWeight = FontWeight.SemiBold)
            Bilgi("Bitcoin", kisaAdres(Cuzdan.hesap?.btc.orEmpty()))
            Bilgi("EVM (ETH/BNB/POL/Base/Arb/OP/AVAX)", kisaAdres(Cuzdan.hesap?.evm.orEmpty()))
            Cuzdan.hesap?.sol?.let { Bilgi("Solana", kisaAdres(it)) }
            Cuzdan.hesap?.ltc?.let { Bilgi("Litecoin", kisaAdres(it)) }
            Cuzdan.hesap?.doge?.let { Bilgi("Dogecoin", kisaAdres(it)) }
        }
        if (!Cuzdan.yedeklendi) AyarSatiri("⚠️", "Cüzdanı yedekle", "Henüz yedeklenmedi! 12 kelimeyi yaz ve doğrula", Sari) { git(CEkran.Yedekle) }
        AyarSatiri("🔑", "Kurtarma kelimelerini göster", "Şifren sorulur") { diyalog = 1 }
        AyarSatiri("🔒", "Şifreyi değiştir", "Eski şifren gerekir") { diyalog = 2 }
        AyarSatiri("➕", "Token ekle", "Adıyla ara ya da sözleşme adresi gir") { git(CEkran.TokenEkle) }
        AyarSatiri("💱", "Para birimi: " + if (Cuzdan.tl) "Türk Lirası (₺)" else "Dolar ($)", "Değiştirmek için dokun") { Cuzdan.tl = !Cuzdan.tl }
        AyarSatiri("🗑️", "Cüzdanı bu cihazdan sil", "Kelimelerin yoksa paran kaybolur!", Kirmizi) { diyalog = 3 }
        kelimeler?.let { k ->
            GizliEkran()
            Kart(Modifier.fillMaxWidth()) {
                Text("Kurtarma kelimelerin", fontWeight = FontWeight.SemiBold)
                Text("Kimseye gösterme. Ekran görüntüsü alma.", color = Kirmizi, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp))
                KelimeIzgarasi(k)
                TextButton({ kelimeler = null }) { Text("Gizle") }
            }
        }
    }

    when (diyalog) {
        1 -> SifreDiyalogu("Kelimeleri göster", "Göster", { diyalog = 0 }) { s -> kelimeler = Cuzdan.kelimeler(s) }
        2 -> SifreDegistirDiyalogu { diyalog = 0 }
        3 -> {
            var onay by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { diyalog = 0 },
                title = { Text("Cüzdan silinsin mi?") },
                text = {
                    Column {
                        Text("Kurtarma kelimelerini bir yere yazmadıysan cüzdandaki her şey SONSUZA KADAR kaybolur. Onaylamak için SİL yaz.")
                        OutlinedTextField(onay, { onay = it }, Modifier.padding(top = 10.dp), singleLine = true)
                    }
                },
                confirmButton = {
                    val tamam = onay.trim().uppercase(Locale("tr")) == "SİL"
                    TextButton({ Cuzdan.sil(); diyalog = 0 }, enabled = tamam) { Text("Sil", color = if (tamam) Kirmizi else Soluk) }
                },
                dismissButton = { TextButton({ diyalog = 0 }) { Text("Vazgeç") } },
            )
        }
    }
}

@Composable
private fun AyarSatiri(emoji: String, baslik: String, alt: String, renk: Color = Color.White, tikla: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Yuzey.copy(alpha = .85f)).clickable(onClick = tikla).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(emoji, fontSize = 22.sp); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(baslik, fontWeight = FontWeight.SemiBold, color = renk)
            Text(alt, color = Soluk, fontSize = 12.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Soluk)
    }
}

@Composable
private fun SifreDiyalogu(baslik: String, dugme: String, kapat: () -> Unit, tamam: suspend (String) -> Unit) {
    val kapsam = rememberCoroutineScope()
    var s by remember { mutableStateOf("") }
    var hata by remember { mutableStateOf<String?>(null) }
    var calisiyor by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = kapat,
        title = { Text(baslik) },
        text = {
            Column {
                SifreAlani(s, { s = it; hata = null }, "Cüzdan şifren")
                hata?.let { Text(it, color = Kirmizi, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            TextButton({
                kapsam.launch {
                    calisiyor = true
                    try { tamam(s); kapat() } catch (e: Exception) { hata = e.message }
                    calisiyor = false
                }
            }, enabled = s.isNotEmpty() && !calisiyor) { Text(if (calisiyor) "…" else dugme) }
        },
        dismissButton = { TextButton(kapat) { Text("Vazgeç") } },
    )
}

@Composable
private fun SifreDegistirDiyalogu(kapat: () -> Unit) {
    val kapsam = rememberCoroutineScope()
    var eski by remember { mutableStateOf("") }
    var yeni by remember { mutableStateOf("") }
    var hata by remember { mutableStateOf<String?>(null) }
    var calisiyor by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = kapat,
        title = { Text("Şifreyi değiştir") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SifreAlani(eski, { eski = it; hata = null }, "Eski şifre")
                SifreAlani(yeni, { yeni = it; hata = null }, "Yeni şifre (en az 8)")
                hata?.let { Text(it, color = Kirmizi) }
            }
        },
        confirmButton = {
            TextButton({
                if (yeni.length < 8) { hata = "Yeni şifre en az 8 karakter olmalı."; return@TextButton }
                kapsam.launch {
                    calisiyor = true
                    try { Cuzdan.sifreDegistir(eski, yeni); kapat() } catch (e: Exception) { hata = e.message }
                    calisiyor = false
                }
            }, enabled = eski.isNotEmpty() && yeni.isNotEmpty() && !calisiyor) { Text(if (calisiyor) "…" else "Değiştir") }
        },
        dismissButton = { TextButton(kapat) { Text("Vazgeç") } },
    )
}

// ------------------------------- token ekle ------------------------------- //
@Composable
private fun TokenEkle(geri: () -> Unit) {
    val kapsam = rememberCoroutineScope()
    var elle by remember { mutableStateOf(false) }
    var zincir by remember { mutableStateOf(Zincir.ETH) }
    var adres by remember { mutableStateOf("") }
    var ara by remember { mutableStateOf("") }
    var hata by remember { mutableStateOf<String?>(null) }
    var calisiyor by remember { mutableStateOf<String?>(null) }
    var eklendi by remember { mutableStateOf<Varlik?>(null) }
    fun ekle(z: Zincir, s: String) {
        kapsam.launch {
            calisiyor = "$z:$s"; hata = null
            try { eklendi = Cuzdan.tokenEkle(z, s); adres = ""; Cuzdan.yenile() } catch (e: Exception) { hata = e.message }
            calisiyor = null
        }
    }
    UstCubuk("Token ekle", geri = geri)
    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Hap(!elle, "Adıyla ara") { elle = false; hata = null }
        Hap(elle, "Adresle ekle") { elle = true; hata = null }
    }
    hata?.let { Text(it, color = Kirmizi, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
    eklendi?.let { Text("${it.ad} (${it.sembol}) eklendi!", color = Yesil, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }

    if (!elle) {
        OutlinedTextField(
            ara, { ara = it; eklendi = null }, Modifier.fillMaxWidth().padding(16.dp, 8.dp),
            placeholder = { Text("Token ara: pepe, shib, bonk, wif…") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true, shape = RoundedCornerShape(16.dp),
        )
        var gecikmeli by remember { mutableStateOf("") }
        LaunchedEffect(ara) { delay(500); gecikmeli = ara.trim() }
        if (gecikmeli.length < 2) {
            Text(
                "Ethereum, BNB Chain, Polygon, Base, Arbitrum, Optimism, Avalanche ve Solana'daki tokenleri adıyla bulabilirsin. " +
                    "Sahip olduğun tokenler zaten kendiliğinden listeye eklenir.",
                color = Soluk, fontSize = 13.sp, modifier = Modifier.padding(20.dp),
            )
            return
        }
        val (d, tekrar) = rememberYukleyici(gecikmeli) { Cuzdan.tokenAra(gecikmeli) }
        DurumGoster(d, tekrar) { liste ->
            if (liste.isEmpty()) Text("Bulunamadı. Sözleşme adresiyle eklemeyi dene.", color = Soluk, modifier = Modifier.padding(20.dp))
            else LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(liste, key = { "${it.zincir}:${it.sozlesme}" }) { a ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Yuzey.copy(alpha = .85f))
                            .clickable(enabled = calisiyor == null) { ekle(a.zincir, a.sozlesme) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(40.dp)) {
                            ResimVeyaEmoji(a.logo.ifBlank { null }, "🪙", Modifier.size(40.dp).clip(CircleShape).background(Yuzey2))
                            ResimVeyaEmoji(a.zincir.logo, "", Modifier.size(17.dp).align(Alignment.BottomEnd).clip(CircleShape).border(2.dp, Arka, CircleShape).background(Color.White))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${a.ad} (${a.sembol})", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                a.zincir.ad + " • " + kisaAdres(a.sozlesme) + if (a.dogrulanmis) "" else " • ⚠️ doğrulanmamış",
                                color = if (a.dogrulanmis) Soluk else Sari, fontSize = 12.sp, maxLines = 1,
                            )
                        }
                        if (calisiyor == "${a.zincir}:${a.sozlesme}") CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Rounded.Add, "Ekle", tint = Mor)
                    }
                }
                item {
                    Text("Aynı adda sahte tokenler olabilir. Doğrulanmamış olanları eklemeden önce sözleşme adresini kontrol et.",
                        color = Soluk, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text("Ağ", fontWeight = FontWeight.SemiBold)
        Row(Modifier.padding(vertical = 8.dp).horizontalScrollSafe(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Zincir.entries.filter { it.evm || it == Zincir.SOL }.forEach { z ->
                FilterChip(zincir == z, { zincir = z; eklendi = null }, { Text(z.ad, fontSize = 12.sp) },
                    leadingIcon = { ResimVeyaEmoji(z.logo, "", Modifier.size(18.dp).clip(CircleShape)) })
            }
        }
        OutlinedTextField(
            adres, { adres = it.trim(); hata = null; eklendi = null }, Modifier.fillMaxWidth(),
            label = { Text(if (zincir == Zincir.SOL) "Token (mint) adresi" else "Token sözleşme adresi (0x…)") }, singleLine = true,
            textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 14.sp), shape = RoundedCornerShape(16.dp),
        )
        Text("Adresi CoinGecko, DexScreener ya da projenin resmi sitesinden al. Sahte tokenlere dikkat!",
            color = Soluk, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(20.dp))
        Button({ ekle(zincir, adres) }, Modifier.fillMaxWidth().height(52.dp), enabled = adres.isNotEmpty() && calisiyor == null, shape = CircleShape) {
            Text(if (calisiyor != null) "Token aranıyor…" else "Ekle", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Modifier.horizontalScrollSafe(): Modifier = this.then(Modifier.horizontalScroll(rememberScrollState()))

// ------------------------------- yedekleme ------------------------------- //
@Composable
private fun YeniAglarSeridi() {
    var diyalog by remember { mutableStateOf(false) }
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).fillMaxWidth().basilabilir(.98f) { diyalog = true }
            .clip(RoundedCornerShape(16.dp)).background(Yuzey).border(1.dp, Cizgi, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IkonKutusu({ Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp), tint = Pembe) }, renk = Pembe.copy(alpha = .14f))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Solana, Litecoin ve Dogecoin", fontWeight = FontWeight.Medium)
            Text("Meme coinler dahil tüm Solana tokenleri. Açmak için dokun.", color = Soluk, fontSize = 13.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Soluk2)
    }
    if (diyalog) SifreDiyalogu("Yeni ağları etkinleştir", "Etkinleştir", { diyalog = false }) { s ->
        Cuzdan.aglariEtkinlestir(s); diyalog = false
    }
}

@Composable
private fun YedekSeridi(yedekle: () -> Unit) {
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Sari.copy(alpha = .08f)).border(1.dp, Sari.copy(alpha = .22f), RoundedCornerShape(16.dp)).padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.WarningAmber, null, Modifier.size(20.dp), tint = Sari)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Cüzdanın yedeklenmedi", fontWeight = FontWeight.Medium)
            Text("Cihazı kaybedersen paran da gider.", color = Soluk, fontSize = 13.sp)
        }
        TextButton(yedekle) { Text("Yedekle", color = Sari, fontWeight = FontWeight.SemiBold) }
    }
}

/** Önce şifre sorar, sonra uyarı → kelimeler → doğrulama. */
@Composable
private fun YedekleEkrani(geri: () -> Unit) {
    var kelimeler by remember { mutableStateOf<String?>(null) }
    var bitti by remember { mutableStateOf(false) }
    val k = kelimeler
    when {
        bitti -> {
            UstCubuk("Cüzdan yedeklendi", geri = geri)
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(40.dp))
                IkonKutusu({ Icon(Icons.Rounded.Check, null, Modifier.size(32.dp), tint = Yesil) }, boyut = 72.dp, renk = Yesil.copy(alpha = .12f))
                Spacer(Modifier.height(16.dp))
                Text("Harika, cüzdanın yedeklendi!", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Text("Kağıdı güvenli bir yerde sakla. Telefonun kaybolsa bile 12 kelimeyle paranı geri alabilirsin.",
                    color = Soluk, textAlign = TextAlign.Center, modifier = Modifier.padding(12.dp))
                Spacer(Modifier.height(16.dp))
                Button(geri, Modifier.fillMaxWidth().height(52.dp), shape = CircleShape) { Text("Cüzdana dön", fontWeight = FontWeight.SemiBold) }
            }
        }
        k == null -> {
            UstCubuk("Cüzdanı yedekle", geri = geri)
            // Şifre doğruysa diyalog kapanır ama ekrandan çıkılmaz; Vazgeç'te geri dönülür
            SifreDiyalogu("Yedeklemek için şifreni gir", "Devam", { if (kelimeler == null) geri() }) { s -> kelimeler = Cuzdan.kelimeler(s) }
        }
        else -> YedeklemeAkisi(k, bitti = { kelimeler = null; bitti = true }, iptal = geri)
    }
}
