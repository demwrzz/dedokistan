@file:OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.Api
import com.dedokistan.app.ApiHata
import com.dedokistan.app.Kullanici
import com.dedokistan.app.harita
import com.dedokistan.app.str
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

// ============================== satırlar ============================== //

private sealed class Satir(val anahtar: String) {
    class M(val m: KMesaj, val devam: Boolean) : Satir(m.anahtar)
    class Gun(val z: Long, a: String) : Satir(a)
    data object Yeni : Satir("yeni")
}

/** Mesajları gün ayraçları, YENİ çizgisi ve art arda gelenlerin gruplanmasıyla satırlara çevirir (eskiden yeniye). */
private fun satirlar(l: List<KMesaj>, yeniSinir: Long): List<Satir> {
    val out = ArrayList<Satir>(l.size + 8)
    var onceki: KMesaj? = null
    var yeniKondu = false
    for (m in l) {
        var ayrim = false
        val g = gunAnahtari(m.zaman)
        if (onceki == null || gunAnahtari(onceki.zaman) != g) { out += Satir.Gun(m.zaman, "g$g"); ayrim = true }
        if (!yeniKondu && m.id > yeniSinir && !m.ben && !m.gecici) { out += Satir.Yeni; yeniKondu = true; ayrim = true }
        val o = onceki
        val devam = !ayrim && o != null && o.yazar == m.yazar && o.kaynak == m.kaynak && m.zaman - o.zaman < 420 && m.yanitId == 0L && m.yanit == null
        out += Satir.M(m, devam)
        onceki = m
    }
    return out
}

private val DUZENLENDI = AnnotatedString(" (düzenlendi)", SpanStyle(color = Soluk2, fontSize = 11.sp))
private val BAHSET_SORGU = Regex("""(?:^|\s)@([A-Za-z0-9_.çğıöşüÇĞİÖŞÜ]{0,20})$""")

private class Oneri(val ad: String, val avatar: String, val alt: String, val varlik: String?, val renk: Color?)

private fun yaziyorMetni(l: List<String>) = buildAnnotatedString {
    val kalin = SpanStyle(fontWeight = FontWeight.SemiBold, color = Metin)
    when (l.size) {
        0 -> {}
        1 -> { withStyle(kalin) { append(l[0]) }; append(" yazıyor…") }
        2 -> { withStyle(kalin) { append(l[0]) }; append(" ve "); withStyle(kalin) { append(l[1]) }; append(" yazıyor…") }
        3 -> { withStyle(kalin) { append(l[0]) }; append(", "); withStyle(kalin) { append(l[1]) }; append(" ve "); withStyle(kalin) { append(l[2]) }; append(" yazıyor…") }
        else -> append("Birkaç kişi yazıyor…")
    }
}

/** Sağ tık (PC) ya da fare ikinci düğmesi. */
private fun Modifier.sagTik(f: () -> Unit): Modifier = composed {
    val g by rememberUpdatedState(f)
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent()
                if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) { e.changes.forEach { it.consume() }; g() }
            }
        }
    }
}

// ============================== kanal ekranı ============================== //

/**
 * Metin kanalı: mesajlar (yanıt, tepki, düzenleme, sabitleme, bahsetme), yazıyor göstergesi, yazı kutusu.
 * [gomulu]: geniş ekranda sunucu listesinin yanında (geri tuşu yok). [uyeSutunu]: sağda üye sütunu açılabiliyor.
 */
@Composable
fun KanalEkrani(u: Ust.Kanal, ben: Kullanici, gomulu: Boolean = false, uyeSutunu: Boolean = false) {
    if (gomulu) key(u.kid) { KanalIcerik(u, ben, true, uyeSutunu) }
    else BoxWithConstraints(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalGenisPanel provides (maxWidth >= 700.dp)) { key(u.kid) { KanalIcerik(u, ben, false, uyeSutunu) } }
    }
}

@Composable
private fun KanalIcerik(u: Ust.Kanal, ben: Kullanici, gomulu: Boolean, uyeSutunu: Boolean) {
    val kid = u.kid
    val s = Cord.sunucu(u.sid) ?: Cord.liste?.firstOrNull { x -> x.kanallar.any { it.id == kid } }
    val sid = s?.id ?: u.sid
    val k = s?.kanallar?.firstOrNull { it.id == kid }
    val ad = k?.ad ?: u.ad
    val global = k?.global ?: u.global
    val sinir = if (global) 1000 else 2000
    val yetkiMesaj = s?.yetkiVar(Y.MESAJ) == true
    val kapsam = rememberCoroutineScope()
    val pano = LocalClipboardManager.current
    val liste = rememberLazyListState()
    val odak = remember { FocusRequester() }
    val gorunur = KanalGorunurlukKancasi(kid)

    val mesajlar = remember { mutableStateListOf<KMesaj>() }
    var yukleniyor by remember { mutableStateOf(true) }
    var hata by remember { mutableStateOf<String?>(null) }
    var baglantiYok by remember { mutableStateOf(false) }
    var daha by remember { mutableStateOf(false) }
    var eskiYukleniyor by remember { mutableStateOf(false) }
    var yeniSinir by remember { mutableLongStateOf(Long.MAX_VALUE) }
    var yazanlar by remember { mutableStateOf(emptyList<String>()) }
    var konu by remember { mutableStateOf(k?.konu ?: "") }
    var deneme by remember { mutableIntStateOf(0) }
    var vurgu by remember { mutableLongStateOf(0L) }
    var yeniSayisi by remember { mutableIntStateOf(0) }
    var sonOkunan by remember { mutableLongStateOf(0L) }
    val acikSpoiler = remember { mutableStateMapOf<Long, Set<Int>>() }
    var uyeler by remember { mutableStateOf(Cord.onbellektekiUyeler(sid) ?: emptyList()) }

    val ilkTaslak = Cord.taslak[kid].orEmpty()
    var yazi by remember { mutableStateOf(TextFieldValue(ilkTaslak, TextRange(ilkTaslak.length))) }
    var yanit by remember { mutableStateOf<KMesaj?>(null) }
    var duzenlenen by remember { mutableStateOf<KMesaj?>(null) }
    var duzenOncesi by remember { mutableStateOf<TextFieldValue?>(null) }
    var eylem by remember { mutableStateOf<KMesaj?>(null) }
    var emojiHedef by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var sabitlerAcik by remember { mutableStateOf(false) }
    var sonYaziyor by remember { mutableLongStateOf(0L) }
    var seciliOneri by remember { mutableIntStateOf(0) }
    var odakIstek by remember { mutableIntStateOf(0) }

    val satirlarD = remember { derivedStateOf { satirlar(mesajlar.toList(), yeniSinir).asReversed() } }
    val hizli = remember(eylem, emojiHedef) { Emojiler.hizli() }

    // ---------------- veri işlemleri ----------------
    fun uygula(l: List<KMesaj>) {
        for (m in l) {
            val i = mesajlar.indexOfFirst { it.id == m.id && !it.gecici }
            if (m.silindi) { if (i >= 0) mesajlar.removeAt(i); continue }
            if (i >= 0) { if (m.surum >= mesajlar[i].surum) mesajlar[i] = m; continue }
            if (m.ben) mesajlar.indexOfFirst { it.gecici && it.metin == m.metin }.takeIf { it >= 0 }?.let { mesajlar.removeAt(it) }
            val j = mesajlar.indexOfFirst { it.gecici || it.id > m.id }
            if (j < 0) mesajlar.add(m) else mesajlar.add(j, m)
        }
    }

    fun mesajDegistir(id: Long, f: (KMesaj) -> KMesaj) {
        val i = mesajlar.indexOfFirst { it.id == id && !it.gecici }
        if (i >= 0) mesajlar[i] = f(mesajlar[i])
    }

    suspend fun eskileriYukle(): Boolean {
        if (eskiYukleniyor || !daha) return false
        val ilk = mesajlar.firstOrNull { !it.gecici }?.id ?: return false
        eskiYukleniyor = true
        return try {
            val r = Api.get("/api/kanal/$kid/mesajlar?once=$ilk", arkaPlan = true)
            val varOlan = mesajlar.map { it.id }.toHashSet()
            mesajlar.addAll(0, r.getJSONArray("mesajlar").harita(KMesaj::json).filter { it.id !in varOlan })
            daha = r.optBoolean("daha")
            true
        } catch (e: ApiHata) { CordUI.bildir(e.message); false } finally { eskiYukleniyor = false }
    }

    fun atla(id: Long) {
        kapsam.launch {
            var n = 0
            while (mesajlar.none { it.id == id } && daha && n < 15) { if (!eskileriYukle()) break; n++ }
            if (mesajlar.none { it.id == id }) { CordUI.bildir("Mesaj bulunamadı, silinmiş olabilir."); return@launch }
            withFrameNanos { }
            val i = satirlarD.value.indexOfFirst { it is Satir.M && it.m.id == id }
            if (i < 0) return@launch
            withTimeoutOrNull(1000) { snapshotFlow { liste.layoutInfo.totalItemsCount }.first { it > i } }
            liste.scrollToItem(i, -(liste.layoutInfo.viewportSize.height / 3))
            vurgu = id
            delay(1800)
            if (vurgu == id) vurgu = 0
        }
    }

    fun tepki(m0: KMesaj, e: String, ekle: Boolean? = null) {
        val m = mesajlar.firstOrNull { it.id == m0.id && !it.gecici } ?: m0
        val mevcut = m.tepkiler.firstOrNull { it.e == e }
        val ekleMi = ekle ?: (mevcut?.ben != true)
        val yeni = when {
            ekleMi && mevcut == null -> m.tepkiler + Tepki(e, 1, true)
            ekleMi && !mevcut!!.ben -> m.tepkiler.map { if (it.e == e) it.copy(n = it.n + 1, ben = true) else it }
            ekleMi -> m.tepkiler
            else -> m.tepkiler.mapNotNull { if (it.e != e || !it.ben) it else if (it.n <= 1) null else it.copy(n = it.n - 1, ben = false) }
        }
        mesajDegistir(m.id) { it.copy(tepkiler = yeni) }
        if (ekleMi) Emojiler.kaydet(e)
        kapsam.launch {
            try {
                uygula(listOf(KMesaj.json(Api.post("/api/kanal/$kid/mesaj/${m.id}", JSONObject().put("islem", "tepki").put("emoji", e).put("ekle", ekleMi)))))
            } catch (x: ApiHata) { mesajDegistir(m.id) { it.copy(tepkiler = m.tepkiler) }; CordUI.bildir(x.message) }
        }
    }

    fun sil(m: KMesaj) {
        mesajlar.removeAll { it.id == m.id && !it.gecici }
        kapsam.launch {
            try { Api.post("/api/kanal/$kid/mesaj/${m.id}", JSONObject().put("islem", "sil")) }
            catch (e: ApiHata) { uygula(listOf(m)); CordUI.bildir(e.message) }
        }
    }

    fun sabitle(m: KMesaj, b: Boolean) {
        kapsam.launch {
            try {
                uygula(listOf(KMesaj.json(Api.post("/api/kanal/$kid/mesaj/${m.id}", JSONObject().put("islem", if (b) "sabitle" else "birak")))))
                CordUI.bildir(if (b) "Mesaj sabitlendi 📌" else "Sabitleme kaldırıldı")
            } catch (e: ApiHata) { CordUI.bildir(e.message) }
        }
    }

    // Menü/pencere kapanırken odak geri ona dönmesin diye bir an sonra yazı kutusuna ver
    fun odakla() { odakIstek++ }

    fun yaziDegisti(v: TextFieldValue) {
        val uzadi = v.text.length > yazi.text.length
        yazi = v
        if (duzenlenen == null) { if (v.text.isBlank()) Cord.taslak.remove(kid) else Cord.taslak[kid] = v.text }
        if (uzadi && duzenlenen == null && v.text.isNotBlank()) {
            val t = System.currentTimeMillis()
            if (t - sonYaziyor > 5000) {
                sonYaziyor = t
                kapsam.launch { try { Api.post("/api/kanal/$kid/yaziyor") } catch (_: ApiHata) {} }
            }
        }
    }

    fun bahsetEkle(kim: String) {
        val t = yazi.text
        val ek = (if (t.isNotEmpty() && !t.endsWith(" ") && !t.endsWith("\n")) " " else "") + "@$kim "
        yaziDegisti(TextFieldValue(t + ek, TextRange((t + ek).length)))
        odakla()
    }

    fun emojiEkle(e: String) {
        val t = yazi.text
        val a = yazi.selection.min.coerceIn(0, t.length)
        val b = yazi.selection.max.coerceIn(0, t.length)
        yaziDegisti(TextFieldValue(t.substring(0, a) + e + t.substring(b), TextRange(a + e.length)))
    }

    fun duzenIptal() {
        duzenlenen = null
        yazi = duzenOncesi ?: TextFieldValue("")
        duzenOncesi = null
    }

    fun duzenlemeyeBasla(m: KMesaj) {
        if (duzenlenen == null) duzenOncesi = yazi
        yanit = null
        duzenlenen = m
        yazi = TextFieldValue(m.metin, TextRange(m.metin.length))
        odakla()
    }

    fun yanitla(m: KMesaj) {
        if (duzenlenen != null) duzenIptal()
        yanit = m
        odakla()
    }

    fun gonder() {
        val metin = yazi.text.trim()
        if (metin.isEmpty()) return
        if (metin.length > sinir) { CordUI.bildir("Mesaj çok uzun (en fazla $sinir karakter)."); return }
        val d = duzenlenen
        if (d != null) {
            duzenIptal()
            if (metin == d.metin) return
            mesajDegistir(d.id) { it.copy(metin = metin, duzenlendi = System.currentTimeMillis() / 1000) }
            kapsam.launch {
                try { uygula(listOf(KMesaj.json(Api.post("/api/kanal/$kid/mesaj/${d.id}", JSONObject().put("islem", "duzenle").put("metin", metin))))) }
                catch (e: ApiHata) { mesajDegistir(d.id) { d }; CordUI.bildir(e.message) }
            }
            return
        }
        val y = yanit
        val gid = -(System.nanoTime() and 0xFFFFFFFFFFL) - 1
        val benimRenk = uyeler.firstOrNull { it.ad == ben.ad }?.renk ?: ""
        val g = KMesaj(
            gid, ben.ad, ben.avatar, metin, System.currentTimeMillis() / 1000, "app", true, ben.id, benimRenk, y?.id ?: 0L,
            y?.let { YanitOnizleme(it.id, it.yazar, it.avatar, it.metin.take(160), false, it.ben) }, 0L, false, false,
            emptyList(), false, emptyList(), 0L, gecici = true, anahtar = "t$gid",
        )
        mesajlar.add(g)
        yazi = TextFieldValue("")
        Cord.taslak.remove(kid)
        yanit = null
        yeniSinir = Long.MAX_VALUE
        yeniSayisi = 0
        liste.requestScrollToItem(0)
        kapsam.launch {
            try {
                val govde = JSONObject().put("metin", metin)
                if (y != null) govde.put("yanit", y.id)
                val r = KMesaj.json(Api.post("/api/kanal/$kid/mesajlar", govde))
                mesajlar.removeAll { it.anahtar == g.anahtar }
                uygula(listOf(r))
                sonOkunan = maxOf(sonOkunan, r.id)
                Cord.kanalOkundu(kid, r.id)
            } catch (e: ApiHata) {
                mesajlar.removeAll { it.anahtar == g.anahtar }
                if (yazi.text.isEmpty()) yaziDegisti(TextFieldValue(metin, TextRange(metin.length)))
                if (y != null && yanit == null) yanit = y
                CordUI.bildir(e.message)
            }
        }
    }

    // ---------------- yükleme ve canlı akış ----------------
    LaunchedEffect(sid) { val sv = s ?: return@LaunchedEffect; try { uyeler = Cord.uyeler(sv) } catch (_: ApiHata) {} }

    LaunchedEffect(deneme) {
        yukleniyor = mesajlar.isEmpty(); hata = null
        var surum: Long
        try {
            val r = Api.get("/api/kanal/$kid/mesajlar")
            val l = r.getJSONArray("mesajlar").harita(KMesaj::json)
            mesajlar.clear(); mesajlar.addAll(l)
            daha = r.optBoolean("daha")
            val okunan = r.optLong("okunan")
            yeniSinir = if (okunan > 0 && l.any { it.id > okunan && !it.ben }) okunan else Long.MAX_VALUE
            yazanlar = r.optJSONArray("yazanlar")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
            konu = r.str("konu")
            surum = r.optLong("surum")
            yukleniyor = false
            val hedef = satirlarD.value.indexOfFirst { it === Satir.Yeni }
            if (hedef > 2) {
                withTimeoutOrNull(1500) { snapshotFlow { liste.layoutInfo.totalItemsCount }.first { it > hedef } }
                liste.scrollToItem(hedef, -(liste.layoutInfo.viewportSize.height * .72f).toInt())
            }
        } catch (e: ApiHata) {
            hata = if (e.kod == 404) "Bu kanal artık yok." else if (e.kod == 403) "Bu kanala erişimin yok." else e.message
            yukleniyor = false
            return@LaunchedEffect
        }
        while (isActive) {
            try {
                val r = Api.get("/api/kanal/$kid/mesajlar?surum=$surum&bekle=25", arkaPlan = true)
                val l = r.getJSONArray("mesajlar").harita(KMesaj::json)
                val altta = liste.firstVisibleItemIndex <= 1
                val oncekiSon = mesajlar.lastOrNull { !it.gecici }?.id ?: 0L
                uygula(l)
                val gelen = l.count { !it.silindi && it.id > oncekiSon && !it.ben }
                if (gelen > 0) {
                    if (altta) liste.requestScrollToItem(0)
                    else { yeniSayisi += gelen; if (yeniSinir == Long.MAX_VALUE) yeniSinir = oncekiSon }
                }
                surum = maxOf(surum, r.optLong("surum"))
                yazanlar = r.optJSONArray("yazanlar")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
                val kn = r.str("konu")
                if (kn != konu) { konu = kn; Cord.kanalKonu(kid, kn) }
                baglantiYok = false
            } catch (e: ApiHata) {
                if (e.kod == 404 || e.kod == 403) { hata = if (e.kod == 404) "Bu kanal artık yok." else "Bu kanala erişimin yok."; return@LaunchedEffect }
                baglantiYok = true
                delay(3000)
            }
        }
    }

    // Yukarı kaydırınca eski mesajlar
    LaunchedEffect(Unit) {
        snapshotFlow { val li = liste.layoutInfo; ((li.visibleItemsInfo.lastOrNull()?.index ?: -1) >= li.totalItemsCount - 3) to li.totalItemsCount }
            .collect { (yakin, _) -> if (yakin && daha && !yukleniyor) eskileriYukle() }
    }

    // En alttayken okundu say
    val altta by remember { derivedStateOf { liste.firstVisibleItemIndex <= 1 } }
    val sonId = mesajlar.lastOrNull { !it.gecici }?.id ?: 0L
    LaunchedEffect(altta, sonId, gorunur, yukleniyor) {
        if (!altta || !gorunur || yukleniyor || sonId <= 0L) return@LaunchedEffect
        yeniSayisi = 0
        if (sonId <= sonOkunan) return@LaunchedEffect
        delay(700)
        sonOkunan = sonId
        Cord.kanalOkundu(kid, sonId)
        try { Api.post("/api/kanal/$kid/okundu", JSONObject().put("son", sonId)) } catch (_: ApiHata) {}
    }

    LaunchedEffect(odakIstek) {
        if (odakIstek == 0) return@LaunchedEffect
        delay(120)
        runCatching { odak.requestFocus() }
    }

    // "yazıyor…" yazan bırakınca kendiliğinden söner
    LaunchedEffect(yazanlar) { if (yazanlar.isNotEmpty()) { delay(10_000); yazanlar = emptyList() } }

    // Üye kartındaki "Bahset" bu kanalın yazı kutusuna yazsın
    DisposableEffect(kid) {
        val f: (String) -> Unit = { kim -> bahsetEkle(kim) }
        CordUI.bahset = f
        onDispose { if (CordUI.bahset === f) CordUI.bahset = null }
    }

    // ---------------- @bahsetme önerileri ----------------
    val herkesIzin = s != null && !s.ana && s.yetkiVar(Y.HERKES)
    val sorgu = remember(yazi.text, yazi.selection) {
        if (!yazi.selection.collapsed) null
        else BAHSET_SORGU.find(yazi.text.substring(0, yazi.selection.start.coerceIn(0, yazi.text.length)))?.groupValues?.get(1)
    }
    val oneriler = remember(sorgu, uyeler, mesajlar.size) {
        if (sorgu == null) emptyList() else {
            val q = sorgu.lowercase()
            val l = LinkedHashMap<String, Oneri>()
            if (herkesIzin && "herkes".startsWith(q)) l["herkes"] = Oneri("herkes", "📣", "Kanaldaki herkese bildirim gider", null, null)
            uyeler.filter { it.ad != ben.ad && it.ad.lowercase().startsWith(q) }
                .sortedWith(compareByDescending<Uye> { it.k.online }.thenBy { it.ad.lowercase() })
                .forEach { l.putIfAbsent(it.ad.lowercase(), Oneri(it.ad, it.k.avatar, it.k.durum, it.k.gorunenVarlik, it.renkC)) }
            mesajlar.asReversed().filter { it.uygulamadan && !it.ben && it.yazar.lowercase().startsWith(q) }
                .forEach { l.putIfAbsent(it.yazar.lowercase(), Oneri(it.yazar, it.avatar, "", null, it.renkC)) }
            l.values.take(8)
        }
    }
    LaunchedEffect(sorgu) { seciliOneri = 0 }

    fun oneriSec(o: Oneri) {
        val t = yazi.text
        val imlec = yazi.selection.start.coerceIn(0, t.length)
        val bas = t.lastIndexOf('@', imlec - 1)
        if (bas < 0) return
        val yeni = t.substring(0, bas) + "@" + o.ad + " " + t.substring(imlec)
        yaziDegisti(TextFieldValue(yeni, TextRange(bas + o.ad.length + 2)))
    }

    // ---------------- görünüm ----------------
    Column(Modifier.fillMaxSize().then(if (gomulu) Modifier.imePadding() else Modifier.navigationBarsPadding().imePadding())) {
        // başlık
        Row(
            Modifier.then(if (!gomulu) Modifier.statusBarsPadding() else Modifier).fillMaxWidth().height(56.dp)
                .padding(start = if (gomulu) 12.dp else 4.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!gomulu) IconButton(Sosyal::geri) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri") }
            Icon(Icons.Rounded.Tag, null, Modifier.size(21.dp), tint = Soluk)
            Spacer(Modifier.width(6.dp))
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(enabled = s != null) { CordUI.ac(CordPanel.KanalBilgi(sid, kid)) }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                Text(ad, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val alt = konu.ifBlank { if (gomulu) "" else (s?.ad ?: u.sunucu) + if (global) " · Discord ile aynı oda" else "" }
                if (alt.isNotBlank()) Text(alt, color = Soluk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (Ses.oturum != null) Text(
                "🔊 Seste", Modifier.padding(end = 4.dp).clip(CircleShape).background(Yesil.copy(alpha = .14f)).clickable { Ses.kucuk = false }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                color = Yesil, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            )
            IconButton({ sabitlerAcik = true }) { Icon(Icons.Rounded.PushPin, "Sabitlenmiş mesajlar", Modifier.size(21.dp), tint = Soluk) }
            IconButton({
                if (uyeSutunu) { Cord.uyeGizli = !Cord.uyeGizli; Api.depo.mantikKoy("cord_uye_gizli", Cord.uyeGizli) }
                else if (s != null) CordUI.ac(CordPanel.Uyeler(s.id))
            }) { Icon(Icons.Rounded.Group, "Üyeler", Modifier.size(22.dp), tint = if (uyeSutunu && !Cord.uyeGizli) Metin else Soluk) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Cizgi))
        if (baglantiYok) Row(Modifier.fillMaxWidth().background(Yuzey).padding(horizontal = 16.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Kirmizi))
            Spacer(Modifier.width(6.dp))
            Text("Bağlantı yeniden kuruluyor…", color = Soluk, fontSize = 12.sp)
        }

        // mesajlar
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val h = hata
            when {
                h != null && mesajlar.isEmpty() -> HataKutusu(h) { deneme++ }
                yukleniyor && mesajlar.isEmpty() -> YukleniyorListe(6, 56)
                else -> LazyColumn(Modifier.fillMaxSize(), state = liste, reverseLayout = true, contentPadding = PaddingValues(top = 8.dp, bottom = 10.dp)) {
                    items(satirlarD.value, key = { it.anahtar }, contentType = { when (it) { is Satir.M -> 0; is Satir.Gun -> 1; Satir.Yeni -> 2 } }) { r ->
                        when (r) {
                            is Satir.M -> {
                                val m = r.m
                                MesajSatiri(
                                    m, r.devam, sid, vurgu == m.id, acikSpoiler[m.id] ?: emptySet(), hizli,
                                    spoilerAc = { n -> acikSpoiler[m.id] = (acikSpoiler[m.id] ?: emptySet()) + n },
                                    kisiAc = { kim -> CordUI.ac(CordPanel.Kisi(sid, kim)) },
                                    yanitaAtla = ::atla,
                                    tepkiTik = { e -> tepki(m, e) },
                                    tepkiEkle = { emojiHedef = { e -> tepki(m, e, true) } },
                                    menu = { if (!m.gecici) eylem = m },
                                    yanitla = { yanitla(m) },
                                    duzenle = if (m.ben && m.uygulamadan) ({ duzenlemeyeBasla(m) }) else null,
                                    modifier = Modifier.animateItem(fadeInSpec = tween(200), placementSpec = null, fadeOutSpec = null),
                                )
                            }
                            is Satir.Gun -> GunAyraci(r.z)
                            Satir.Yeni -> YeniAyraci()
                        }
                    }
                    item(key = "bas", contentType = 3) {
                        if (daha) Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Soluk)
                        } else KanalBasi(ad, global)
                    }
                }
            }
            val yukarida by remember { derivedStateOf { liste.firstVisibleItemIndex > 6 } }
            androidx.compose.animation.AnimatedVisibility(
                !yukleniyor && (yukarida || yeniSayisi > 0), Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it },
            ) {
                Row(
                    Modifier.clip(CircleShape).background(if (yeniSayisi > 0) Pembe else Yuzey3).border(1.dp, Cizgi, CircleShape)
                        .clickable { yeniSayisi = 0; kapsam.launch { liste.scrollToItem(0) } }.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.ArrowDownward, null, Modifier.size(16.dp), tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text(if (yeniSayisi > 0) "$yeniSayisi yeni mesaj" else "Şimdiye dön", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // ---- yazı kutusu
        if (hata == null) {
            Box(Modifier.fillMaxWidth().height(20.dp).padding(start = 16.dp, end = 16.dp)) {
                if (yazanlar.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    YaziyorNoktalari()
                    Spacer(Modifier.width(6.dp))
                    Text(yaziyorMetni(yazanlar), color = Soluk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            AnimatedVisibility(oneriler.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(
                    Modifier.padding(horizontal = 10.dp).padding(bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Yuzey)
                        .border(1.dp, Cizgi, RoundedCornerShape(16.dp)).padding(vertical = 6.dp),
                ) {
                    Text("ÜYELER", color = Soluk2, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .6.sp, modifier = Modifier.padding(start = 14.dp, top = 2.dp, bottom = 4.dp))
                    oneriler.forEachIndexed { i, o ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (i == seciliOneri) Yuzey3 else Color.Transparent).clickable { oneriSec(o) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AvatarBalon(o.avatar, 28, varlik = o.varlik, zemin = if (i == seciliOneri) Yuzey3 else Yuzey)
                            Spacer(Modifier.width(10.dp))
                            Text(o.ad, color = o.renk ?: Metin, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            if (o.alt.isNotBlank()) Text("  ${o.alt}", Modifier.weight(1f), color = Soluk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            val barYazi = when {
                duzenlenen != null -> "Mesajı düzenliyorsun"
                yanit != null -> "${yanit?.yazar} kişisine yanıt veriyorsun"
                else -> null
            }
            AnimatedVisibility(barYazi != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                var son by remember { mutableStateOf("") }
                if (barYazi != null) son = barYazi
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)).background(Yuzey2)
                        .padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (duzenlenen != null) Icons.Rounded.Edit else Icons.AutoMirrored.Rounded.Reply, null, Modifier.size(15.dp), tint = Soluk)
                    Spacer(Modifier.width(8.dp))
                    Text(son, Modifier.weight(1f), color = Soluk, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (MASAUSTU) Text("Esc: iptal", color = Soluk2, fontSize = 11.sp)
                    IconButton({ if (duzenlenen != null) duzenIptal() else yanit = null }, Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Close, "İptal", Modifier.size(16.dp), tint = Soluk)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
                Row(
                    Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(23.dp)).background(Yuzey).border(1.dp, Cizgi, RoundedCornerShape(23.dp))
                        .padding(start = 4.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton({ emojiHedef = { e -> emojiEkle(e); odakla() } }, Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.EmojiEmotions, "Emoji", Modifier.size(22.dp), tint = Soluk)
                    }
                    Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                        if (yazi.text.isEmpty()) Text("#$ad kanalına mesaj gönder", color = Soluk2, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicTextField(
                            yazi, ::yaziDegisti,
                            Modifier.fillMaxWidth().focusRequester(odak).onPreviewKeyEvent { e ->
                                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                val enter = e.key == Key.Enter || e.key == Key.NumPadEnter
                                when {
                                    oneriler.isNotEmpty() && e.key == Key.DirectionDown -> { seciliOneri = (seciliOneri + 1) % oneriler.size; true }
                                    oneriler.isNotEmpty() && e.key == Key.DirectionUp -> { seciliOneri = (seciliOneri - 1 + oneriler.size) % oneriler.size; true }
                                    oneriler.isNotEmpty() && (e.key == Key.Tab || (enter && !e.isShiftPressed)) -> { oneriSec(oneriler[seciliOneri.coerceIn(0, oneriler.lastIndex)]); true }
                                    e.key == Key.Escape && duzenlenen != null -> { duzenIptal(); true }
                                    e.key == Key.Escape && yanit != null -> { yanit = null; true }
                                    MASAUSTU && enter && !e.isShiftPressed -> { gonder(); true }
                                    e.key == Key.DirectionUp && yazi.text.isEmpty() -> {
                                        val son = mesajlar.lastOrNull { it.ben && it.uygulamadan && !it.gecici }
                                        if (son != null) { duzenlemeyeBasla(son); true } else false
                                    }
                                    else -> false
                                }
                            },
                            textStyle = LocalTextStyle.current.copy(color = Metin, fontSize = 15.sp, lineHeight = 20.sp),
                            maxLines = 8, cursorBrush = SolidColor(Pembe),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                val aktif = yazi.text.isNotBlank() && yazi.text.length <= sinir
                val arka by animateColorAsState(if (aktif) Pembe else Yuzey2, tween(180), label = "g")
                val olcek by animateFloatAsState(if (aktif) 1f else .92f, spring(.5f, Spring.StiffnessMedium), label = "gs")
                Box(
                    Modifier.size(46.dp).graphicsLayer { scaleX = olcek; scaleY = olcek }.clip(CircleShape).background(arka)
                        .basilabilir(.88f, etkin = aktif, onClick = ::gonder),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (duzenlenen != null) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.Send,
                        if (duzenlenen != null) "Kaydet" else "Gönder", Modifier.size(20.dp), tint = if (aktif) Color.White else Soluk2,
                    )
                }
            }
            if (yazi.text.length > sinir - 200) Text(
                "${yazi.text.length}/$sinir", Modifier.align(Alignment.End).padding(end = 22.dp, bottom = 6.dp),
                color = if (yazi.text.length > sinir) Kirmizi else Soluk2, fontSize = 11.sp, style = Rakam,
            )
        }
    }

    // ---------------- mesaja basılı tutunca ----------------
    eylem?.let { m ->
        AltSayfa({ eylem = null }) { kapat ->
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                AvatarBalon(m.avatar, 30)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.yazar, fontWeight = FontWeight.SemiBold, color = m.renkC ?: Metin, maxLines = 1)
                    Text(duzMetin(m.metin), color = Soluk, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                hizli.forEach { e ->
                    val benim = m.tepkiler.any { it.e == e && it.ben }
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(if (benim) Pembe.copy(alpha = .22f) else Yuzey2).clickable { tepki(m, e); kapat() },
                        contentAlignment = Alignment.Center,
                    ) { Text(e, fontSize = 21.sp) }
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Yuzey2).clickable { kapat(); emojiHedef = { e -> tepki(m, e, true) } },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.AddReaction, "Başka tepki", Modifier.size(20.dp), tint = Soluk) }
            }
            MenuOgesi(Icons.AutoMirrored.Rounded.Reply, "Yanıtla") { yanitla(m); kapat() }
            if (m.ben && m.uygulamadan) MenuOgesi(Icons.Rounded.Edit, "Düzenle") { duzenlemeyeBasla(m); kapat() }
            MenuOgesi(Icons.Rounded.ContentCopy, "Metni kopyala") { pano.setText(AnnotatedString(m.metin)); CordUI.bildir("Kopyalandı"); kapat() }
            if (m.uygulamadan && !m.ben) MenuOgesi(Icons.Rounded.AlternateEmail, "Bahset") { bahsetEkle(m.yazar); kapat() }
            if (yetkiMesaj) MenuOgesi(Icons.Rounded.PushPin, if (m.sabit) "Sabitlemeyi kaldır" else "Sabitle") { sabitle(m, !m.sabit); kapat() }
            if (m.uygulamadan) MenuOgesi(Icons.Rounded.Person, "Profil") { kapat(); CordUI.ac(CordPanel.Kisi(sid, m.yazar)) }
            if ((m.ben && m.uygulamadan) || yetkiMesaj) OnayliOge(Icons.Rounded.Delete, "Mesajı sil", "Bu mesaj herkes için silinir.") { sil(m); kapat() }
        }
    }

    emojiHedef?.let { hedef -> EmojiPaneli({ emojiHedef = null }) { e -> hedef(e); Emojiler.kaydet(e) } }

    if (sabitlerAcik) AltSayfa({ sabitlerAcik = false }) { kapat ->
        PanelBaslik("📌 Sabitlenmiş mesajlar", "#$ad")
        val (d, tekrar) = rememberYukleyici(kid) { Api.get("/api/kanal/$kid/mesajlar?sabit=1").getJSONArray("mesajlar").harita(KMesaj::json) }
        DurumGoster(d, tekrar, iskelet = { YukleniyorListe(3, 64) }) { l ->
            if (l.isEmpty()) BosDurum(
                Icons.Rounded.PushPin, "Sabitlenmiş mesaj yok",
                if (yetkiMesaj) "Bir mesaja basılı tut ve “Sabitle”yi seç." else "Yöneticiler önemli mesajları burada sabitler.",
            )
            else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                l.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Yuzey2).clickable { kapat(); atla(m.id) }.padding(12.dp),
                    ) {
                        AvatarBalon(m.avatar, 32)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(m.yazar, Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold, color = m.renkC ?: Metin, maxLines = 1)
                                Spacer(Modifier.width(8.dp))
                                Text(zamanYazi(m.zaman), color = Soluk2, fontSize = 11.sp)
                            }
                            Text(duzMetin(m.metin), fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

// ============================== mesaj satırı ============================== //

@Composable
private fun MesajSatiri(
    m: KMesaj, devam: Boolean, sid: Int, vurgulu: Boolean, acik: Set<Int>, hizli: List<String>,
    spoilerAc: (Int) -> Unit, kisiAc: (String) -> Unit, yanitaAtla: (Long) -> Unit,
    tepkiTik: (String) -> Unit, tepkiEkle: () -> Unit, menu: () -> Unit, yanitla: () -> Unit, duzenle: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val uri = LocalUriHandler.current
    val hover = remember { MutableInteractionSource() }
    val ustunde by hover.collectIsHoveredAsState()
    val arka by animateColorAsState(
        when { vurgulu -> Pembe.copy(alpha = .18f); m.bahsetti -> Pembe.copy(alpha = .07f); ustunde -> Color(0x0AFFFFFF); else -> Color.Transparent },
        tween(if (vurgulu) 120 else 500), label = "arka",
    )
    Box(
        modifier.fillMaxWidth().background(arka).hoverable(hover)
            .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onLongClick = menu, onClick = {})
            .sagTik(menu)
            .alpha(if (m.gecici) .55f else 1f),
    ) {
        if (m.bahsetti) Box(Modifier.matchParentSize()) { Box(Modifier.width(2.dp).fillMaxHeight().background(Pembe)) }
        Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = if (devam) 1.dp else 10.dp, bottom = 2.dp)) {
            if (m.yanitId > 0L || m.yanit != null) YanitSatiri(m.yanit, sid) { m.yanit?.let { yanitaAtla(it.id) } }
            Row {
                if (devam) Box(Modifier.width(40.dp).padding(top = 4.dp), contentAlignment = Alignment.TopCenter) {
                    if (ustunde) Text(saatYazi(m.zaman), color = Soluk2, fontSize = 10.sp, style = Rakam)
                } else Box(Modifier.padding(top = 2.dp).clip(CircleShape).clickable(enabled = m.uygulamadan) { kisiAc(m.yazar) }) { AvatarBalon(m.avatar, 40) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    if (!devam) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            m.yazar, Modifier.weight(1f, fill = false).clickableSade { if (m.uygulamadan) kisiAc(m.yazar) },
                            color = m.renkC ?: Metin, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (m.kaynak == "discord") { Spacer(Modifier.width(6.dp)); Rozet("Discord", Mavi) }
                        Spacer(Modifier.width(8.dp))
                        Text(zamanYazi(m.zaman), color = Soluk2, fontSize = 11.sp, maxLines = 1)
                        if (m.sabit) Text("  📌", fontSize = 11.sp)
                    }
                    MesajIcerik(m, acik, spoilerAc, kisiAc)
                    val resimler = remember(m.metin) { resimAdresleri(m.metin) }
                    resimler.forEach { adres ->
                        coil3.compose.AsyncImage(
                            adres, "Görsel",
                            Modifier.padding(top = 6.dp).widthIn(max = 320.dp).heightIn(max = 260.dp).clip(RoundedCornerShape(10.dp))
                                .clickable { runCatching { uri.openUri(adres) } },
                            contentScale = ContentScale.Fit,
                        )
                    }
                    if (m.tepkiler.isNotEmpty()) TepkiSatiri(m.tepkiler, tepkiTik, tepkiEkle)
                }
            }
        }
        if (ustunde && !m.gecici) HoverAraclari(Modifier.align(Alignment.TopEnd).padding(end = 12.dp).offset(y = (-2).dp), hizli, tepkiTik, yanitla, duzenle, menu)
    }
}

@Composable
private fun MesajIcerik(m: KMesaj, acik: Set<Int>, spoilerAc: (Int) -> Unit, kisiAc: (String) -> Unit) {
    if (jumboMu(m.metin)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(m.metin, fontSize = 40.sp, lineHeight = 50.sp)
            if (m.duzenlendi > 0) Text(DUZENLENDI, Modifier.padding(bottom = 8.dp))
        }
        return
    }
    val bloklar = remember(m.metin, m.duzenlendi, m.bahsedilenler, acik) {
        MdCozucu(m.bahsedilenler, acik, kisiAc, spoilerAc).cozumle(m.metin, if (m.duzenlendi > 0) DUZENLENDI else null)
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        bloklar.forEach { b ->
            when (b) {
                is MdBlok.Paragraf -> Text(b.metin, fontSize = 15.sp, lineHeight = 21.sp, color = Metin)
                is MdBlok.Baslik -> Text(
                    b.metin, fontWeight = FontWeight.Bold, color = Metin,
                    fontSize = when (b.seviye) { 1 -> 22.sp; 2 -> 19.sp; else -> 16.sp }, lineHeight = when (b.seviye) { 1 -> 28.sp; 2 -> 25.sp; else -> 22.sp },
                )
                is MdBlok.Madde -> Row {
                    Text("•", color = Soluk, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(start = 4.dp, end = 8.dp))
                    Text(b.metin, fontSize = 15.sp, lineHeight = 21.sp, color = Metin)
                }
                is MdBlok.Alinti -> Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(Soluk2))
                    Spacer(Modifier.width(10.dp))
                    Text(b.metin, fontSize = 15.sp, lineHeight = 21.sp, color = Metin)
                }
                is MdBlok.Kod -> Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF111114)).border(1.dp, Cizgi, RoundedCornerShape(8.dp))
                        .horizontalScroll(rememberScrollState()).padding(10.dp),
                ) { Text(b.metin, fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp, softWrap = false, color = Metin) }
            }
        }
    }
}

@Composable
private fun YanitSatiri(y: YanitOnizleme?, sid: Int, tik: () -> Unit) {
    val renk = y?.let { yy -> Cord.onbellektekiUyeler(sid)?.firstOrNull { it.ad == yy.yazar }?.renkC }
    Row(Modifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.width(52.dp).fillMaxHeight().drawBehind {
                val x = 20.dp.toPx()
                val y0 = size.height * .5f
                val r = 6.dp.toPx()
                val p = Path().apply {
                    moveTo(x, size.height + 4.dp.toPx())
                    lineTo(x, y0 + r)
                    cubicTo(x, y0 + r * .45f, x + r * .45f, y0, x + r, y0)
                    lineTo(size.width - 6.dp.toPx(), y0)
                }
                drawPath(p, Soluk2.copy(alpha = .8f), style = Stroke(2.dp.toPx()))
            },
        )
        if (y == null || y.silindi) Text("Orijinal mesaj silindi", color = Soluk2, fontSize = 13.sp, fontStyle = FontStyle.Italic)
        else Row(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).clickable(onClick = tik), verticalAlignment = Alignment.CenterVertically) {
            AvatarBalon(y.avatar, 16)
            Spacer(Modifier.width(5.dp))
            Text(y.yazar, color = renk ?: Soluk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Text(duzMetin(y.metin), Modifier.weight(1f, fill = false), color = Soluk, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TepkiSatiri(l: List<Tepki>, tik: (String) -> Unit, ekle: () -> Unit) {
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        l.forEach { t ->
            Row(
                Modifier.clip(RoundedCornerShape(9.dp)).background(if (t.ben) Pembe.copy(alpha = .16f) else Yuzey2)
                    .border(1.dp, if (t.ben) Pembe.copy(alpha = .6f) else Cizgi, RoundedCornerShape(9.dp)).clickable { tik(t.e) }
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t.e, fontSize = 15.sp)
                Spacer(Modifier.width(5.dp))
                Text("${t.n}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (t.ben) EtiketRenk else Soluk, style = Rakam)
            }
        }
        Box(
            Modifier.clip(RoundedCornerShape(9.dp)).background(Yuzey2).border(1.dp, Cizgi, RoundedCornerShape(9.dp)).clickable(onClick = ekle)
                .padding(horizontal = 8.dp, vertical = 5.dp),
        ) { Icon(Icons.Rounded.AddReaction, "Tepki ekle", Modifier.size(16.dp), tint = Soluk) }
    }
}

/** Fareyle mesajın üstüne gelince sağ üstte çıkan küçük araç çubuğu (PC). */
@Composable
private fun HoverAraclari(modifier: Modifier, hizli: List<String>, tepki: (String) -> Unit, yanitla: () -> Unit, duzenle: (() -> Unit)?, menu: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(10.dp)).background(Yuzey2).border(1.dp, Cizgi, RoundedCornerShape(10.dp)).padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        hizli.take(3).forEach { e ->
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).clickable { tepki(e) }, contentAlignment = Alignment.Center) { Text(e, fontSize = 16.sp) }
        }
        AracDugmesi(Icons.AutoMirrored.Rounded.Reply, "Yanıtla", yanitla)
        if (duzenle != null) AracDugmesi(Icons.Rounded.Edit, "Düzenle", duzenle)
        AracDugmesi(Icons.Rounded.MoreHoriz, "Daha fazla", menu)
    }
}

@Composable
private fun AracDugmesi(ikon: androidx.compose.ui.graphics.vector.ImageVector, ad: String, f: () -> Unit) {
    Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = f), contentAlignment = Alignment.Center) {
        Icon(ikon, ad, Modifier.size(18.dp), tint = Soluk)
    }
}

@Composable
private fun GunAyraci(z: Long) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(Cizgi))
        Text(gunYazi(z), color = Soluk2, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Cizgi))
    }
}

@Composable
private fun YeniAyraci() {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(Pembe.copy(alpha = .7f)))
        Text(
            "YENİ", Modifier.clip(RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp)).background(Pembe).padding(horizontal = 7.dp, vertical = 1.dp),
            color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = .5.sp,
        )
    }
}

@Composable
private fun KanalBasi(ad: String, global: Boolean) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 12.dp)) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(Yuzey3), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Tag, null, Modifier.size(36.dp), tint = Metin)
        }
        Spacer(Modifier.height(12.dp))
        Text("#$ad kanalına hoş geldin!", fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
        Text(
            if (global) "Bu, #$ad kanalının başlangıcı. Buraya yazılanlar Discord'a da gider." else "Bu, #$ad kanalının başlangıcı.",
            color = Soluk, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun YaziyorNoktalari() {
    val t = rememberInfiniteTransition(label = "yaziyor")
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val a by t.animateFloat(.25f, 1f, infiniteRepeatable(tween(500, delayMillis = i * 160, easing = LinearEasing), RepeatMode.Reverse), label = "n$i")
            Box(Modifier.size(5.dp).alpha(a).clip(CircleShape).background(Metin))
        }
    }
}

// ============================== emoji seçici ============================== //

@Composable
fun EmojiPaneli(onKapat: () -> Unit, sec: (String) -> Unit) {
    val son = remember { Emojiler.son() }
    var grup by remember { mutableIntStateOf(if (son.isNotEmpty()) -1 else 0) }
    AltSayfa(onKapat, kaydir = false) { kapat ->
        LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (son.isNotEmpty()) item {
                EmojiSekme("🕘", grup == -1) { grup = -1 }
            }
            itemsIndexed(EMOJI_GRUPLARI) { i, g -> EmojiSekme(g.ikon, grup == i) { grup = i } }
        }
        val l = if (grup == -1) son else EMOJI_GRUPLARI[grup].liste
        Text(
            if (grup == -1) "Son kullanılanlar" else EMOJI_GRUPLARI[grup].ad, color = Soluk2, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp),
        )
        LazyVerticalGrid(GridCells.Adaptive(46.dp), Modifier.fillMaxWidth().height(300.dp).padding(horizontal = 8.dp)) {
            gridItems(l) { e ->
                Box(Modifier.height(46.dp).clip(RoundedCornerShape(10.dp)).clickable { sec(e); kapat() }, contentAlignment = Alignment.Center) {
                    Text(e, fontSize = 25.sp)
                }
            }
        }
    }
}

@Composable
private fun EmojiSekme(ikon: String, secili: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(if (secili) Yuzey3 else Color.Transparent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(ikon, fontSize = 20.sp) }
}
