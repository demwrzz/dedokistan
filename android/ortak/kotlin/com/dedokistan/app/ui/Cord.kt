@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.dedokistan.app.str
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

// ============================== sesli kanal ============================== //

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

// ============================== paneller ============================== //

/** Alttan açılan paneller (geniş ekranda ortada açılır). */
sealed class CordPanel {
    data object Ekle : CordPanel()
    data class Davet(val sid: Int) : CordPanel()
    data class Menu(val sid: Int) : CordPanel()
    data class BildirimAyar(val sid: Int) : CordPanel()
    data class Duzenle(val sid: Int) : CordPanel()
    data class KanalEkle(val sid: Int, val tur: String = "metin") : CordPanel()
    data class KanalAyar(val sid: Int, val kid: Int) : CordPanel()
    data class KanalBilgi(val sid: Int, val kid: Int) : CordPanel()
    data class Uyeler(val sid: Int) : CordPanel()
    data class Kisi(val sid: Int, val ad: String) : CordPanel()
    data class Roller(val sid: Int) : CordPanel()
    data class RolDuzenle(val sid: Int, val rid: Int) : CordPanel()
    data object VarlikSec : CordPanel()
}

object CordUI {
    var panel by mutableStateOf<CordPanel?>(null)
    var bildiri by mutableStateOf<String?>(null)
        private set
    var bildiriNo by mutableIntStateOf(0)
        private set
    /** Açık metin kanalının yazı kutusuna "@ad " ekler (kanal açık değilse null). */
    var bahset: ((String) -> Unit)? = null

    fun ac(p: CordPanel) { panel = p }
    fun kapat() { panel = null }
    fun bildir(m: String?) { if (m.isNullOrBlank()) return; bildiri = m; bildiriNo++ }
    fun bildiriBitti(no: Int) { if (no == bildiriNo) bildiri = null }
}

private val IKONLAR = listOf("🏰", "🎮", "🔥", "🎧", "⚽", "🍕", "🐺", "🚀", "💀", "🌙", "🎨", "📚")
private val SeritArka = Color(0xFF060607)
val PanelArka = Color(0xFF0E0E12)

/** Panel açıkken geniş ekranda mı (ortada pencere) yoksa telefonda mı (alttan sayfa). */
val LocalGenisPanel = staticCompositionLocalOf { false }

// ============================== ana ekran ============================== //

@Composable
fun SohbetEkrani(ben: Kullanici, benGuncelle: (Kullanici) -> Unit) {
    var hata by remember { mutableStateOf<String?>(null) }
    var deneme by remember { mutableIntStateOf(0) }
    LaunchedEffect(deneme) {
        while (true) {
            try { Cord.yenile(); hata = null } catch (e: ApiHata) { if (Cord.liste == null) hata = e.message }
            delay(if (Ses.oturum != null) 3000 else 5000)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val genis = maxWidth >= 900.dp
        val uyeSutunu = maxWidth >= 1240.dp
        // Bildirime dokunulunca o kanalı aç
        val hazir = Cord.liste != null
        LaunchedEffect(Cord.acilacak, hazir, genis) {
            val kid = Cord.acilacak ?: return@LaunchedEffect
            val l = Cord.liste ?: return@LaunchedEffect
            Cord.acilacak = null
            val s = l.firstOrNull { x -> x.kanallar.any { it.id == kid } } ?: return@LaunchedEffect
            val k = s.kanallar.first { it.id == kid }
            Cord.sec(s.id)
            Cord.kanalSec(s.id, k.id)
            if (!genis) {
                Sosyal.yigin.removeAll { it is Ust.Kanal }
                Sosyal.ac(Ust.Kanal(k.id, k.ad, s.ad, k.global, s.id))
            }
        }
        val s = Cord.secili()
        // Menüler geniş pencerede ortada pencere, telefonda alttan çıkan sayfa olarak açılsın
        CompositionLocalProvider(LocalGenisPanel provides (maxWidth >= 700.dp)) {
            Row(Modifier.fillMaxSize()) {
                SunucuSeridi()
                Box(Modifier.width(1.dp).fillMaxHeight().background(Cizgi))
                Box(Modifier.then(if (genis) Modifier.width(272.dp).background(PanelArka) else Modifier.weight(1f)).fillMaxHeight()) {
                    val l = Cord.liste
                    when {
                        Cord.dmAcik -> DmAna()
                        l == null && hata != null -> Box(Modifier.padding(16.dp).statusBarsPadding()) { HataKutusu(hata!!) { hata = null; deneme++ } }
                        l == null -> Column(Modifier.statusBarsPadding().padding(top = 8.dp)) { YukleniyorListe(6, 44) }
                        s == null -> BosDurum(Icons.Rounded.AddCircleOutline, "Henüz sunucun yok", "Soldaki + ile kur ya da davetle katıl.", Modifier.align(Alignment.Center))
                        else -> Crossfade(s.id, animationSpec = tween(180), label = "sunucu") { id ->
                            Cord.sunucu(id)?.let { SunucuPaneli(it, genis, ben) }
                        }
                    }
                }
                if (genis) {
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Cizgi))
                    Box(Modifier.weight(1f).fillMaxHeight().background(Arka)) {
                        when {
                            Cord.dmAcik -> BosDurum(Icons.Rounded.Forum, "Özel mesajlar", "Soldan bir sohbet seç ya da arkadaşlarına göz at.", Modifier.align(Alignment.Center))
                            Cord.liste == null -> {}
                            s == null -> BosDurum(Icons.Rounded.Forum, "DedokCord", "Bir sunucu kur ya da davetle katıl.", Modifier.align(Alignment.Center))
                            else -> {
                                val k = Cord.seciliKanal(s)
                                if (k == null) BosDurum(Icons.Rounded.Tag, "Metin kanalı yok", "Sunucu menüsünden bir metin kanalı aç.", Modifier.align(Alignment.Center))
                                else key(k.id) { KanalEkrani(Ust.Kanal(k.id, k.ad, s.ad, k.global, s.id), ben, gomulu = true, uyeSutunu = uyeSutunu) }
                            }
                        }
                    }
                    if (uyeSutunu && !Cord.dmAcik && s != null && !Cord.uyeGizli) {
                        Box(Modifier.width(1.dp).fillMaxHeight().background(Cizgi))
                        UyeSutunu(s, Modifier.width(250.dp).fillMaxHeight().background(PanelArka))
                    }
                }
            }
        }
    }
}

/** Basınca içe göçen; basılı tutunca ayrı iş yapan tıklama. */
private fun Modifier.basUzun(onUzun: (() -> Unit)?, onClick: () -> Unit): Modifier = composed {
    val kaynak = remember { MutableInteractionSource() }
    val basili by kaynak.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (basili) .9f else 1f,
        if (basili) spring(stiffness = Spring.StiffnessHigh) else spring(.55f, Spring.StiffnessMediumLow), label = "bas",
    )
    graphicsLayer { scaleX = s; scaleY = s }.combinedClickable(interactionSource = kaynak, indication = null, onLongClick = onUzun, onClick = onClick)
}

@Composable
private fun SunucuSeridi() {
    Column(
        Modifier.width(72.dp).fillMaxHeight().background(SeritArka).verticalScroll(rememberScrollState()).statusBarsPadding().padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val rz = Sosyal.dmSayi + Sosyal.istekSayi
        SeritSimgesi(Cord.dmAcik, false, false, if (Cord.dmAcik) Pembe else Yuzey2, rz, null, { Cord.dmAcik = true }) {
            Icon(Icons.Rounded.Forum, "Özel mesajlar", Modifier.size(22.dp), tint = Metin)
        }
        Box(Modifier.width(30.dp).height(2.dp).clip(CircleShape).background(Yuzey3))
        Cord.liste.orEmpty().forEach { s ->
            SeritSimgesi(
                !Cord.dmAcik && s.id == Cord.seciliId, s.okunmadi && s.bildirim != "hic", s.sesteKimVar, s.renk.copy(alpha = .22f), s.bahsetme,
                { CordUI.ac(CordPanel.Menu(s.id)) }, { Cord.sec(s.id) },
            ) { Text(s.ikon, fontSize = 23.sp) }
        }
        SeritSimgesi(false, false, false, Yuzey, 0, null, { CordUI.ac(CordPanel.Ekle) }) { Icon(Icons.Rounded.Add, "Sunucu ekle", tint = Yesil) }
    }
}

@Composable
private fun SeritSimgesi(
    secili: Boolean, yeni: Boolean, ses: Boolean, arka: Color, sayi: Int, onUzun: (() -> Unit)?, onClick: () -> Unit,
    icerik: @Composable () -> Unit,
) {
    val kose by animateDpAsState(if (secili) 16.dp else 24.dp, spring(.7f, Spring.StiffnessMedium), label = "k")
    val cizgi by animateDpAsState(if (secili) 34.dp else if (yeni) 8.dp else 0.dp, spring(.7f, Spring.StiffnessMedium), label = "c")
    Box(Modifier.fillMaxWidth().height(48.dp)) {
        Box(Modifier.align(Alignment.CenterStart).width(4.dp).height(cizgi).clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)).background(Metin))
        Box(Modifier.align(Alignment.Center)) {
            Box(Modifier.size(48.dp).basUzun(onUzun, onClick).clip(RoundedCornerShape(kose)).background(arka), contentAlignment = Alignment.Center) { icerik() }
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

/** Kırmızı sayı rozeti (bahsetme sayısı). */
@Composable
fun SayiRozeti(n: Int, modifier: Modifier = Modifier) {
    Text(
        if (n > 99) "99+" else "$n", modifier.clip(CircleShape).background(Kirmizi).padding(horizontal = 6.dp, vertical = 1.dp),
        color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, style = Rakam,
    )
}

@Composable
private fun SunucuPaneli(s: Sunucu, genis: Boolean, ben: Kullanici) {
    val uri = LocalUriHandler.current
    val kapsam = rememberCoroutineScope()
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
                    CordUI.bildir("Sesli kanal tarayıcında açıldı 🔊")
                }
            } catch (e: ApiHata) { CordUI.bildir(e.message) }
        }
    }
    val seciliKid = if (genis) Cord.seciliKanal(s)?.id else null
    Column(Modifier.fillMaxSize()) {
        // ---- başlık
        Row(
            Modifier.statusBarsPadding().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(s.renk.copy(alpha = .25f), Yuzey))).border(1.dp, Cizgi, RoundedCornerShape(18.dp))
                .clickable { CordUI.ac(CordPanel.Menu(s.id)) }.padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val boyut = if (genis) 36.dp else 42.dp
            Box(Modifier.size(boyut).clip(RoundedCornerShape(12.dp)).background(s.renk.copy(alpha = .25f)), contentAlignment = Alignment.Center) { Text(s.ikon, fontSize = if (genis) 19.sp else 22.sp) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(s.ad, fontWeight = FontWeight.Bold, fontSize = if (genis) 15.sp else 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${s.uyeSayisi} üye" + if (s.ana) " · Discord'a bağlı" else "", color = Soluk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton({ CordUI.ac(CordPanel.Davet(s.id)) }, Modifier.size(36.dp)) { Icon(Icons.Rounded.PersonAdd, "Davet et", Modifier.size(19.dp)) }
            Icon(Icons.Rounded.ExpandMore, "Sunucu menüsü", Modifier.padding(end = 4.dp).size(22.dp), tint = Soluk)
        }
        // ---- kanallar
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp)) {
            listOf("metin" to "Metin kanalları", "ses" to "Ses kanalları").forEach { (tur, baslik) ->
                val liste = s.kanallar.filter { it.tur == tur }
                item(key = "b$tur") {
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(baslik.uppercase(), color = Soluk2, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .7.sp, modifier = Modifier.weight(1f))
                        if (s.yetkiVar(Y.KANAL)) Icon(
                            Icons.Rounded.Add, "Kanal ekle",
                            Modifier.size(28.dp).clip(CircleShape).clickable { CordUI.ac(CordPanel.KanalEkle(s.id, tur)) }.padding(5.dp), tint = Soluk,
                        )
                    }
                }
                items(liste, key = { it.id }) { k ->
                    Column(Modifier.animateItem()) {
                        KanalSatiri(k, s, k.id == seciliKid, onAyar = { CordUI.ac(CordPanel.KanalAyar(s.id, k.id)) }) {
                            when {
                                k.sesli -> sesKatil(k)
                                genis -> Cord.kanalSec(s.id, k.id)
                                else -> Sosyal.ac(Ust.Kanal(k.id, k.ad, s.ad, k.global, s.id))
                            }
                        }
                        k.ses.forEach { p -> SesKisiSatiri(p, s.id) }
                    }
                }
            }
            item(key = "ipucu") {
                Text(
                    if (SES_UYGULAMADA) "Sesli kanala dokun: sesli sohbet ve kamera." else "Sesli kanala tıkla: sesli sohbet, kamera ve ekran paylaşımı tarayıcında açılır.",
                    color = Soluk2, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp),
                )
            }
        }
        KullaniciSeridi(ben)
    }
}

@Composable
private fun KanalSatiri(k: Kanal, s: Sunucu, secili: Boolean, onAyar: () -> Unit, onClick: () -> Unit) {
    val benim = Ses.oturum?.kid == k.id
    val okunmadi = k.okunmadi
    val sessiz = s.bildirim == "hic"
    val renk = when { benim -> Yesil; secili || (okunmadi && !sessiz) -> Metin; else -> Soluk }
    val yonetici = s.yetkiVar(Y.KANAL)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 1.dp).clip(RoundedCornerShape(10.dp))
            .background(when { benim -> Yesil.copy(alpha = .08f); secili -> Yuzey3; else -> Color.Transparent })
            .combinedClickable(onLongClick = if (yonetici) onAyar else null, onClick = onClick)
            .padding(start = 10.dp, end = 4.dp).height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (k.sesli) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.Tag, null, Modifier.size(19.dp), tint = renk.copy(alpha = .85f))
        Spacer(Modifier.width(8.dp))
        Text(
            k.ad, Modifier.weight(1f), color = renk, fontWeight = if (okunmadi && !sessiz) FontWeight.Bold else FontWeight.Medium,
            fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (k.ses.isNotEmpty()) Text("${k.ses.size}", color = Soluk, fontSize = 12.sp, modifier = Modifier.padding(end = 6.dp))
        if (k.bahsetme > 0) SayiRozeti(k.bahsetme, Modifier.padding(end = 6.dp))
        else if (okunmadi && !sessiz && !secili) Box(Modifier.padding(end = 8.dp).size(8.dp).clip(CircleShape).background(Metin))
        if (yonetici) Icon(Icons.Rounded.MoreHoriz, "Kanal ayarları", Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onAyar).padding(6.dp), tint = Soluk2)
    }
}

@Composable
private fun SesKisiSatiri(p: SesKisi, sid: Int) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { CordUI.ac(CordPanel.Kisi(sid, p.ad)) }
            .padding(start = 36.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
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

/** Kanal listesinin altında: senin avatarın, durumun; dokununca durum seçilir. */
@Composable
private fun KullaniciSeridi(ben: Kullanici) {
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Cizgi))
        Row(
            Modifier.fillMaxWidth().background(SeritArka.copy(alpha = .55f)).clickable { CordUI.ac(CordPanel.VarlikSec) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AvatarBalon(ben.avatar, 34, varlik = ben.gorunenVarlik, zemin = Color(0xFF0A0A0C))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(ben.ad, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(ben.durum.ifBlank { Varlik.ad(ben.gorunenVarlik) }, color = Soluk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (Ses.oturum != null) {
                IconButton({ Ses.komut("mikrofon") }, Modifier.size(36.dp)) {
                    Icon(if (Ses.sessiz) Icons.Rounded.MicOff else Icons.Rounded.Mic, "Mikrofon", Modifier.size(19.dp), tint = if (Ses.sessiz) Kirmizi else Metin)
                }
            }
            Icon(Icons.Rounded.UnfoldMore, null, Modifier.size(18.dp), tint = Soluk2)
        }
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

// ============================== üyeler ============================== //

/** Üyeleri gruplar: ayrı gösterilen roller (çevrimiçi olanlar), sonra çevrimiçi, sonra çevrimdışı. */
fun uyeGruplari(s: Sunucu, l: List<Uye>): List<Pair<String, List<Uye>>> {
    val out = mutableListOf<Pair<String, List<Uye>>>()
    val kalan = l.toMutableList()
    val siralama = compareBy<Uye> { it.ad.lowercase() }
    for (r in s.roller.filter { it.ayri }.sortedByDescending { it.sira }) {
        val g = kalan.filter { it.k.online && it.ayriRol == r.id }
        if (g.isNotEmpty()) { out += r.ad to g.sortedWith(siralama); kalan.removeAll(g) }
    }
    val (acik, kapali) = kalan.partition { it.k.online }
    if (acik.isNotEmpty()) out += "Çevrimiçi" to acik.sortedWith(siralama)
    if (kapali.isNotEmpty()) out += "Çevrimdışı" to kapali.sortedWith(siralama)
    return out
}

@Composable
private fun UyeGrupBasligi(ad: String, n: Int) {
    Text(
        "${ad.uppercase()} — $n", color = Soluk2, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .6.sp,
        modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 4.dp),
    )
}

@Composable
private fun UyeSatiri(u: Uye, sid: Int, zemin: Color) {
    val acik = u.k.online
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { CordUI.ac(CordPanel.Kisi(sid, u.ad)) }
            .padding(horizontal = 8.dp, vertical = 5.dp).alpha(if (acik) 1f else .45f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarBalon(u.k.avatar, 34, varlik = u.k.gorunenVarlik, zemin = zemin)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(u.ad, Modifier.weight(1f, fill = false), color = u.renkC ?: Metin, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (u.sahip) Text(" 👑", fontSize = 12.sp)
            }
            if (u.k.durum.isNotBlank()) Text(u.k.durum, color = Soluk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Geniş ekranda sağdaki üye sütunu. */
@Composable
private fun UyeSutunu(s: Sunucu, modifier: Modifier) {
    var liste by remember(s.id) { mutableStateOf(Cord.onbellektekiUyeler(s.id)) }
    LaunchedEffect(s.id, Cord.uyeSurum) {
        var zorla = false
        while (true) {
            try { liste = Cord.uyeler(s, zorla) } catch (_: ApiHata) {}
            delay(30_000); zorla = true
        }
    }
    val l = liste
    if (l == null) Column(modifier.statusBarsPadding()) { YukleniyorListe(6, 40) }
    else LazyColumn(modifier, contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 16.dp)) {
        uyeGruplari(s, l).forEach { (ad, g) ->
            item(key = "g$ad") { UyeGrupBasligi(ad, g.size) }
            items(g, key = { "u" + it.ad }) { UyeSatiri(it, s.id, PanelArka) }
        }
    }
}

// ============================== panel kabı ============================== //

/**
 * Telefonda alttan açılan sayfa, geniş ekranda ortada küçük pencere.
 * [icerik] kendisine verilen "kapat"ı çağırınca kayarak kapanır.
 */
@Composable
fun AltSayfa(onKapat: () -> Unit, kaydir: Boolean = true, icerik: @Composable ColumnScope.(kapat: () -> Unit) -> Unit) {
    val govde = if (kaydir) Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 18.dp)
                else Modifier.fillMaxWidth().padding(bottom = 12.dp)
    if (LocalGenisPanel.current) {
        androidx.compose.ui.window.Dialog(onDismissRequest = onKapat) {
            Column(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Yuzey)
                    .border(1.dp, Cizgi, RoundedCornerShape(22.dp)).padding(top = 18.dp),
            ) { Column(govde) { icerik(onKapat) } }
        }
    } else {
        val durum = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val kapsam = rememberCoroutineScope()
        val kapat: () -> Unit = { kapsam.launch { durum.hide() }.invokeOnCompletion { onKapat() } }
        ModalBottomSheet(
            onDismissRequest = onKapat, sheetState = durum, containerColor = Yuzey, contentColor = Metin,
            scrimColor = Color.Black.copy(alpha = .55f), shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 12.dp).size(36.dp, 4.dp).clip(CircleShape).background(Soluk2)) },
        ) { Column(govde) { icerik(kapat) } }
    }
}

private class Islem(private val kapsam: CoroutineScope) {
    var hata by mutableStateOf<String?>(null)
    var mesgul by mutableStateOf(false)
    fun calistir(f: suspend () -> Unit) {
        if (mesgul) return
        mesgul = true; hata = null
        kapsam.launch { try { f() } catch (e: ApiHata) { hata = e.message } finally { mesgul = false } }
    }
}

@Composable
private fun rememberIslem(): Islem {
    val k = rememberCoroutineScope()
    return remember { Islem(k) }
}

@Composable
fun PanelBaslik(baslik: String, alt: String? = null) {
    Column(Modifier.padding(bottom = 12.dp)) {
        Text(baslik, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        if (alt != null) Text(alt, color = Soluk, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
fun AltBaslik(m: String) {
    Text(m, color = Soluk2, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .6.sp, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
}

@Composable
private fun HataYazi(m: String?) {
    if (m != null) Text("⚠️ $m", color = Kirmizi, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
}

/** Panelleri ve kısa bildirileri gösterir. Uygulamanın en üstünde bir kez çağrılır. */
@Composable
fun CordKatmani(ben: Kullanici, benGuncelle: (Kullanici) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalGenisPanel provides (maxWidth >= 700.dp)) {
            CordUI.panel?.let { p -> key(p) { PanelGoster(p, ben, benGuncelle) } }
        }
        val no = CordUI.bildiriNo
        LaunchedEffect(no) { delay(2800); CordUI.bildiriBitti(no) }
        AnimatedVisibility(
            CordUI.bildiri != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 14.dp, start = 16.dp, end = 16.dp),
            enter = fadeIn(tween(160)) + slideInVertically { -it }, exit = fadeOut(tween(200)),
        ) {
            var son by remember { mutableStateOf("") }
            CordUI.bildiri?.let { son = it }
            Text(
                son, Modifier.clip(RoundedCornerShape(14.dp)).background(Yuzey3).border(1.dp, Cizgi, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun PanelGoster(p: CordPanel, ben: Kullanici, benGuncelle: (Kullanici) -> Unit) {
    val s: Sunucu? = when (p) {
        is CordPanel.Davet -> Cord.sunucu(p.sid)
        is CordPanel.Menu -> Cord.sunucu(p.sid)
        is CordPanel.BildirimAyar -> Cord.sunucu(p.sid)
        is CordPanel.Duzenle -> Cord.sunucu(p.sid)
        is CordPanel.KanalEkle -> Cord.sunucu(p.sid)
        is CordPanel.KanalAyar -> Cord.sunucu(p.sid)
        is CordPanel.KanalBilgi -> Cord.sunucu(p.sid)
        is CordPanel.Uyeler -> Cord.sunucu(p.sid)
        is CordPanel.Roller -> Cord.sunucu(p.sid)
        is CordPanel.RolDuzenle -> Cord.sunucu(p.sid)
        else -> null
    }
    val sunucuGerekli = p !is CordPanel.Ekle && p !is CordPanel.Kisi && p !is CordPanel.VarlikSec
    if (sunucuGerekli && s == null) { LaunchedEffect(Unit) { CordUI.kapat() }; return }
    when (p) {
        CordPanel.Ekle -> EklePaneli()
        is CordPanel.Davet -> DavetPaneli(s!!)
        is CordPanel.Menu -> MenuPaneli(s!!)
        is CordPanel.BildirimAyar -> BildirimPaneli(s!!)
        is CordPanel.Duzenle -> DuzenlePaneli(s!!)
        is CordPanel.KanalEkle -> KanalEklePaneli(s!!, p.tur)
        is CordPanel.KanalAyar -> {
            val k = s!!.kanallar.firstOrNull { it.id == p.kid }
            if (k != null) KanalAyarPaneli(s, k) else LaunchedEffect(Unit) { CordUI.kapat() }
        }
        is CordPanel.KanalBilgi -> {
            val k = s!!.kanallar.firstOrNull { it.id == p.kid }
            if (k != null) KanalBilgiPaneli(s, k) else LaunchedEffect(Unit) { CordUI.kapat() }
        }
        is CordPanel.Uyeler -> UyelerPaneli(s!!)
        is CordPanel.Kisi -> KisiPaneli(p.sid, p.ad, ben)
        is CordPanel.Roller -> RollerPaneli(s!!)
        is CordPanel.RolDuzenle -> {
            val r = s!!.roller.firstOrNull { it.id == p.rid }
            if (r != null) RolDuzenlePaneli(s, r) else LaunchedEffect(Unit) { CordUI.ac(CordPanel.Roller(s.id)) }
        }
        CordPanel.VarlikSec -> VarlikPaneli(ben, benGuncelle)
    }
}

// ============================== tek tek paneller ============================== //

@Composable
private fun EklePaneli() {
    val islem = rememberIslem()
    var ad by remember { mutableStateOf("") }
    var ikon by remember { mutableStateOf(IKONLAR[0]) }
    var davet by remember { mutableStateOf("") }
    AltSayfa(CordUI::kapat) { kapat ->
        PanelBaslik("Sunucu kur", "Arkadaşlarınla kendi yerin: kanallar, roller, sesli sohbet.")
        IkonSecici(IKONLAR, ikon) { ikon = it }
        Spacer(Modifier.height(10.dp))
        GirisSatiri(ad, { ad = it.take(40) }, "Sunucu adı", "Kur", islem.mesgul) {
            islem.calistir { val s = Sunucu.json(Api.post("/api/sunucular", JSONObject().put("ad", ad.trim()).put("ikon", ikon))); Cord.guncelle(s); Cord.sec(s.id); kapat() }
        }
        Spacer(Modifier.height(22.dp))
        PanelBaslik("Davetle katıl")
        GirisSatiri(davet, { davet = it.take(120) }, "Davet kodu ya da bağlantısı", "Katıl", islem.mesgul) {
            islem.calistir { val s = Sunucu.json(Api.post("/api/sunucular/katil", JSONObject().put("davet", davet.trim()))); Cord.guncelle(s); Cord.sec(s.id); kapat() }
        }
        HataYazi(islem.hata)
    }
}

@Composable
private fun DavetPaneli(s: Sunucu) {
    val pano = LocalClipboardManager.current
    val link = "${Api.sunucu}/davet/${s.davet}"
    var kopyalandi by remember { mutableStateOf(false) }
    AltSayfa(CordUI::kapat) {
        PanelBaslik("${s.ikon} ${s.ad} sunucusuna davet et", "Bu bağlantıyı alan herkes sunucuya katılabilir.")
        Text(link, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Yuzey2).padding(14.dp), fontSize = 14.sp)
        Text("Davet kodu: ${s.davet}", color = Soluk, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
        Spacer(Modifier.height(14.dp))
        Button(
            { pano.setText(AnnotatedString(link)); kopyalandi = true }, Modifier.fillMaxWidth().height(48.dp), shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = Mor, contentColor = Arka),
        ) { Text(if (kopyalandi) "Kopyalandı ✓" else "Bağlantıyı kopyala", fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun MenuPaneli(s: Sunucu) {
    val islem = rememberIslem()
    AltSayfa(CordUI::kapat) { kapat ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(s.renk.copy(alpha = .25f)), contentAlignment = Alignment.Center) { Text(s.ikon, fontSize = 24.sp) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(s.ad, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("${s.uyeSayisi} üye", color = Soluk, fontSize = 12.sp)
            }
        }
        MenuOgesi(Icons.Rounded.PersonAdd, "Davet et") { CordUI.ac(CordPanel.Davet(s.id)) }
        if (s.okunmadi) MenuOgesi(Icons.Rounded.DoneAll, "Okundu olarak işaretle") {
            islem.calistir { Cord.guncelle(Sunucu.json(Api.post("/api/sunucu/${s.id}", JSONObject().put("islem", "okundu")))); CordUI.bildir("Hepsi okundu ✓"); kapat() }
        }
        MenuOgesi(Icons.Rounded.Notifications, "Bildirim ayarları", alt = bildirimAdi(s.bildirim)) { CordUI.ac(CordPanel.BildirimAyar(s.id)) }
        MenuOgesi(Icons.Rounded.Group, "Üyeler") { CordUI.ac(CordPanel.Uyeler(s.id)) }
        if (!s.ana && s.yetkiVar(Y.ROL)) MenuOgesi(Icons.Rounded.Shield, "Roller") { CordUI.ac(CordPanel.Roller(s.id)) }
        if (s.yetkiVar(Y.KANAL)) MenuOgesi(Icons.Rounded.Add, "Kanal oluştur") { CordUI.ac(CordPanel.KanalEkle(s.id)) }
        if (!s.ana && s.yetkiVar(Y.SUNUCU)) {
            MenuOgesi(Icons.Rounded.Edit, "Sunucuyu düzenle") { CordUI.ac(CordPanel.Duzenle(s.id)) }
            MenuOgesi(Icons.Rounded.Refresh, "Davet bağlantısını yenile") {
                islem.calistir { Cord.guncelle(Sunucu.json(Api.post("/api/sunucu/${s.id}", JSONObject().put("islem", "davet_yenile")))); CordUI.bildir("Yeni davet bağlantısı hazır"); kapat() }
            }
        }
        if (!s.ana && s.sahip) OnayliOge(Icons.Rounded.Delete, "Sunucuyu sil", "${s.ad} ve tüm mesajları kalıcı olarak silinsin mi?") {
            islem.calistir { Api.post("/api/sunucu/${s.id}", JSONObject().put("islem", "sil")); Cord.cikar(s.id); kapat() }
        }
        else if (!s.ana) OnayliOge(Icons.AutoMirrored.Rounded.Logout, "Sunucudan ayrıl", "${s.ad} sunucusundan ayrılınsın mı?") {
            islem.calistir { Api.post("/api/sunucu/${s.id}", JSONObject().put("islem", "ayril")); Cord.cikar(s.id); kapat() }
        }
        HataYazi(islem.hata)
    }
}

private fun bildirimAdi(v: String) = when (v) { "bahsetme" -> "Yalnızca @bahsetmeler"; "hic" -> "Kapalı"; else -> "Tüm mesajlar" }

@Composable
private fun BildirimPaneli(s: Sunucu) {
    val islem = rememberIslem()
    AltSayfa(CordUI::kapat) {
        PanelBaslik("Bildirim ayarları", "${s.ikon} ${s.ad}")
        listOf(
            Triple("tum", "Tüm mesajlar", "Her yeni mesajda bildirim gelir."),
            Triple("bahsetme", "Yalnızca @bahsetmeler", "Biri senden bahsedince ya da mesajını yanıtlayınca."),
            Triple("hic", "Hiçbiri", "Bu sunucudan bildirim gelmez, kanallar soluk görünür."),
        ).forEach { (v, ad, aciklama) ->
            val secili = s.bildirim == v
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(if (secili) Yuzey3 else Yuzey2)
                    .clickable { if (!secili) islem.calistir { Cord.guncelle(Sunucu.json(Api.post("/api/sunucu/${s.id}", JSONObject().put("islem", "bildirim").put("seviye", v)))) } }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(ad, fontWeight = FontWeight.SemiBold)
                    Text(aciklama, color = Soluk, fontSize = 12.sp)
                }
                RadioButton(secili, null, colors = RadioButtonDefaults.colors(selectedColor = Pembe, unselectedColor = Soluk2))
            }
        }
        HataYazi(islem.hata)
    }
}

@Composable
private fun DuzenlePaneli(s: Sunucu) {
    val islem = rememberIslem()
    var ad by remember { mutableStateOf(s.ad) }
    var ikon by remember { mutableStateOf(s.ikon) }
    AltSayfa(CordUI::kapat) { kapat ->
        PanelBaslik("Sunucuyu düzenle")
        IkonSecici((listOf(s.ikon) + IKONLAR).distinct(), ikon) { ikon = it }
        Spacer(Modifier.height(10.dp))
        GirisSatiri(ad, { ad = it.take(40) }, "Sunucu adı", "Kaydet", islem.mesgul) {
            islem.calistir { Cord.guncelle(Sunucu.json(Api.post("/api/sunucu/${s.id}", JSONObject().put("islem", "duzenle").put("ad", ad.trim()).put("ikon", ikon)))); kapat() }
        }
        HataYazi(islem.hata)
    }
}

@Composable
private fun KanalEklePaneli(s: Sunucu, ilkTur: String) {
    val islem = rememberIslem()
    var ad by remember { mutableStateOf("") }
    var konu by remember { mutableStateOf("") }
    var tur by remember { mutableStateOf(ilkTur) }
    AltSayfa(CordUI::kapat) { kapat ->
        PanelBaslik("Kanal oluştur", "${s.ikon} ${s.ad}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Hap(tur == "metin", "# Metin") { tur = "metin" }
            Hap(tur == "ses", "🔊 Ses") { tur = "ses" }
        }
        Spacer(Modifier.height(12.dp))
        if (tur == "metin") {
            Alan(konu, { konu = it.take(120) }, "Konu (isteğe bağlı): bu kanal ne için?")
            Spacer(Modifier.height(8.dp))
        }
        GirisSatiri(ad, { ad = it.take(30) }, if (tur == "ses") "Oyun Odası" else "kanal-adi", "Oluştur", islem.mesgul) {
            islem.calistir {
                val g = JSONObject().put("ad", ad.trim()).put("tur", tur)
                if (tur == "metin" && konu.isNotBlank()) g.put("konu", konu.trim())
                Cord.guncelle(Sunucu.json(Api.post("/api/sunucu/${s.id}/kanallar", g))); kapat()
            }
        }
        HataYazi(islem.hata)
    }
}

@Composable
private fun KanalAyarPaneli(s: Sunucu, k: Kanal) {
    val islem = rememberIslem()
    var ad by remember { mutableStateOf(k.ad) }
    var konu by remember { mutableStateOf(k.konu) }
    fun gonder(g: JSONObject, sonra: () -> Unit = {}) = islem.calistir { Cord.guncelle(Sunucu.json(Api.post("/api/kanal/${k.id}", g))); sonra() }
    AltSayfa(CordUI::kapat) { kapat ->
        PanelBaslik((if (k.sesli) "🔊 " else "# ") + k.ad, "Kanal ayarları")
        GirisSatiri(ad, { ad = it.take(30) }, "Kanal adı", "Kaydet", islem.mesgul) {
            gonder(JSONObject().put("islem", "adlandir").put("ad", ad.trim())) { CordUI.bildir("Kanal adı kaydedildi") }
        }
        if (!k.sesli) {
            Spacer(Modifier.height(10.dp))
            GirisSatiri(konu, { konu = it.take(120) }, "Kanal konusu", "Kaydet", islem.mesgul, bosOlabilir = true) {
                gonder(JSONObject().put("islem", "konu").put("konu", konu.trim())) { Cord.kanalKonu(k.id, konu.trim()); CordUI.bildir("Konu kaydedildi") }
            }
        }
        Spacer(Modifier.height(10.dp))
        val ayni = s.kanallar.filter { it.tur == k.tur }
        val sira = ayni.indexOfFirst { it.id == k.id }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ gonder(JSONObject().put("islem", "tasi").put("yon", -1)) }, Modifier.weight(1f), enabled = sira > 0 && !islem.mesgul, shape = CircleShape) {
                Icon(Icons.Rounded.ArrowUpward, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Yukarı")
            }
            OutlinedButton({ gonder(JSONObject().put("islem", "tasi").put("yon", 1)) }, Modifier.weight(1f), enabled = sira in 0 until ayni.lastIndex && !islem.mesgul, shape = CircleShape) {
                Icon(Icons.Rounded.ArrowDownward, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Aşağı")
            }
        }
        if (!k.global) {
            Spacer(Modifier.height(10.dp))
            OnayliOge(Icons.Rounded.Delete, "Kanalı sil", "${k.ad} kanalı ve mesajları silinsin mi?") {
                gonder(JSONObject().put("islem", "sil")) { kapat() }
            }
        }
        HataYazi(islem.hata)
    }
}

@Composable
private fun KanalBilgiPaneli(s: Sunucu, k: Kanal) {
    val islem = rememberIslem()
    AltSayfa(CordUI::kapat) { kapat ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Tag, null, Modifier.size(26.dp), tint = Soluk)
            Spacer(Modifier.width(6.dp))
            Text(k.ad, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        Spacer(Modifier.height(8.dp))
        if (k.konu.isNotBlank()) Text(k.konu, fontSize = 15.sp, lineHeight = 21.sp) else Text("Bu kanalın konusu yok.", color = Soluk, fontSize = 14.sp)
        if (k.global) Text(
            "Bu kanal Discord sunucusundaki sohbetle aynı oda: buraya yazılanlar Discord'a da gider.",
            color = Soluk, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
        )
        Text("${s.ikon} ${s.ad} · ${s.uyeSayisi} üye", color = Soluk2, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp))
        if (k.okunmadi) MenuOgesi(Icons.Rounded.DoneAll, "Okundu olarak işaretle") {
            islem.calistir { Api.post("/api/kanal/${k.id}/okundu", JSONObject().put("son", k.son)); Cord.kanalOkundu(k.id, k.son); kapat() }
        }
        MenuOgesi(Icons.Rounded.Notifications, "Bildirim ayarları", alt = bildirimAdi(s.bildirim)) { CordUI.ac(CordPanel.BildirimAyar(s.id)) }
        MenuOgesi(Icons.Rounded.Group, "Üyeler") { CordUI.ac(CordPanel.Uyeler(s.id)) }
        if (s.yetkiVar(Y.KANAL)) MenuOgesi(Icons.Rounded.Settings, "Kanalı düzenle") { CordUI.ac(CordPanel.KanalAyar(s.id, k.id)) }
        HataYazi(islem.hata)
    }
}

@Composable
private fun UyelerPaneli(s: Sunucu) {
    var liste by remember { mutableStateOf(Cord.onbellektekiUyeler(s.id)) }
    var hata by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Cord.uyeSurum) { try { liste = Cord.uyeler(s, zorla = true); hata = null } catch (e: ApiHata) { hata = e.message } }
    AltSayfa(CordUI::kapat) {
        PanelBaslik("Üyeler · ${s.uyeSayisi}", "${s.ikon} ${s.ad}")
        val l = liste
        when {
            l == null && hata != null -> HataYazi(hata)
            l == null -> YukleniyorListe(4, 44)
            else -> uyeGruplari(s, l).forEach { (ad, g) ->
                UyeGrupBasligi(ad, g.size)
                g.forEach { UyeSatiri(it, s.id, Yuzey) }
            }
        }
    }
}

@Composable
private fun KisiPaneli(sid: Int, ad: String, ben: Kullanici) {
    val s = Cord.sunucu(sid)
    val islem = rememberIslem()
    var veri by remember { mutableStateOf<Kullanici?>(null) }
    var uye by remember { mutableStateOf(s?.let { Cord.onbellektekiUyeler(it.id)?.firstOrNull { u -> u.ad.equals(ad, true) } }) }
    var hata by remember { mutableStateOf<String?>(null) }
    var rolSec by remember { mutableStateOf(false) }
    LaunchedEffect(ad) {
        try { veri = Kullanici.json(Api.get("/api/kullanici/${Api.q(ad)}")) } catch (e: ApiHata) { hata = e.message }
        if (s != null) try { uye = Cord.uyeler(s).firstOrNull { it.ad.equals(ad, true) } } catch (_: ApiHata) {}
    }
    AltSayfa(CordUI::kapat) { kapat ->
        val k = veri ?: uye?.k
        if (k == null) {
            if (hata != null) HataYazi(hata) else YukleniyorListe(2, 64)
            return@AltSayfa
        }
        val benim = k.ad == ben.ad
        val varlik = if (benim) ben.gorunenVarlik else k.gorunenVarlik
        val u = uye
        // ---- kapak + avatar
        Box(Modifier.fillMaxWidth().height(132.dp)) {
            KapakCizimi(k.kapak, Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(18.dp)), kar = false)
            Box(Modifier.align(Alignment.BottomStart).padding(start = 12.dp)) {
                Box(Modifier.size(86.dp).clip(CircleShape).background(Yuzey).padding(5.dp)) { AvatarBalon(k.avatar, 76) }
                VarlikNoktasi(varlik, 24.dp, Yuzey, Modifier.align(Alignment.BottomEnd).offset((-3).dp, (-3).dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text(k.ad, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = u?.renkC ?: Metin)
            if (u?.sahip == true) Text("  👑", fontSize = 16.sp)
            if (benim) { Spacer(Modifier.width(8.dp)); Rozet("Sen") }
        }
        val gorunur = varlik != "cevrimdisi" && (varlik != "gorunmez" || benim)
        Text(
            if (gorunur) Varlik.ad(varlik) else "Son görülme: ${once(k.sonGorulme)}",
            color = if (gorunur && varlik != "gorunmez") Varlik.renk(varlik) else Soluk, fontSize = 13.sp,
        )
        if (k.durum.isNotBlank()) Text(
            k.durum, Modifier.padding(top = 8.dp).clip(CircleShape).background(Yuzey2).border(1.dp, Cizgi, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
            fontSize = 13.sp,
        )
        if (k.bio.isNotBlank()) {
            AltBaslik("HAKKINDA")
            Text(k.bio, fontSize = 14.sp, lineHeight = 20.sp)
        }
        // ---- roller
        if (s != null && !s.ana && u != null) {
            val roller = u.roller.mapNotNull { id -> s.roller.firstOrNull { it.id == id } }
            val yonetebilir = s.yetkiVar(Y.ROL) && (benim || u.ustSira < s.ustSira)
            fun rolVer(r: Rol, ver: Boolean) = islem.calistir {
                val y = Uye.json(Api.post("/api/sunucu/${s.id}/uye", JSONObject().put("kullanici", k.ad).put("rol", r.id).put("ver", ver)).getJSONObject("uye"))
                uye = y; Cord.uyeDegisti(s.id, y); rolSec = false
            }
            if (roller.isNotEmpty() || yonetebilir) {
                AltBaslik("ROLLER")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    roller.forEach { r ->
                        Row(
                            Modifier.clip(RoundedCornerShape(8.dp)).background(Yuzey2).border(1.dp, Cizgi, RoundedCornerShape(8.dp)).padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(r.renkC ?: Soluk2))
                            Spacer(Modifier.width(6.dp))
                            Text(r.ad, fontSize = 13.sp)
                            if (yonetebilir && r.sira < s.ustSira) Icon(
                                Icons.Rounded.Close, "Rolü al", Modifier.padding(start = 4.dp).size(16.dp).clip(CircleShape).clickable { rolVer(r, false) }, tint = Soluk,
                            )
                        }
                    }
                    if (yonetebilir) Text(
                        "+ Rol ver", Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, Cizgi, RoundedCornerShape(8.dp)).clickable { rolSec = !rolSec }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        fontSize = 13.sp, color = Soluk,
                    )
                }
                if (rolSec) {
                    val verilebilir = s.roller.filter { it.sira < s.ustSira && it.id !in u.roller }.sortedByDescending { it.sira }
                    Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Yuzey2)) {
                        if (verilebilir.isEmpty()) Text("Verilebilecek başka rol yok. Roller menüsünden yeni rol oluşturabilirsin.", color = Soluk, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                        verilebilir.forEach { r ->
                            Row(Modifier.fillMaxWidth().clickable { rolVer(r, true) }.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(r.renkC ?: Soluk2))
                                Spacer(Modifier.width(10.dp))
                                Text(r.ad, color = r.renkC ?: Metin, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
        // ---- düğmeler
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!benim) {
                Button(
                    { kapat(); Sosyal.ac(Ust.Dm(k.ad)) }, Modifier.weight(1f).height(46.dp), shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Mor, contentColor = Arka),
                ) { Text("Mesaj", fontWeight = FontWeight.SemiBold) }
                OutlinedButton({ kapat(); Sosyal.ac(Ust.Profil(k.ad)) }, Modifier.weight(1f).height(46.dp), shape = CircleShape) { Text("Profil") }
            } else {
                Button(
                    { kapat(); Sosyal.ac(Ust.Duzenle) }, Modifier.weight(1f).height(46.dp), shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Mor, contentColor = Arka),
                ) { Text("Profili düzenle", fontWeight = FontWeight.SemiBold) }
                OutlinedButton({ CordUI.ac(CordPanel.VarlikSec) }, Modifier.weight(1f).height(46.dp), shape = CircleShape) { Text("Durum") }
            }
        }
        Spacer(Modifier.height(6.dp))
        val bahset = CordUI.bahset
        if (!benim && bahset != null) MenuOgesi(Icons.Rounded.AlternateEmail, "Bahset") { bahset(k.ad); kapat() }
        if (s != null && !s.ana && !benim && u != null && !u.sahip && s.yetkiVar(Y.AT) && u.ustSira < s.ustSira) {
            OnayliOge(Icons.Rounded.PersonRemove, "Sunucudan çıkar", "${k.ad} sunucudan çıkarılsın mı?") {
                islem.calistir {
                    Cord.guncelle(Sunucu.json(Api.post("/api/sunucu/${s.id}", JSONObject().put("islem", "at").put("kullanici", k.ad))))
                    Cord.uyeDegisti(s.id); CordUI.bildir("${k.ad} sunucudan çıkarıldı"); kapat()
                }
            }
        }
        HataYazi(islem.hata)
    }
}

fun yetkiOzeti(b: Int): String =
    if (b and Y.YONETICI != 0) "Yönetici" else YETKILER.filter { b and it.bit != 0 }.joinToString { it.ad }.ifBlank { "Özel yetkisi yok" }

@Composable
private fun RollerPaneli(s: Sunucu) {
    val islem = rememberIslem()
    AltSayfa(CordUI::kapat) {
        PanelBaslik("Roller", "Üstteki rol alttakinden güçlüdür. Yalnızca kendi rolünün altındakileri düzenleyebilirsin.")
        val l = s.roller.sortedByDescending { it.sira }
        if (l.isEmpty()) Text("Henüz rol yok. Moderatör gibi roller oluşturup üyelere verebilirsin.", color = Soluk, fontSize = 14.sp)
        l.forEach { r ->
            val kilitli = r.sira >= s.ustSira
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(Yuzey2)
                    .clickable(enabled = !kilitli) { CordUI.ac(CordPanel.RolDuzenle(s.id, r.id)) }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(r.renkC ?: Soluk2))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.ad, fontWeight = FontWeight.SemiBold, color = r.renkC ?: Metin)
                    Text(yetkiOzeti(r.yetki) + if (r.ayri) " · ayrı gösterilir" else "", color = Soluk, fontSize = 12.sp, maxLines = 2)
                }
                Icon(if (kilitli) Icons.Rounded.Lock else Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = Soluk2)
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            {
                islem.calistir {
                    val y = Sunucu.json(Api.post("/api/sunucu/${s.id}/roller", JSONObject().put("islem", "ekle").put("ad", "yeni rol").put("ayri", true)))
                    Cord.guncelle(y)
                    y.roller.minByOrNull { it.sira }?.let { CordUI.ac(CordPanel.RolDuzenle(s.id, it.id)) }
                }
            },
            Modifier.fillMaxWidth().height(48.dp), enabled = !islem.mesgul, shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = Mor, contentColor = Arka),
        ) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Rol oluştur", fontWeight = FontWeight.SemiBold) }
        HataYazi(islem.hata)
    }
}

@Composable
private fun RolDuzenlePaneli(s: Sunucu, r: Rol) {
    val islem = rememberIslem()
    var ad by remember { mutableStateOf(r.ad) }
    var renk by remember { mutableStateOf(r.renk) }
    var ayri by remember { mutableStateOf(r.ayri) }
    var yetki by remember { mutableIntStateOf(r.yetki) }
    val geri = { CordUI.ac(CordPanel.Roller(s.id)) }
    fun gonder(g: JSONObject, sonra: () -> Unit) = islem.calistir {
        Cord.guncelle(Sunucu.json(Api.post("/api/sunucu/${s.id}/roller", g.put("rol", r.id)))); Cord.uyeDegisti(s.id); sonra()
    }
    AltSayfa(geri) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
            IconButton(geri, Modifier.size(36.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Roller") }
            Spacer(Modifier.width(6.dp))
            Text("Rolü düzenle", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Alan(ad, { ad = it.take(24) }, "Rol adı")
        AltBaslik("RENK")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf("") + ROL_RENKLERI).forEach { h ->
                val secili = renk.equals(h, true)
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(hexRenk(h) ?: Yuzey2)
                        .border(if (secili) 3.dp else 1.dp, if (secili) Metin else Cizgi, CircleShape).clickable { renk = h },
                    contentAlignment = Alignment.Center,
                ) { if (h.isBlank()) Icon(Icons.Rounded.Block, "Renksiz", Modifier.size(18.dp), tint = Soluk) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Üyeleri ayrı göster", fontWeight = FontWeight.Medium)
                Text("Üye listesinde bu rol için ayrı bir bölüm açılır.", color = Soluk, fontSize = 12.sp)
            }
            Switch(ayri, { ayri = it })
        }
        AltBaslik("YETKİLER")
        YETKILER.forEach { y ->
            val izin = s.yetkiVar(y.bit) || s.yetkiVar(Y.YONETICI)
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(y.ad, fontWeight = FontWeight.Medium, color = if (izin) Metin else Soluk)
                    Text(y.aciklama, color = Soluk, fontSize = 12.sp)
                }
                Switch(yetki and y.bit != 0, { yetki = if (it) yetki or y.bit else yetki and y.bit.inv() }, enabled = izin)
            }
        }
        Spacer(Modifier.height(10.dp))
        val ustVar = s.roller.any { it.sira == r.sira + 1 } && r.sira + 1 < s.ustSira
        val altVar = s.roller.any { it.sira == r.sira - 1 }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ gonder(JSONObject().put("islem", "tasi").put("yon", 1)) {} }, Modifier.weight(1f), enabled = ustVar && !islem.mesgul, shape = CircleShape) {
                Icon(Icons.Rounded.ArrowUpward, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Yukarı")
            }
            OutlinedButton({ gonder(JSONObject().put("islem", "tasi").put("yon", -1)) {} }, Modifier.weight(1f), enabled = altVar && !islem.mesgul, shape = CircleShape) {
                Icon(Icons.Rounded.ArrowDownward, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Aşağı")
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(
            { gonder(JSONObject().put("islem", "duzenle").put("ad", ad.trim()).put("renk", renk).put("yetki", yetki).put("ayri", ayri)) { CordUI.bildir("Rol kaydedildi"); geri() } },
            Modifier.fillMaxWidth().height(48.dp), enabled = ad.isNotBlank() && !islem.mesgul, shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = Mor, contentColor = Arka),
        ) { Text("Kaydet", fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(6.dp))
        OnayliOge(Icons.Rounded.Delete, "Rolü sil", "${r.ad} rolü silinsin mi? Bu rol herkesten alınır.") {
            gonder(JSONObject().put("islem", "sil")) { geri() }
        }
        HataYazi(islem.hata)
    }
}

@Composable
private fun VarlikPaneli(ben: Kullanici, benGuncelle: (Kullanici) -> Unit) {
    val islem = rememberIslem()
    var durum by remember { mutableStateOf(ben.durum) }
    val secili = ben.varlikSecim.ifBlank { "cevrimici" }
    AltSayfa(CordUI::kapat) { kapat ->
        PanelBaslik("Durumun", "Diğerleri seni nasıl görsün?")
        Varlik.SECENEKLER.forEach { v ->
            val bu = v == secili
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(if (bu) Yuzey3 else Yuzey2)
                    .clickable { if (!bu) islem.calistir { benGuncelle(Kullanici.json(Api.post("/api/ben", JSONObject().put("varlik", v)))) } }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VarlikNoktasi(v, 16.dp, if (bu) Yuzey3 else Yuzey2)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(Varlik.ad(v), fontWeight = FontWeight.SemiBold)
                    Text(Varlik.aciklama(v), color = Soluk, fontSize = 12.sp)
                }
                if (bu) Icon(Icons.Rounded.Check, null, tint = Pembe)
            }
        }
        AltBaslik("ÖZEL DURUM")
        Alan(durum, { durum = it.take(40) }, "Ne yapıyorsun?")
        LazyRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(HAZIR_DURUMLAR) { h -> Hap(durum == h, h) { durum = h } }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ben.durum.isNotBlank()) OutlinedButton(
                { islem.calistir { benGuncelle(Kullanici.json(Api.post("/api/ben", JSONObject().put("durum", "")))); durum = "" } },
                Modifier.weight(1f).height(46.dp), enabled = !islem.mesgul, shape = CircleShape,
            ) { Text("Temizle") }
            Button(
                { islem.calistir { benGuncelle(Kullanici.json(Api.post("/api/ben", JSONObject().put("durum", durum.trim())))); CordUI.bildir("Durumun kaydedildi"); kapat() } },
                Modifier.weight(1f).height(46.dp), enabled = durum.trim() != ben.durum && !islem.mesgul, shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Mor, contentColor = Arka),
            ) { Text("Kaydet", fontWeight = FontWeight.SemiBold) }
        }
        HataYazi(islem.hata)
    }
}

// ============================== küçük parçalar ============================== //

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
fun Alan(deger: String, degis: (String) -> Unit, ipucu: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        deger, degis, modifier.fillMaxWidth(), placeholder = { Text(ipucu, color = Soluk2) }, singleLine = true, shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Metin.copy(alpha = .4f), unfocusedBorderColor = Cizgi, cursorColor = Pembe),
    )
}

@Composable
private fun GirisSatiri(deger: String, degis: (String) -> Unit, ipucu: String, dugme: String, mesgul: Boolean, bosOlabilir: Boolean = false, gonder: () -> Unit) {
    val olur = (bosOlabilir || deger.isNotBlank()) && !mesgul
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            deger, degis, Modifier.weight(1f), placeholder = { Text(ipucu, color = Soluk2) }, singleLine = true, shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Metin.copy(alpha = .4f), unfocusedBorderColor = Cizgi, cursorColor = Pembe),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (olur) gonder() }),
        )
        Spacer(Modifier.width(8.dp))
        Button(
            gonder, Modifier.height(52.dp), enabled = olur, shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Mor, contentColor = Arka),
        ) {
            if (mesgul) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Arka) else Text(dugme, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun MenuOgesi(ikon: ImageVector, metin: String, renk: Color = Metin, alt: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(Yuzey2).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = if (alt == null) 13.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ikon, null, Modifier.size(20.dp), tint = renk)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(metin, color = renk, fontWeight = FontWeight.SemiBold)
            if (alt != null) Text(alt, color = Soluk, fontSize = 12.sp)
        }
    }
}

@Composable
fun OnayliOge(ikon: ImageVector, metin: String, soru: String, onay: () -> Unit) {
    var sor by remember { mutableStateOf(false) }
    MenuOgesi(ikon, if (sor) "Emin misin? Tekrar dokun" else metin, Kirmizi) { if (sor) onay() else sor = true }
    if (sor) Text(soru, color = Soluk, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 2.dp))
}
