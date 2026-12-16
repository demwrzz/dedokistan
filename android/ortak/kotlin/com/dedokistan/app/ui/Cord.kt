package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.Api
import com.dedokistan.app.ApiHata
import com.dedokistan.app.Kullanici
import com.dedokistan.app.harita
import com.dedokistan.app.str
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

// ============================== veri ============================== //

data class SesKisi(val id: Int, val ad: String, val avatar: String, val sessiz: Boolean, val sagir: Boolean, val kamera: Boolean, val ekran: Boolean) {
    companion object {
        fun json(o: JSONObject) = SesKisi(o.optInt("id"), o.str("ad"), o.str("avatar"), o.optBoolean("sessiz"), o.optBoolean("sagir"), o.optBoolean("kamera"), o.optBoolean("ekran"))
    }
}

data class Kanal(val id: Int, val ad: String, val tur: String, val global: Boolean, val son: Long, val ses: List<SesKisi>) {
    val sesli get() = tur == "ses"
    companion object {
        fun json(o: JSONObject) = Kanal(
            o.optInt("id"), o.str("ad"), o.str("tur"), o.optBoolean("global"), o.optLong("son"),
            o.optJSONArray("ses")?.harita(SesKisi::json) ?: emptyList(),
        )
    }
}

data class Sunucu(
    val id: Int, val ad: String, val ikon: String, val renk: Color, val davet: String,
    val sahip: Boolean, val ana: Boolean, val uyeSayisi: Int, val kanallar: List<Kanal>,
) {
    companion object {
        fun json(o: JSONObject) = Sunucu(
            o.optInt("id"), o.str("ad"), o.str("ikon"), hexRenk(o.str("renk")) ?: Pembe, o.str("davet"),
            o.optBoolean("sahip"), o.optBoolean("ana"), o.optInt("uye_sayisi"), o.getJSONArray("kanallar").harita(Kanal::json),
        )
    }
}

/** DedokCord durumu: sunucu listesi, seçili sunucu, okunmamış kanallar. */
object Cord {
    var liste by mutableStateOf<List<Sunucu>?>(null)
    var seciliId by mutableIntStateOf(0)
    var dmAcik by mutableStateOf(false)
    private val gorulen = mutableStateMapOf<Int, Long>()
    private var yuklendi = false

    private fun gorulenYukle() {
        if (yuklendi) return
        yuklendi = true
        seciliId = Api.depo.sayi("cord_secili").toInt()
        runCatching { JSONObject(Api.depo.yazi("cord_gorulen") ?: "{}") }.getOrNull()?.let { o ->
            o.keys().forEach { k -> k.toIntOrNull()?.let { gorulen[it] = o.optLong(k) } }
        }
    }
    private fun gorulenKaydet() {
        val o = JSONObject(); gorulen.forEach { (k, v) -> o.put("$k", v) }
        Api.depo.yaziKoy("cord_gorulen", o.toString())
    }
    fun goruldu(kid: Int, id: Long) { if ((gorulen[kid] ?: -1) < id) { gorulen[kid] = id; gorulenKaydet() } }
    fun okunmadi(k: Kanal) = !k.sesli && k.son > (gorulen[k.id] ?: k.son)
    fun okunmadi(s: Sunucu) = s.kanallar.any { okunmadi(it) }

    suspend fun yenile() {
        gorulenYukle()
        val l = Api.get("/api/sunucular", arkaPlan = true).getJSONArray("sunucular").harita(Sunucu::json)
        var yeniGorulen = false
        for (s in l) for (k in s.kanallar) if (!k.sesli && gorulen[k.id] == null) { gorulen[k.id] = k.son; yeniGorulen = true }
        if (yeniGorulen) gorulenKaydet()
        if (l.none { it.id == seciliId }) seciliId = l.firstOrNull()?.id ?: 0
        liste = l
    }
    fun sec(id: Int) { seciliId = id; dmAcik = false; Api.depo.sayiKoy("cord_secili", id.toLong()) }
    fun guncelle(s: Sunucu) {
        val l = liste.orEmpty()
        liste = if (l.any { it.id == s.id }) l.map { if (it.id == s.id) s else it } else l + s
    }
    fun cikar(id: Int) { liste = liste.orEmpty().filter { it.id != id }; if (seciliId == id) seciliId = liste?.firstOrNull()?.id ?: 0 }
    fun temizle() { liste = null }
}

data class SesOturum(val kid: Int, val kanal: String, val sunucu: String, val url: String, val anahtar: Long = System.nanoTime())

/** Sesli kanal oturumu. Android'de ses.html uygulamanın içinde (WebView), PC'de tarayıcıda açılır. */
object Ses {
    var oturum by mutableStateOf<SesOturum?>(null)
    var kucuk by mutableStateOf(false)
    var kisi by mutableIntStateOf(1)
    var sessiz by mutableStateOf(false)
    var konusan by mutableStateOf(false)
    /** Platform katmanı sayfaya komut iletir ("mikrofon", "sagir", "ayril"). */
    var komutGonder: ((String) -> Unit)? = null

    fun komut(k: String) { komutGonder?.invoke(k) }
    fun kapat() { oturum = null; kucuk = false; komutGonder = null; konusan = false }

    /** Sayfadan gelen olaylar: {"olay": "...", ...} */
    fun olay(j: JSONObject) {
        when (j.optString("olay")) {
            "baglandi" -> { kisi = j.optInt("kisi", 1); oturum = oturum?.copy(kanal = j.optString("kanal", oturum?.kanal ?: ""), sunucu = j.optString("sunucu", oturum?.sunucu ?: "")) }
            "kisiler" -> kisi = j.optInt("kisi", kisi)
            "durum" -> sessiz = j.optBoolean("sessiz")
            "konusan" -> konusan = (j.optJSONArray("idler")?.length() ?: 0) > 0
            "kucult" -> kucuk = true
            "ayrildi" -> if (j.optString("neden").isBlank()) kapat() else kucuk = false
            "kapat" -> kapat()
        }
    }
}

// ============================== ekran ============================== //

private sealed class Diyalog {
    data object Ekle : Diyalog()
    data class Davet(val s: Sunucu) : Diyalog()
    data class Menu(val s: Sunucu) : Diyalog()
    data class Duzenle(val s: Sunucu) : Diyalog()
    data class Uyeler(val s: Sunucu) : Diyalog()
    data class KanalEkle(val s: Sunucu, val tur: String) : Diyalog()
    data class KanalAyar(val s: Sunucu, val k: Kanal) : Diyalog()
}

private val IKONLAR = listOf("🏰", "🎮", "🔥", "🎧", "⚽", "🍕", "🐺", "🚀", "💀", "🌙", "🎨", "📚")
private val SeritArka = Color(0xFF060607)

@Composable
fun SohbetEkrani(ben: Kullanici) {
    var hata by remember { mutableStateOf<String?>(null) }
    var diyalog by remember { mutableStateOf<Diyalog?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            try { Cord.yenile(); hata = null } catch (e: ApiHata) { if (Cord.liste == null) hata = e.message }
            delay(if (Ses.oturum != null) 3000 else 5000)
        }
    }
    Row(Modifier.fillMaxSize()) {
        SunucuSeridi(onEkle = { diyalog = Diyalog.Ekle })
        Box(Modifier.width(1.dp).fillMaxHeight().background(Cizgi))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            val l = Cord.liste
            when {
                Cord.dmAcik -> DmAna()
                l == null && hata != null -> Box(Modifier.padding(16.dp).statusBarsPadding()) { HataKutusu(hata!!) { hata = null } }
                l == null -> Column(Modifier.statusBarsPadding().padding(top = 8.dp)) { YukleniyorListe(6, 44) }
                else -> {
                    val s = l.firstOrNull { it.id == Cord.seciliId }
                    if (s == null) BosDurum(Icons.Rounded.AddCircleOutline, "Henüz sunucun yok", "Soldaki + ile kur ya da davetle katıl.", Modifier.align(Alignment.Center))
                    else Crossfade(s.id, animationSpec = tween(180), label = "sunucu") { _ -> SunucuPaneli(s) { diyalog = it } }
                }
            }
        }
    }
    diyalog?.let { d -> DiyalogGoster(d, { diyalog = it }) }
}

@Composable
private fun SunucuSeridi(onEkle: () -> Unit) {
    Column(
        Modifier.width(70.dp).fillMaxHeight().background(SeritArka).verticalScroll(rememberScrollState()).statusBarsPadding().padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val rz = Sosyal.dmSayi + Sosyal.istekSayi
        SeritSimgesi(Cord.dmAcik, false, false, if (Cord.dmAcik) Pembe else Yuzey2, rz, { Cord.dmAcik = true }) {
            Icon(Icons.Rounded.Forum, "Mesajlar", Modifier.size(22.dp), tint = Metin)
        }
        Box(Modifier.width(30.dp).height(2.dp).clip(CircleShape).background(Yuzey3))
        Cord.liste.orEmpty().forEach { s ->
            SeritSimgesi(!Cord.dmAcik && s.id == Cord.seciliId, Cord.okunmadi(s), s.kanallar.any { it.ses.isNotEmpty() }, s.renk.copy(alpha = .22f), 0, { Cord.sec(s.id) }) {
                Text(s.ikon, fontSize = 23.sp)
            }
        }
        SeritSimgesi(false, false, false, Yuzey, 0, onEkle) { Icon(Icons.Rounded.Add, "Sunucu ekle", tint = Yesil) }
    }
}

@Composable
private fun SeritSimgesi(secili: Boolean, yeni: Boolean, ses: Boolean, arka: Color, sayi: Int, onClick: () -> Unit, icerik: @Composable () -> Unit) {
    val kose by animateDpAsState(if (secili) 16.dp else 24.dp, spring(.7f, Spring.StiffnessMedium), label = "k")
    val cizgi by animateDpAsState(if (secili) 34.dp else if (yeni) 8.dp else 0.dp, spring(.7f, Spring.StiffnessMedium), label = "c")
    Box(Modifier.fillMaxWidth().height(48.dp)) {
        Box(Modifier.align(Alignment.CenterStart).width(4.dp).height(cizgi).clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)).background(Metin))
        Box(Modifier.align(Alignment.Center)) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(kose)).background(arka).basilabilir(.9f, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) { icerik() }
            if (ses) Box(Modifier.align(Alignment.BottomEnd).offset(3.dp, 3.dp).size(16.dp).border(3.dp, SeritArka, CircleShape).clip(CircleShape).background(Yesil))
            if (sayi > 0) Text(
                if (sayi > 9) "9+" else "$sayi",
                Modifier.align(Alignment.BottomEnd).offset(5.dp, 5.dp).border(3.dp, SeritArka, CircleShape).clip(CircleShape).background(Kirmizi).padding(horizontal = 6.dp, vertical = 1.dp),
                color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun DmAna() {
    var sekme by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)) {
            Text("Mesajlar", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SayiliHap("Özel", sekme == 0, Sosyal.dmSayi) { sekme = 0 }
                SayiliHap("Arkadaşlar", sekme == 1, Sosyal.istekSayi) { sekme = 1 }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Cizgi))
        Crossfade(sekme, animationSpec = tween(200), label = "dm") { if (it == 0) MesajlarListesi() else ArkadaslarEkrani() }
    }
}

@Composable
private fun SayiliHap(metin: String, secili: Boolean, sayi: Int, onClick: () -> Unit) {
    Box(Modifier.padding(top = 4.dp, end = 6.dp)) {
        Hap(secili, metin, onClick = onClick)
        if (sayi > 0) Text(
            "$sayi", Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-6).dp).border(2.dp, Arka, CircleShape).clip(CircleShape).background(Pembe).padding(horizontal = 6.dp),
            color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SunucuPaneli(s: Sunucu, ac: (Diyalog) -> Unit) {
    val uri = LocalUriHandler.current
    val kapsam = rememberCoroutineScope()
    var bildiri by remember { mutableStateOf<String?>(null) }
    fun sesKatil(k: Kanal) {
        if (Ses.oturum?.kid == k.id) { Ses.kucuk = false; return }
        kapsam.launch {
            try {
                val b = Api.post("/api/ses/bilet", JSONObject().put("kanal", k.id))
                val url = Api.sunucu + b.str("yol")
                if (SES_UYGULAMADA) {
                    Ses.oturum = SesOturum(k.id, b.str("kanal"), b.str("sunucu"), url)
                    Ses.kucuk = false; Ses.kisi = 1; Ses.sessiz = false
                } else {
                    uri.openUri(url)
                    bildiri = "Sesli kanal tarayıcında açıldı 🔊"
                }
            } catch (e: ApiHata) { bildiri = e.message }
        }
    }
    LaunchedEffect(bildiri) { if (bildiri != null) { delay(3000); bildiri = null } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 24.dp)) {
            item {
                Row(
                    Modifier.statusBarsPadding().padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(s.renk.copy(alpha = .25f), Yuzey))).border(1.dp, Cizgi, RoundedCornerShape(20.dp))
                        .padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(s.renk.copy(alpha = .25f)), contentAlignment = Alignment.Center) { Text(s.ikon, fontSize = 23.sp) }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.ad, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${s.uyeSayisi} üye" + if (s.ana) " · Discord'a bağlı" else "", color = Soluk, fontSize = 12.sp, maxLines = 1)
                    }
                    IconButton({ ac(Diyalog.Davet(s)) }) { Icon(Icons.Rounded.PersonAdd, "Davet et", Modifier.size(21.dp)) }
                    IconButton({ ac(Diyalog.Menu(s)) }, Modifier.size(40.dp)) { Icon(Icons.Rounded.MoreHoriz, "Sunucu menüsü") }
                }
            }
            listOf("metin" to "Metin kanalları", "ses" to "Ses kanalları").forEach { (tur, baslik) ->
                item(key = "b$tur") {
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 18.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(baslik.uppercase(), color = Soluk2, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .7.sp, modifier = Modifier.weight(1f))
                        if (s.sahip) Icon(Icons.Rounded.Add, "Kanal ekle", Modifier.size(28.dp).clip(CircleShape).clickable { ac(Diyalog.KanalEkle(s, tur)) }.padding(5.dp), tint = Soluk)
                    }
                }
                items(s.kanallar.filter { it.tur == tur }, key = { it.id }) { k ->
                    Column(Modifier.animateItem()) {
                        KanalSatiri(k, s.sahip, onAyar = { ac(Diyalog.KanalAyar(s, k)) }) {
                            if (k.sesli) sesKatil(k) else Sosyal.ac(Ust.Kanal(k.id, k.ad, s.ad, k.global))
                        }
                        k.ses.forEach { p -> SesKisiSatiri(p) }
                    }
                }
            }
            item {
                Text(
                    if (SES_UYGULAMADA) "Sesli kanala dokun: sesli sohbet ve kamera." else "Sesli kanala dokun: sesli sohbet, kamera ve ekran paylaşımı tarayıcında açılır.",
                    color = Soluk2, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp),
                )
            }
        }
        AnimatedVisibility(bildiri != null, Modifier.align(Alignment.BottomCenter).padding(12.dp), enter = fadeIn() + slideInVertically { it }, exit = fadeOut()) {
            Text(bildiri.orEmpty(), Modifier.clip(RoundedCornerShape(14.dp)).background(Yuzey3).padding(horizontal = 14.dp, vertical = 10.dp), fontSize = 13.sp)
        }
    }
}

@Composable
private fun KanalSatiri(k: Kanal, sahip: Boolean, onAyar: () -> Unit, onClick: () -> Unit) {
    val okunmadi = Cord.okunmadi(k)
    val benim = Ses.oturum?.kid == k.id
    val renk = when { benim -> Yesil; okunmadi -> Metin; else -> Soluk }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (benim) Yesil.copy(alpha = .08f) else Color.Transparent)
            .clickable(onClick = onClick).padding(start = 10.dp, end = 4.dp).height(42.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (k.sesli) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.Tag, null, Modifier.size(19.dp), tint = renk.copy(alpha = .85f))
        Spacer(Modifier.width(8.dp))
        Text(k.ad, Modifier.weight(1f), color = renk, fontWeight = if (okunmadi) FontWeight.Bold else FontWeight.Medium, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (k.ses.isNotEmpty()) Text("${k.ses.size}", color = Soluk, fontSize = 12.sp, modifier = Modifier.padding(end = 6.dp))
        if (okunmadi) Box(Modifier.padding(end = 8.dp).size(8.dp).clip(CircleShape).background(Metin))
        if (sahip) Icon(Icons.Rounded.MoreHoriz, "Kanal ayarları", Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onAyar).padding(6.dp), tint = Soluk2)
    }
}

@Composable
private fun SesKisiSatiri(p: SesKisi) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { Sosyal.ac(Ust.Profil(p.ad)) }.padding(start = 36.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarBalon(p.avatar, 24)
        Spacer(Modifier.width(8.dp))
        Text(p.ad, Modifier.weight(1f), color = Soluk, fontSize = 14.sp, maxLines = 1)
        if (p.ekran) Rozet("CANLI", Kirmizi, Modifier.padding(start = 4.dp))
        if (p.kamera) Icon(Icons.Rounded.Videocam, "Kamera", Modifier.padding(start = 4.dp).size(16.dp), tint = Soluk)
        if (p.sagir) Icon(Icons.Rounded.HeadsetOff, "Sağır", Modifier.padding(start = 4.dp).size(16.dp), tint = Kirmizi)
        else if (p.sessiz) Icon(Icons.Rounded.MicOff, "Sessiz", Modifier.padding(start = 4.dp).size(16.dp), tint = Kirmizi)
    }
}

/** Alt menünün üstünde: sesli kanaldayken küçük bar. */
@Composable
fun SesBari() {
    val o = Ses.oturum
    AnimatedVisibility(o != null && Ses.kucuk, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        val nokta by animateDpAsState(if (Ses.konusan) 4.dp else 0.dp, tween(150), label = "n")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0E1411)).border(1.dp, Yesil.copy(alpha = .32f), RoundedCornerShape(18.dp))
                .clickable { Ses.kucuk = false }.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp + nokta * 2), contentAlignment = Alignment.Center) {
                Box(Modifier.size(10.dp + nokta * 2).clip(CircleShape).background(Yesil.copy(alpha = .3f)))
                Box(Modifier.size(10.dp).clip(CircleShape).background(Yesil))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Seste · ${o?.kanal.orEmpty()}", color = Yesil, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                Text("${o?.sunucu.orEmpty()} · ${Ses.kisi} kişi", color = Soluk, fontSize = 12.sp, maxLines = 1)
            }
            SesBarDugme(if (Ses.sessiz) Icons.Rounded.MicOff else Icons.Rounded.Mic, "Mikrofon", if (Ses.sessiz) Kirmizi.copy(alpha = .22f) else Yuzey3) { Ses.komut("mikrofon") }
            Spacer(Modifier.width(6.dp))
            SesBarDugme(Icons.Rounded.CallEnd, "Ayrıl", Kirmizi) { Ses.komut("ayril") }
        }
    }
}

@Composable
private fun SesBarDugme(ikon: ImageVector, ad: String, arka: Color, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(arka).basilabilir(.88f, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(ikon, ad, Modifier.size(20.dp), tint = Metin)
    }
}

// ============================== metin kanalı ============================== //

@Composable
fun KanalEkrani(u: Ust.Kanal, ben: Kullanici) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.statusBarsPadding().fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Sosyal::geri) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri") }
            Icon(Icons.Rounded.Tag, null, Modifier.size(20.dp), tint = Soluk)
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(u.ad, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1)
                Text(u.sunucu + if (u.global) " · Discord ile aynı oda" else "", color = Soluk, fontSize = 12.sp, maxLines = 1)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Cizgi))
        if (u.global) SohbetGorunurlukKancasi()
        SohbetAkisi(
            yol = "/api/kanal/${u.kid}/mesajlar", yerTutucu = "#${u.ad} kanalına yaz", sinir = if (u.global) 500 else 1000,
            bosMetin = "#${u.ad} kanalının başlangıcı", okundu = { Cord.goruldu(u.kid, it) },
        )
    }
}

// ============================== diyaloglar ============================== //

@Composable
private fun DiyalogGoster(d: Diyalog, degistir: (Diyalog?) -> Unit) {
    val kapsam = rememberCoroutineScope()
    var hata by remember(d) { mutableStateOf<String?>(null) }
    var mesgul by remember(d) { mutableStateOf(false) }
    val kapat = { degistir(null) }
    fun islem(f: suspend () -> Unit) {
        if (mesgul) return
        mesgul = true; hata = null
        kapsam.launch { try { f() } catch (e: ApiHata) { hata = e.message } finally { mesgul = false } }
    }
    @Composable fun Hata() { hata?.let { Text("⚠️ $it", color = Kirmizi, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) } }

    when (d) {
        Diyalog.Ekle -> {
            var ad by remember { mutableStateOf("") }
            var ikon by remember { mutableStateOf(IKONLAR[0]) }
            var davet by remember { mutableStateOf("") }
            Panel(kapat) {
                Text("Sunucu kur", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(10.dp))
                IkonSecici(IKONLAR, ikon) { ikon = it }
                Spacer(Modifier.height(10.dp))
                GirisSatiri(ad, { ad = it.take(40) }, "Sunucu adı", "Kur", mesgul) {
                    islem { val s = Sunucu.json(Api.post("/api/sunucular", JSONObject().put("ad", ad.trim()).put("ikon", ikon))); Cord.guncelle(s); Cord.sec(s.id); kapat() }
                }
                Spacer(Modifier.height(18.dp))
                Text("Davetle katıl", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(10.dp))
                GirisSatiri(davet, { davet = it.take(120) }, "Davet kodu ya da bağlantısı", "Katıl", mesgul) {
                    islem { val s = Sunucu.json(Api.post("/api/sunucular/katil", JSONObject().put("davet", davet.trim()))); Cord.guncelle(s); Cord.sec(s.id); kapat() }
                }
                Hata()
            }
        }
        is Diyalog.Davet -> {
            val pano = LocalClipboardManager.current
            val link = "${Api.sunucu}/davet/${d.s.davet}"
            var kopyalandi by remember { mutableStateOf(false) }
            Panel(kapat) {
                Text("${d.s.ikon} ${d.s.ad} sunucusuna davet et", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("Bu bağlantıyı alan herkes sunucuya katılabilir.", color = Soluk, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                Text(link, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Yuzey2).padding(14.dp), fontSize = 14.sp)
                Text("Davet kodu: ${d.s.davet}", color = Soluk, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                Spacer(Modifier.height(14.dp))
                Button({ pano.setText(AnnotatedString(link)); kopyalandi = true }, Modifier.fillMaxWidth().height(48.dp), shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Mor, contentColor = Arka)) { Text(if (kopyalandi) "Kopyalandı ✓" else "Bağlantıyı kopyala", fontWeight = FontWeight.SemiBold) }
            }
        }
        is Diyalog.Menu -> Panel(kapat) {
            val s = d.s
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                Text(s.ikon, fontSize = 26.sp); Spacer(Modifier.width(10.dp))
                Column { Text(s.ad, fontWeight = FontWeight.Bold); Text("${s.uyeSayisi} üye", color = Soluk, fontSize = 12.sp) }
            }
            MenuOgesi(Icons.Rounded.PersonAdd, "Davet et") { degistir(Diyalog.Davet(s)) }
            MenuOgesi(Icons.Rounded.Group, "Üyeler") { degistir(Diyalog.Uyeler(s)) }
            if (s.sahip) {
                MenuOgesi(Icons.Rounded.Add, "Kanal ekle") { degistir(Diyalog.KanalEkle(s, "metin")) }
                MenuOgesi(Icons.Rounded.Edit, "Sunucuyu düzenle") { degistir(Diyalog.Duzenle(s)) }
                MenuOgesi(Icons.Rounded.Refresh, "Davet bağlantısını yenile") { islem { Cord.guncelle(Sunucu.json(Api.post("/api/sunucu/${s.id}", JSONObject().put("islem", "davet_yenile")))); kapat() } }
                OnayliOge(Icons.Rounded.Delete, "Sunucuyu sil", "${s.ad} ve tüm mesajları kalıcı olarak silinsin mi?") {
                    islem { Api.post("/api/sunucu/${s.id}", JSONObject().put("islem", "sil")); Cord.cikar(s.id); kapat() }
                }
            } else if (!s.ana) OnayliOge(Icons.AutoMirrored.Rounded.ArrowBack, "Sunucudan ayrıl", "${s.ad} sunucusundan ayrılınsın mı?") {
                islem { Api.post("/api/sunucu/${s.id}", JSONObject().put("islem", "ayril")); Cord.cikar(s.id); kapat() }
            }
            Hata()
        }
        is Diyalog.Duzenle -> {
            var ad by remember { mutableStateOf(d.s.ad) }
            var ikon by remember { mutableStateOf(d.s.ikon) }
            Panel(kapat) {
                Text("Sunucuyu düzenle", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(10.dp))
                IkonSecici((listOf(d.s.ikon) + IKONLAR).distinct(), ikon) { ikon = it }
                Spacer(Modifier.height(10.dp))
                GirisSatiri(ad, { ad = it.take(40) }, "Sunucu adı", "Kaydet", mesgul) {
                    islem { Cord.guncelle(Sunucu.json(Api.post("/api/sunucu/${d.s.id}", JSONObject().put("islem", "duzenle").put("ad", ad.trim()).put("ikon", ikon)))); kapat() }
                }
                Hata()
            }
        }
        is Diyalog.KanalEkle -> {
            var ad by remember { mutableStateOf("") }
            var tur by remember { mutableStateOf(d.tur) }
            Panel(kapat) {
                Text("Kanal ekle", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Hap(tur == "metin", "# Metin") { tur = "metin" }
                    Hap(tur == "ses", "🔊 Ses") { tur = "ses" }
                }
                Spacer(Modifier.height(10.dp))
                GirisSatiri(ad, { ad = it.take(30) }, if (tur == "ses") "Oyun Odası" else "kanal-adi", "Ekle", mesgul) {
                    islem { Cord.guncelle(Sunucu.json(Api.post("/api/sunucu/${d.s.id}/kanallar", JSONObject().put("ad", ad.trim()).put("tur", tur)))); kapat() }
                }
                Hata()
            }
        }
        is Diyalog.KanalAyar -> {
            var ad by remember { mutableStateOf(d.k.ad) }
            Panel(kapat) {
                Text((if (d.k.sesli) "🔊 " else "# ") + d.k.ad, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(10.dp))
                GirisSatiri(ad, { ad = it.take(30) }, "Kanal adı", "Kaydet", mesgul) {
                    islem { Cord.guncelle(Sunucu.json(Api.post("/api/kanal/${d.k.id}", JSONObject().put("islem", "adlandir").put("ad", ad.trim())))); kapat() }
                }
                if (!d.k.global) {
                    Spacer(Modifier.height(8.dp))
                    OnayliOge(Icons.Rounded.Delete, "Kanalı sil", "${d.k.ad} kanalı ve mesajları silinsin mi?") {
                        islem { Cord.guncelle(Sunucu.json(Api.post("/api/kanal/${d.k.id}", JSONObject().put("islem", "sil")))); kapat() }
                    }
                }
                Hata()
            }
        }
        is Diyalog.Uyeler -> {
            val (durum, tekrar) = rememberYukleyici(d.s.id) { Api.get("/api/sunucu/${d.s.id}/uyeler").getJSONArray("uyeler").harita { Kullanici.json(it) to it.optBoolean("sahip") } }
            Panel(kapat) {
                Text("Üyeler · ${d.s.uyeSayisi}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(10.dp))
                DurumGoster(durum, tekrar, iskelet = { YukleniyorListe(3, 48) }) { liste ->
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        liste.sortedByDescending { it.first.online }.forEach { (k, sahip) ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { kapat(); Sosyal.ac(Ust.Profil(k.ad)) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                AvatarBalon(k.avatar, 36, online = k.online)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(k.ad + if (sahip) " 👑" else "", fontWeight = FontWeight.SemiBold)
                                    Text(k.durum.ifBlank { if (k.online) "Çevrimiçi" else once(k.sonGorulme) }, color = Soluk, fontSize = 12.sp, maxLines = 1)
                                }
                                if (d.s.sahip && !sahip && !d.s.ana) TextButton({
                                    islem { Cord.guncelle(Sunucu.json(Api.post("/api/sunucu/${d.s.id}", JSONObject().put("islem", "at").put("kullanici", k.ad)))); tekrar() }
                                }) { Text("Çıkar", color = Kirmizi) }
                            }
                        }
                    }
                }
                Hata()
            }
        }
    }
}

@Composable
private fun Panel(kapat: () -> Unit, icerik: @Composable ColumnScope.() -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = kapat) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Yuzey).border(1.dp, Cizgi, RoundedCornerShape(24.dp)).padding(18.dp),
            content = icerik,
        )
    }
}

@Composable
private fun IkonSecici(liste: List<String>, secili: String, sec: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(liste) { e ->
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(if (e == secili) Pembe.copy(alpha = .18f) else Yuzey2)
                    .border(1.dp, if (e == secili) Pembe else Cizgi, RoundedCornerShape(14.dp)).clickable { sec(e) },
                contentAlignment = Alignment.Center,
            ) { Text(e, fontSize = 22.sp) }
        }
    }
}

@Composable
private fun GirisSatiri(deger: String, degis: (String) -> Unit, ipucu: String, dugme: String, mesgul: Boolean, gonder: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            deger, degis, Modifier.weight(1f), placeholder = { Text(ipucu, color = Soluk2) }, singleLine = true, shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Metin.copy(alpha = .4f), unfocusedBorderColor = Cizgi, cursorColor = Pembe),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (deger.isNotBlank()) gonder() }),
        )
        Spacer(Modifier.width(8.dp))
        Button(gonder, Modifier.height(52.dp), enabled = deger.isNotBlank() && !mesgul, shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Mor, contentColor = Arka)) {
            if (mesgul) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Arka) else Text(dugme, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun MenuOgesi(ikon: ImageVector, metin: String, renk: Color = Metin, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(Yuzey2).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ikon, null, Modifier.size(20.dp), tint = renk)
        Spacer(Modifier.width(12.dp))
        Text(metin, color = renk, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun OnayliOge(ikon: ImageVector, metin: String, soru: String, onay: () -> Unit) {
    var sor by remember { mutableStateOf(false) }
    MenuOgesi(ikon, if (sor) "Emin misin? Tekrar dokun" else metin, Kirmizi) { if (sor) onay() else sor = true }
    if (sor) Text(soru, color = Soluk, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 2.dp))
}
