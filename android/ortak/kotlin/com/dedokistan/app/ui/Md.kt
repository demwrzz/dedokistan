package com.dedokistan.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em

/**
 * Mesaj yazı biçimi (web sürümüyle aynı kurallar):
 * **kalın**, *italik*, _italik_, __altı çizili__, ~~üstü çizili~~, `kod`, ```kod bloğu```,
 * > alıntı, # başlık, - liste, ||spoiler||, bağlantılar ve @bahsetmeler.
 */
sealed class MdBlok {
    class Paragraf(val metin: AnnotatedString) : MdBlok()
    class Alinti(val metin: AnnotatedString) : MdBlok()
    class Kod(val metin: String) : MdBlok()
    class Baslik(val seviye: Int, val metin: AnnotatedString) : MdBlok()
    class Madde(val metin: AnnotatedString) : MdBlok()
}

val EtiketRenk = Color(0xFFFFC2AE)
val EtiketArka = Color(0x38FF6A3D)
private val SpoilerKapali = Color(0xFF34343C)
private val SpoilerAcik = Color(0x1AFFFFFF)
private val KOD = SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0xFF26262D), fontSize = .88.em)
private val URL_RE = Regex("""https?://[^\s<>"'`]+""")
private val SON_NOKTALAMA = Regex("""[.,:;!?)\]]+$""")
private val AD_RE = Regex("""[A-Za-z0-9_.çğıöşüÇĞİÖŞÜ]{2,20}""")
private val HERKES_ADLAR = setOf("herkes", "everyone")
private val ALINTI_RE = Regex("""^>\s(.*)$""")
private val BASLIK_RE = Regex("""^(#{1,3})\s+(.+)$""")
private val MADDE_RE = Regex("""^\s*[-*]\s+(.+)$""")
private val DIL_RE = Regex("""^[A-Za-z0-9+#-]{1,15}\n""")

/**
 * @param adlar mesajda gerçekten var olan hesapların adları (sunucu söyler); yalnızca bunlar bahsetme olarak boyanır.
 * @param acikSpoiler açılmış spoiler sıra numaraları.
 */
class MdCozucu(
    private val adlar: List<String>,
    private val acikSpoiler: Set<Int> = emptySet(),
    private val bahsetTik: ((String) -> Unit)? = null,
    private val spoilerTik: ((Int) -> Unit)? = null,
) {
    private var spoilerNo = 0

    fun cozumle(metin: String, sonEk: AnnotatedString? = null): List<MdBlok> {
        spoilerNo = 0
        val p = metin.replace("\uE000", "").replace("\uE001", "").split("```")
        fun kapali(i: Int) = i % 2 == 1 && i < p.size - 1   // kapanmış kod bloğu
        val out = mutableListOf<MdBlok>()
        for (i in p.indices) {
            if (kapali(i)) { out += MdBlok.Kod(p[i].replace(DIL_RE, "").trim('\n')); continue }
            var t = if (i % 2 == 1) "```" + p[i] else p[i]   // kapanmamış ``` düz yazı
            if (i > 0 && kapali(i - 1)) t = t.removePrefix("\n")
            if (kapali(i + 1)) t = t.removeSuffix("\n")
            if (t.isNotEmpty()) bloklar(t, out)
        }
        if (sonEk != null) {
            when (val son = out.lastOrNull()) {
                is MdBlok.Paragraf -> out[out.lastIndex] = MdBlok.Paragraf(son.metin + sonEk)
                is MdBlok.Madde -> out[out.lastIndex] = MdBlok.Madde(son.metin + sonEk)
                is MdBlok.Alinti -> out[out.lastIndex] = MdBlok.Alinti(son.metin + sonEk)
                else -> out += MdBlok.Paragraf(sonEk)
            }
        }
        return out
    }

    private fun bloklar(t: String, out: MutableList<MdBlok>) {
        val alinti = mutableListOf<String>()
        val paragraf = mutableListOf<String>()
        fun alintiBitir() { if (alinti.isNotEmpty()) { out += MdBlok.Alinti(satirlar(alinti)); alinti.clear() } }
        fun paragrafBitir() { if (paragraf.isNotEmpty()) { out += MdBlok.Paragraf(satirlar(paragraf)); paragraf.clear() } }
        for (l in t.split("\n")) {
            val q = ALINTI_RE.find(l)
            if (q != null || l == ">") { paragrafBitir(); alinti += q?.groupValues?.get(1) ?: ""; continue }
            alintiBitir()
            val h = BASLIK_RE.find(l)
            val m = if (h == null) MADDE_RE.find(l) else null
            when {
                h != null -> { paragrafBitir(); out += MdBlok.Baslik(h.groupValues[1].length, satir(h.groupValues[2])) }
                m != null -> { paragrafBitir(); out += MdBlok.Madde(satir(m.groupValues[1])) }
                else -> paragraf += l
            }
        }
        alintiBitir(); paragrafBitir()
    }

    private fun satirlar(l: List<String>) = buildAnnotatedString { l.forEachIndexed { i, x -> if (i > 0) append("\n"); ic(x, this, false) } }
    fun satir(s: String) = buildAnnotatedString { ic(s, this, false) }

    private fun harfMi(c: Char) = c.isLetterOrDigit()

    /** Tek satırlık yazıyı biçimleriyle ekler. [gizli]: açılmamış spoilerin içi (renk ve bağlantı yok). */
    private fun ic(s: String, b: AnnotatedString.Builder, gizli: Boolean) {
        val duz = StringBuilder()
        fun bosalt() { if (duz.isNotEmpty()) { b.append(if (gizli) gizle(duz.toString()) else duz.toString()); duz.clear() } }
        fun kapanis(isaret: String, bas: Int): Int {
            val j = s.indexOf(isaret, bas)
            return if (j > bas) j else -1
        }
        var i = 0
        while (i < s.length) {
            val c = s[i]
            // satır içi kod
            if (c == '`') {
                val j = s.indexOf('`', i + 1)
                if (j > i + 1) {
                    bosalt()
                    val kod = s.substring(i + 1, j)
                    if (gizli) b.append(gizle(kod)) else b.withStyle(KOD) { append(kod) }
                    i = j + 1; continue
                }
            }
            // bağlantı
            if (c == 'h' && (s.startsWith("http://", i) || s.startsWith("https://", i)) && (i == 0 || !harfMi(s[i - 1]))) {
                val m = URL_RE.find(s, i)
                if (m != null && m.range.first == i) {
                    var u = m.value
                    var kuyruk = ""
                    SON_NOKTALAMA.find(u)?.let { n -> if (!(n.value.startsWith(")") && u.contains("("))) { kuyruk = n.value; u = u.dropLast(kuyruk.length) } }
                    if (u.length > 8) {
                        bosalt()
                        if (gizli) b.append(gizle(u))
                        else b.withLink(LinkAnnotation.Url(u, TextLinkStyles(SpanStyle(color = Mavi)))) { append(u) }
                        duz.append(kuyruk)
                        i += m.value.length; continue
                    }
                }
            }
            // @bahsetme
            if (c == '@' && (i == 0 || !(harfMi(s[i - 1]) || s[i - 1] == '_' || s[i - 1] == '@'))) {
                val m = AD_RE.find(s, i + 1)
                if (m != null && m.range.first == i + 1) {
                    var ad = m.value
                    var gercek = bul(ad)
                    var kuyruk = ""
                    if (gercek == null && ad.endsWith(".")) {
                        val kisa = ad.trimEnd('.')
                        if (kisa.length >= 2) { gercek = bul(kisa); if (gercek != null) { kuyruk = ad.substring(kisa.length); ad = kisa } }
                    }
                    if (gercek != null) {
                        bosalt()
                        if (gizli) b.append(gizle("@$ad"))
                        else {
                            val herkes = gercek.lowercase() in HERKES_ADLAR
                            val stil = SpanStyle(color = EtiketRenk, background = EtiketArka, fontWeight = FontWeight.Medium)
                            val tik = bahsetTik
                            if (herkes || tik == null) b.withStyle(stil) { append("@$ad") }
                            else b.withLink(LinkAnnotation.Clickable("bahset:$gercek", TextLinkStyles(stil)) { tik(gercek) }) { append("@$ad") }
                        }
                        duz.append(kuyruk)
                        i += 1 + m.value.length; continue
                    }
                }
            }
            // ||spoiler||, **kalın**, __altı çizili__, ~~üstü çizili~~
            if (i + 1 < s.length) {
                val iki = s.substring(i, i + 2)
                if (iki == "||" || iki == "**" || iki == "__" || iki == "~~") {
                    val j = kapanis(iki, i + 2)
                    if (j > 0) {
                        bosalt()
                        val icerik = s.substring(i + 2, j)
                        when (iki) {
                            "||" -> spoiler(icerik, b, gizli)
                            "**" -> b.withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { ic(icerik, this, gizli) }
                            "__" -> b.withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { ic(icerik, this, gizli) }
                            else -> b.withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { ic(icerik, this, gizli) }
                        }
                        i = j + 2; continue
                    }
                }
            }
            // *italik* ve _italik_
            if ((c == '*' || c == '_') && i + 1 < s.length) {
                val once = if (i > 0) s[i - 1] else ' '
                val acilabilir = !harfMi(once) && once != c && !s[i + 1].isWhitespace() && s[i + 1] != c
                if (acilabilir) {
                    var j = i + 1
                    var bulunan = -1
                    while (j < s.length) {
                        val x = s[j]
                        if (x == c) {
                            val sonra = if (j + 1 < s.length) s[j + 1] else ' '
                            val ok = !s[j - 1].isWhitespace() && (if (c == '*') sonra != '*' else !(harfMi(sonra) || sonra == '_'))
                            if (ok && j > i + 1) bulunan = j
                            break
                        }
                        j++
                    }
                    if (bulunan > 0) {
                        bosalt()
                        b.withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { ic(s.substring(i + 1, bulunan), this, gizli) }
                        i = bulunan + 1; continue
                    }
                }
            }
            duz.append(c)
            i++
        }
        bosalt()
    }

    private fun bul(ad: String): String? {
        val k = ad.lowercase()
        if (k in HERKES_ADLAR) return ad
        return adlar.firstOrNull { it.lowercase() == k }
    }

    private fun spoiler(icerik: String, b: AnnotatedString.Builder, gizli: Boolean) {
        val no = spoilerNo++
        if (gizli) { ic(icerik, b, true); return }
        if (no in acikSpoiler) { b.withStyle(SpanStyle(background = SpoilerAcik)) { ic(icerik, this, false) }; return }
        val stil = SpanStyle(color = Color.Transparent, background = SpoilerKapali)
        val tik = spoilerTik
        if (tik == null) b.withStyle(stil) { ic(icerik, this, true) }
        else b.withLink(LinkAnnotation.Clickable("spoiler:$no", TextLinkStyles(stil)) { tik(no) }) { ic(icerik, this, true) }
    }

    /** Gizli yazıda emojiler renkli çizildiği için boşlukla değiştirilir. */
    private fun gizle(s: String): String {
        val o = StringBuilder()
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            i += Character.charCount(cp)
            when {
                cp == 0x200D || cp == 0xFE0F || cp in 0x1F3FB..0x1F3FF -> {}
                emojiMi(cp) -> o.append("\u2003")
                else -> o.appendCodePoint(cp)
            }
        }
        return o.toString()
    }
}

fun emojiMi(cp: Int) = cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2300..0x23FF || cp in 0x2B00..0x2BFF ||
    cp in 0x2190..0x21FF || cp in 0x2900..0x297F || cp in 0x25A0..0x25FF || cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299 ||
    cp == 0xA9 || cp == 0xAE || cp == 0x203C || cp == 0x2049 || cp == 0x2122 || cp == 0x2139

/** Yalnızca emojiden oluşan kısa mesajlar büyük gösterilir. */
fun jumboMu(metin: String): Boolean {
    if (metin.isBlank() || metin.length > 80) return false
    var adet = 0
    var oncekiBirlesik = false
    var tusBekliyor = false
    var i = 0
    while (i < metin.length) {
        val cp = metin.codePointAt(i)
        i += Character.charCount(cp)
        when {
            Character.isWhitespace(cp) -> {}
            cp == 0x200D -> { oncekiBirlesik = true; continue }
            cp == 0xFE0F || cp == 0xFE0E || cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F -> {}
            cp == 0x20E3 -> { if (!tusBekliyor) return false; tusBekliyor = false; adet++ }
            cp in '0'.code..'9'.code || cp == '#'.code || cp == '*'.code -> { if (tusBekliyor) return false; tusBekliyor = true }
            emojiMi(cp) -> if (!oncekiBirlesik) adet++
            else -> return false
        }
        oncekiBirlesik = false
    }
    return !tusBekliyor && adet in 1..27
}

/** Önizleme için biçimsiz metin (spoiler gizli kalır). */
fun duzMetin(s: String): String = s
    .replace(Regex("```[A-Za-z0-9+#-]*\n?"), "")
    .replace(Regex("""\|\|[\s\S]+?\|\|"""), "▒▒▒▒")
    .replace(Regex("""(?m)^>\s?|^#{1,3}\s+|^\s*[-*]\s+"""), "")
    .replace(Regex("""\*\*|__|~~|`"""), "")
    .replace(Regex("""(^|[^\p{L}\p{N}*])\*([^\s*](?:[^*\n]*[^\s*])?)\*"""), "$1$2")
    .replace(Regex("""\s+"""), " ").trim()

// yalnızca bilinen görsel sitelerinden önizleme (rastgele sunuculara IP adresin gitmesin)
private val RESIM_SITE = Regex("""^(cdn\.discordapp\.com|media\.discordapp\.net|i\.imgur\.com|media\.tenor\.com|media\d?\.giphy\.com|i\.giphy\.com|i\.redd\.it|pbs\.twimg\.com|upload\.wikimedia\.org|images\.unsplash\.com)$""")
private val RESIM_UZANTI = Regex("""\.(png|jpe?g|gif|webp)$""", RegexOption.IGNORE_CASE)

fun resimAdresleri(metin: String): List<String> {
    val l = mutableListOf<String>()
    for (m in URL_RE.findAll(metin)) {
        val u = m.value.replace(SON_NOKTALAMA, "")
        val uri = runCatching { java.net.URI(u) }.getOrNull() ?: continue
        if (uri.scheme == "https" && RESIM_SITE.matches(uri.host ?: "") && RESIM_UZANTI.containsMatchIn(uri.path ?: "") && u !in l) l += u
        if (l.size >= 4) break
    }
    return l
}
