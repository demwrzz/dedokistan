package com.dedokistan.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.dedokistan.app.Api
import com.dedokistan.app.Kullanici
import com.dedokistan.app.harita
import com.dedokistan.app.str
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ============================== yetkiler, roller, durum ============================== //

/** Sunucu yetkileri (sunucudaki bit değerleriyle aynı). */
object Y {
    const val YONETICI = 1
    const val SUNUCU = 2
    const val KANAL = 4
    const val ROL = 8
    const val AT = 16
    const val MESAJ = 32
    const val HERKES = 64
}

class YetkiBilgi(val bit: Int, val ad: String, val aciklama: String)

val YETKILER = listOf(
    YetkiBilgi(Y.YONETICI, "Yönetici", "Her şeyi yapabilir. Yalnızca çok güvendiğin kişilere ver."),
    YetkiBilgi(Y.SUNUCU, "Sunucuyu yönet", "Sunucunun adını, simgesini ve davet bağlantısını değiştirir."),
    YetkiBilgi(Y.KANAL, "Kanalları yönet", "Kanal açar, siler, adlandırır, konusunu yazar, sıralar."),
    YetkiBilgi(Y.ROL, "Rolleri yönet", "Kendi rolünün altındaki rolleri düzenler, üyelere verir."),
    YetkiBilgi(Y.AT, "Üye at", "Kendinden düşük roldeki üyeleri sunucudan çıkarır."),
    YetkiBilgi(Y.MESAJ, "Mesajları yönet", "Başkalarının mesajlarını siler, mesaj sabitler."),
    YetkiBilgi(Y.HERKES, "@herkes", "@herkes yazınca bütün üyelere bildirim gider."),
)

val ROL_RENKLERI = listOf("#FF6A3D", "#FF5C5C", "#F472B6", "#C084FC", "#8B93FF", "#5AA9FF", "#2DD4BF", "#3DD68C", "#A3E635", "#FFC53D", "#F59E0B", "#A1A1AA")

object Varlik {
    val SECENEKLER = listOf("cevrimici", "bosta", "rahatsiz", "gorunmez")
    fun ad(v: String?) = when (v) {
        "cevrimici" -> "Çevrimiçi"; "bosta" -> "Boşta"; "rahatsiz" -> "Rahatsız Etmeyin"; "gorunmez" -> "Görünmez"; else -> "Çevrimdışı"
    }
    fun aciklama(v: String) = when (v) {
        "cevrimici" -> "Herkes seni çevrimiçi görür."
        "bosta" -> "Uzaktasın ama yine de ulaşılabilirsin."
        "rahatsiz" -> "Telefonda ve bilgisayarda bildirim gelmez."
        "gorunmez" -> "Çevrimdışı görünürsün, her şeyi kullanmaya devam edersin."
        else -> ""
    }
    fun renk(v: String?): Color = when (v) { "cevrimici" -> Yesil; "bosta" -> Sari; "rahatsiz" -> Kirmizi; else -> Soluk2 }
}

val HAZIR_DURUMLAR = listOf("🎄 Yılbaşı modunda", "🎮 Oyunda", "😴 Uyuyor", "📚 Ders çalışıyor", "🎧 Müzik dinliyor", "☕ Kahve molası")

/** Avatarın köşesindeki durum noktası. Görünmez/çevrimdışı içi boş halka. */
@Composable
fun VarlikNoktasi(v: String, boyut: Dp, zemin: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(boyut).clip(CircleShape).background(zemin).padding(boyut * .2f)) {
        if (v == "gorunmez" || v == "cevrimdisi" || v.isBlank()) Box(Modifier.fillMaxSize().border(boyut * .17f, Soluk2, CircleShape))
        else Box(Modifier.fillMaxSize().clip(CircleShape).background(Varlik.renk(v)))
    }
}

// ============================== veri ============================== //

data class SesKisi(val id: Int, val ad: String, val avatar: String, val sessiz: Boolean, val sagir: Boolean, val kamera: Boolean, val ekran: Boolean) {
    companion object {
        fun json(o: JSONObject) = SesKisi(o.optInt("id"), o.str("ad"), o.str("avatar"), o.optBoolean("sessiz"), o.optBoolean("sagir"), o.optBoolean("kamera"), o.optBoolean("ekran"))
    }
}

data class Rol(val id: Int, val ad: String, val renk: String, val sira: Int, val yetki: Int, val ayri: Boolean) {
    val renkC: Color? get() = if (renk.isBlank()) null else hexRenk(renk)
    companion object {
        fun json(o: JSONObject) = Rol(o.optInt("id"), o.str("ad"), o.str("renk"), o.optInt("sira"), o.optInt("yetki"), o.optBoolean("ayri"))
    }
}

data class Kanal(
    val id: Int, val ad: String, val tur: String, val global: Boolean, val konu: String,
    val son: Long, val okunan: Long, val bahsetme: Int, val ses: List<SesKisi>,
) {
    val sesli get() = tur == "ses"
    val okunmadi get() = !sesli && son > okunan
    companion object {
        fun json(o: JSONObject) = Kanal(
            o.optInt("id"), o.str("ad"), o.str("tur"), o.optBoolean("global"), o.str("konu"),
            o.optLong("son"), if (o.has("okunan")) o.optLong("okunan") else o.optLong("son"), o.optInt("bahsetme"),
            o.optJSONArray("ses")?.harita(SesKisi::json) ?: emptyList(),
        )
    }
}

data class Sunucu(
    val id: Int, val ad: String, val ikon: String, val renk: Color, val davet: String,
    val sahip: Boolean, val ana: Boolean, val uyeSayisi: Int, val kanallar: List<Kanal>,
    val yetki: Int = 0, val ustSira: Int = 0, val roller: List<Rol> = emptyList(), val bildirim: String = "tum",
) {
    fun yetkiVar(b: Int) = (yetki and b) != 0
    val okunmadi get() = kanallar.any { it.okunmadi }
    val bahsetme get() = kanallar.sumOf { it.bahsetme }
    val sesteKimVar get() = kanallar.any { it.ses.isNotEmpty() }
    companion object {
        fun json(o: JSONObject) = Sunucu(
            o.optInt("id"), o.str("ad"), o.str("ikon"), hexRenk(o.str("renk")) ?: Pembe, o.str("davet"),
            o.optBoolean("sahip"), o.optBoolean("ana"), o.optInt("uye_sayisi"), o.getJSONArray("kanallar").harita(Kanal::json),
            o.optInt("yetki"), o.optInt("ust_sira"), o.optJSONArray("roller")?.harita(Rol::json) ?: emptyList(), o.str("bildirim").ifBlank { "tum" },
        )
    }
}

/** Sunucu üye listesindeki biri: hesabı + o sunucudaki rolleri. */
data class Uye(val k: Kullanici, val sahip: Boolean, val roller: List<Int>, val renk: String, val ayriRol: Int, val ustSira: Int) {
    val ad get() = k.ad
    val renkC: Color? get() = if (renk.isBlank()) null else hexRenk(renk)
    companion object {
        fun json(o: JSONObject) = Uye(
            Kullanici.json(o), o.optBoolean("sahip"),
            o.optJSONArray("roller")?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: emptyList(),
            o.str("renk"), o.optInt("ayri_rol"), o.optInt("ust_sira"),
        )
    }
}

data class Tepki(val e: String, val n: Int, val ben: Boolean)
data class YanitOnizleme(val id: Long, val yazar: String, val avatar: String, val metin: String, val silindi: Boolean, val ben: Boolean)

/** Kanal mesajı (yanıt, tepki, düzenleme, sabitleme, bahsetme bilgisiyle). */
data class KMesaj(
    val id: Long, val yazar: String, val avatar: String, val metin: String, val zaman: Long, val kaynak: String, val ben: Boolean,
    val kid: Int?, val renk: String, val yanitId: Long, val yanit: YanitOnizleme?, val duzenlendi: Long, val silindi: Boolean,
    val sabit: Boolean, val tepkiler: List<Tepki>, val bahsetti: Boolean, val bahsedilenler: List<String>, val surum: Long,
    /** Gönderiliyor (sunucu henüz onaylamadı). */
    val gecici: Boolean = false,
    val anahtar: String = "m$id",
) {
    val renkC: Color? get() = if (renk.isBlank()) null else hexRenk(renk)
    val uygulamadan get() = kaynak == "app"
    companion object {
        fun json(o: JSONObject): KMesaj {
            val y = o.optJSONObject("yanit")
            return KMesaj(
                o.optLong("id"), o.str("yazar"), o.str("avatar"), o.str("metin"), o.optLong("zaman"), o.str("kaynak"), o.optBoolean("ben"),
                if (o.isNull("kid")) null else o.optInt("kid"), o.str("renk"), o.optLong("yanit_id"),
                y?.let { YanitOnizleme(it.optLong("id"), it.str("yazar"), it.str("avatar"), it.str("metin"), it.optBoolean("silindi"), it.optBoolean("ben")) },
                o.optLong("duzenlendi"), o.optBoolean("silindi"), o.optBoolean("sabit"),
                o.optJSONArray("tepkiler")?.harita { Tepki(it.str("e"), it.optInt("n"), it.optBoolean("ben")) } ?: emptyList(),
                o.optBoolean("bahsetti"),
                o.optJSONArray("bahsedilenler")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
                o.optLong("surum"),
            )
        }
    }
}

// ============================== durum ============================== //

/** DedokCord durumu: sunucu listesi, seçili sunucu ve kanal, üye listeleri, taslaklar. */
object Cord {
    var liste by mutableStateOf<List<Sunucu>?>(null)
    var seciliId by mutableIntStateOf(0)
    var dmAcik by mutableStateOf(false)
    /** Geniş ekranda her sunucuda açık olan metin kanalı. */
    val kanalSecim = mutableStateMapOf<Int, Int>()
    /** Geniş ekranda sağdaki üye sütunu gizli mi. */
    var uyeGizli by mutableStateOf(false)
    /** Kanal → yarım kalan mesaj. */
    val taslak = mutableMapOf<Int, String>()
    /** Bildirime dokununca açılacak kanal. */
    var acilacak by mutableStateOf<Int?>(null)
    /** Üye listeleri değişince (rol verildi, biri atıldı) artar. */
    var uyeSurum by mutableIntStateOf(0)
    private val uyeOnbellek = mutableMapOf<Int, Pair<Long, List<Uye>>>()
    private var yuklendi = false

    private fun ilkYukle() {
        if (yuklendi) return
        yuklendi = true
        seciliId = Api.depo.sayi("cord_secili").toInt()
        uyeGizli = Api.depo.mantik("cord_uye_gizli", false)
        runCatching { JSONObject(Api.depo.yazi("cord_kanal") ?: "{}") }.getOrNull()?.let { o ->
            o.keys().forEach { k -> k.toIntOrNull()?.let { kanalSecim[it] = o.optInt(k) } }
        }
        Api.depo.yaziKoy("cord_gorulen", null)  // eski sürümün yerel okundu kaydı (artık sunucuda)
    }

    /** Sunucudan gelen listede, burada az önce okunduğu işaretlenen kanallar okunmamış görünmesin. */
    private fun okunanKoru(yeni: Sunucu): Sunucu {
        val eski = liste?.firstOrNull { it.id == yeni.id } ?: return yeni
        return yeni.copy(kanallar = yeni.kanallar.map { k ->
            val e = eski.kanallar.firstOrNull { it.id == k.id }
            if (e != null && e.okunan > k.okunan) k.copy(okunan = e.okunan, bahsetme = 0) else k
        })
    }

    suspend fun yenile() {
        ilkYukle()
        val l = Api.get("/api/sunucular", arkaPlan = true).getJSONArray("sunucular").harita(Sunucu::json).map(::okunanKoru)
        if (l.none { it.id == seciliId }) seciliId = l.firstOrNull()?.id ?: 0
        liste = l
        sayacGuncelle()
    }

    private fun sayacGuncelle() { Sosyal.bahsetmeSayi = liste.orEmpty().sumOf { it.bahsetme } }

    fun sec(id: Int) { seciliId = id; dmAcik = false; Api.depo.sayiKoy("cord_secili", id.toLong()) }
    fun secili(): Sunucu? = liste?.firstOrNull { it.id == seciliId }
    fun sunucu(id: Int): Sunucu? = liste?.firstOrNull { it.id == id }

    fun kanalSec(sid: Int, kid: Int) {
        kanalSecim[sid] = kid
        val o = JSONObject(); kanalSecim.forEach { (k, v) -> o.put("$k", v) }
        Api.depo.yaziKoy("cord_kanal", o.toString())
    }
    /** Geniş ekranda açılacak metin kanalı: son seçilen, yoksa ilk metin kanalı. */
    fun seciliKanal(s: Sunucu): Kanal? {
        val metin = s.kanallar.filter { !it.sesli }
        return metin.firstOrNull { it.id == kanalSecim[s.id] } ?: metin.firstOrNull()
    }

    fun guncelle(s: Sunucu) {
        val l = liste.orEmpty()
        val y = okunanKoru(s)
        liste = if (l.any { it.id == s.id }) l.map { if (it.id == s.id) y else it } else l + y
        sayacGuncelle()
    }
    fun cikar(id: Int) {
        liste = liste.orEmpty().filter { it.id != id }
        if (seciliId == id) seciliId = liste?.firstOrNull()?.id ?: 0
        uyeOnbellek.remove(id)
        sayacGuncelle()
    }
    fun temizle() { liste = null; uyeOnbellek.clear(); taslak.clear(); Sosyal.bahsetmeSayi = 0 }

    /** Kanal burada okundu: sunucuya da bildirildi, liste beklemeden güncellensin. */
    fun kanalOkundu(kid: Int, son: Long) {
        liste = liste?.map { s ->
            if (s.kanallar.none { it.id == kid }) s
            else s.copy(kanallar = s.kanallar.map { if (it.id == kid) it.copy(okunan = maxOf(it.okunan, son), son = maxOf(it.son, son), bahsetme = 0) else it })
        }
        sayacGuncelle()
    }
    fun kanalKonu(kid: Int, konu: String) {
        liste = liste?.map { s -> if (s.kanallar.none { it.id == kid && it.konu != konu }) s else s.copy(kanallar = s.kanallar.map { if (it.id == kid) it.copy(konu = konu) else it }) }
    }

    suspend fun uyeler(s: Sunucu, zorla: Boolean = false): List<Uye> {
        val c = uyeOnbellek[s.id]
        if (c != null && !zorla && System.currentTimeMillis() - c.first < 60_000) return c.second
        val l = Api.get("/api/sunucu/${s.id}/uyeler", arkaPlan = true).getJSONArray("uyeler").harita(Uye::json)
        uyeOnbellek[s.id] = System.currentTimeMillis() to l
        return l
    }
    fun onbellektekiUyeler(sid: Int): List<Uye>? = uyeOnbellek[sid]?.second
    fun uyeDegisti(sid: Int, u: Uye? = null) {
        val c = uyeOnbellek[sid]
        if (u != null && c != null) uyeOnbellek[sid] = c.first to (if (c.second.any { it.ad == u.ad }) c.second.map { if (it.ad == u.ad) u else it } else c.second + u)
        else uyeOnbellek.remove(sid)
        uyeSurum++
    }
}

// ============================== emoji ============================== //

class EmojiGrup(val ikon: String, val ad: String, val liste: List<String>)

val HIZLI_TEPKI = listOf("👍", "❤️", "😂", "😮", "😢", "🔥")

object Emojiler {
    fun son(): List<String> = runCatching { JSONArray(Api.depo.yazi("cord_emoji") ?: "[]") }.getOrNull()
        ?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotBlank() } } }?.take(24) ?: emptyList()
    fun kaydet(e: String) { Api.depo.yaziKoy("cord_emoji", JSONArray((listOf(e) + son().filter { it != e }).take(24)).toString()) }
    fun hizli(): List<String> = (son() + HIZLI_TEPKI).distinct().take(6)
}

// ============================== tarih ============================== //

private val saatBicim = SimpleDateFormat("HH:mm", Locale("tr"))
private val tarihBicim = SimpleDateFormat("dd.MM.yyyy", Locale("tr"))
private val gunBicim = SimpleDateFormat("d MMMM yyyy", Locale("tr"))
private val tamBicim = SimpleDateFormat("d MMMM yyyy EEEE HH:mm", Locale("tr"))

fun saatYazi(z: Long): String = synchronized(saatBicim) { saatBicim.format(Date(z * 1000)) }
fun gunYazi(z: Long): String = synchronized(gunBicim) { gunBicim.format(Date(z * 1000)) }
fun tamTarih(z: Long): String = synchronized(tamBicim) { tamBicim.format(Date(z * 1000)) }
fun gunAnahtari(z: Long): Int {
    val c = Calendar.getInstance().apply { timeInMillis = z * 1000 }
    return c.get(Calendar.YEAR) * 10000 + c.get(Calendar.MONTH) * 100 + c.get(Calendar.DAY_OF_MONTH)
}
/** "Bugün 21:04", "Dün 21:04" ya da "17.12.2026 21:04". */
fun zamanYazi(z: Long): String {
    val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
    val bugun = c.timeInMillis / 1000
    return when {
        z >= bugun -> "Bugün ${saatYazi(z)}"
        z >= bugun - 86_400 -> "Dün ${saatYazi(z)}"
        else -> synchronized(tarihBicim) { tarihBicim.format(Date(z * 1000)) } + " " + saatYazi(z)
    }
}

val EMOJI_GRUPLARI = listOf(
    EmojiGrup("😀", "Yüzler", "😀 😃 😄 😁 😆 😅 🤣 😂 🙂 🙃 😉 😊 😇 🥰 😍 🤩 😘 😋 😛 😜 🤪 😝 🤑 🤗 🤭 🤫 🤔 🤐 🤨 😐 😑 😶 😏 😒 🙄 😬 🤥 😌 😔 😪 🤤 😴 😷 🤒 🤕 🤢 🤮 🥵 🥶 🥴 😵 🤯 🤠 🥳 😎 🤓 🧐 😕 😟 🙁 😮 😯 😲 😳 🥺 😦 😧 😨 😰 😥 😢 😭 😱 😖 😣 😞 😓 😩 😫 🥱 😤 😡 😠 🤬 😈 👿 💀 ☠️ 💩 🤡 👹 👺 👻 👽 👾 🤖 😺 😸 😹 😻 😼 😽 🙀 😿 😾".split(" ")),
    EmojiGrup("👍", "İnsanlar", "👋 🤚 ✋ 🖖 👌 🤌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 👐 🤲 🤝 🙏 💪 🦾 🧠 👀 👁️ 👅 👄 💅 🤳 🙋 🙆 🙅 🤷 🤦 🙇 💃 🕺 🧑‍💻 🧑‍🎓 🧑‍🍳 👮 🥷 🎅 🤶 👶 🧒 👦 👧 🧑 👨 👩 🧓 👴 👵".split(" ")),
    EmojiGrup("❤️", "Kalpler", "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❤️‍🔥 💕 💞 💓 💗 💖 💘 💝 💟 ♥️ 💯 💢 💥 💫 💦 💨 💬 💭 💤".split(" ")),
    EmojiGrup("🐶", "Doğa", "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🙈 🙉 🙊 🐔 🐧 🐦 🐤 🦆 🦅 🦉 🦇 🐺 🐗 🐴 🦄 🐝 🐛 🦋 🐌 🐞 🐢 🐍 🦎 🐙 🦑 🦀 🐡 🐠 🐟 🐬 🐳 🦈 🐊 🐅 🐘 🦒 🐪 🐄 🐑 🐐 🦌 🐕 🐈 🐓 🦃 🕊️ 🐇 🐿️ 🌵 🌲 🌳 🌴 🌱 🌿 🍀 🍁 🍂 🌷 🌹 🌺 🌸 🌼 🌻 🌞 🌝 🌚 🌙 ⭐ 🌟 ✨ ⚡ 🔥 🌈 ☀️ ⛅ ☁️ 🌧️ ⛈️ ❄️ ☃️ ⛄ 🌊".split(" ")),
    EmojiGrup("🍕", "Yiyecek", "🍏 🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🍆 🥑 🥦 🌽 🥕 🧄 🧅 🥔 🥐 🍞 🥖 🧀 🥚 🍳 🥞 🥓 🥩 🍗 🍖 🌭 🍔 🍟 🍕 🥪 🌮 🌯 🥙 🧆 🍝 🍜 🍲 🍛 🍣 🍱 🥟 🍤 🍚 🍙 🍘 🍥 🍢 🍡 🍧 🍨 🍦 🥧 🧁 🍰 🎂 🍮 🍭 🍬 🍫 🍿 🍩 🍪 🥜 🍯 🥛 ☕ 🍵 🧃 🥤 🧋 🍺 🍻 🥂 🍷 🧉 🧊".split(" ")),
    EmojiGrup("⚽", "Etkinlik", "⚽ 🏀 🏈 ⚾ 🎾 🏐 🏉 🎱 🏓 🏸 🥅 🏒 🏏 ⛳ 🏹 🎣 🥊 🥋 🛹 ⛸️ 🎿 🏂 🏋️ 🤸 🚴 🏆 🥇 🥈 🥉 🏅 🎖️ 🎗️ 🎫 🎟️ 🎪 🎭 🎨 🎬 🎤 🎧 🎼 🎹 🥁 🎷 🎺 🎸 🎻 🎲 ♟️ 🎯 🎳 🎮 🕹️ 🧩 🎰 🎉 🎊 🎈 🎁 🎀 🎄 🎃 🎆 🎇 🧨".split(" ")),
    EmojiGrup("🚀", "Yerler", "🚗 🚕 🚙 🚌 🏎️ 🚓 🚑 🚒 🚚 🚜 🏍️ 🛵 🚲 🛴 🚨 🚔 ✈️ 🛫 🛬 🚀 🛸 🚁 ⛵ 🚤 🚢 ⚓ 🗺️ 🗽 🗼 🏰 🏯 🏟️ 🎡 🎢 🎠 ⛲ 🏖️ 🏝️ 🏜️ 🌋 ⛰️ 🏔️ 🏕️ 🏠 🏡 🏢 🏥 🏦 🏫 🏪 🕌 ⛪ 🕍 🌃 🌆 🌇 🌉 🌌 🇹🇷".split(" ")),
    EmojiGrup("💡", "Nesneler", "⌚ 📱 💻 ⌨️ 🖥️ 🖱️ 💾 💿 📷 📸 📹 🎥 📺 📻 🎙️ ⏰ ⌛ ⏳ 📡 🔋 🔌 💡 🔦 🕯️ 💸 💵 💰 💳 💎 ⚖️ 🔧 🔨 🛠️ ⛏️ 🔩 ⚙️ 🧲 💣 🔪 🗡️ ⚔️ 🛡️ ⚰️ 🔮 💊 💉 🧬 🦠 🧪 🌡️ 🧹 🧻 🛁 🔑 🗝️ 🚪 🛏️ 🧸 🖼️ 🛍️ 🛒 ✉️ 📦 📝 📁 📅 📌 📍 ✂️ 🖊️ ✏️ 🔍 🔒 🔓".split(" ")),
    EmojiGrup("✅", "Semboller", "✅ ☑️ ✔️ ❌ ❎ ➕ ➖ ➗ ✖️ ♾️ ❓ ❔ ❕ ❗ ⚠️ 🚫 ⛔ 📛 🔞 ♻️ 🔰 ⭕ 🛑 🆗 🆒 🆕 🆓 🆙 🆘 🔝 🔙 🔜 ▶️ ⏸️ ⏹️ ⏺️ ⏭️ ⏮️ 🔀 🔁 🔂 🔄 🔃 🎵 🎶 ➡️ ⬅️ ⬆️ ⬇️ ↗️ ↘️ ↙️ ↖️ 🔴 🟠 🟡 🟢 🔵 🟣 ⚫ ⚪ 🟥 🟧 🟨 🟩 🟦 🟪 ⬛ ⬜ 🔶 🔷 🔺 🔻 💠 🔘 🏁 🚩 🏳️ 🏴 🏳️‍🌈 0️⃣ 1️⃣ 2️⃣ 3️⃣ 4️⃣ 5️⃣ 6️⃣ 7️⃣ 8️⃣ 9️⃣ 🔟".split(" ")),
)
