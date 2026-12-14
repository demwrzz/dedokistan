package com.dedokistan.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.Api
import com.dedokistan.app.Platform
import kotlin.math.*
import kotlin.random.Random

// ============================================================================
//  Stres Kuklası: sabit adımlı Verlet fizikli, anatomik organları olan bir ragdoll.
//  Düşünce gerçekten yığılır, sakinleşince kendisi kalkar. Karın kesiği animasyonla
//  açılır, organlar ve bağırsaklar damarlarıyla dışarı çekilebilir. Kukla konuşur.
//  Erkek/kadın seçilebilir. +18 uyarısı ve kansız mod var.
// ============================================================================

private class Nokta(var x: Float, var y: Float, val r: Float) {
    var ox = x; var oy = y
    var tutulu = false
}

private class Cubuk(var a: Nokta, var b: Nokta, val boy: Float, val sert: Float = 1f, val grup: String? = null) { var kopuk = false; var ayrik = false; var capa = false }
private class Kas(val a: Nokta, val b: Nokta, val boy: Float, val sert: Float, val enAz: Boolean, val kafaya: Boolean, val bag: List<Cubuk>)
private class UzuvYara(val t: Float, val m: Float) { var ac = 0f; var l = 0f }
private class Kemik(val c: Cubuk, val w: Float, val ad: String, val deri: Boolean) {
    var yanik = 0f; var testere = 0f; var vurus = 0; var kesik = 0; var kok: Nokta? = null
    val yara = mutableListOf<UzuvYara>()
}

// tür: 0 kan, 1 duman, 2 kıvılcım, 3 ateş, 4 kovan, 5 parıltı (kansız)
private class Parca(var x: Float, var y: Float, var vx: Float, var vy: Float, var omur: Float, val boy: Float, val tur: Int) { val omur0 = omur }
// tür: 0 zemin gölü, 1 duvar lekesi, 2 is
private class Leke(val x: Float, val y: Float, var r: Float, var hedef: Float, val tur: Int, val kansiz: Boolean = false)
// tür: 0 kurşun, 1 morluk, 2 kesik, 3 bıçak deliği
private class Iz(val u: Float, val v: Float, val tur: Int, val aci: Float, val boy: Float, val m: Float = 0f) { var l = 0f }
private class Akinti(val u: Float, val v: Float, val m: Float, val hz: Float) { var l = 0f }
private class Yara(val testere: Boolean) { val pts = ArrayList<Offset>(); var ac = 0f; val ak = ArrayList<Akinti>() }
private class Kesi(var x: Float, var y: Float, var a: Float, var L: Float)
private class Bag(val u: Float, val v: Float, val boy: Float) { var ger = 0f; var ax = 0f; var ay = 0f }
private class Capa(val p: Nokta, val u: Float, val v: Float)
private class Soz(val m: String, val sure: Float, val onc: Int) { var t = 0f }

private enum class OT { Beyin, Goz, Tiroid, Kalp, Akciger, Karaciger, Mide, Pankreas, Bobrek, Mesane, Kemik, Dis, Ince, Kalin }

private class Organ(val tur: OT, val pts: List<Nokta>, val zincir: List<Cubuk>, val boy: Float, var aci: Float, val ayna: Boolean) { var atis = 0f; var bag: Bag? = null }
private class IcOrgan(val tur: OT, val u: Float, val v: Float, val ayna: Boolean = false)
private class Bomba(val x: Float, var y: Float, var sure: Float) { var vy = 0f }
// tür: 0 kesik izi, 1 balyoz, 2 mermi izi, 3 şok halkası, 4 yazı, 5 namlu alevi, 6 saplanan bıçak
private class Efekt(val tur: Int, val x: Float, val y: Float, val x2: Float, val y2: Float, val omur0: Float, val metin: String = "", val renk: Color = Color.White) { var omur = omur0 }

private enum class Ifade { Normal, Korku, Aci, Sersem, Ofke, Sok, Olu, Bitkin }

enum class Alet(val emoji: String, val ad: String, val ipucu: String) {
    El("✋", "Tut", "Sürükle, fırlat. Açık karından organ çek"),
    Bicak("🔪", "Bıçak", "Kaydır: kes, dokun: sapla"),
    Testere("🪚", "Testere", "Basılı tut ve gezdir: biç"),
    Balyoz("🔨", "Balyoz", "Dokun: ez, kır"),
    Tabanca("🔫", "Tabanca", "Dokun: ateş et"),
    Bomba("💣", "Bomba", "Dokun: bomba bırak"),
    Alev("🔥", "Alev", "Basılı tut: yak"),
    Sok("⚡", "Şok", "Basılı tut: elektrik ver"),
}

private val ORGAN_ADI = mapOf(
    OT.Beyin to "BEYİN", OT.Goz to "GÖZ", OT.Tiroid to "TİROİD", OT.Kalp to "KALP", OT.Akciger to "AKCİĞER", OT.Karaciger to "KARACİĞER",
    OT.Mide to "MİDE", OT.Pankreas to "PANKREAS", OT.Bobrek to "BÖBREK", OT.Mesane to "MESANE", OT.Ince to "İNCE BAĞIRSAK", OT.Kalin to "KALIN BAĞIRSAK",
)
private val IYELIK = mapOf(
    OT.Kalp to "kalbim", OT.Akciger to "akciğerim", OT.Karaciger to "karaciğerim", OT.Mide to "midem", OT.Pankreas to "pankreasım",
    OT.Bobrek to "böbreğim", OT.Mesane to "mesanem", OT.Ince to "bağırsaklarım", OT.Kalin to "bağırsaklarım",
)
private val SOZ = mapOf(
    "selam" to listOf("Merhaba! Ben senin stres kuklanım.", "Hadi, içini dök bakalım.", "Bugün kime sinirlendin?"),
    "tokat" to listOf("Ay!", "Bu da neydi?!", "Tamam, anladım!", "Yüzüme değil!", "Hey! Ayıp oluyor!"),
    "ofke" to listOf("YETER ARTIK!", "Bir daha vurursan görürsün!", "Sinirlendim ama!"),
    "tut" to listOf("Bırak beni!", "İndir beni yere!", "Nereye götürüyorsun?!", "Başım dönüyor!"),
    "firlat" to listOf("Aaaaaaa!", "Uçuyorum!", "Yerçekimi beni seviyor..."),
    "bicak" to listOf("Ahh! O keskin!", "Kesme beni!", "Bu iz kalır ama!", "Sargı bezi lazım!", "Ay ay ay!"),
    "sapla" to listOf("Ahhh!", "Bıçağı çıkar!", "Bu çok acıttı!"),
    "karin" to listOf("Bu... benim içim mi?!", "Lütfen kapat şunu!", "Organlarım üşüyor!", "Orası açık kalmamalı!"),
    "organ" to listOf("{O}! Bırak onu!", "Hey, o benim {o}!", "{O} lazım bana!", "Geri koy onu!"),
    "organKop" to listOf("{O} gitti!", "{O}... geri dikebilir misin?", "Şimdi {o} olmadan ne yapacağım?!"),
    "bagirsak" to listOf("Bağırsaklarım dışarıda!", "Onlar içeride kalmalıydı!", "Toplayın şunları!"),
    "kolKop" to listOf("Kolum! KOLUM!", "Kolum nereye gitti?!", "Bir şey eksik gibi..."),
    "bacakKop" to listOf("Bacağım! Nasıl yürüyeceğim?!", "Bacağım gitti!", "Ayağa kalkamıyorum!"),
    "balyoz" to listOf("Of kafam...", "Yıldızlar görüyorum...", "Kulaklarım çınlıyor."),
    "ates" to listOf("Vuruldum!", "Bu çok acıttı!", "Çelik yelek giymeliydim!"),
    "bomba" to listOf("O ne? Bomba mı?!", "Hayır hayır hayır!", "Kaçmam lazım!"),
    "alev" to listOf("Yanıyorum!", "Sıcak! Sıcak!", "Su! Su getirin!"),
    "sok" to listOf("Bzzzzzt!", "Elektriiiik!", "Saçlarım diken diken!"),
    "testere" to listOf("Testere mi?! Ciddi misin?!", "Dur! Konuşalım!", "O sesi hiç sevmedim!"),
    "bitkin" to listOf("Başım dönüyor...", "Çok kan kaybettim...", "Gözlerim kararıyor..."),
    "bos" to listOf("Sıkıldım...", "Hadi, bir şey yap.", "Stresin geçti mi?", "Bugün nasıl geçti?", "Beni unuttun mu?", "Burada öylece duruyorum..."),
    "kalk" to listOf("Hâlâ ayaktayım!", "Bu kadar mı?", "Pes etmem!", "Daha güçlü vur!"),
    "dus" to listOf("Ahh, yere düştüm!", "Of, belim...", "Kalkmama yardım et!"),
    "olum" to listOf("Ahh... son sözüm...", "Veda vakti...", "Işığı görüyorum..."),
    "kask" to listOf("Ha! Kaskım var!", "Tınnn! Hiçbir şey olmadı!", "Kask işe yarıyor!", "Kafama işlemez!"),
    "kaskGitti" to listOf("Kaskım! Kaskım uçtu!", "Hayır! Kaskım gitti!", "Şimdi korumasızım!"),
    "zirh" to listOf("Zırhım var, işlemez!", "Hah! Çelik yelek!", "Gıdıklıyor sadece!", "Boşuna uğraşma!"),
    "zirhGitti" to listOf("Zırhım parçalandı!", "Yeleğim gitti!", "Bu kadar sağlam değilmiş!"),
)
private const val ADIM = 1f / 120f

private fun yumusak(t: Float) = t * t * (3 - 2 * t)

private class KuklaOyun(val g: Float, val h: Float, val kadin: Boolean, var gor: Gorunum = Gorunum()) {
    val s = min(g / 380f, h / 590f)
    val zemin = h - 24 * s
    val noktalar = mutableListOf<Nokta>()
    val cubuklar = mutableListOf<Cubuk>()
    val kemikler = mutableListOf<Kemik>()
    val kaslar = mutableListOf<Kas>()
    val parcalar = ArrayList<Parca>()
    var lekeler = ArrayList<Leke>()
    val organlar = mutableListOf<Organ>()
    val icOrganlar = mutableListOf<IcOrgan>()
    val bombalar = mutableListOf<Bomba>()
    val govdeIz = mutableListOf<Iz>()
    val kafaIz = mutableListOf<Iz>()
    val yaralar = mutableListOf<Yara>()
    val efektler = mutableListOf<Efekt>()
    val capalar = mutableListOf<Capa>()
    val kanayan = HashMap<Nokta, Float>()
    val segirme = HashMap<Nokta, Float>()
    var kansiz = false
    var sesli: ((String, Boolean) -> Unit)? = null
    var olay: ((String) -> Unit)? = null
    var foto: ImageBitmap? = null
    var selamMetni: String? = null; var korkuSure = 0f
    var kaskCan = 0f; var zirhCan = 0f
    val kaskIz = ArrayList<Offset>(); val zirhIz = ArrayList<Offset>(); val ucanlar = ArrayList<Ucan>()
    private var yanikDedi = false
    var govdeHasar = 0f; var kafaHasar = 0f
    var govdeYanik = 0f; var kafaYanik = 0f
    var kanKaybi = 0f
    var kafaYok = false; var olu = false
    var aciSure = 0f; var sersemGoster = 0f; var ofke = 0f
    var tokatlar = 0; var tokatSure = 0f
    var sarsinti = 0f; var flas = 0f; var flasX = 0f; var flasY = 0f
    var yavas = 0f
    var puan = 0; var kombo = 0; var komboSure = 0f
    var zaman = 0f; private var birikim = 0f
    var sokToplam = 0f
    var isaretX = g / 2; var isaretY = h / 2
    var testereP: Offset? = null; var testereAci = 0f
    var alevP: Offset? = null
    var sokP: Offset? = null; var sokHedef: Nokta? = null
    // 0 ayakta, 1 yerde, 2 kalkıyor
    var durum = 0; private var yerdeSure = 0f; private var kalkSure = 0f; private var kalkX = 0f; var denge = 1f
    var tut: Nokta? = null; private var tutHedef: Offset? = null; private var tutSure = 0f
    private var aktifYara: Yara? = null; private val bicakKemik = HashSet<Kemik>()
    var kesi: Kesi? = null; var acik = 0f; private var acikHedef = 0f
    private var karinDedi = false; private var bitkinDedi = false; private var nefesYok = 0f
    var soz: Soz? = null; private val sozSon = HashMap<String, Float>(); private var bosSure = -6f; private var selamVerdi = false
    private val rnd = Random(System.nanoTime())

    lateinit var kafa: Nokta; lateinit var boyun: Nokta; lateinit var orta: Nokta; lateinit var kalca: Nokta
    lateinit var solOmuz: Nokta; lateinit var sagOmuz: Nokta; lateinit var solKalca: Nokta; lateinit var sagKalca: Nokta
    lateinit var solAyak: Nokta; lateinit var sagAyak: Nokta
    private var govdeN = listOf<Nokta>(); private var govdeR = listOf<Offset>()
    private var kolHedef = listOf<Triple<Nokta, Offset, String>>()
    val kafaR = 30 * s

    init { kur() }

    fun kur() {
        noktalar.clear(); cubuklar.clear(); kemikler.clear(); kaslar.clear(); organlar.clear(); bombalar.clear(); efektler.clear()
        govdeIz.clear(); kafaIz.clear(); yaralar.clear(); kanayan.clear(); segirme.clear(); parcalar.clear(); capalar.clear()
        govdeHasar = 0f; kafaHasar = 0f; govdeYanik = 0f; kafaYanik = 0f; kanKaybi = 0f
        kafaYok = false; olu = false; sokToplam = 0f
        aciSure = 0f; sersemGoster = 0f; ofke = 0f; kombo = 0; zaman = 0f; birikim = 0f
        durum = 0; yerdeSure = 0f; kalkSure = 0f; denge = 1f; tut = null; tutHedef = null; aktifYara = null
        kesi = null; acik = 0f; acikHedef = 0f; karinDedi = false; bitkinDedi = false; nefesYok = 0f
        soz = null; sozSon.clear(); bosSure = -6f; selamVerdi = false
        testereP = null; alevP = null; sokP = null; sokHedef = null
        kaskCan = if (gor.kask) 100f else 0f; zirhCan = if (gor.zirh) 150f else 0f
        kaskIz.clear(); zirhIz.clear(); ucanlar.clear(); yanikDedi = false; korkuSure = 0f
        icOrganlar.clear()
        icOrganlar += listOf(
            IcOrgan(OT.Akciger, -18f, 30f, true), IcOrgan(OT.Akciger, 18f, 30f), IcOrgan(OT.Kalp, 5f, 22f),
            IcOrgan(OT.Karaciger, -11f, 6f), IcOrgan(OT.Mide, 15f, 5f), IcOrgan(OT.Pankreas, 3f, -4f),
            IcOrgan(OT.Bobrek, -20f, -10f, true), IcOrgan(OT.Bobrek, 20f, -10f), IcOrgan(OT.Mesane, 0f, -50f),
            IcOrgan(OT.Ince, 0f, -30f), IcOrgan(OT.Kalin, 0f, -27f),
        )
        val cx = g / 2
        val om = if (kadin) 33f else 38f; val kx = if (kadin) 23f else 20f; val ki = if (kadin) .88f else 1f
        fun n(x: Float, y: Float, r: Float = 9f) = Nokta(cx + x * s, zemin + y * s, r * s).also { noktalar += it }
        fun c(a: Nokta, b: Nokta, sert: Float = 1f, grup: String? = null) = Cubuk(a, b, hypot(a.x - b.x, a.y - b.y), sert, grup).also { cubuklar += it }
        kafa = n(0f, -330f, 30f); boyun = n(0f, -293f)
        solOmuz = n(-om, -284f); sagOmuz = n(om, -284f)
        orta = n(0f, -232f, 14f); kalca = n(0f, -176f, 12f)
        solKalca = n(-kx, -170f); sagKalca = n(kx, -170f)
        val solDirsek = n(-om - 12, -222f); val solEl = n(-om - 16, -162f, 8f)
        val sagDirsek = n(om + 12, -222f); val sagEl = n(om + 16, -162f, 8f)
        val solDiz = n(-24f, -94f); solAyak = n(-26f, -10f, 10f)
        val sagDiz = n(24f, -94f); sagAyak = n(26f, -10f, 10f)
        val boyunC = c(kafa, boyun, 1f, "boyun")
        c(kafa, solOmuz, .35f, "boyun"); c(kafa, sagOmuz, .35f, "boyun")
        c(boyun, solOmuz); c(boyun, sagOmuz); c(solOmuz, sagOmuz); c(solOmuz, orta); c(sagOmuz, orta)
        c(boyun, orta); c(orta, kalca); c(kalca, solKalca); c(kalca, sagKalca); c(solKalca, sagKalca)
        c(solKalca, orta); c(sagKalca, orta); c(solOmuz, kalca, .6f); c(sagOmuz, kalca, .6f)
        c(solOmuz, sagKalca, .5f); c(sagOmuz, solKalca, .5f)
        kemikler += Kemik(boyunC, 20 * s * ki, "boyun", true)
        kemikler += Kemik(c(solOmuz, solDirsek, 1f, "solOmuz"), 18 * s * ki, "solUstKol", true)
        kemikler += Kemik(c(solDirsek, solEl, 1f, "solDirsek"), 14 * s * ki, "solOnKol", true)
        kemikler += Kemik(c(sagOmuz, sagDirsek, 1f, "sagOmuz"), 18 * s * ki, "sagUstKol", true)
        kemikler += Kemik(c(sagDirsek, sagEl, 1f, "sagDirsek"), 14 * s * ki, "sagOnKol", true)
        kemikler += Kemik(c(solKalca, solDiz, 1f, "solKalca"), 24 * s * ki, "solUyluk", false)
        kemikler += Kemik(c(solDiz, solAyak, 1f, "solDiz"), 19 * s * ki, "solBaldir", false)
        kemikler += Kemik(c(sagKalca, sagDiz, 1f, "sagKalca"), 24 * s * ki, "sagUyluk", false)
        kemikler += Kemik(c(sagDiz, sagAyak, 1f, "sagDiz"), 19 * s * ki, "sagBaldir", false)
        fun kc(ad: String) = kemikler.first { it.ad == ad }.c
        fun kas(a: Nokta, b: Nokta, sert: Float, oran: Float, vararg bag: String) =
            kaslar.add(Kas(a, b, hypot(a.x - b.x, a.y - b.y) * (if (oran > 0) oran else 1f), sert, oran > 0, a === kafa || b === kafa, bag.map { kc(it) }))
        kas(solKalca, solAyak, .06f, 0f, "solUyluk", "solBaldir"); kas(sagKalca, sagAyak, .06f, 0f, "sagUyluk", "sagBaldir")
        kas(orta, solDiz, .03f, 0f, "solUyluk"); kas(orta, sagDiz, .03f, 0f, "sagUyluk"); kas(solDiz, sagDiz, .02f, 0f, "solUyluk", "sagUyluk")
        kas(solOmuz, solEl, .03f, 0f, "solUstKol", "solOnKol"); kas(sagOmuz, sagEl, .03f, 0f, "sagUstKol", "sagOnKol"); kas(kafa, orta, .05f, 0f, "boyun")
        // eklem sınırları: uzuv kendi üstüne katlanmaz, kafa gövdeye gömülmez
        kas(solOmuz, solEl, .5f, .52f, "solUstKol", "solOnKol"); kas(sagOmuz, sagEl, .5f, .52f, "sagUstKol", "sagOnKol")
        kas(solKalca, solAyak, .5f, .62f, "solUyluk", "solBaldir"); kas(sagKalca, sagAyak, .5f, .62f, "sagUyluk", "sagBaldir")
        kas(kafa, orta, .6f, .88f, "boyun"); kas(kafa, solOmuz, .5f, .85f, "boyun"); kas(kafa, sagOmuz, .5f, .85f, "boyun")
        kas(solDiz, sagDiz, .3f, .35f, "solUyluk", "sagUyluk"); kas(solAyak, sagAyak, .3f, .25f, "solBaldir", "sagBaldir")
        // gövde katı bir şekil gibi davranır, ters dönmez
        govdeN = listOf(boyun, solOmuz, sagOmuz, orta, kalca, solKalca, sagKalca)
        val mx0 = govdeN.sumOf { it.x.toDouble() }.toFloat() / 7; val my0 = govdeN.sumOf { it.y.toDouble() }.toFloat() / 7
        govdeR = govdeN.map { Offset(it.x - mx0, it.y - my0) }
        val my = (boyun.y + kalca.y) / 2
        kolHedef = listOf(solDirsek to "solOmuz", solEl to "solDirsek", sagDirsek to "sagOmuz", sagEl to "sagDirsek")
            .map { (p, gr) -> Triple(p, Offset((p.x - cx) / s, -(p.y - my) / s), gr) }
    }

    fun kemik(ad: String) = kemikler.first { it.ad == ad }

    // ------------------------------------------------------------------ gövde koordinatları (u: sağ, v: yukarı)
    fun eksen(): FloatArray {
        val ux = boyun.x - kalca.x; val uy = boyun.y - kalca.y; val l = max(hypot(ux, uy), 1f)
        return floatArrayOf(ux / l, uy / l, -uy / l, ux / l, (boyun.x + kalca.x) / 2, (boyun.y + kalca.y) / 2)
    }
    fun gD(u: Float, v: Float): Offset { val e = eksen(); return Offset(e[4] + e[2] * u * s + e[0] * v * s, e[5] + e[3] * u * s + e[1] * v * s) }
    fun gY(x: Float, y: Float): Offset { val e = eksen(); val dx = x - e[4]; val dy = y - e[5]; return Offset((dx * e[2] + dy * e[3]) / s, (dx * e[0] + dy * e[1]) / s) }
    fun govdeIc(x: Float, y: Float): Boolean { val l = gY(x, y); return abs(l.x) < 40 && abs(l.y) < 60 }
    fun kafaIc(x: Float, y: Float) = !kafaYok && hypot(x - kafa.x, y - kafa.y) < kafaR * 1.15f
    fun nabiz() = if (olu) 0f else max(0f, sin(zaman * 7.5f)).pow(3)
    private fun bacakVar() = cubuklar.none { (it.kopuk || it.ayrik) && it.grup in BACAK }
    private fun tum(): List<Nokta> { val l = ArrayList<Nokta>(noktalar); for (o in organlar) l.addAll(o.pts); return l }

    /** Açık karın deliğinin içinde mi (gövde yerel çizim koordinatı: x = u, y = -v). */
    fun delikte(x: Float, y: Float, pay: Float = 1.25f): Boolean {
        val k = kesi ?: return false
        if (acik < .05f) return false
        val l = gY(x, y); val dx = l.x - k.x; val dy = -l.y - k.y; val ca = cos(k.a); val sa = sin(k.a)
        val p = dx * ca + dy * sa; val q = -dx * sa + dy * ca; val wd = max(5f, 30 * acik)
        return (p / (k.L / 2)).pow(2) + (q / wd).pow(2) < pay
    }

    // ------------------------------------------------------------------ konuşma
    fun konus(kat: String, onc: Int = 0, organ: OT? = null) {
        if (kafaYok || (olu && kat != "olum")) return
        val z = soz
        if (z != null && z.t < z.sure && z.onc > onc) return
        if (zaman - (sozSon[kat] ?: -99f) < (if (onc >= 2) .5f else 2.5f)) return
        val liste = SOZ[kat] ?: return
        var m = liste[rnd.nextInt(liste.size)]
        if (organ != null) {
            val iy = IYELIK[organ] ?: "organım"
            m = m.replace("{o}", iy).replace("{O}", iy.replaceFirstChar { it.uppercase() })
        }
        sozSon[kat] = zaman; soz = Soz(m, 1.4f + m.length * .06f, onc); bosSure = 0f
        sesli?.invoke(m, kadin)
    }

    fun soyle(m: String, onc: Int = 1) {
        if (kafaYok || olu) return
        soz = Soz(m, 1.6f + m.length * .06f, onc); bosSure = 0f
        sesli?.invoke(m, kadin)
    }

    var olumsuz = false

    fun oldur(metin: String? = null) {
        if (olu || olumsuz) return
        konus("olum", 3); olu = true; durum = 1; olay?.invoke("olum")
        if (metin != null) { val p = if (kafaYok) boyun else kafa; yazi(p.x, p.y - 40 * s, metin, Color(0xFFFF4D4D)) }
    }

    fun dus() { durum = 1; yerdeSure = 0f }

    // ------------------------------------------------------------------ güncelleme
    fun guncelle(dt1: Float) {
        val dt0 = if (yavas > 0) dt1 * .3f else dt1
        yavas = max(0f, yavas - dt1)
        zaman += dt0
        durumGuncelle(dt0)
        birikim = min(birikim + dt0, ADIM * 5)
        while (birikim >= ADIM) { adim(); birikim -= ADIM }
        surekli(dt0)
        for (u in ucanlar) {
            u.vy += 1400 * s * dt0; u.x += u.vx * dt0; u.y += u.vy * dt0; u.a += u.va * dt0; u.omur -= dt0
            val yerY = zemin - 8 * s
            if (u.y > yerY) { u.y = yerY; u.vy = -u.vy * .35f; u.vx *= .7f; u.va *= .6f }
            if (u.x < 0 || u.x > g) { u.vx = -u.vx * .5f; u.x = u.x.coerceIn(0f, g) }
        }
        ucanlar.removeAll { it.omur <= 0 }
        val it = parcalar.iterator()
        while (it.hasNext()) {
            val p = it.next()
            val yercekimi = when (p.tur) { 1 -> -220f; 3 -> -380f; 2 -> 900f; else -> 1400f }
            p.vy += yercekimi * s * dt0; p.x += p.vx * dt0; p.y += p.vy * dt0; p.omur -= dt0
            if (p.tur == 1 || p.tur == 3) p.vx *= .97f
            var carpti = false
            if (p.y > zemin) { p.y = zemin; carpti = true }
            if (p.x < 0) { p.x = 0f; carpti = true }
            if (p.x > g) { p.x = g; carpti = true }
            if (carpti && p.tur == 0) { lekeEkle(p.x, p.y, p.boy); it.remove() }
            else if (carpti && p.tur == 4) { p.vy = -p.vy * .4f; p.vx *= .6f; p.y = zemin - 1; if (p.omur <= 0) it.remove() }
            else if (p.omur <= 0 || carpti) it.remove()
        }
        for (l in lekeler) if (l.r < l.hedef) l.r += (l.hedef - l.r) * min(1f, dt0 * 1.5f)
        val kit = kanayan.entries.iterator()
        while (kit.hasNext()) {
            val e = kit.next(); val p = e.key
            e.setValue(e.value - dt0 * (if (olu) 1.6f else 1f))
            if (e.value <= 0) { kit.remove(); continue }
            val kv = min(1f, e.value / 2f)
            val fiskir = if (olu) .15f else .3f + .7f * nabiz()
            if (rnd.nextFloat() < (.25f + kv * .6f) * (.4f + fiskir)) {
                val dx = p.x - orta.x; val dy = p.y - orta.y; val l = max(hypot(dx, dy), 1f)
                val hiz = (80 + 380 * kv * fiskir) * s
                kan(p.x, p.y, dx / l * hiz, dy / l * hiz - 120 * s * fiskir, 1, 1.6f)
                kanKaybi = min(if (olumsuz) .6f else 1f, kanKaybi + .0011f)
            }
        }
        if (kanKaybi >= 1f) oldur("KAN KAYBI")
        // yaralar yavaşça açılır, kan sızar ve aşağı akar
        for (y in yaralar) { y.ac += (1 - y.ac) * min(1f, dt0 * 2.2f); for (d in y.ak) d.l = min(d.m, d.l + d.hz * dt0) }
        for (iz in govdeIz) if (iz.m > 0) iz.l = min(iz.m, iz.l + 9 * dt0)
        for (k in kemikler) for (w in k.yara) { w.ac += (1 - w.ac) * min(1f, dt0 * 2.2f); w.l = min(w.m, w.l + 10 * dt0) }
        if (!kansiz && !olu && yaralar.isNotEmpty() && rnd.nextFloat() < .05f * min(5, yaralar.size)) {
            val y = yaralar[rnd.nextInt(yaralar.size)]
            if (y.pts.isNotEmpty()) { val p = y.pts[rnd.nextInt(y.pts.size)]; val w = gD(p.x, p.y); kan(w.x, w.y, 0f, 30 * s, 1, .9f); kanKaybi = min(if (olumsuz) .6f else 1f, kanKaybi + .0004f) }
        }
        // karın kesiği animasyonla açılır
        val onceki = acik
        acik += (acikHedef - acik) * min(1f, dt0 * .9f)
        if (acik > .3f && onceki <= .3f && !karinDedi) { karinDedi = true; konus("karin", 2) }
        val k = kesi
        if (k != null && acik > .05f && acik < acikHedef - .02f && !kansiz && rnd.nextFloat() < .5f) {
            val t = rnd.nextFloat() * 6.28f; val px = cos(t) * k.L / 2; val py = sin(t) * 30 * acik
            val lx = k.x + px * cos(k.a) - py * sin(k.a); val ly = k.y + px * sin(k.a) + py * cos(k.a)
            val w = gD(lx, -ly); kan(w.x, w.y, 0f, 20 * s, 1, 1.2f)
        }
        val sit = segirme.entries.iterator()
        while (sit.hasNext()) {
            val e = sit.next(); e.setValue(e.value - dt0)
            if (e.value <= 0) { sit.remove(); continue }
            val p = e.key
            if (!p.tutulu && rnd.nextFloat() < .1f) { p.ox = p.x - (rnd.nextFloat() - .5f) * 4 * s; p.oy = p.y + rnd.nextFloat() * 3 * s }
        }
        for (o in organlar) {
            val p = o.pts[0]; val yerde = p.y >= zemin - p.r - 1
            o.aci += (p.x - p.ox) / max(o.boy * .8f, 1f) * 57f * (if (yerde) 1f else .25f)
            if (o.atis > 0) { o.atis -= dt0; if (o.tur == OT.Kalp && !p.tutulu && sin(zaman * 7.5f) > .97f && rnd.nextFloat() < .3f) p.oy = p.y + 2 * s }
        }
        val bit = bombalar.iterator()
        val patlayan = mutableListOf<Bomba>()
        while (bit.hasNext()) {
            val b = bit.next()
            b.vy += 1400 * s * dt0; b.y += b.vy * dt0
            if (b.y > zemin - 14 * s) { b.y = zemin - 14 * s; b.vy = -b.vy * .3f }
            b.sure -= dt0
            if (rnd.nextFloat() < .5f && parcalar.size < 1000) parcalar += Parca(b.x + 12 * s, b.y - 21 * s, (rnd.nextFloat() - .5f) * 80 * s, -rnd.nextFloat() * 120 * s, .3f, 1.6f * s, 2)
            if (b.sure <= 0) { bit.remove(); patlayan += b }
        }
        for (b in patlayan) patlat(b.x, b.y)
        val eit = efektler.iterator()
        while (eit.hasNext()) { val e = eit.next(); e.omur -= dt1; if (e.omur <= 0) eit.remove() }
        soz?.let { it.t += dt1; if (it.t > it.sure) soz = null }
        aciSure = max(0f, aciSure - dt0); sersemGoster = max(0f, sersemGoster - dt0)
        ofke = max(0f, ofke - dt0); tokatSure = max(0f, tokatSure - dt0); if (tokatSure <= 0) tokatlar = 0
        komboSure = max(0f, komboSure - dt0); if (komboSure <= 0) kombo = 0
        sarsinti = max(0f, sarsinti - dt1 * 3); flas = max(0f, flas - dt1 * 3)
        if (sokP == null) sokToplam = max(0f, sokToplam - dt0 * .05f)
        if (!olu && icOrganlar.none { it.tur == OT.Akciger } && organlar.none { it.tur == OT.Akciger && it.bag != null }) { nefesYok += dt0; if (nefesYok > 2.5f) oldur("NEFESSİZ KALDI") }
        val tp = tut
        if (tp != null && tp in noktalar) { tutSure += dt1; if (tutSure > .35f && tutSure - dt1 <= .35f) konus("tut", 1) }
        if (!selamVerdi && zaman > .8f) {
            selamVerdi = true
            val sm = selamMetni
            if (sm != null) { selamMetni = null; soyle(sm, 1); if (sm.startsWith("Yine") || sm.startsWith("Ah hayır") || sm.startsWith("Sen mi")) korkuSure = 2.6f } else konus("selam")
        }
        korkuSure = max(0f, korkuSure - dt0)
        if (!yanikDedi && (govdeYanik > .5f || kafaYanik > .5f)) { yanikDedi = true; olay?.invoke("yanik") }
        if (!bitkinDedi && kanKaybi > .45f) { bitkinDedi = true; konus("bitkin", 1) }
        bosSure += dt0
        if (bosSure > 11 && durum == 0 && !olu) { konus("bos"); bosSure = -rnd.nextFloat() * 6 }
    }

    // ayakta (0), yerde (1), kalkıyor (2). Düşünce gerçekten yığılır, sakinleşince yavaşça kalkar.
    private fun durumGuncelle(dt: Float) {
        val dik = -eksen()[1]
        val engel = olu || kafaYok || !bacakVar() || noktalar.any { it.tutulu } || (sokP != null && sokHedef != null) || kanKaybi > .62f
        if (durum != 1 && (engel || (durum == 0 && dik < .7f))) {
            if (durum == 0 && !engel) konus("dus")
            durum = 1; yerdeSure = 0f
        } else if (durum == 1) {
            var ke = 0f; for (p in noktalar) ke += hypot(p.x - p.ox, p.y - p.oy); ke /= noktalar.size
            if (!engel && ke < .5f * s) yerdeSure += dt else yerdeSure = max(0f, yerdeSure - dt)
            if (yerdeSure > 2f) { durum = 2; kalkSure = 0f; kalkX = kalca.x.coerceIn(60 * s, g - 60 * s) }
        } else if (durum == 2) {
            kalkSure += dt
            if (kalkSure > 1.4f && dik > .96f) { durum = 0; konus("kalk") }
            else if (kalkSure > 4.5f) { durum = 1; yerdeSure = 0f }
        }
        denge = when (durum) { 0 -> 1f; 2 -> yumusak(min(1f, kalkSure / 1.4f)); else -> 0f }
    }

    private fun lekeEkle(x: Float, y: Float, boy: Float) {
        if (y >= zemin - 1) {
            val l = lekeler.firstOrNull { it.tur == 0 && abs(it.x - x) < it.hedef * 1.4f }
            if (l != null) { l.hedef = min(l.hedef + boy * .18f, 90 * s); return }
            if (lekeler.size > 300) lekeler.removeAt(0)
            lekeler += Leke(x, zemin, boy * .5f, boy * (1.4f + rnd.nextFloat()), 0, kansiz)
        } else {
            if (lekeler.size > 300) lekeler.removeAt(0)
            lekeler += Leke(x, y, boy, boy * (1.2f + rnd.nextFloat() * 1.4f), 1, kansiz)
        }
    }

    // ------------------------------------------------------------------ fizik (sabit adım)
    private fun adim() {
        for (cp in capalar) { val w = gD(cp.u, cp.v); cp.p.ox = cp.p.x; cp.p.oy = cp.p.y; cp.p.x = w.x; cp.p.y = w.y }
        val hepsi = tum(); val yer = 1500 * s; val vm = 26 * s
        for (p in hepsi) {
            if (p.tutulu) continue
            var vx = (p.x - p.ox) * .996f; var vy = (p.y - p.oy) * .996f
            val v = hypot(vx, vy); if (v > vm) { vx *= vm / v; vy *= vm / v }
            p.ox = p.x; p.oy = p.y
            p.x += vx; p.y += vy + yer * ADIM * ADIM
        }
        val tp = tut; val th = tutHedef
        if (tp != null && th != null) { tp.ox = tp.x; tp.oy = tp.y; tp.x += (th.x - tp.x) * .3f; tp.y += (th.y - tp.y) * .3f }
        if (sokP != null && sokHedef != null) noktalar.forEachIndexed { i, q -> if (!q.tutulu) { q.x += sin(zaman * 55 + i * 1.7f) * 1.4f * s; q.y += cos(zaman * 47 + i * 2.3f) * 1.1f * s } }
        val bagli = organlar.filter { it.bag != null }
        for (o in bagli) { val b = o.bag!!; val w = gD(b.u, b.v); b.ax = w.x; b.ay = w.y }
        val gevsek = if (olu) .25f else if (sokP != null) .3f else 1f
        repeat(6) {
            for (c in cubuklar) if (!c.kopuk) coz(c.a, c.b, c.boy, c.sert)
            govdeSekil(.45f)
            if (denge > 0) dengele(denge)
            for (k in kaslar) {
                if ((kafaYok && k.kafaya) || k.bag.any { it.kopuk || it.ayrik }) continue
                if (k.enAz) { if (hypot(k.a.x - k.b.x, k.a.y - k.b.y) < k.boy) coz(k.a, k.b, k.boy, k.sert) }
                else coz(k.a, k.b, k.boy, k.sert * gevsek)
            }
            for (o in organlar) for (c in o.zincir) if (!c.kopuk) coz(c.a, c.b, c.boy, c.sert)
            for (o in bagli) bagCoz(o)
            for (p in hepsi) sinir(p)
        }
        for (o in bagli) {
            val b = o.bag ?: continue
            val p = o.pts[0]; val d = hypot(p.x - b.ax, p.y - b.ay)
            if (d > 60 * s && durum != 1) dus()
            if (d > 115 * s) b.ger += ADIM * d / (115 * s) else b.ger = max(0f, b.ger - ADIM * .5f)
            if (b.ger > .7f || d > 230 * s) bagKop(o)
        }
        for (o in organlar) for (z in o.zincir) if (z.capa && !z.kopuk && hypot(z.a.x - z.b.x, z.a.y - z.b.y) > z.boy * 9) {
            z.kopuk = true; kanayan[z.a] = 2f; kan(z.a.x, z.a.y, 0f, -200 * s, 14, 3f); yazi(z.a.x, z.a.y - 24 * s, "KOPTU!", Color(0xFFFF8FA3))
        }
    }

    private fun coz(a: Nokta, b: Nokta, boy: Float, sert: Float) {
        val dx = b.x - a.x; val dy = b.y - a.y
        val d = max(hypot(dx, dy), .001f)
        val f = (d - boy) / d * .5f * sert
        if (!a.tutulu) { a.x += dx * f; a.y += dy * f }
        if (!b.tutulu) { b.x -= dx * f; b.y -= dy * f }
    }

    private fun govdeSekil(k: Float) {
        var cx = 0f; var cy = 0f
        for (p in govdeN) { cx += p.x; cy += p.y }
        cx /= govdeN.size; cy /= govdeN.size
        var A = 0f; var B = 0f
        govdeN.forEachIndexed { i, p -> val qx = p.x - cx; val qy = p.y - cy; val r = govdeR[i]; A += r.x * qx + r.y * qy; B += r.x * qy - r.y * qx }
        val l = hypot(A, B).takeIf { it > 0f } ?: 1f; val co = A / l; val si = B / l
        govdeN.forEachIndexed { i, p ->
            if (p.tutulu) return@forEachIndexed
            val r = govdeR[i]
            p.x += (cx + r.x * co - r.y * si - p.x) * k; p.y += (cy + r.x * si + r.y * co - p.y) * k
        }
    }

    private fun dengele(r: Float) {
        val k = .02f * r
        val a0 = if (durum == 2) kalkX else (solAyak.x + sagAyak.x) / 2
        val ax = a0 + (g / 2 - a0) * .003f + sin(zaman * .9f) * .8f * s
        kafa.x += (ax - kafa.x) * k; kafa.y += (zemin - 330 * s - kafa.y) * k
        kalca.x += (ax - kalca.x) * k; kalca.y += (zemin - 176 * s - kalca.y) * k
        solAyak.x += (ax - 24 * s - solAyak.x) * k; sagAyak.x += (ax + 24 * s - sagAyak.x) * k
        for ((p, hedef, gr) in kolHedef) {
            if (p.tutulu) continue
            val omuz = gr.replace("Dirsek", "Omuz")
            if (cubuklar.any { (it.kopuk || it.ayrik) && (it.grup == gr || it.grup == omuz) }) continue
            val w = gD(hedef.x, hedef.y)
            p.x += (w.x - p.x) * k * .3f; p.y += (w.y - p.y) * k * .3f
        }
    }

    private fun bagCoz(o: Organ) {
        val b = o.bag ?: return
        val p = o.pts[0]; val dx = b.ax - p.x; val dy = b.ay - p.y; val d = hypot(dx, dy)
        if (d <= b.boy) return
        val f = (d - b.boy) / d
        if (!p.tutulu) { p.x += dx * f * .2f; p.y += dy * f * .2f }
        if (!orta.tutulu) { orta.x -= dx * f * .012f; orta.y -= dy * f * .012f }
    }

    private fun bagKop(o: Organ) {
        val b = o.bag ?: return
        val p = o.pts[0]; o.bag = null
        kan(b.ax, b.ay, 0f, -300 * s, 24, 3.4f); kan(p.x, p.y, 0f, -150 * s, 10, 2.6f)
        kanayan[orta] = (kanayan[orta] ?: 0f) + 2.5f; kanayan[p] = 1.5f
        yazi(p.x, p.y - 26 * s, (ORGAN_ADI[o.tur] ?: "") + " KOPTU!", Color(0xFFFF8FA3)); vurus(80, p.x, p.y); sarsinti = .4f; aci(1f)
        olay?.invoke("organ")
        if (o.tur == OT.Kalp) { konus("organKop", 3, OT.Kalp); oldur("KALBİ SÖKÜLDÜ!") } else konus("organKop", 2, o.tur)
    }

    private fun sinir(p: Nokta) {
        if (p.y > zemin - p.r) {
            p.y = zemin - p.r
            val vx = p.x - p.ox
            p.ox = p.x - vx * .78f
            if (abs(vx) < .05f * s) p.ox = p.x
            if (p.oy < p.y) p.oy = p.y + (p.y - p.oy) * .2f
        }
        if (p.y < p.r) p.y = p.r
        if (p.x < p.r) { p.x = p.r; p.ox = p.x + (p.x - p.ox) * .4f }
        if (p.x > g - p.r) { p.x = g - p.r; p.ox = p.x + (p.x - p.ox) * .4f }
    }

    private fun itme(p: Nokta, vx: Float, vy: Float) { p.ox = p.x - vx; p.oy = p.y - vy }

    fun enYakin(x: Float, y: Float, menzil: Float): Nokta? {
        var en: Nokta? = null; var ed = Float.MAX_VALUE
        for (p in tum()) { val d = hypot(p.x - x, p.y - y) - p.r; if (d < menzil && d < ed) { ed = d; en = p } }
        return en
    }

    fun kan(x: Float, y: Float, vx: Float, vy: Float, n: Int, boy: Float = 2.6f) {
        if (parcalar.size > 1000) return
        repeat(n) {
            parcalar += Parca(x, y, vx + (rnd.nextFloat() - .5f) * 160 * s, vy + (rnd.nextFloat() - .5f) * 160 * s, 2.5f,
                (boy * .75f + rnd.nextFloat() * 1.8f) * s, if (kansiz) 5 else 0)
        }
    }

    private fun parca(x: Float, y: Float, vx: Float, vy: Float, omur: Float, boy: Float, tur: Int) { if (parcalar.size < 1000) parcalar += Parca(x, y, vx, vy, omur, boy, tur) }

    private fun kivilcim(x: Float, y: Float, n: Int, hiz: Float = 500f) = repeat(n) {
        val a = rnd.nextFloat() * 6.28f; val v = (.3f + rnd.nextFloat()) * hiz * s
        parca(x, y, cos(a) * v, sin(a) * v - 120 * s, .25f + rnd.nextFloat() * .3f, (1.2f + rnd.nextFloat()) * s, 2)
    }

    private fun duman(x: Float, y: Float, n: Int) = repeat(n) { parca(x + (rnd.nextFloat() - .5f) * 10 * s, y, (rnd.nextFloat() - .5f) * 40 * s, -40 * s, 1.2f + rnd.nextFloat(), (6 + rnd.nextFloat() * 8) * s, 1) }

    fun yazi(x: Float, y: Float, m: String, r: Color = Color.White) { if (efektler.count { it.tur == 4 } < 8) efektler += Efekt(4, x, y, 0f, 0f, 1.1f, m, r) }

    private fun vurus(p: Int, x: Float, y: Float) {
        kombo++; komboSure = 1.4f
        val carpan = 1 + kombo / 5
        puan += p * carpan
        if (p >= 15) yazi(x, y - 20 * s, "+${p * carpan}", Color(0xFFFFD34D))
    }

    private fun aci(sure: Float = .6f) { aciSure = max(aciSure, sure) }

    // ------------------------------------------------------------------ hasar
    // Uzuv eklem yerinden ayrılır: gövde tarafındaki nokta kopyalanır, kemik kopyaya bağlanır ve bütün olarak düşer.
    fun kopar(grup: String) {
        if (grup == "boyun" && olumsuz) return
        val k = kemikler.firstOrNull { it.c.grup == grup && !it.c.ayrik && !it.c.kopuk } ?: return
        for (c in cubuklar) if (c.grup == grup && c !== k.c) c.kopuk = true
        val boyunMu = k.ad == "boyun"
        val kok = if (boyunMu) k.c.b else k.c.a
        val yeni = Nokta(kok.x, kok.y, kok.r).also { it.ox = kok.ox; it.oy = kok.oy }
        noktalar += yeni
        if (boyunMu) k.c.b = yeni else k.c.a = yeni
        k.c.ayrik = true; k.kok = kok; k.yara.clear()
        kanayan[kok] = 2.8f; kanayan[yeni] = 2.2f
        val uc = if (boyunMu) k.c.a else k.c.b
        segirme[yeni] = 3f; segirme[uc] = 3f
        for (km in kemikler) if (km.c.a === uc) segirme[km.c.b] = 3f
        itme(yeni, (kok.x - orta.x) * .03f, -3 * s); itme(uc, (uc.x - orta.x) * .02f, -2 * s)
        vurus(50, kok.x, kok.y); aci(1f); sarsinti = .5f
        kan(kok.x, kok.y, (kok.x - orta.x) * 4, -300 * s, 26, 3f)
        yazi(kok.x, kok.y - 30 * s, "KOPTU!", Color(0xFFFF6B6B))
        when {
            boyunMu -> { yavas = .6f; tiroidCikar(); oldur() }
            grup in BACAK -> { konus("bacakKop", 3); dus(); olay?.invoke("uzuv") }
            else -> { konus("kolKop", 3); olay?.invoke("uzuv") }
        }
    }

    private fun tiroidCikar() { if (!kansiz) organEkle(OT.Tiroid, boyun.x, boyun.y, (rnd.nextFloat() - .5f) * 300 * s, -400 * s) }

    private fun esik() {
        if (govdeHasar >= 60) {
            if (kesi == null) kesi = Kesi(0f, -4f, PI.toFloat() / 2, 100f)
            acikHedef = max(acikHedef, min(1f, (govdeHasar - 60f) / 90f))
        }
        if (govdeHasar >= 150 && icOrganlar.any { it.tur == OT.Ince || it.tur == OT.Kalin }) bagirsakDok()
        if (govdeHasar >= 260) oldur()
    }

    private fun hasarGovde(m: Float, x: Float, y: Float, firlat: Boolean = true) {
        govdeHasar += m; vurus(m.roundToInt(), x, y); esik()
        if (firlat && govdeHasar >= 110 && delikte(x, y, 1.6f)) { val l = gY(x, y); organFirlat(l.x, l.y) }
    }

    private fun hasarKafa(m: Float) {
        if (kafaYok) return
        if (kaskKorur(m, kafa.x, kafa.y - kafaR * .6f)) return
        kafaHasar += m; vurus(m.roundToInt(), kafa.x, kafa.y)
        if (kafaHasar >= 120) kafaPatlat()
    }

    private fun kafaPatlat() {
        if (olumsuz) { kafaHasar = 90f; return }
        val x = kafa.x; val y = kafa.y
        soz = null; kafaYok = true; yavas = .8f; vurus(200, x, y); oldur("KAFA GİTTİ!")
        for (c in cubuklar) if (c.grup == "boyun") c.kopuk = true
        kanayan[boyun] = 4f; sarsinti = 1f
        kan(x, y, 0f, -400 * s, 130, 4f)
        if (!kansiz) {
            organEkle(OT.Beyin, x, y - 6 * s, 0f, -500 * s)
            organEkle(OT.Goz, x - 10 * s, y, -300 * s, -400 * s); organEkle(OT.Goz, x + 10 * s, y, 300 * s, -400 * s)
            repeat(5) { organEkle(OT.Kemik, x, y, (rnd.nextFloat() - .5f) * 900 * s, -300 * s - rnd.nextFloat() * 500 * s) }
            repeat(4) { organEkle(OT.Dis, x, y + 10 * s, (rnd.nextFloat() - .5f) * 700 * s, -200 * s - rnd.nextFloat() * 400 * s) }
            tiroidCikar()
        }
        kafa.x = boyun.x; kafa.y = boyun.y; kafa.ox = kafa.x; kafa.oy = kafa.y
        olay?.invoke("kafa")
    }

    // ------------------------------------------------------------------ kask ve zırh: darbeyi kendileri yer, sonunda parçalanır
    private fun kaskKorur(m: Float, x: Float, y: Float): Boolean {
        if (kaskCan <= 0 || kafaYok) return false
        kaskCan -= m
        kivilcim(x, y, 8, 420f); sarsinti = max(sarsinti, .2f); vurus(max(1, (m * .5f).roundToInt()), x, y)
        if (kaskIz.size < 10) kaskIz += Offset((rnd.nextFloat() - .5f) * 1.3f, -.45f - rnd.nextFloat() * .45f)
        if (kaskCan <= 0) kaskDus() else { yazi(x, y - 24 * s, "TINN!", Color(0xFFCFD8E3)); konus("kask", 1) }
        return true
    }
    private fun kaskDus() {
        kaskCan = 0f
        ucanlar += Ucan(kafa.x, kafa.y - kafaR * .5f, (rnd.nextFloat() - .5f) * 500 * s, -650 * s, 0f, (rnd.nextFloat() - .5f) * 900f, 0)
        yazi(kafa.x, kafa.y - 50 * s, "KASK UÇTU!", Color(0xFFFFD34D)); konus("kaskGitti", 2); olay?.invoke("kask")
    }
    private fun zirhKorur(m: Float, x: Float, y: Float): Boolean {
        if (zirhCan <= 0 || !govdeIc(x, y)) return false
        zirhCan -= m
        kivilcim(x, y, 8, 420f); vurus(max(1, (m * .5f).roundToInt()), x, y)
        val l = gY(x, y); if (zirhIz.size < 16) zirhIz += Offset(l.x, -l.y)
        if (zirhCan <= 0) zirhKir() else { yazi(x, y - 24 * s, "ZIRH!", Color(0xFFCFD8E3)); konus("zirh", 1) }
        return true
    }
    private fun zirhKir() {
        zirhCan = 0f
        repeat(4) { ucanlar += Ucan(orta.x + (rnd.nextFloat() - .5f) * 40 * s, orta.y + (rnd.nextFloat() - .5f) * 50 * s, (rnd.nextFloat() - .5f) * 700 * s, -300 * s - rnd.nextFloat() * 400 * s, 0f, (rnd.nextFloat() - .5f) * 1000f, 1) }
        yazi(orta.x, orta.y - 40 * s, "ZIRH PARÇALANDI!", Color(0xFFFFD34D)); konus("zirhGitti", 2)
    }

    // bağırsak zinciri: bir ucu gövdedeki bir noktaya bağlı, diğer ucu serbest ya da elde
    private fun zincirYap(tur: OT, hx: Float, hy: Float): Organ {
        icOrganlar.removeAll { it.tur == tur }
        val ince = tur == OT.Ince
        val n = if (ince) 24 else 14; val ara = (if (ince) 7f else 9f) * s; val r = (if (ince) 4.2f else 6.2f) * s
        val u = if (ince) -4f else 10f; val v = if (ince) -26f else -22f
        val a = gD(u, v)
        val cp = Capa(Nokta(a.x, a.y, 2 * s).also { it.tutulu = true }, u, v); capalar += cp
        val dx = hx - a.x; val dy = hy - a.y; val L = max(hypot(dx, dy), 1f); val ux = dx / L; val uy = dy / L
        val ad = min(L / (n - 1), ara * .85f); val yn = sqrt(max(0f, ara * ara - ad * ad)) * .5f
        val pts = (0 until n).map { i -> val d = ad * (n - 1 - i); val sg = if (i % 2 == 1) yn else -yn; Nokta(a.x + ux * d - uy * sg, a.y + uy * d + ux * sg, r) }
        val z = pts.zipWithNext { p, q -> Cubuk(p, q, ara, .9f) }.toMutableList()
        z += Cubuk(pts.last(), cp.p, ara, .9f).also { it.capa = true }
        val o = Organ(tur, pts, z, r * 2, 0f, false).also { it.atis = 4f }
        organlar += o
        pts.forEach { segirme[it] = 1.5f }
        kan(a.x, a.y, 0f, -200 * s, 20, 3f); kanayan[orta] = (kanayan[orta] ?: 0f) + 1.5f
        return o
    }

    private fun bagirsakDok() {
        if (kansiz) return
        sarsinti = .6f; yavas = .4f
        val m = gD(0f, -20f)
        yazi(m.x, m.y - 30 * s, "BAĞIRSAKLAR!", Color(0xFFFF8FA3)); vurus(150, m.x, m.y); konus("bagirsak", 2)
        for (tur in listOf(OT.Ince, OT.Kalin)) if (icOrganlar.any { it.tur == tur }) {
            val o = zincirYap(tur, m.x + (rnd.nextFloat() - .5f) * 30 * s, m.y + 70 * s)
            o.pts.forEach { itme(it, (rnd.nextFloat() - .5f) * 4 * s, -2 * s) }
        }
    }

    private fun organFirlat(u: Float, v: Float, hepsi: Boolean = false) {
        if (kansiz) return
        val adaylar = icOrganlar.filter { it.tur != OT.Ince && it.tur != OT.Kalin }
        val sec = if (hepsi) adaylar else listOfNotNull(adaylar.minByOrNull { hypot(it.u - u, it.v - v) }?.takeIf { hypot(it.u - u, it.v - v) < 34 })
        for (io in sec) {
            icOrganlar.remove(io)
            val w = gD(io.u, io.v)
            organEkle(io.tur, w.x, w.y, (w.x - orta.x) * 8 + (rnd.nextFloat() - .5f) * 300 * s, -320 * s - rnd.nextFloat() * 380 * s, io.ayna)
            if (!hepsi) yazi(w.x, w.y - 26 * s, ORGAN_ADI[io.tur] ?: "", Color(0xFFFF8FA3))
            kan(w.x, w.y, 0f, -250 * s, 16, 3f)
            if (io.tur == OT.Kalp) oldur("KALBİ PATLADI!")
        }
    }

    fun organEkle(t: OT, x: Float, y: Float, vx: Float, vy: Float, ayna: Boolean = false): Organ {
        val boy = when (t) {
            OT.Kalp -> 13f; OT.Akciger -> 16f; OT.Karaciger -> 17f; OT.Mide -> 13f; OT.Pankreas -> 12f; OT.Bobrek -> 9f
            OT.Mesane -> 8f; OT.Beyin -> 22f; OT.Goz -> 7f; OT.Tiroid -> 8f; OT.Kemik -> 6f; OT.Dis -> 3f; else -> 6f
        } * s
        val p = Nokta(x, y, boy * .8f)
        itme(p, vx / 120, vy / 120)
        val o = Organ(t, listOf(p), emptyList(), boy, rnd.nextFloat() * 360, ayna)
        if (t == OT.Kalp && !olu) o.atis = 8f else if (t != OT.Kemik && t != OT.Dis) o.atis = 2f
        organlar += o
        segirme[p] = if (t == OT.Kalp) 2f else 1f
        if (organlar.size > 80) organlar.removeAt(0)
        return o
    }

    private fun uzuvVur(x: Float, y: Float, gereken: Int): Kemik? {
        val k = kemikler.filter { !it.c.kopuk && !it.c.ayrik }.minByOrNull { segMesafe(x, y, it.c.a.x, it.c.a.y, it.c.b.x, it.c.b.y) } ?: return null
        if (segMesafe(x, y, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y) > 30 * s) return null
        k.vurus++
        if (k.vurus >= gereken) k.c.grup?.let { kopar(it) }
        return k
    }

    private fun uzuvYara(k: Kemik, t: Float) { if (k.yara.size < 6) k.yara += UzuvYara(t, if (kansiz) 0f else 6 + rnd.nextFloat() * 12) }

    // ------------------------------------------------------------------ aletler
    fun tutBasla(x: Float, y: Float) {
        tutHedef = Offset(x, y)
        if (!kansiz && delikte(x, y, 1.8f)) {
            val l = gY(x, y)
            val en = icOrganlar.filter { it.tur != OT.Ince && it.tur != OT.Kalin }.minByOrNull { hypot(it.u - l.x, it.v - l.y) }?.takeIf { hypot(it.u - l.x, it.v - l.y) < 22 }
            if (en != null) {
                icOrganlar.remove(en)
                val w = gD(en.u, en.v); val o = organEkle(en.tur, w.x, w.y, 0f, 0f, en.ayna)
                o.aci = 0f; o.bag = Bag(en.u, en.v, 9 * s); segirme.remove(o.pts[0])
                tut = o.pts[0].also { it.tutulu = true }
                yazi(w.x, w.y - 26 * s, ORGAN_ADI[en.tur] ?: "", Color(0xFFFF8FA3)); kan(w.x, w.y, 0f, -120 * s, 8, 2.4f); aci(1f); vurus(30, w.x, w.y)
                konus("organ", 2, en.tur); olay?.invoke("organ")
                return
            }
            val bg = if (l.y < 2) icOrganlar.firstOrNull { it.tur == OT.Ince } ?: icOrganlar.firstOrNull { it.tur == OT.Kalin } else null
            if (bg != null) {
                val o = zincirYap(bg.tur, x, y); tut = o.pts[0].also { it.tutulu = true }; aci(1f); vurus(60, x, y)
                yazi(x, y - 26 * s, ORGAN_ADI[bg.tur] ?: "", Color(0xFFFF8FA3)); konus("bagirsak", 2)
                return
            }
        }
        val p = enYakin(x, y, 40 * s) ?: return
        tut = p; p.tutulu = true; tutSure = 0f
    }
    fun tutTasi(x: Float, y: Float) { tutHedef = Offset(x, y) }
    fun tutBirak() {
        val p = tut ?: return
        p.tutulu = false
        val v = hypot(p.x - p.ox, p.y - p.oy)
        p.ox = p.x - (p.x - p.ox) * 1.2f; p.oy = p.y - (p.y - p.oy) * 1.2f
        if (v > 5 * s && p in noktalar) konus("firlat", 1)
        tut = null; tutHedef = null
    }

    fun tokat(x: Float, y: Float) {
        val p = enYakin(x, y, 50 * s) ?: return
        val dx = p.x - x; val dy = p.y - y; val l = max(hypot(dx, dy), 1f)
        val k = 22 * s
        itme(p, dx / l * k, dy / l * k - 10 * s)
        vurus(5, x, y); aci(); sarsinti = .15f
        tokatlar++; tokatSure = 2f
        if (tokatlar == 4) olay?.invoke("tokat")
        if (tokatlar >= 4) { ofke = 3f; konus("ofke", 2) } else konus("tokat", 1)
        efektler += Efekt(3, x, y, 0f, 0f, .25f)
        if (p in noktalar) {
            if (p == kafa) hasarKafa(6f) else if (govdeIc(x, y)) hasarGovde(4f, x, y, false)
            kan(p.x, p.y, dx / l * 200 * s, -200 * s, 3)
        }
    }

    fun balyoz(x: Float, y: Float) {
        efektler += Efekt(1, x, y, 0f, 0f, .32f)
        val p = enYakin(x, y, 60 * s) ?: return
        val k = 55 * s
        itme(p, (rnd.nextFloat() - .5f) * 20 * s, k)
        for (q in noktalar) if (q !== p && hypot(q.x - p.x, q.y - p.y) < 50 * s) itme(q, 0f, k * .45f)
        vurus(20, x, y); aci(1f); sarsinti = .8f
        flas = .35f; flasX = x; flasY = y
        efektler += Efekt(3, x, y, 0f, 0f, .4f)
        val korumali = (p == kafa && kaskCan > 0) || (p != kafa && govdeIc(x, y) && zirhCan > 0)
        if (!korumali) kan(p.x, p.y, 0f, -450 * s, 30, 3.5f)
        dus()
        when {
            p == kafa && kaskCan > 0 -> { kaskKorur(45f, x, y); sersemGoster = 1.2f }
            govdeIc(x, y) && zirhKorur(28f, x, y) -> {}
            p == kafa -> {
                hasarKafa(45f); sersemGoster = 2.6f
                kafaIz += Iz((x - kafa.x) / s, (y - kafa.y) / s, 1, 0f, 1f)
                if (!kansiz && rnd.nextFloat() < .6f) organEkle(OT.Dis, kafa.x, kafa.y + 10 * s, (rnd.nextFloat() - .5f) * 400 * s, -300 * s)
                konus("balyoz", 1)
            }
            govdeIc(x, y) -> { val l = gY(x, y); govdeIz += Iz(l.x, l.y, 1, 0f, 1.2f); hasarGovde(40f, x, y); konus("balyoz", 1) }
            else -> uzuvVur(x, y, 2)
        }
    }

    fun ates(x: Float, y: Float) {
        flas = .25f; flasX = x; flasY = y; sarsinti = .25f
        efektler += Efekt(2, g + 10, y - 60 * s, x, y, .12f)
        efektler += Efekt(5, g - 6 * s, y - 60 * s, 0f, 0f, .08f)
        parca(g - 20 * s, y - 60 * s, -150 * s, -300 * s, 3f, 2.5f * s, 4)
        val p = enYakin(x, y, 22 * s) ?: return
        itme(p, (p.x - x) * .25f - 5 * s, -6 * s)
        aci()
        val korumali = (kafaIc(x, y) && kaskCan > 0) || (!kafaIc(x, y) && govdeIc(x, y) && zirhCan > 0)
        if (!korumali) kan(x, y, -200 * s + (rnd.nextFloat() - .5f) * 200 * s, -250 * s, 22, 3f)
        when {
            kafaIc(x, y) && kaskCan > 0 -> { kaskKorur(40f, x, y); if (kaskCan > 0) yazi(x + 20 * s, y, "SEKTİ!", Color(0xFFFFD34D)) }
            govdeIc(x, y) && zirhKorur(30f, x, y) -> { if (zirhCan > 0) yazi(x + 20 * s, y, "SEKTİ!", Color(0xFFFFD34D)) }
            kafaIc(x, y) -> { kafaIz += Iz((x - kafa.x) / s, (y - kafa.y) / s, 0, 0f, 1f); hasarKafa(40f); kanayan[kafa] = 1.2f; sersemGoster = 1.5f; dus(); konus("ates", 1) }
            govdeIc(x, y) -> {
                val l = gY(x, y); govdeIz += Iz(l.x, l.y, 0, 0f, 1f, if (kansiz) 0f else 10 + rnd.nextFloat() * 14)
                hasarGovde(30f, x, y); kanayan[orta] = (kanayan[orta] ?: 0f) + .8f; konus("ates", 1)
            }
            else -> {
                vurus(15, x, y)
                val k = uzuvVur(x, y, 3)
                if (k != null && !k.c.ayrik) uzuvYara(k, segT(x, y, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y))
                konus("ates", 1)
            }
        }
    }

    // bıçak: her darbe tek bir kesik çizgisi bırakır, yara yavaşça açılır
    fun bicakBasla() { aktifYara = null; bicakKemik.clear() }

    /** Kesik işlendiyse true; çok kısa hareket biriktirilsin diye false döner. */
    fun kes(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        val L = hypot(x2 - x1, y2 - y1)
        if (L < 2 * s) return false
        if (L > 6 * s) efektler += Efekt(0, x1, y1, x2, y2, .3f)
        for (k in kemikler.toList()) {
            if (k.c.kopuk || k.c.ayrik || k.c.grup == null || k in bicakKemik) continue
            if (!kesisir(x1, y1, x2, y2, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y)) continue
            bicakKemik += k; k.kesik++
            val t = segT((x1 + x2) / 2, (y1 + y2) / 2, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y)
            val px = k.c.a.x + (k.c.b.x - k.c.a.x) * t; val py = k.c.a.y + (k.c.b.y - k.c.a.y) * t
            kan(px, py, (x2 - x1) * 4, -160 * s, 10, 2.6f); aci(.6f); vurus(10, px, py)
            if (k.kesik >= 2 || L > 55 * s) kopar(k.c.grup) else { uzuvYara(k, t); konus("bicak", 1) }
        }
        for (o in organlar) for (c in o.zincir) if (!c.kopuk && kesisir(x1, y1, x2, y2, c.a.x, c.a.y, c.b.x, c.b.y)) {
            c.kopuk = true; kanayan[c.a] = 1f; kan(c.a.x, c.a.y, 0f, -100 * s, 6)
        }
        val mx = (x1 + x2) / 2; val my = (y1 + y2) / 2
        if (govdeIc(mx, my) && zirhCan > 0) {
            zirhCan -= L / s * .04f; if (rnd.nextFloat() < .5f) kivilcim(mx, my, 2, 300f)
            if (rnd.nextFloat() < .08f) konus("zirh", 1)
            if (zirhCan <= 0) zirhKir()
        } else if (govdeIc(mx, my)) {
            val l1 = gY(x1, y1); val l2 = gY(x2, y2)
            val y = aktifYara ?: Yara(false).also { it.pts += l1; aktifYara = it; yaralar += it; if (yaralar.size > 30) yaralar.removeAt(0) }
            if (y.pts.size < 60) y.pts += l2
            if (!kansiz && rnd.nextFloat() < .35f && y.ak.size < 8) y.ak += Akinti(l2.x, l2.y, 6 + rnd.nextFloat() * 18, 5 + rnd.nextFloat() * 8)
            govdeHasar += L / s * .1f; puan += 1; aci(.5f); esik()
            kan(mx, my, (x2 - x1) * 2, -120 * s, 2, 2f)
        }
        if (kafaIc(mx, my) && L > 5 * s && kaskCan > 0) {
            kaskCan -= L / s * .05f; kivilcim(mx, my, 2, 300f); if (kaskCan <= 0) kaskDus() else if (rnd.nextFloat() < .1f) konus("kask", 1)
        } else if (kafaIc(mx, my) && L > 5 * s && kafaIz.size < 30) {
            val aciD = Math.toDegrees(atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())).toFloat()
            kafaIz += Iz((mx - kafa.x) / s, (my - kafa.y) / s, 2, aciD, .8f)
            hasarKafa(6f); kan(mx, my, 0f, -150 * s, 6); aci(); konus("bicak", 1)
        }
        return true
    }

    fun bicakBitir() {
        val y = aktifYara; aktifYara = null
        if (y == null || y.pts.size < 2) return
        val a = y.pts.first(); val b = y.pts.last(); val kor = hypot(a.x - b.x, a.y - b.y)
        val w = gD(b.x, b.y); vurus((10 + kor * .3f).roundToInt(), w.x, w.y)
        if (kor >= 34 && !kansiz) karinAc(a, b, kor) else konus("bicak", 1)
    }

    private fun karinAc(a: Offset, b: Offset, kor: Float) {
        val x0 = a.x; val y0 = -a.y; val x1 = b.x; val y1 = -b.y
        val ang = atan2(y1 - y0, x1 - x0)
        val k0 = kesi
        val k = if (k0 == null || acik < .05f) Kesi((x0 + x1) / 2, (y0 + y1) / 2, ang, min(110f, kor * 1.15f)).also { kesi = it; acikHedef = max(acikHedef, .62f) }
        else k0.also { it.L = min(110f, max(it.L, kor * 1.15f)); acikHedef = min(1f, acikHedef + .3f) }
        val wm = 30f; val ca = abs(cos(k.a)); val sa = abs(sin(k.a))
        repeat(20) { if (ca * k.L / 2 + sa * wm > 38 || sa * k.L / 2 + ca * wm > 58) k.L *= .9f }
        val hx = ca * k.L / 2 + sa * wm; val hy = sa * k.L / 2 + ca * wm
        k.x = k.x.coerceIn(min(0f, -38 + hx), max(0f, 38 - hx)); k.y = k.y.coerceIn(min(0f, -58 + hy), max(0f, 58 - hy))
        kanayan[orta] = (kanayan[orta] ?: 0f) + 1.5f
        val w = gD(k.x, -k.y); vurus(40, w.x, w.y); aci(1f)
    }

    fun sapla(x: Float, y: Float) {
        efektler += Efekt(6, x, y, 0f, 0f, .4f)
        val p = enYakin(x, y, 26 * s) ?: return
        itme(p, (p.x - x) * .05f, 3 * s); aci(.9f); sarsinti = .2f
        val korumali = (kafaIc(x, y) && kaskCan > 0) || (!kafaIc(x, y) && govdeIc(x, y) && zirhCan > 0)
        if (!korumali) kan(x, y, (rnd.nextFloat() - .5f) * 200 * s, -260 * s, 14, 2.8f)
        when {
            kafaIc(x, y) && kaskCan > 0 -> kaskKorur(20f, x, y)
            govdeIc(x, y) && zirhKorur(18f, x, y) -> {}
            kafaIc(x, y) -> { kafaIz += Iz((x - kafa.x) / s, (y - kafa.y) / s, 3, -60f, 1f); hasarKafa(20f); konus("sapla", 1) }
            govdeIc(x, y) -> {
                val l = gY(x, y); govdeIz += Iz(l.x, l.y, 3, -60f + (rnd.nextFloat() - .5f) * 30, 1f, if (kansiz) 0f else 12 + rnd.nextFloat() * 14)
                hasarGovde(18f, x, y); kanayan[orta] = (kanayan[orta] ?: 0f) + .5f; konus("sapla", 1)
            }
            else -> {
                val k = kemikler.filter { !it.c.kopuk && !it.c.ayrik }.minByOrNull { segMesafe(x, y, it.c.a.x, it.c.a.y, it.c.b.x, it.c.b.y) }
                if (k != null && segMesafe(x, y, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y) < 22 * s) {
                    uzuvYara(k, segT(x, y, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y)); vurus(12, x, y); konus("sapla", 1)
                }
            }
        }
    }

    fun bombaKoy(x: Float, y: Float) { if (bombalar.size < 6) { bombalar += Bomba(x, y, 1.6f); konus("bomba", 1) } }

    private fun patlat(x: Float, y: Float) {
        val R = 170 * s
        flas = 1f; flasX = x; flasY = y; sarsinti = 1.2f; aci(1.5f); vurus(100, x, y); yavas = .5f; sersemGoster = 3f; dus()
        efektler += Efekt(3, x, y, 0f, 0f, .5f, "büyük")
        for (p in tum()) {
            val dx = p.x - x; val dy = p.y - y; val d = max(hypot(dx, dy), 1f)
            if (d < R) { val k = (1 - d / R) * 70 * s; itme(p, dx / d * k, dy / d * k - k * .5f) }
        }
        for (k in kemikler.toList()) {
            val mx = (k.c.a.x + k.c.b.x) / 2; val my = (k.c.a.y + k.c.b.y) / 2
            val d = hypot(mx - x, my - y)
            if (d < R) k.yanik = min(1f, k.yanik + (1 - d / R) * .6f)
            if (!k.c.kopuk && !k.c.ayrik && d < R * .55f && rnd.nextFloat() < .75f) k.c.grup?.let { kopar(it) }
        }
        if (hypot(orta.x - x, orta.y - y) < R) govdeYanik = min(1f, govdeYanik + .4f)
        if (hypot(orta.x - x, orta.y - y) < R * .7f && !zirhKorur(160f, orta.x, orta.y)) { hasarGovde(160f, orta.x, orta.y, false); organFirlat(0f, 0f, true) }
        olay?.invoke("bomba")
        if (hypot(kafa.x - x, kafa.y - y) < R * .6f) hasarKafa(130f)
        repeat(30) { parca(x, y, (rnd.nextFloat() - .5f) * 700 * s, -rnd.nextFloat() * 600 * s, .9f + rnd.nextFloat(), (8 + rnd.nextFloat() * 14) * s, 1) }
        repeat(24) { parca(x, y, (rnd.nextFloat() - .5f) * 500 * s, -rnd.nextFloat() * 500 * s, .5f, (6 + rnd.nextFloat() * 8) * s, 3) }
        kivilcim(x, y, 30, 700f)
        lekeler += Leke(x, zemin, 30 * s, 46 * s, 2)
    }

    // basılı tutulan aletler
    fun basla(a: Alet, x: Float, y: Float) {
        when (a) {
            Alet.Testere -> { testereP = Offset(x, y); aktifYara = null; konus("testere", 1) }
            Alet.Alev -> { alevP = Offset(x, y); konus("alev", 1) }
            Alet.Sok -> { sokP = Offset(x, y); sokHedef = enYakin(x, y, 60 * s)?.takeIf { it in noktalar }; if (sokHedef != null) konus("sok", 1) }
            else -> {}
        }
    }
    fun tasi(a: Alet, x1: Float, y1: Float, x2: Float, y2: Float) {
        when (a) {
            Alet.Testere -> {
                testereP = Offset(x2, y2)
                for (o in organlar) for (c in o.zincir) if (!c.kopuk && kesisir(x1, y1, x2, y2, c.a.x, c.a.y, c.b.x, c.b.y)) { c.kopuk = true; kanayan[c.a] = 1f }
            }
            Alet.Alev -> alevP = Offset(x2, y2)
            Alet.Sok -> { sokP = Offset(x2, y2); enYakin(x2, y2, 60 * s)?.takeIf { it in noktalar }?.let { if (sokHedef == null) konus("sok", 1); sokHedef = it } }
            else -> {}
        }
    }
    fun bitir() {
        if (testereP != null) bicakBitir()
        testereP = null; alevP = null; sokP = null; sokHedef = null
    }

    private fun surekli(dt: Float) {
        testereP?.let { t ->
            testereAci += dt * 1400
            var degdi = false
            for (k in kemikler.toList()) {
                if (k.c.kopuk || k.c.ayrik) continue
                if (segMesafe(t.x, t.y, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y) < k.w * .5f + 10 * s) {
                    degdi = true
                    if (k.testere == 0f) uzuvYara(k, segT(t.x, t.y, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y))
                    k.testere += dt
                    kan(t.x, t.y, (rnd.nextFloat() - .5f) * 600 * s, -300 * s * rnd.nextFloat(), 2)
                    if (k.testere > .3f) k.c.grup?.let { kopar(it) }
                }
            }
            if (govdeIc(t.x, t.y) && zirhCan > 0) {
                degdi = true; zirhCan -= 60 * dt; puan += 1; kivilcim(t.x, t.y, 2, 500f)
                if (zirhCan <= 0) zirhKir() else if (rnd.nextFloat() < dt) konus("zirh", 1)
            } else if (govdeIc(t.x, t.y)) {
                degdi = true; govdeHasar += 55 * dt; puan += 1; aci(.3f)
                val l = gY(t.x, t.y)
                val y = aktifYara ?: Yara(true).also { it.pts += l; aktifYara = it; yaralar += it; if (yaralar.size > 30) yaralar.removeAt(0) }
                val son = y.pts.last()
                if (hypot(son.x - l.x, son.y - l.y) > 3 && y.pts.size < 80) {
                    y.pts += Offset(l.x + (rnd.nextFloat() - .5f) * 2, l.y + (rnd.nextFloat() - .5f) * 2)
                    if (!kansiz && rnd.nextFloat() < .3f && y.ak.size < 10) y.ak += Akinti(l.x, l.y, 8 + rnd.nextFloat() * 16, 6 + rnd.nextFloat() * 8)
                }
                esik()
                if (govdeHasar >= 110 && rnd.nextFloat() < dt * 1.5f && delikte(t.x, t.y, 1.6f)) organFirlat(l.x, l.y)
                kan(t.x, t.y, (rnd.nextFloat() - .5f) * 700 * s, -400 * s * rnd.nextFloat(), 3)
            }
            if (kafaIc(t.x, t.y) && kaskCan > 0) { degdi = true; kaskCan -= 70 * dt; kivilcim(t.x, t.y, 2, 500f); if (kaskCan <= 0) kaskDus() }
            else if (kafaIc(t.x, t.y)) { degdi = true; kafaHasar += 80 * dt; aci(.3f); if (kafaHasar >= 120) kafaPatlat(); kan(t.x, t.y, (rnd.nextFloat() - .5f) * 600 * s, -400 * s, 3) }
            for (o in organlar) for (c in o.zincir) if (!c.kopuk && hypot(c.a.x - t.x, c.a.y - t.y) < 12 * s) { c.kopuk = true; degdi = true }
            if (degdi) { sarsinti = max(sarsinti, .12f); kivilcim(t.x, t.y, 1, 300f) }
        }
        alevP?.let { a ->
            repeat(3) { parca(a.x + (rnd.nextFloat() - .5f) * 16 * s, a.y, (rnd.nextFloat() - .5f) * 120 * s, (-80 - rnd.nextFloat() * 120) * s, .45f + rnd.nextFloat() * .35f, (7 + rnd.nextFloat() * 8) * s, 3) }
            val R = 48 * s
            var yandi = false
            for (k in kemikler) if (!k.c.kopuk && segMesafe(a.x, a.y, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y) < R) { k.yanik = min(1f, k.yanik + dt * .55f); yandi = true }
            if (hypot(a.x - orta.x, a.y - orta.y) < R * 1.6f) { govdeYanik = min(1f, govdeYanik + dt * (if (zirhCan > 0) .12f else .45f)); yandi = true }
            if (!kafaYok && hypot(a.x - kafa.x, a.y - kafa.y) < R * 1.2f) { kafaYanik = min(1f, kafaYanik + dt * (if (kaskCan > 0) .15f else .5f)); kafaHasar += dt * (if (kaskCan > 0) 3 else 12); yandi = true; if (kafaHasar >= 120) kafaPatlat() }
            if (yandi) { aci(.4f); puan += 1; if (rnd.nextFloat() < .3f) duman(a.x, a.y - 20 * s, 1); govdeHasar += dt * 6; if (govdeHasar > 260) oldur() }
        }
        sokP?.let { p ->
            val hd = sokHedef
            if (hd != null) {
                sokToplam += dt; puan += 1; aci(.3f)
                if (rnd.nextFloat() < .4f) kivilcim(hd.x, hd.y, 2, 400f)
                if (sokToplam > 4f && !olu) { kafaYanik = max(kafaYanik, .5f); oldur("KIZARDI!") }
                if (olu && rnd.nextFloat() < .2f) duman(kafa.x, kafa.y - kafaR, 1)
            }
            if (rnd.nextFloat() < .3f) kivilcim(p.x, p.y, 1, 200f)
        }
        if (rnd.nextFloat() < .1f) {
            if (govdeYanik > .5f) duman(orta.x, orta.y - 20 * s, 1)
            for (k in kemikler) if (k.yanik > .6f && !k.c.kopuk && rnd.nextFloat() < .15f) duman((k.c.a.x + k.c.b.x) / 2, (k.c.a.y + k.c.b.y) / 2, 1)
        }
    }

    fun ifade(): Ifade = when {
        olu -> Ifade.Olu
        sokP != null && sokHedef != null -> Ifade.Sok
        sersemGoster > 0 -> Ifade.Sersem
        aciSure > 0 -> Ifade.Aci
        tut != null && tut !in noktalar -> Ifade.Aci
        noktalar.any { it.tutulu } || organlar.any { it.bag != null } || bombalar.isNotEmpty() || alevP != null || testereP != null || korkuSure > 0 -> Ifade.Korku
        ofke > 0 -> Ifade.Ofke
        kanKaybi > .45f || acik > .3f -> Ifade.Bitkin
        else -> Ifade.Normal
    }

    companion object {
        val BACAK = setOf("solKalca", "sagKalca", "solDiz", "sagDiz")
        fun segMesafe(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
            val dx = bx - ax; val dy = by - ay
            val t = (((px - ax) * dx + (py - ay) * dy) / max(dx * dx + dy * dy, .001f)).coerceIn(0f, 1f)
            return hypot(px - (ax + dx * t), py - (ay + dy * t))
        }
        fun segT(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
            val dx = bx - ax; val dy = by - ay
            return (((px - ax) * dx + (py - ay) * dy) / max(dx * dx + dy * dy, .001f)).coerceIn(0f, 1f)
        }
        fun kesisir(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float): Boolean {
            fun yon(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float) = (qx - px) * (ry - py) - (qy - py) * (rx - px)
            return yon(cx, cy, dx, dy, ax, ay) * yon(cx, cy, dx, dy, bx, by) < 0 && yon(ax, ay, bx, by, cx, cy) * yon(ax, ay, bx, by, dx, dy) < 0
        }
    }
}

//  Çizim yardımcıları
// ============================================================================
private val KAN = Color(0xFF8E0A0A)
private val KAN_ACIK = Color(0xFFC81E1E)
private val KAN_KOYU = Color(0xFF4A0303)
private val TEN = Color(0xFFE6B593)
private val TEN_KOYU = Color(0xFFB07A58)
private val SOLGUN = Color(0xFFC4C6C8)
private val KOMUR = Color(0xFF2A1A12)
private val KEMIK = Color(0xFFF2EBDD)
private val YAG = Color(0xFFF1D27A)
private val KASR = Color(0xFFA8323A)
private val KOT = Color(0xFF2C4A7A)
private val SAC = Color(0xFF3A2618)

private fun DrawScope.daire(x: Float, y: Float, r: Float, c: Color) = drawCircle(c, max(r, .1f), Offset(x, y))
private fun DrawScope.daire(x: Float, y: Float, r: Float, b: Brush) = drawCircle(b, max(r, .1f), Offset(x, y))
private fun DrawScope.oval(x: Float, y: Float, rx: Float, ry: Float, c: Color) = drawOval(c, Offset(x - rx, y - ry), Size(rx * 2, ry * 2))
private fun DrawScope.oval(x: Float, y: Float, rx: Float, ry: Float, b: Brush) = drawOval(b, Offset(x - rx, y - ry), Size(rx * 2, ry * 2))
private fun DrawScope.cizgi(x1: Float, y1: Float, x2: Float, y2: Float, w: Float, c: Color) = drawLine(c, Offset(x1, y1), Offset(x2, y2), w, StrokeCap.Round)
private fun DrawScope.yol(p: Path, w: Float, c: Color) = drawPath(p, c, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
private fun DrawScope.yer(x: Float, y: Float, derece: Float = 0f, ayna: Boolean = false, olcek: Float = 1f, blok: DrawScope.() -> Unit) =
    withTransform({ translate(x, y); rotate(derece, Offset.Zero); if (ayna || olcek != 1f) scale(if (ayna) -olcek else olcek, olcek, Offset.Zero) }, blok)
private fun rg(merkez: Offset, r: Float, c1: Color, c2: Color, c3: Color) = Brush.radialGradient(listOf(c1, c2, c3), merkez, max(r, .1f))

private fun tenRengi(o: KuklaOyun, yanik: Float) = lerp(lerp(o.gor.tenR(), SOLGUN, o.kanKaybi * .7f), KOMUR, yanik * .85f)

// ---------------------------------------------------------------- organlar (orijinde, b = boyut)
private fun DrawScope.organSekil(t: OT, b: Float, zaman: Float, atiyor: Boolean) {
    when (t) {
        OT.Kalp -> {
            val p = if (atiyor) max(0f, sin(zaman * 7.5f)).pow(3) else 0f
            yer(0f, 0f, olcek = 1f + p * .08f) {
                cizgi(b * .1f, -b * .5f, b * .15f, -b * 1.2f, b * .34f, Color(0xFF7E1A1A))
                val kemer = Path().apply { moveTo(b * .12f, -b * .6f); cubicTo(b * .15f, -b * 1.45f, -b * .5f, -b * 1.45f, -b * .55f, -b * .9f) }
                yol(kemer, b * .34f, Color(0xFF7E1A1A)); yol(kemer, b * .26f, Color(0xFFC0392B))
                cizgi(-b * .15f, -b * .5f, -b * .38f, -b * 1.05f, b * .28f, Color(0xFF5A4A92))
                cizgi(b * .45f, -b * .4f, b * .52f, -b * 1.2f, b * .25f, Color(0xFF34509A))
                val govde = Path().apply {
                    moveTo(0f, b); cubicTo(-b * 1.15f, b * .25f, -b * .95f, -b * .75f, -b * .15f, -b * .6f)
                    cubicTo(b * .4f, -b * .95f, b * 1.1f, -b * .55f, b * .85f, b * .05f); cubicTo(b * .6f, b * .6f, b * .2f, b * .85f, 0f, b); close()
                }
                drawPath(govde, rg(Offset(-b * .3f, -b * .3f), b * 1.4f, Color(0xFFC63A40), Color(0xFF8A1820), Color(0xFF4E080C)))
                drawPath(govde, Color(0xFF3E0508), style = Stroke(b * .06f))
                val dmr = Path().apply { moveTo(-b * .1f, -b * .5f); quadraticTo(b * .15f, b * .2f, -b * .05f, b * .9f) }
                yol(dmr, b * .12f, Color(0xFFE9C46A)); yol(dmr, b * .05f, Color(0xFF8B1A1A))
                oval(-b * .45f, -b * .25f, b * .2f, b * .12f, Color.White.copy(alpha = .28f))
            }
        }
        OT.Akciger -> {
            val p = Path().apply {
                moveTo(b * .35f, -b * 1.25f); cubicTo(-b * .4f, -b * 1.15f, -b * .85f, -b * .1f, -b * .72f, b * 1.0f)
                quadraticTo(-b * .1f, b * 1.35f, b * .55f, b * 1.05f); cubicTo(b * .15f, b * .55f, b * .62f, -b * .1f, b * .35f, -b * 1.25f); close()
            }
            drawPath(p, rg(Offset(-b * .2f, -b * .2f), b * 1.5f, Color(0xFFF4BCC4), Color(0xFFD98494), Color(0xFFA84E60)))
            drawPath(p, Color(0xFF8E3E50), style = Stroke(b * .06f))
            cizgi(-b * .66f, b * .25f, b * .3f, -b * .25f, b * .05f, Color(0xFF9E4A5C))
            for ((dx, dy) in listOf(-.3f to -.5f, -.45f to .5f, .0f to .7f, -.1f to -.1f, .1f to .3f, -.5f to -.1f)) daire(b * dx, b * dy, b * .07f, Color(0x55702030))
            cizgi(b * .45f, -b * .55f, b * .95f, -b * .95f, b * .2f, Color(0xFFE8D8C8))
            for (i in 0..2) cizgi(b * (.55f + i * .13f), -b * (.62f + i * .1f) - b * .08f, b * (.55f + i * .13f), -b * (.62f + i * .1f) + b * .08f, b * .04f, Color(0xFFBFAE9C))
        }
        OT.Karaciger -> {
            val p = Path().apply { moveTo(-b * 1.3f, -b * .2f); cubicTo(-b * 1.0f, -b * .85f, b * .6f, -b * .9f, b * 1.2f, -b * .35f); quadraticTo(b * .7f, b * .1f, -b * .1f, b * .55f); quadraticTo(-b * .9f, b * .6f, -b * 1.3f, -b * .2f); close() }
            drawPath(p, rg(Offset(-b * .3f, -b * .4f), b * 1.6f, Color(0xFFA03A30), Color(0xFF6E1C16), Color(0xFF3E0C08)))
            drawPath(p, Color(0xFF2E0806), style = Stroke(b * .05f))
            cizgi(-b * .05f, -b * .72f, -b * .2f, b * .35f, b * .05f, Color(0xFF3A0B08))
            oval(b * .15f, b * .35f, b * .2f, b * .13f, Color(0xFF6F8F3A)); oval(b * .1f, b * .32f, b * .08f, b * .05f, Color(0x55FFFFFF))
            oval(-b * .6f, -b * .45f, b * .25f, b * .1f, Color.White.copy(alpha = .18f))
        }
        OT.Mide -> {
            val p = Path().apply { moveTo(-b * .2f, -b * 1.1f); lineTo(-b * .15f, -b * .6f); cubicTo(b * 1.1f, -b * .9f, b * 1.0f, b * .9f, -b * .1f, b * .8f); quadraticTo(-b * .7f, b * .7f, -b * .9f, b * .3f) }
            yol(p, b * 1.0f, Color(0xFFA0584C)); yol(p, b * .86f, Color(0xFFE29C8A)); yol(p, b * .3f, Color(0x33FFFFFF))
            for (i in 0..3) cizgi(b * (.1f + i * .15f), -b * .2f + i * b * .15f, b * (.35f + i * .1f), b * .1f + i * b * .12f, b * .05f, Color(0xFFB86A5A))
        }
        OT.Pankreas -> {
            for (pass in 0..1) for (i in 0..9) {
                val f = i / 9f
                daire(-b * 1.2f + f * b * 2.4f, b * .1f - f * b * .3f + sin(f * 9) * b * .05f, b * (.42f - f * .2f) + (if (pass == 0) b * .04f else 0f), if (pass == 0) Color(0xFFB98A2E) else Color(0xFFE6B85A))
            }
            for (i in 0..12) daire(-b * 1.1f + i * b * .18f, b * .05f - i * b * .02f, b * .05f, Color(0x66FFF1C0))
        }
        OT.Bobrek -> {
            cizgi(b * .25f, b * .1f, b * .35f, b * 1.7f, b * .12f, Color(0xFFE8D19A))
            cizgi(b * .25f, -b * .05f, b * .85f, -b * .2f, b * .18f, Color(0xFFB02A2A)); cizgi(b * .25f, b * .05f, b * .85f, b * .15f, b * .18f, Color(0xFF34509A))
            val p = Path().apply { moveTo(0f, -b); cubicTo(-b * .95f, -b, -b * .95f, b, 0f, b); cubicTo(b * .55f, b, b * .6f, b * .4f, b * .3f, b * .15f); quadraticTo(b * .15f, 0f, b * .3f, -b * .15f); cubicTo(b * .6f, -b * .4f, b * .55f, -b, 0f, -b); close() }
            drawPath(p, rg(Offset(-b * .3f, -b * .3f), b * 1.3f, Color(0xFFB54840), Color(0xFF7A2020), Color(0xFF4A1010)))
            oval(-b * .05f, -b * 1.05f, b * .42f, b * .18f, Color(0xFFE8B84F))
            oval(-b * .35f, -b * .4f, b * .15f, b * .25f, Color.White.copy(alpha = .2f))
        }
        OT.Mesane -> {
            cizgi(0f, b * .7f, 0f, b * 1.35f, b * .25f, Color(0xFFC88A6A))
            oval(0f, 0f, b, b * .85f, rg(Offset(-b * .3f, -b * .3f), b * 1.3f, Color(0xFFF2C7A2), Color(0xFFD9A07A), Color(0xFFA0684A)))
            for (i in 0..2) yol(Path().apply { moveTo(-b * .6f + i * b * .4f, -b * .6f); quadraticTo(-b * .4f + i * b * .4f, 0f, -b * .5f + i * b * .4f, b * .5f) }, b * .04f, Color(0x88B03030))
        }
        OT.Beyin -> {
            cizgi(b * .15f, b * .55f, b * .25f, b * 1.0f, b * .22f, Color(0xFFE0A3AA))
            oval(b * .45f, b * .5f, b * .38f, b * .24f, Color(0xFFD48E99))
            for (i in 0..3) cizgi(b * .15f, b * (.38f + i * .08f), b * .75f, b * (.38f + i * .08f), b * .03f, Color(0xFFA85A68))
            oval(0f, 0f, b, b * .72f, rg(Offset(-b * .3f, -b * .3f), b * 1.3f, Color(0xFFF6CCD0), Color(0xFFE2A2AB), Color(0xFFB8707C)))
            val kv = Color(0xFFB46C76)
            for (i in 0..13) {
                val a = i * 0.9f; val cx = cos(a) * b * .55f * ((i % 3) / 3f + .4f); val cy = sin(a * 1.3f) * b * .35f * ((i % 4) / 4f + .3f)
                drawArc(kv, i * 47f, 150f, false, Offset(cx - b * .18f, cy - b * .12f), Size(b * .36f, b * .24f), style = Stroke(b * .045f, cap = StrokeCap.Round))
            }
            yol(Path().apply { moveTo(-b * .9f, b * .05f); quadraticTo(-b * .2f, -b * .05f, b * .4f, b * .3f) }, b * .05f, kv)
            cizgi(-b * .05f, -b * .72f, b * .05f, -b * .1f, b * .05f, kv)
        }
        OT.Goz -> {
            val sinir = Path().apply { moveTo(-b * .9f, 0f); cubicTo(-b * 1.6f, b * .2f, -b * 1.9f, b * .8f, -b * 2.6f, b * .7f) }
            yol(sinir, b * .45f, Color(0xFFD9B8A8)); yol(sinir, b * .15f, Color(0xFFB03030))
            daire(0f, 0f, b, rg(Offset(-b * .3f, -b * .3f), b * 1.3f, Color.White, Color(0xFFEDE2D6), Color(0xFFC9B8A8)))
            for (i in 0..4) { val a = 2.2f + i * .4f; cizgi(cos(a) * b * .95f, sin(a) * b * .95f, cos(a + .15f) * b * .45f, sin(a + .1f) * b * .45f, b * .05f, Color(0xAAC0282C)) }
            daire(b * .35f, 0f, b * .5f, rg(Offset(b * .35f, 0f), b * .5f, Color(0xFF7FB4E0), Color(0xFF3B6EA5), Color(0xFF1F3F66)))
            daire(b * .38f, 0f, b * .23f, Color.Black); daire(b * .2f, -b * .18f, b * .12f, Color.White.copy(alpha = .9f))
        }
        OT.Tiroid -> {
            cizgi(0f, -b * 1.3f, 0f, b * 1.3f, b * .55f, Color(0xFFE6D3C0))
            for (i in -3..3) cizgi(-b * .27f, i * b * .35f, b * .27f, i * b * .35f, b * .07f, Color(0xFFC9B39C))
            oval(-b * .55f, 0f, b * .42f, b * .8f, Color(0xFFB8453F)); oval(b * .55f, 0f, b * .42f, b * .8f, Color(0xFFB8453F))
            oval(0f, b * .25f, b * .4f, b * .2f, Color(0xFFA83C36))
            oval(-b * .65f, -b * .3f, b * .12f, b * .25f, Color.White.copy(alpha = .2f)); oval(b * .45f, -b * .3f, b * .12f, b * .25f, Color.White.copy(alpha = .2f))
        }
        OT.Kemik -> {
            cizgi(-b, 0f, b, 0f, b * .7f, KEMIK)
            daire(-b, -b * .2f, b * .45f, KEMIK); daire(b, b * .2f, b * .45f, KEMIK); daire(-b * .9f, b * .25f, b * .35f, KEMIK)
            cizgi(-b * .6f, -b * .1f, b * .6f, -b * .1f, b * .12f, Color(0x33000000))
        }
        OT.Dis -> {
            drawRoundRect(Color(0xFFFAF6EC), Offset(-b * .8f, -b), Size(b * 1.6f, b * 1.3f), CornerRadius(b * .5f))
            cizgi(-b * .4f, b * .3f, -b * .45f, b * 1.1f, b * .5f, Color(0xFFE6DCC8)); cizgi(b * .4f, b * .3f, b * .45f, b * 1.1f, b * .5f, Color(0xFFE6DCC8))
            cizgi(-b * .5f, b * 1.1f, -b * .45f, b * 1.25f, b * .3f, KAN)
        }
        else -> {}
    }
    if (t != OT.Kemik && t != OT.Dis && t != OT.Goz && t != OT.Beyin) islak(b)
}

// ıslak, parlak organ yüzeyi
private fun DrawScope.islak(b: Float) {
    oval(-b * .3f, -b * .42f, b * .32f, b * .09f, Color(0x33FFFFFF)); daire(-b * .15f, -b * .5f, b * .05f, Color(0x80FFFFFF)); daire(b * .3f, b * .2f, b * .035f, Color(0x4DFFFFFF))
}

private class YuzVeri(val s: Float, val kadin: Boolean, private val i: Ifade, val soz: Soz?, val kanKaybi: Float, val kafaHasar: Float, val kansiz: Boolean, val ten: Color = TEN, val kas: Color = SAC) { fun ifade() = i }
private fun kasRengi(g: Gorunum, k: Boolean) = if (g.stil(k) == 2) Color(0xFF3A2618) else g.sacR(k)
private fun KuklaOyun.yuzVeri() = YuzVeri(s, kadin, ifade(), soz, kanKaybi, kafaHasar, kansiz, gor.tenR(), kasRengi(gor, kadin))

private val TAYT = Color(0xFF3B3552)
private val SAC_K = Color(0xFF5A3420)


private fun DrawScope.zincirCiz(o: Organ) {
    val ince = o.tur == OT.Ince
    val gruplar = mutableListOf<MutableList<Nokta>>(); var cur = mutableListOf<Nokta>()
    o.pts.forEachIndexed { i, n ->
        cur += n
        val z = o.zincir.getOrNull(i)
        if (i < o.pts.size - 1 && z != null && z.kopuk) { gruplar += cur; cur = mutableListOf() }
    }
    if (cur.isNotEmpty()) gruplar += cur
    val son = o.zincir.lastOrNull()
    if (son != null && son.capa && !son.kopuk && gruplar.isNotEmpty()) gruplar.last() += son.b
    for (ps in gruplar) {
        val yp = Path().apply {
            moveTo(ps[0].x, ps[0].y)
            for (i in 1 until ps.size - 1) quadraticTo(ps[i].x, ps[i].y, (ps[i].x + ps[i + 1].x) / 2, (ps[i].y + ps[i + 1].y) / 2)
            if (ps.size > 1) lineTo(ps.last().x, ps.last().y)
        }
        if (ince) { yol(yp, o.boy * 1.05f, Color(0xFFA45460)); yol(yp, o.boy * .82f, Color(0xFFEBA9AE)); yol(yp, o.boy * .2f, Color(0x55FFFFFF)) }
        else { yol(yp, o.boy * 1.05f, Color(0xFF8A4A42)); yol(yp, o.boy * .85f, Color(0xFFD49A8C)) }
    }
    if (!ince) for ((i, n) in o.pts.withIndex()) if (i % 2 == 0) drawCircle(Color(0xFF9E5E55), o.boy * .42f, Offset(n.x, n.y), style = Stroke(o.boy * .08f))
    for (c in o.zincir) if (c.kopuk) daire(c.a.x, c.a.y, o.boy * .45f, KAN_KOYU)
}


// ---------------------------------------------------------------- gövde içi (gövde yerel çerçevesinde, x = u*s, y = -v*s)
private fun DrawScope.govdeIci(o: KuklaOyun, t: Float) {
    val s = o.s
    cizgi(3 * s, -40 * s, 3 * s, 50 * s, 4.5f * s, Color(0xFFB02A2A))
    cizgi(-4 * s, -40 * s, -4 * s, 50 * s, 4.5f * s, Color(0xFF34509A))
    cizgi(3 * s, 44 * s, 14 * s, 62 * s, 3 * s, Color(0xFFB02A2A)); cizgi(3 * s, 44 * s, -14 * s, 62 * s, 3 * s, Color(0xFFB02A2A))
    val atiyor = !o.olu
    fun ic(tur: OT) = o.icOrganlar.filter { it.tur == tur }
    for (io in ic(OT.Bobrek)) yer(io.u * s, -io.v * s, ayna = io.ayna) { organSekil(OT.Bobrek, 8.5f * s, t, atiyor) }
    if (o.icOrganlar.any { it.tur == OT.Kalin }) {
        val p = Path().apply { moveTo(-8 * s, 48 * s); quadraticTo(-24 * s, 46 * s, -24 * s, 34 * s); lineTo(-24 * s, 16 * s); quadraticTo(0f, 10 * s, 24 * s, 16 * s); lineTo(24 * s, 40 * s); quadraticTo(20 * s, 48 * s, 8 * s, 48 * s) }
        yol(p, 10 * s, Color(0xFF8A4A42)); yol(p, 8 * s, Color(0xFFD49A8C))
        for (i in 0..8) drawCircle(Color(0x669E5E55), 4 * s, Offset(-24 * s, 18 * s + i * 2 * s), style = Stroke(1f * s))
    }
    if (o.icOrganlar.any { it.tur == OT.Ince }) {
        oval(0f, 32 * s, 19 * s, 13 * s, Color(0xFFB8686E))
        for (i in 0..11) {
            val x = -14 * s + (i % 4) * 9.3f * s; val y = 24 * s + (i / 4) * 7.5f * s
            drawArc(Color(0xFFEBA9AE), i * 40f + t * 3, 280f, false, Offset(x - 5 * s, y - 4 * s), Size(10 * s, 8 * s), style = Stroke(3.2f * s, cap = StrokeCap.Round))
        }
    }
    for (io in ic(OT.Mesane)) yer(io.u * s, -io.v * s) { organSekil(OT.Mesane, 7f * s, t, atiyor) }
    for (io in ic(OT.Pankreas)) yer(io.u * s, -io.v * s, -10f) { organSekil(OT.Pankreas, 11f * s, t, atiyor) }
    for (io in ic(OT.Mide)) yer(io.u * s, -io.v * s, 10f) { organSekil(OT.Mide, 11f * s, t, atiyor) }
    for (io in ic(OT.Karaciger)) yer(io.u * s, -io.v * s) { organSekil(OT.Karaciger, 16f * s, t, atiyor) }
    drawArc(Color(0xFFB0505C), 200f, 140f, false, Offset(-30 * s, -16 * s), Size(60 * s, 30 * s), style = Stroke(3 * s))
    val nefes = if (o.olu) 1f else 1f + sin(t * 2.2f) * .03f
    for (io in ic(OT.Akciger)) yer(io.u * s, -io.v * s, ayna = io.ayna, olcek = nefes) { organSekil(OT.Akciger, 15f * s, t, atiyor) }
    for (io in ic(OT.Kalp)) yer(io.u * s, -io.v * s, 15f) { organSekil(OT.Kalp, 11f * s, t, atiyor) }
    for (i in 0..6) for (yon in listOf(-1f, 1f)) {
        val y = -48 * s + i * 7.5f * s
        val p = Path().apply { moveTo(yon * 4 * s, y); quadraticTo(yon * 36 * s, y + 2 * s, yon * 32 * s, y + 14 * s) }
        yol(p, 2.8f * s, Color(0xAAD9CDB8)); yol(p, 1.6f * s, KEMIK.copy(alpha = .8f))
    }
    cizgi(0f, -50 * s, 0f, -14 * s, 5 * s, Color(0xAAD9CDB8)); cizgi(0f, -50 * s, 0f, -14 * s, 3 * s, KEMIK.copy(alpha = .85f))
}


// ---------------------------------------------------------------- yüz (kafa yerel çerçevesinde)
private fun DrawScope.yuz(o: YuzVeri, r: Float, t: Float, bakX: Float, bakY: Float) {
    val s = o.s; val K = o.kadin
    val ifade = o.ifade()
    val gy = r * .02f
    val titre = if (ifade == Ifade.Sok || ifade == Ifade.Korku) sin(t * 38) * r * .012f else 0f
    val kirpma = (t % 3.7f) < .12f && (ifade == Ifade.Normal || ifade == Ifade.Bitkin)
    val z = o.soz
    val konusuyor = z != null && z.t < z.m.length / 34f + .1f
    val kasRenk = lerp(o.kas, Color.Black, .2f)
    val (kIc, kDis) = when (ifade) {
        Ifade.Korku, Ifade.Sok -> .42f to .34f
        Ifade.Aci -> .36f to .22f
        Ifade.Ofke -> .17f to .32f
        Ifade.Bitkin, Ifade.Olu -> .24f to .2f
        else -> .27f to .28f
    }
    for (sx in listOf(-1f, 1f)) cizgi(sx * r * .14f, gy - r * kIc, sx * r * .52f, gy - r * kDis, (if (K) 2.4f else 3.2f) * s, kasRenk)
    for (sx in listOf(-1f, 1f)) {
        val ex = sx * r * .33f + titre; val ey = gy
        when (ifade) {
            Ifade.Olu -> {
                val q = r * .12f
                cizgi(ex - q, ey - q, ex + q, ey + q, 3.2f * s, Color.Black); cizgi(ex - q, ey + q, ex + q, ey - q, 3.2f * s, Color.Black)
            }
            Ifade.Aci -> {
                yol(Path().apply { moveTo(ex - sx * r * .15f, ey - r * .07f); lineTo(ex + sx * r * .1f, ey); lineTo(ex - sx * r * .15f, ey + r * .07f) }, 3f * s, Color.Black)
                val d = (t * 1.3f) % 1f
                oval(ex + sx * r * .05f, ey + r * .12f + d * r * .45f, r * .05f, r * .08f, Color(0xCC9FD3FF))
            }
            Ifade.Sersem -> {
                val p = Path(); val don = t * 8 * sx
                for (i in 0..24) { val a = don + i * .55f; val rr = r * .015f * i * .55f; if (i == 0) p.moveTo(ex + cos(a) * rr, ey + sin(a) * rr) else p.lineTo(ex + cos(a) * rr, ey + sin(a) * rr) }
                oval(ex, ey, r * .19f, r * .16f, Color.White); yol(p, 2.2f * s, Color.Black)
            }
            else -> {
                val buyuk = ifade == Ifade.Korku || ifade == Ifade.Sok
                val rx = r * (if (buyuk) .2f else .17f); val ry = r * (if (buyuk) .18f else .12f)
                if (kirpma) { cizgi(ex - rx, ey, ex + rx, ey, 2.6f * s, Color(0xFF5A3A28)); continue }
                oval(ex, ey, rx + 1.2f * s, ry + 1.2f * s, Color(0xFF8A5A40))
                oval(ex, ey, rx, ry, Color(0xFFFAF7F2))
                val ir = r * (if (buyuk) .065f else .09f)
                val ix = ex + bakX * r * .07f; val iy = ey + bakY * r * .05f
                daire(ix, iy, ir, if (K) rg(Offset(ix, iy), ir, Color(0xFF8FC79A), Color(0xFF3E8A55), Color(0xFF1F4A2E)) else rg(Offset(ix, iy), ir, Color(0xFF7FB4E0), Color(0xFF3B6EA5), Color(0xFF1F3F66)))
                daire(ix, iy, ir * .5f, Color.Black); daire(ix - ir * .35f, iy - ir * .35f, ir * .3f, Color.White)
                val kapak = when (ifade) { Ifade.Ofke -> .55f; Ifade.Bitkin -> .6f; else -> 0f }
                if (kapak > 0) {
                    val ov = Path().apply { addOval(Rect(ex - rx - s, ey - ry - s, ex + rx + s, ey + ry + s)) }
                    clipPath(ov) { drawRect(lerp(o.ten, SOLGUN, o.kanKaybi * .7f), Offset(ex - rx - s, ey - ry - s), Size(rx * 2 + 2 * s, (ry * 2 + 2 * s) * kapak)) }
                }
                drawArc(Color(0xFF4A2E20), 200f, 140f, false, Offset(ex - rx, ey - ry), Size(rx * 2, ry * 2), style = Stroke((if (K) 2.6f else 2f) * s))
                if (K) for (i in 0..2) {
                    val a = Math.toRadians(205.0 + i * 22).toFloat(); val x0 = ex + cos(a) * rx; val y0 = ey + sin(a) * ry
                    cizgi(x0, y0, x0 + cos(a) * r * .07f + sx * r * .03f, y0 + sin(a) * r * .07f, 1.4f * s, Color(0xFF2A1810))
                }
            }
        }
    }
    yol(Path().apply { moveTo(-r * .02f, gy + r * .02f); quadraticTo(-r * .12f, gy + r * .26f, -r * .02f, gy + r * .3f) }, 2.4f * s, lerp(o.ten, Color.Black, .28f))
    daire(-r * .08f, gy + r * .3f, r * .035f, Color(0x66603020)); daire(r * .06f, gy + r * .3f, r * .035f, Color(0x66603020))
    if (o.kafaHasar > 25 && !o.kansiz) cizgi(-r * .05f, gy + r * .33f, -r * .03f, gy + r * .55f, 2.6f * s, KAN)
    val my = gy + r * .52f
    val dudak = if (K) Color(0xFFB8475E) else Color(0xFF7A3A30)
    if (konusuyor && z != null && (ifade == Ifade.Normal || ifade == Ifade.Bitkin || ifade == Ifade.Korku || ifade == Ifade.Ofke)) {
        val ac = .3f + .7f * abs(sin(z.t * 17))
        oval(0f, my, r * .17f, r * .03f + r * .12f * ac, Color(0xFF3A0E0C))
        if (ac > .5f) cizgi(-r * .09f, my - r * .08f * ac, r * .09f, my - r * .08f * ac, 2 * s, Color.White)
        drawOval(dudak, Offset(-r * .18f, my - r * .04f - r * .13f * ac), Size(r * .36f, (r * .04f + r * .13f * ac) * 2), style = Stroke((if (K) 2.6f else 2f) * s))
    } else when (ifade) {
        Ifade.Normal -> drawArc(dudak, 20f, 140f, false, Offset(-r * .26f, my - r * .16f), Size(r * .52f, r * .2f), style = Stroke((if (K) 3.2f else 2.6f) * s, cap = StrokeCap.Round))
        Ifade.Korku -> { oval(0f, my, r * .13f, r * .17f, Color(0xFF3A0E0C)); cizgi(-r * .08f, my - r * .12f, r * .08f, my - r * .12f, 2.5f * s, Color.White) }
        Ifade.Aci -> {
            val w = r * (.24f + sin(t * 30) * .02f)
            val p = Path().apply { moveTo(-w, my - r * .08f); lineTo(w, my - r * .08f); lineTo(w * .7f, my + r * .15f); lineTo(-w * .7f, my + r * .15f); close() }
            drawPath(p, Color(0xFF3A0E0C)); drawRect(Color.White, Offset(-w * .9f, my - r * .08f), Size(w * 1.8f, r * .06f))
            oval(0f, my + r * .1f, w * .45f, r * .05f, Color(0xFFD06070))
        }
        Ifade.Sersem -> {
            val p = Path().apply { moveTo(-r * .22f, my); for (i in 1..6) lineTo(-r * .22f + i * r * .073f, my + (if (i % 2 == 0) 0f else r * .05f)) }
            yol(p, 2.4f * s, dudak); oval(r * .12f, my + r * .1f, r * .06f, r * .09f, Color(0xFFD06070))
        }
        Ifade.Ofke, Ifade.Sok -> {
            val w = r * .24f
            drawRect(dudak, Offset(-w - s, my - r * .09f - s), Size(w * 2 + 2 * s, r * .18f + 2 * s))
            drawRect(Color(0xFFF7F2E6), Offset(-w, my - r * .09f), Size(w * 2, r * .18f))
            cizgi(-w, my, w, my, 1.2f * s, Color(0xFF9A8A78))
            for (i in 1..4) cizgi(-w + i * w * .4f, my - r * .09f, -w + i * w * .4f, my + r * .09f, 1.2f * s, Color(0xFF9A8A78))
        }
        Ifade.Olu -> { oval(0f, my, r * .14f, r * .1f, Color(0xFF3A0E0C)); oval(r * .06f, my + r * .12f, r * .07f, r * .11f, Color(0xFFD06070)) }
        Ifade.Bitkin -> drawArc(dudak, 200f, 140f, false, Offset(-r * .2f, my - r * .02f), Size(r * .4f, r * .16f), style = Stroke(2.4f * s, cap = StrokeCap.Round))
    }
    if (K && ifade != Ifade.Olu) { oval(-r * .5f, gy + r * .3f, r * .12f, r * .06f, Color(0x38E65A6E)); oval(r * .5f, gy + r * .3f, r * .12f, r * .06f, Color(0x38E65A6E)) }
    if (ifade == Ifade.Ofke) { oval(-r * .5f, gy + r * .3f, r * .13f, r * .07f, Color(0x55FF3030)); oval(r * .5f, gy + r * .3f, r * .13f, r * .07f, Color(0x55FF3030)) }
    if (ifade == Ifade.Korku) { val d = (t * .9f) % 1f; oval(r * .72f, -r * .3f + d * r * .5f, r * .06f, r * .1f, Color(0xBB9FD3FF)) }
}


private fun DrawScope.yildiz(x: Float, y: Float, r: Float, c: Color) {
    val p = Path()
    for (i in 0..9) { val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5; val rr = if (i % 2 == 0) r else r * .45f; if (i == 0) p.moveTo(x + cos(a) * rr, y + sin(a) * rr) else p.lineTo(x + cos(a) * rr, y + sin(a) * rr) }
    p.close(); drawPath(p, c)
}

// kesik uç: kemiğe dik bir kesit (deri, ince yağ, kas, kemik), yanında sarkan kan
private fun DrawScope.guduk(x: Float, y: Float, w: Float, derece: Float, deri: Color, kansiz: Boolean, t: Float) = yer(x, y, derece) {
    oval(0f, 0f, w * .26f, w * .52f, lerp(deri, Color.Black, .35f))
    oval(0f, 0f, w * .21f, w * .47f, if (kansiz) Color(0xFFBDBDC8) else Color(0xFFE6C36A))
    oval(0f, 0f, w * .18f, w * .42f, if (kansiz) Color(0xFF9A9AA8) else KASR)
    if (!kansiz) {
        oval(-w * .03f, -w * .12f, w * .1f, w * .18f, Color(0xFFC8505A))
        oval(w * .03f, w * .16f, w * .08f, w * .12f, Color(0xFF6E1018))
    }
    oval(w * .02f, w * .04f, w * .08f, w * .13f, KEMIK); daire(w * .02f, w * .04f, w * .04f, Color(0xFFB04040))
    if (!kansiz) {
        val d = (t * .8f + x * .01f) % 1f
        cizgi(w * .1f, w * .3f, w * .1f + d * w * .3f, w * .3f + d * w * .05f, w * .12f * (1 - d), KAN)
    }
}

private fun DrawScope.izCiz(x: Float, y: Float, iz: Iz, s: Float, kansiz: Boolean) {
    when (iz.tur) {
        0 -> {
            daire(x, y, 7.5f * s, Color(0x22000000))
            daire(x, y, 6f * s, if (kansiz) Color(0xFF55555F) else KAN_KOYU); daire(x, y, 3.2f * s, Color.Black)
            if (!kansiz) { val l = (if (iz.m > 0) iz.l else 8f) * s; cizgi(x, y, x + 1, y + l, 2.6f * s, KAN); daire(x + 1, y + l, 1.8f * s, KAN) }
        }
        1 -> { daire(x, y, 15 * s * iz.boy, Color(0x405B2A4A)); daire(x, y, 9 * s * iz.boy, Color(0x405B2A6A)) }
        3 -> {
            yer(x, y, iz.aci) {
                cizgi(-6 * s, 0f, 6 * s, 0f, 4.5f * s, if (kansiz) Color(0xFF55555F) else KAN_KOYU)
                cizgi(-5 * s, 0f, 5 * s, 0f, 2 * s, if (kansiz) Color(0xFF8A8A95) else Color(0xFF2A0000))
            }
            if (!kansiz) { val l = (if (iz.m > 0) iz.l else 8f) * s; cizgi(x, y, x, y + l, 2.4f * s, KAN); daire(x, y + l, 1.7f * s, KAN) }
        }
        else -> yer(x, y, iz.aci) {
            val l = 14 * s * iz.boy
            cizgi(-l, 0f, l, 0f, 5 * s, if (kansiz) Color(0xFF55555F) else KAN_KOYU)
            cizgi(-l * .85f, 0f, l * .85f, 0f, 2.6f * s, if (kansiz) Color(0xFFBDBDC8) else KASR)
            cizgi(-l * .7f, 0f, l * .7f, 0f, 1f * s, if (kansiz) Color(0xFF8A8A95) else Color(0xFF2A0000))
        }
    }
}

private fun derece(y: Float, x: Float) = Math.toDegrees(atan2(y.toDouble(), x.toDouble())).toFloat()

// ---------------------------------------------------------------- kukla
private fun DrawScope.kuklaCiz(o: KuklaOyun, t: Float) {
    val s = o.s; val K = o.kadin
    val kansiz = o.kansiz

    for (l in o.lekeler) when (l.tur) {
        2 -> oval(l.x, l.y, l.r * 1.4f, l.r * .25f, Color.Black.copy(alpha = .5f))
        0 -> { oval(l.x, l.y, l.r * 1.6f, l.r * .32f, if (l.kansiz) Color(0x557FB2FF) else Color(0xE6700808)); if (!l.kansiz) oval(l.x - l.r * .3f, l.y - l.r * .05f, l.r * .5f, l.r * .08f, Color(0x33FFFFFF)) }
        else -> daire(l.x, l.y, l.r, if (l.kansiz) Color(0x557FB2FF) else Color(0xD98E0A0A))
    }

    val G = o.gor; val kumas = G.kumas(); val uzunKol = G.ust >= 2; val altRenk = G.altR(K)
    fun kolMu(k: Kemik) = k.ad.endsWith("Kol")
    fun kemikRenk(k: Kemik) = if (k.deri) { if (uzunKol && kolMu(k)) lerp(kumas, KOMUR, k.yanik * .8f) else tenRengi(o, k.yanik) } else lerp(altRenk, KOMUR, k.yanik * .8f)
    fun kolluk(k: Kemik) {
        if (G.ust != 1 || k.c.kopuk || !k.ad.endsWith("UstKol")) return
        val a = k.c.a; val b = k.c.b; val ex = a.x + (b.x - a.x) * .48f; val ey = a.y + (b.y - a.y) * .48f; val rk = lerp(kumas, KOMUR, k.yanik * .8f)
        cizgi(a.x, a.y, ex, ey, k.w + 6.5f * s, lerp(rk, Color.Black, .4f)); cizgi(a.x, a.y, ex, ey, k.w + 3.5f * s, rk)
    }
    fun kemikCiz(k: Kemik) {
        if (k.c.kopuk) return
        val a = k.c.a; val b = k.c.b; val w = k.w; val rnk = kemikRenk(k)
        cizgi(a.x, a.y, b.x, b.y, w + 3.5f * s, lerp(rnk, Color.Black, .45f))
        cizgi(a.x, a.y, b.x, b.y, w, rnk)
        val dx = b.x - a.x; val dy = b.y - a.y; val l = max(hypot(dx, dy), 1f)
        val nx = -dy / l * w * .22f; val ny = dx / l * w * .22f
        cizgi(a.x + nx, a.y + ny, b.x + nx, b.y + ny, w * .25f, Color.White.copy(alpha = .16f))
        cizgi(a.x - nx * 1.4f, a.y - ny * 1.4f, b.x - nx * 1.4f, b.y - ny * 1.4f, w * .2f, Color.Black.copy(alpha = .12f))
        if (!k.deri) cizgi(a.x + nx * .3f, a.y + ny * .3f, b.x + nx * .3f, b.y + ny * .3f, .8f * s, Color(0x55D4B04A))
        if (k.yanik > .5f) for (i in 1..3) daire(a.x + dx * i / 4f, a.y + dy * i / 4f, w * .12f, Color(0xFFFF6A00).copy(alpha = ((k.yanik - .5f) * abs(sin(t * 6 + i))).coerceIn(0f, 1f)))
        // uzuv yaraları: kemiğe dik açılan kesik ve aşağı akan kan
        for (yr in k.yara) {
            val px = a.x + dx * yr.t; val py = a.y + dy * yr.t; val ux = -dy / l; val uy = dx / l; val L = w * .42f; val ac = yr.ac
            cizgi(px - ux * L, py - uy * L, px + ux * L, py + uy * L, (2.6f + 3 * ac) * s, lerp(rnk, Color.Black, .5f))
            cizgi(px - ux * L * .9f, py - uy * L * .9f, px + ux * L * .9f, py + uy * L * .9f, (1.4f + 2.4f * ac) * s, if (kansiz) Color(0xFF8A8A95) else if (k.deri) Color(0xFFB0303A) else Color(0xFF5A1018))
            cizgi(px - ux * L * .7f, py - uy * L * .7f, px + ux * L * .7f, py + uy * L * .7f, (.5f + ac) * s, if (kansiz) Color(0xFF55555F) else Color(0xFF2A0000))
            if (yr.l > .5f) { cizgi(px, py, px, py + yr.l * s, 2 * s, KAN); daire(px, py + yr.l * s, 1.5f * s, KAN) }
        }
    }
    fun el(k: Kemik) {
        if (k.c.kopuk) return
        val a = k.c.a; val b = k.c.b; val dx = b.x - a.x; val dy = b.y - a.y; val l = max(hypot(dx, dy), 1f)
        val ux = dx / l; val uy = dy / l; val rnk = tenRengi(o, k.yanik); val ks = if (K) .88f else 1f
        val px = b.x + ux * 3 * s; val py = b.y + uy * 3 * s
        for (i in 0..3) {
            val ang = (i - 1.5f) * .2f; val cx = ux * cos(ang) - uy * sin(ang); val cy = ux * sin(ang) + uy * cos(ang)
            val bx = px + (-uy) * (i - 1.5f) * 2.6f * s * ks; val by = py + ux * (i - 1.5f) * 2.6f * s * ks
            val boyP = (if (i == 1 || i == 2) 11f else 9f) * s * ks
            cizgi(bx, by, bx + cx * boyP, by + cy * boyP, 3.6f * s * ks, lerp(rnk, Color.Black, .4f)); cizgi(bx, by, bx + cx * boyP, by + cy * boyP, 2.6f * s * ks, rnk)
            if (K) daire(bx + cx * boyP, by + cy * boyP, 1.1f * s, Color(0xFFC8506A))
        }
        if (uzunKol) cizgi(a.x + dx * .88f, a.y + dy * .88f, b.x, b.y, k.w + 4.5f * s, lerp(kumas, Color.Black, .25f))
        cizgi(px, py, px + (ux * .5f - uy * .9f) * 8 * s, py + (uy * .5f + ux * .9f) * 8 * s, 3.4f * s * ks, rnk)
        daire(px, py, 7.5f * s * ks, lerp(rnk, Color.Black, .35f)); daire(px, py, 6.6f * s * ks, rnk)
    }
    fun ayak(k: Kemik) {
        if (k.c.kopuk) return
        val b = k.c.b
        if (K) {
            oval(b.x + 3 * s, b.y + 3 * s, 12 * s, 6 * s, Color(0xFF7A1E3A)); oval(b.x + s, b.y + s, 10 * s, 4 * s, Color(0xFFB03050))
            cizgi(b.x - 7 * s, b.y + 6 * s, b.x + 14 * s, b.y + 6 * s, 1.6f * s, Color(0xFFEEEEEE)); return
        }
        oval(b.x + 3 * s, b.y + 3 * s, 14 * s, 7 * s, Color(0xFF141418)); oval(b.x + 1 * s, b.y + 1 * s, 12 * s, 5 * s, Color(0xFF26262E))
        cizgi(b.x - 9 * s, b.y + 7 * s, b.x + 16 * s, b.y + 7 * s, 2 * s, Color(0xFFD8D8D8))
    }
    kemikCiz(o.kemik("solUyluk")); kemikCiz(o.kemik("solBaldir")); ayak(o.kemik("solBaldir"))
    kemikCiz(o.kemik("solUstKol")); kolluk(o.kemik("solUstKol")); kemikCiz(o.kemik("solOnKol")); el(o.kemik("solOnKol"))
    val ten = tenRengi(o, o.govdeYanik)
    val omuzRenk = if (G.ust > 0) lerp(kumas, KOMUR, o.govdeYanik * .8f) else ten
    if (!o.kemik("solUstKol").c.ayrik) daire(o.solOmuz.x, o.solOmuz.y, (if (G.ust > 0) 12f else 10f) * s * (if (K) .9f else 1f), omuzRenk)

    // gövde
    val e = o.eksen()
    val oS = o.solOmuz; val oG = o.sagOmuz; val kS = o.solKalca; val kG = o.sagKalca
    val bel = if (K) 34f else 33f; val yan = if (K) 32f else 40f
    val b1 = o.gD(-bel, -40f); val b2 = o.gD(bel, -40f); val u70 = o.gD(0f, 66f); val r42 = o.gD(yan, 4f); val l42 = o.gD(-yan, 4f)
    val kw = (kG.x - kS.x) * (if (K) .6f else .35f)
    val pant = Path().apply { moveTo(b1.x, b1.y); lineTo(b2.x, b2.y); lineTo(kG.x + kw, kG.y); lineTo(kS.x - kw, kS.y); close() }
    drawPath(pant, altRenk); drawPath(pant, lerp(altRenk, Color.Black, .4f), style = Stroke(3f))
    val govde = Path().apply {
        moveTo(oS.x, oS.y); quadraticTo(u70.x, u70.y, oG.x, oG.y); quadraticTo(r42.x, r42.y, b2.x, b2.y); lineTo(b1.x, b1.y); quadraticTo(l42.x, l42.y, oS.x, oS.y); close()
    }
    drawPath(govde, rg(o.gD(-8f, 14f), 62 * s, lerp(ten, Color.White, .12f), ten, lerp(ten, Color.Black, .25f)))
    val giysi = G.ust > 0
    val kumasY = lerp(kumas, KOMUR, o.govdeYanik * .8f)
    if (giysi) {
        drawPath(govde, rg(o.gD(-8f, 14f), 62 * s, lerp(kumasY, Color.White, .14f), kumasY, lerp(kumasY, Color.Black, .3f)))
        clipPath(govde) { yer(o.gD(0f, 0f).x, o.gD(0f, 0f).y, derece(e[3], e[2])) { giysiDetay(G.ust, kumasY, ten, s, K) } }
    }
    drawPath(govde, lerp(if (giysi) kumasY else ten, Color.Black, .45f), style = Stroke(2.4f * s))
    val mrk = o.gD(0f, 0f)
    yer(mrk.x, mrk.y, derece(e[3], e[2])) {
        val gl = lerp(ten, Color.Black, .3f).copy(alpha = if (K) .3f else .5f)
        if (!giysi) {
            for (sx in listOf(-1f, 1f)) yol(Path().apply { moveTo(sx * 5 * s, -52 * s); quadraticTo(sx * 18 * s, -48 * s, sx * 30 * s, -51 * s) }, 1.6f * s, gl)
            if (!K) for (sx in listOf(-1f, 1f)) drawArc(gl, 20f, 140f, false, Offset(sx * 15 * s - 15 * s, -44 * s), Size(30 * s, 22 * s), style = Stroke(1.8f * s))
            cizgi(0f, -30 * s, 0f, 26 * s, 1.4f * s, gl)
            if (!K) for (yy in listOf(-12f, 0f, 12f)) for (sx in listOf(-1f, 1f)) cizgi(sx * 3 * s, yy * s, sx * 12 * s, yy * s + 1.5f * s, 1.3f * s, gl)
            oval(0f, 24 * s, 2 * s, 2.6f * s, lerp(ten, Color.Black, .5f))
        }
        if (K && !giysi) {
            // spor üstü
            val ustRenk = lerp(Color(0xFFC2365A), KOMUR, o.govdeYanik * .8f)
            cizgi(-25 * s, -46 * s, -20 * s, -57 * s, 4 * s, ustRenk); cizgi(25 * s, -46 * s, 20 * s, -57 * s, 4 * s, ustRenk)
            val ust = Path().apply {
                moveTo(-28 * s, -47 * s); quadraticTo(-14 * s, -30 * s, 0f, -33 * s); quadraticTo(14 * s, -30 * s, 28 * s, -47 * s)
                lineTo(33 * s, -22 * s); quadraticTo(33 * s, -10 * s, 31 * s, -4 * s); lineTo(-31 * s, -4 * s); quadraticTo(-33 * s, -10 * s, -33 * s, -22 * s); close()
            }
            drawPath(ust, ustRenk); drawPath(ust, Color(0xFF7E1C38), style = Stroke(1.6f * s))
            cizgi(-29 * s, -8 * s, 29 * s, -8 * s, 3 * s, Color(0x2EFFFFFF))
            yol(Path().apply { moveTo(-20 * s, -36 * s); quadraticTo(-8 * s, -24 * s, 0f, -27 * s) }, 1.6f * s, Color(0x38FFFFFF))
        }
        if (o.govdeYanik > .4f) for (i in 0..7) daire(((i * 37) % 50 - 25) * s, ((i * 53) % 80 - 40) * s, 3 * s, Color(0xFFFF7A2A).copy(alpha = ((o.govdeYanik - .4f) * (.4f + .6f * abs(sin(t * 5 + i)))).coerceIn(0f, 1f)))
        // bıçak ve testere kesikleri
        for (y in o.yaralar) {
            if (y.pts.size < 2) continue
            val a = y.ac
            val p = Path().apply { y.pts.forEachIndexed { i, q -> if (i == 0) moveTo(q.x * s, -q.y * s) else lineTo(q.x * s, -q.y * s) } }
            yol(p, (2.4f + (if (y.testere) 6f else 3.6f) * a) * s, lerp(ten, Color.Black, .55f))
            yol(p, (1.4f + (if (y.testere) 4.5f else 2.6f) * a) * s, if (kansiz) Color(0xFF8A8A95) else Color(0xFFB0303A))
            yol(p, (.5f + (if (y.testere) 2f else 1.1f) * a) * s, if (kansiz) Color(0xFF55555F) else Color(0xFF2A0000))
            if (!kansiz) for (d in y.ak) if (d.l > .5f) {
                cizgi(d.u * s, -d.v * s, d.u * s, -d.v * s + d.l * s, (1.8f - d.l / d.m * .6f) * s, KAN); daire(d.u * s, -d.v * s + d.l * s, 1.4f * s, KAN)
            }
        }
        // açılan karın: kesik yönünde, deri kanatları geriye kıvrılır
        val k = o.kesi
        if (k != null && o.acik > .02f) {
            val a = o.acik; val cx = k.x * s; val cy = k.y * s; val ca = cos(k.a); val sa = sin(k.a); val lh = k.L / 2 * s; val wd = max(.8f * s, 30 * a * s)
            fun elips(ek: Float) = Path().apply {
                for (i in 0..44) {
                    val q = i / 44f * PI.toFloat() * 2; val px = cos(q) * (lh + ek * .35f); val py = sin(q) * (wd + ek)
                    val X = cx + px * ca - py * sa; val Y = cy + px * sa + py * ca
                    if (i == 0) moveTo(X, Y) else lineTo(X, Y)
                }
                close()
            }
            drawPath(elips(15 * a * s), Color(0x4D000000))
            val kanat = elips(12.5f * a * s)
            drawPath(kanat, if (kansiz) Color(0xFFA8A8B4) else Color(0xFFD9A07E)); drawPath(kanat, lerp(ten, Color.Black, .35f), style = Stroke(2.2f * s))
            drawPath(elips(6.5f * a * s + 1.2f * s), if (kansiz) Color(0xFF9A9AA8) else YAG)
            drawPath(elips(3 * a * s + .6f * s), if (kansiz) Color(0xFF6A6A75) else KASR)
            val delik = elips(0f)
            clipPath(delik) {
                drawRect(if (kansiz) Color(0xFF3A3A44) else Color(0xFF3A0606), Offset(-60 * s, -70 * s), Size(120 * s, 140 * s))
                if (!kansiz) govdeIci(o, t)
                else for (i in 0..6) cizgi(-30 * s, -48 * s + i * 7.5f * s, 30 * s, -46 * s + i * 7.5f * s, 3 * s, Color(0xFFBDBDC8))
                drawRect(Brush.radialGradient(0f to Color.Transparent, .7f to Color(0x40000000), 1f to (if (kansiz) Color(0x99000000) else Color(0xCC3C0000)), center = Offset(cx, cy), radius = max(max(lh, wd), 1f)), Offset(-60 * s, -70 * s), Size(120 * s, 140 * s))
            }
            drawPath(delik, if (kansiz) Color(0xFF55555F) else Color(0xE65A0000), style = Stroke(1.2f * s))
        }
        if (o.zirhCan > 0) zirhCiz(s, o.zirhCan, o.zirhIz)
    }
    for (iz in o.govdeIz) { val w = o.gD(iz.u, iz.v); izCiz(w.x, w.y, iz, s, kansiz) }
    cizgi(b1.x, b1.y, b2.x, b2.y, 7 * s, if (K) Color(0xFF2A2438) else Color(0xFF3B2A1E))
    if (!K || G.ust == 3) drawRect(Color(0xFFD4B04A), Offset((b1.x + b2.x) / 2 - 5 * s, (b1.y + b2.y) / 2 - 4 * s), Size(10 * s, 8 * s), style = Stroke(2 * s))

    // boyun ve kafa
    kemikCiz(o.kemik("boyun"))
    if (!o.kafaYok) {
        val k = o.kafa; val r = o.kafaR
        val bn = o.kemik("boyun").c.b
        val aciK = derece(k.y - bn.y, k.x - bn.x) + 90f
        val tk = tenRengi(o, o.kafaYanik)
        val ifade = o.ifade()
        val dx = o.isaretX - k.x; val dy = o.isaretY - k.y; val dl = max(hypot(dx, dy), 1f)
        val rad = Math.toRadians(-aciK.toDouble()).toFloat()
        val bx = (dx * cos(rad) - dy * sin(rad)) / dl; val by = (dx * sin(rad) + dy * cos(rad)) / dl
        val sac = lerp(G.sacR(K), KOMUR, o.kafaYanik * .6f); val stil = G.stil(K); val foto = o.foto
        yer(k.x, k.y, aciK) {
            if (foto == null && o.kafaYanik < .7f) sacCiz(stil, sac, r, s, true)
            for (sx in listOf(-1f, 1f)) { daire(sx * r * .9f, r * .05f, r * .2f, lerp(tk, Color.Black, .3f)); daire(sx * r * .9f, r * .05f, r * .11f, lerp(tk, Color.Black, .45f)) }
            oval(0f, 0f, r * .9f + 2f * s, r + 2f * s, lerp(tk, Color.Black, .45f))
            oval(0f, 0f, r * .9f, r, rg(Offset(-r * .3f, -r * .3f), r * 1.4f, lerp(tk, Color.White, .15f), tk, lerp(tk, Color.Black, .2f)))
            if (!K) drawArc(Color(0x22301A10), 20f, 140f, false, Offset(-r * .75f, r * .1f), Size(r * 1.5f, r * .85f), style = Stroke(r * .14f))
            if (ifade == Ifade.Sok) for (i in 0..10) {
                val a = (200 + i * 14) * PI.toFloat() / 180; val l = r * (1.5f + sin(t * 40 + i) * .12f)
                cizgi(cos(a) * r * .8f, sin(a) * r * .8f, cos(a) * l, sin(a) * l, 3.5f * s, sac)
            }
            if (foto != null) fotoYuz(foto, o.yuzVeri(), r, t)
            else {
                if (o.kafaYanik < .7f) sacCiz(stil, sac, r, s, false)
                else for (i in 0..6) daire(-r * .6f + i * r * .2f, -r * .75f, r * .08f, Color(0xFF1A1008))
                yuz(o.yuzVeri(), r, t, bx, by)
            }
            if (o.kaskCan > 0) kaskCiz(r, s, o.kaskCan, o.kaskIz)
            if (o.kafaYanik > .3f) oval(0f, 0f, r * .9f, r, KOMUR.copy(alpha = ((o.kafaYanik - .3f) * .6f).coerceIn(0f, 1f)))
            if (o.kafaHasar >= 60 && !kansiz) yol(Path().apply { moveTo(-r * .1f, -r); lineTo(r * .1f, -r * .6f); lineTo(-r * .05f, -r * .3f); lineTo(r * .15f, -r * .05f) }, 3f * s, KAN_KOYU)
            if (ifade == Ifade.Sersem) for (i in 0..2) { val a = t * 4 + i * 2.09f; yildiz(cos(a) * r * .9f, -r * 1.25f + sin(a) * r * .2f, r * .14f, Color(0xFFFFD34D)) }
        }
        for (iz in o.kafaIz) izCiz(k.x + iz.u * s, k.y + iz.v * s, iz, s, kansiz)
    }

    kemikCiz(o.kemik("sagUyluk")); kemikCiz(o.kemik("sagBaldir")); ayak(o.kemik("sagBaldir"))
    if (!o.kemik("sagUstKol").c.ayrik) daire(o.sagOmuz.x, o.sagOmuz.y, (if (G.ust > 0) 12f else 10f) * s * (if (K) .9f else 1f), omuzRenk)
    kemikCiz(o.kemik("sagUstKol")); kolluk(o.kemik("sagUstKol")); kemikCiz(o.kemik("sagOnKol")); el(o.kemik("sagOnKol"))
    for (k in o.kemikler) if (k.c.ayrik && !k.c.kopuk) {
        val boyunMu = k.ad == "boyun"
        val uc = if (boyunMu) k.c.b else k.c.a; val diger = if (boyunMu) k.c.a else k.c.b
        guduk(uc.x, uc.y, k.w, derece(uc.y - diger.y, uc.x - diger.x), kemikRenk(k), kansiz, t)
        k.kok?.let { kk -> if (!boyunMu) guduk(kk.x, kk.y, k.w, derece(kk.y - o.orta.y, kk.x - o.orta.x), kemikRenk(k), kansiz, t) }
    }
    if (o.kafaYok || o.kemik("boyun").c.ayrik) guduk(o.boyun.x, o.boyun.y, 22 * s, derece(e[1], e[0]) + 180f, ten, kansiz, t)

    // dışarıdaki organlar, bağırsaklar ve damar bağları (gövdenin önünde)
    for (org in o.organlar) {
        val b = org.bag ?: continue
        val p = org.pts[0]; val a = o.gD(b.u, b.v); val d = hypot(p.x - a.x, p.y - a.y); val th = max(.3f, 1 - d / (160 * s))
        val nx = -(p.y - a.y) / max(d, 1f); val ny = (p.x - a.x) / max(d, 1f); val mx = (a.x + p.x) / 2; val my = (a.y + p.y) / 2 + 16 * s * th
        for ((off, w, col) in listOf(Triple(0f, 5.5f, Color(0xFF4A0A0A)), Triple(-1.6f, 3f, Color(0xFFB02A2A)), Triple(1.8f, 2.6f, Color(0xFF34509A)))) {
            yol(Path().apply { moveTo(a.x + nx * off * s, a.y + ny * off * s); quadraticTo(mx + nx * off * s, my + ny * off * s, p.x + nx * off * s, p.y + ny * off * s) }, w * s * th, col)
        }
        daire(a.x, a.y, 3 * s, KAN_KOYU)
    }
    for (org in o.organlar) if (org.tur == OT.Ince || org.tur == OT.Kalin) zincirCiz(org)
    for (org in o.organlar) if (org.tur != OT.Ince && org.tur != OT.Kalin) {
        val p = org.pts[0]
        yer(p.x, p.y, org.aci, org.ayna) { organSekil(org.tur, org.boy, t, org.atis > 0 || (org.bag != null && org.tur == OT.Kalp && !o.olu)) }
    }

    for (u in o.ucanlar) yer(u.x, u.y, u.a) {
        val al = (u.omur / 1.5f).coerceIn(0f, 1f)
        if (al < 1f) drawContext.canvas.saveLayer(Rect(-80 * s, -80 * s, 80 * s, 80 * s), Paint().apply { alpha = al })
        if (u.tur == 0) translate(0f, o.kafaR * .55f) { kaskCiz(o.kafaR, s, 10f, o.kaskIz, false) }
        else { drawRoundRect(Color(0xFF4A533C), Offset(-13 * s, -14 * s), Size(26 * s, 28 * s), CornerRadius(4 * s)); drawRoundRect(Color(0xFF1C2018), Offset(-13 * s, -14 * s), Size(26 * s, 28 * s), CornerRadius(4 * s), style = Stroke(1.4f * s)); daire(-9 * s, -10 * s, 1.2f * s, Color(0xFFB8BDA8)); daire(9 * s, 10 * s, 1.2f * s, Color(0xFFB8BDA8)) }
        if (al < 1f) drawContext.canvas.restore()
    }
    for (b in o.bombalar) {
        daire(b.x, b.y, 14 * s, Color(0xFF1B1B20)); daire(b.x - 5 * s, b.y - 5 * s, 4 * s, Color.White.copy(alpha = .25f))
        cizgi(b.x + 6 * s, b.y - 10 * s, b.x + 12 * s, b.y - 20 * s, 3 * s, Color(0xFF8A6A3A))
        daire(b.x + 12 * s, b.y - 21 * s, 5 * s, if (sin(t * 40) > 0) Color(0xFFFFD34D) else Color(0xFFFF6A00))
        if (b.sure < .6f && sin(t * 60) > 0) daire(b.x, b.y, 20 * s, Color.Red.copy(alpha = .4f))
    }
}

private fun DrawScope.efektCiz(o: KuklaOyun, olcer: TextMeasurer) {
    val s = o.s
    for (e in o.efektler) {
        val f = (e.omur / e.omur0).coerceIn(0f, 1f)
        when (e.tur) {
            0 -> { cizgi(e.x, e.y, e.x2, e.y2, 7 * s * f, Color.White.copy(alpha = .25f * f)); cizgi(e.x, e.y, e.x2, e.y2, 2.5f * s * f, Color.White.copy(alpha = .9f * f)) }
            1 -> {
                val k = 1 - f
                val aci = if (k < .45f) -70f + k / .45f * 70f else 0f
                yer(e.x, e.y, aci) {
                    cizgi(0f, 0f, 46 * s, -46 * s, 6 * s, Color(0xFF6B4A2E))
                    yer(0f, 0f, 45f) { drawRect(Color(0xFF5A5F68), Offset(-16 * s, -10 * s), Size(32 * s, 20 * s)); drawRect(Color(0x55FFFFFF), Offset(-16 * s, -10 * s), Size(32 * s, 5 * s)) }
                }
            }
            2 -> { cizgi(e.x, e.y, e.x2, e.y2, 3 * s, Color(0xFFFFE6A0).copy(alpha = f)); cizgi(e.x, e.y, e.x2, e.y2, 1.2f * s, Color.White.copy(alpha = f)) }
            3 -> { val R = (if (e.metin == "büyük") 160f else 50f) * s * (1 - f); drawCircle(Color.White.copy(alpha = .5f * f), max(R, .1f), Offset(e.x, e.y), style = Stroke(4 * s * f + .5f)) }
            4 -> {
                val y = e.y - (1 - f) * 50 * s
                val a = min(1f, f * 2)
                val m = olcer.measure(e.metin, TextStyle(color = e.renk.copy(alpha = a), fontSize = 18.sp, fontWeight = FontWeight.Black))
                drawText(m, Color.Black.copy(alpha = a * .6f), Offset(e.x - m.size.width / 2 + 2, y - m.size.height / 2 + 2))
                drawText(m, topLeft = Offset(e.x - m.size.width / 2, y - m.size.height / 2))
            }
            5 -> daire(e.x, e.y, 16 * s * f, Color(0xFFFFE680).copy(alpha = f))
            6 -> {
                // saplanan bıçak: içeri girer, çıkar
                val k = 1 - f; val d = if (k < .35f) k / .35f else 1 - (k - .35f) / .65f; val gir = d * 14 * s; val al = min(1f, f * 3)
                yer(e.x, e.y, -40f) {
                    val x0 = -gir
                    val bicak = Path().apply { moveTo(x0, 0f); lineTo(x0 + 36 * s, -4.5f * s); lineTo(x0 + 36 * s, 3 * s); close() }
                    drawPath(bicak, Color(0xFFD6DCE4).copy(alpha = al)); drawPath(bicak, Color(0xFF8A929C).copy(alpha = al), style = Stroke(1 * s))
                    cizgi(x0 + 4 * s, -.5f * s, x0 + 34 * s, -3 * s, 1 * s, Color.White.copy(alpha = .7f * al))
                    drawRect(Color(0xFF2A2A30).copy(alpha = al), Offset(x0 + 36 * s, -6 * s), Size(4 * s, 12 * s))
                    drawRect(Color(0xFF4A3020).copy(alpha = al), Offset(x0 + 40 * s, -4 * s), Size(22 * s, 8 * s))
                    if (!o.kansiz && d > .2f) cizgi(x0, 0f, x0 + gir + 4 * s, 0f, 2.2f * s, KAN.copy(alpha = al))
                }
            }
        }
    }
    o.testereP?.let { p ->
        yer(p.x, p.y, o.testereAci) {
            daire(0f, 0f, 22 * s, Color(0xFF8A9099))
            for (i in 0 until 16) {
                val a = i * PI.toFloat() / 8
                drawPath(Path().apply { moveTo(cos(a) * 21 * s, sin(a) * 21 * s); lineTo(cos(a + .2f) * 27 * s, sin(a + .2f) * 27 * s); lineTo(cos(a + .38f) * 21 * s, sin(a + .38f) * 21 * s); close() }, Color(0xFFC9CED6))
            }
            daire(0f, 0f, 16 * s, Color(0xFFB0B6BF)); daire(0f, 0f, 5 * s, Color(0xFF3A3F48))
            for (i in 0..2) { val a = i * 2.09f; cizgi(cos(a) * 7 * s, sin(a) * 7 * s, cos(a) * 14 * s, sin(a) * 14 * s, 1.5f * s, Color(0x66000000)) }
        }
    }
    o.sokP?.let { p ->
        val h = o.sokHedef
        if (h != null) {
            val ark = Path().apply {
                moveTo(p.x, p.y)
                for (i in 1..7) { val f = i / 8f; lineTo(p.x + (h.x - p.x) * f + (Random.nextFloat() - .5f) * 26 * s, p.y + (h.y - p.y) * f + (Random.nextFloat() - .5f) * 26 * s) }
                lineTo(h.x, h.y)
            }
            yol(ark, 6 * s, Color(0x557FD3FF)); yol(ark, 2 * s, Color.White)
        }
        daire(p.x, p.y, 10 * s, Color(0x667FD3FF)); daire(p.x, p.y, 4 * s, Color.White)
    }
}

// konuşma balonu: yazı daktilo gibi akar
private fun DrawScope.balonCiz(o: KuklaOyun, olcer: TextMeasurer) {
    val z = o.soz ?: return
    if (o.kafaYok) return
    val hd = o.kafa; val r = o.kafaR
    val stil = TextStyle(color = Color(0xFF15171D), fontSize = 14.sp, fontWeight = FontWeight.Bold)
    val enFazla = (190.dp.toPx()).toInt()
    val tam = olcer.measure(z.m, stil, constraints = Constraints(maxWidth = enFazla))
    val pad = 11.dp.toPx(); val ust = 64.dp.toPx()
    val bw = tam.size.width + pad * 2; val bh = tam.size.height + pad * 1.4f
    val bx = (hd.x - bw / 2).coerceIn(6f, max(6f, size.width - bw - 6f)); val by = max(ust, hd.y - r * 1.25f - bh - 14 * o.s)
    val pop = min(1f, z.t / .16f); val sol = if (z.t > z.sure - .3f) max(0f, (z.sure - z.t) / .3f) else 1f; val sc = .6f + .4f * yumusak(pop)
    val tx = hd.x.coerceIn(bx + 14, bx + bw - 14)
    withTransform({ scale(sc, sc, Offset(tx, by + bh)) }) {
        drawRoundRect(Color.Black.copy(alpha = .35f * sol), Offset(bx + 2, by + 3), Size(bw, bh), CornerRadius(14.dp.toPx()))
        drawRoundRect(Color.White.copy(alpha = sol), Offset(bx, by), Size(bw, bh), CornerRadius(14.dp.toPx()))
        drawPath(Path().apply { moveTo(tx - 7, by + bh - 1); lineTo(tx + 7, by + bh - 1); lineTo(hd.x + (tx - hd.x) * .2f, min(by + bh + 12 * o.s, hd.y - r)); close() }, Color.White.copy(alpha = sol))
        val n = min(z.m.length, (z.t * 34).toInt())
        if (n > 0) {
            val yazilan = olcer.measure(z.m.substring(0, n), stil.copy(color = stil.color.copy(alpha = sol)), constraints = Constraints(maxWidth = enFazla))
            drawText(yazilan, topLeft = Offset(bx + pad, by + pad * .7f))
        }
    }
}


// Şok anında röntgen: iskelet görünür
private fun DrawScope.iskeletCiz(o: KuklaOyun) {
    val s = o.s
    val parlak = Color(0xFFE8F6FF); val hale = Color(0x557FD3FF)
    for (k in o.kemikler) if (!k.c.kopuk) {
        val a = k.c.a; val b = k.c.b
        cizgi(a.x, a.y, b.x, b.y, k.w * .55f, hale); cizgi(a.x, a.y, b.x, b.y, k.w * .22f, parlak)
        daire(a.x, a.y, k.w * .2f, parlak); daire(b.x, b.y, k.w * .2f, parlak)
    }
    val e = o.eksen(); val m = o.gD(0f, 0f)
    yer(m.x, m.y, Math.toDegrees(atan2(e[3].toDouble(), e[2].toDouble())).toFloat()) {
        cizgi(0f, -56 * s, 0f, 50 * s, 6 * s, hale); for (i in 0..12) daire(0f, -54 * s + i * 8.5f * s, 2.6f * s, parlak)
        for (i in 0..6) for (yon in listOf(-1f, 1f)) { val y = -48 * s + i * 7.5f * s; yol(Path().apply { moveTo(yon * 3 * s, y); quadraticTo(yon * 36 * s, y + 2 * s, yon * 30 * s, y + 14 * s) }, 2.2f * s, parlak) }
        oval(0f, 50 * s, 26 * s, 10 * s, hale); drawOval(parlak, Offset(-24 * s, 42 * s), Size(48 * s, 16 * s), style = Stroke(2.4f * s))
    }
    if (!o.kafaYok) {
        val k = o.kafa; val r = o.kafaR
        drawOval(parlak, Offset(k.x - r * .82f, k.y - r * .92f), Size(r * 1.64f, r * 1.7f), style = Stroke(2.6f * s))
        daire(k.x - r * .32f, k.y, r * .17f, Color(0xFF0A1A2A)); daire(k.x + r * .32f, k.y, r * .17f, Color(0xFF0A1A2A))
        for (i in 0..5) cizgi(k.x - r * .3f + i * r * .12f, k.y + r * .5f, k.x - r * .3f + i * r * .12f, k.y + r * .68f, 2 * s, parlak)
    }
}

private fun DrawScope.parcaCiz(o: KuklaOyun) {
    for (p in o.parcalar) {
        when (p.tur) {
            0 -> {
                val v = hypot(p.vx, p.vy); val l = min(v * .012f, p.boy * 3)
                cizgi(p.x - p.vx / max(v, 1f) * l, p.y - p.vy / max(v, 1f) * l, p.x, p.y, p.boy * 1.6f, KAN)
                daire(p.x - p.boy * .2f, p.y - p.boy * .2f, p.boy * .4f, KAN_ACIK.copy(alpha = .6f))
            }
            1 -> daire(p.x, p.y, p.boy * (2 - p.omur / p.omur0), Color(0xFF3A3A40).copy(alpha = (p.omur / p.omur0).coerceIn(0f, 1f) * .45f))
            2 -> cizgi(p.x, p.y, p.x - p.vx * .02f, p.y - p.vy * .02f, p.boy, Color(0xFFFFD27A).copy(alpha = (p.omur / p.omur0).coerceIn(0f, 1f)))
            3 -> {
                val f = (p.omur / p.omur0).coerceIn(0f, 1f)
                daire(p.x, p.y, p.boy * (.6f + f * .6f), lerp(Color(0xFFFF3A00), Color(0xFFFFE070), f).copy(alpha = f * .85f))
                daire(p.x, p.y, p.boy * f * .45f, Color(0xFFFFF6C0).copy(alpha = f))
            }
            4 -> drawRect(Color(0xFFD4A84A), Offset(p.x - p.boy, p.y - p.boy * .5f), Size(p.boy * 2, p.boy))
            else -> daire(p.x, p.y, p.boy * .8f, Color(0xFFFFE680))
        }
    }
}


// ============================================================================
//  ULTİ MOD: ameliyat sedyesi
// ============================================================================
enum class UAlet(val emoji: String, val ad: String, val ipucu: String) {
    Nester("🔪", "Neşter", "Kaydır: kes. Uzun kesik karnı/göğsü açar"),
    Tut("✋", "Tut", "Organı tut, çek, tepsiye at"),
    Sok("⚡", "Şok", "Dokun: defibrilatör (canlandırır)"),
    Tokat("👋", "Tokat", "Yüzüne dokun"),
}

private val IYELIK_U = mapOf("kalp" to "kalbim", "akciger" to "akciğerim", "karaciger" to "karaciğerim", "mide" to "midem", "pankreas" to "pankreasım",
    "bobrek" to "böbreğim", "mesane" to "mesanem", "dalak" to "dalağım", "safra" to "safra kesem", "ince" to "ince bağırsağım", "kalin" to "kalın bağırsağım")
private val ORGAN_U = mapOf("kalp" to "KALP", "akciger" to "AKCİĞER", "karaciger" to "KARACİĞER", "safra" to "SAFRA KESESİ", "mide" to "MİDE", "dalak" to "DALAK",
    "pankreas" to "PANKREAS", "bobrek" to "BÖBREK", "mesane" to "MESANE", "ince" to "İNCE BAĞIRSAK", "kalin" to "KALIN BAĞIRSAK")
private val SOZ_U = mapOf(
    "selam" to listOf("Neredeyim? Burası hastane mi?", "Doktor? Narkoz verdiniz mi?!", "Bu sedye neden bu kadar soğuk?", "Ameliyat mı olacağım? Kimse bana sormadı!"),
    "nester" to listOf("Neşter mi o?!", "Hissediyorum! Narkoz tutmadı!", "Ahh! Yavaş!", "Orası benim karnım!", "Keskin! Çok keskin!"),
    "karin" to listOf("Karnımı açtın!", "İçimi görüyor musun?", "Rüzgâr giriyor içeri!", "Bu... benim içim mi?!"),
    "gogus" to listOf("Kalbimi görebiliyor musun?", "Kaburgalarımı ayırdın!", "Göğsüm açık kaldı!"),
    "o_kalp" to listOf("Kalbime dokunma!", "Kalbim elinde atıyor!", "O benim tek kalbim!"),
    "o_akciger" to listOf("Nefes... alamıyorum!", "Akciğerim! Hava lazım!"),
    "o_karaciger" to listOf("Karaciğerim! Ona ihtiyacım var!", "Karaciğer kocaman ya!"),
    "o_safra" to listOf("Safra kesem patlarsa yandık!", "O yeşil şey ne?!"),
    "o_mide" to listOf("Midem! Daha yeni yemek yemiştim!", "Midem bulanıyor!"),
    "o_dalak" to listOf("Dalak mı? Ne işe yarıyordu o?", "Dalağımı da mı alıyorsun?!"),
    "o_pankreas" to listOf("Pankreas! Şekerim fırlayacak!", "Onun adını bile bilmiyordum!"),
    "o_bobrek" to listOf("Böbreğimi satma!", "Karaborsaya mı götürüyorsun?!", "İki tane var diye birini alma!"),
    "o_mesane" to listOf("Tuvaletim geldi!", "Dikkat! O dolu!"),
    "o_ince" to listOf("Bağırsaklarım metrelerce uzunmuş!", "Çekmeye devam etme!", "Ne kadar uzun bu?!"),
    "o_kalin" to listOf("Dikkat! O dolu!", "Orayı kesme, pişman olursun!", "Kalın bağırsağım!"),
    "damar" to listOf("Damarımı kestin!", "Kan fışkırıyor!", "Tampon! Tampon lazım!"),
    "kopar" to listOf("AAAAH! Kopardın!", "Söktün onu!", "O yerinden çıkmamalıydı!", "ACIYOR!"),
    "tepsi" to listOf("{O} tepside... Geri koyar mısın?", "Organlarımı koleksiyon mu yapıyorsun?!", "{O} gitti!", "Bunları geri dikeceksin değil mi?"),
    "geriTak" to listOf("Geri taktın! Teşekkürler doktor!", "Oh, yerine oturdu.", "Bu sefer düzgün dik!"),
    "diski" to listOf("Iyy! O koku ne?!", "Sedyeyi kirlettin!", "Tuvalete gidecektim zaten...", "Ameliyathane kokuyor!"),
    "mide" to listOf("Midemdekiler döküldü!", "Kahvaltım dışarıda!"),
    "idrar" to listOf("Altıma kaçırdım... ama içeriden!", "Mesanem patladı!"),
    "safra" to listOf("Safra! Her yer yeşil!", "Acı acı bir şey aktı!"),
    "kesik" to listOf("{O}! Kesme onu!", "{O} kanıyor!", "{O} delindi!"),
    "bagirsakKes" to listOf("Bağırsağımı ikiye böldün!", "Şimdi nasıl sindireceğim?!"),
    "sok" to listOf("Bzzzt! Uyandım!", "Kalbim fırladı!", "Elektrik çarptı!"),
    "canlan" to listOf("Geri döndüm!", "Ne oldu? Öldüm mü?", "Işıktan geri çağırdın!"),
    "tokat" to listOf("Uyanığım zaten!", "Ay! Bir de tokat mı?!", "Hasta haklarım var!"),
    "bitkin" to listOf("Başım dönüyor...", "Çok kan kaybettim...", "Gözlerim kararıyor..."),
    "nefes" to listOf("Nefes... alamıyorum...", "Ciğerlerim nerede?!"),
    "olumsuz" to listOf("Kalbim yok ama yaşıyorum?!", "Ölemiyorum bile!", "Bu nasıl ölümsüzlük?!"),
    "bos" to listOf("Bitirdin mi doktor?", "Dikiş atacak mısın?", "Sigortam bunu karşılıyor mu?", "Kapatır mısın artık?", "Ameliyat ne zaman bitiyor?"),
    "olum" to listOf("Ahh... son sözüm...", "Veda vakti...", "Işığı görüyorum..."),
)

private class UOrgan(val tur: String, val x: Float, val y: Float, val b: Float, val r: Float, val bolge: Char, val aci: Float, val ayna: Boolean, val ax: Float, val ay: Float) {
    var px = x; var py = y; var durum = "ic"; var kop = false; val kesik = ArrayList<FloatArray>(); var ger = 0f; var atis = 0f
}
private class UPar(var x: Float, var y: Float, var z: Float, val vx: Float, val vy: Float, var vz: Float, val tur: Int, val b: Float)
private class ULeke(val x: Float, val y: Float, val r: Float, val tur: Int, val ic: Boolean)
private class UKesik { val pts = ArrayList<Offset>(); var ac = 0f }
private class UFis(val x: Float, val y: Float, var t: Float)
private class USiz(val tur: Int, val q: UOrgan?, val u: Float, val v: Float, var t: Float)
private class UZaman(val x: Float, val y: Float, var t: Float)
private class UEfk(val tur: Int, val x: Float, val y: Float, val m: String, val renk: Color, var t: Float, val t0: Float)
private class UTepsi(val q: UOrgan?, val tur: String, val ayna: Boolean, val aci: Float, val x: Float, val y: Float, var atis: Float)
private class UNok(var x: Float, var y: Float) { var ox = x; var oy = y; var ic = true; var gizli = false }
private class UKes(var son: Offset) { var uzK = 0f; var uzG = 0f; var deri: UKesik? = null; val org = HashSet<UOrgan>() }

private val ORG_U = listOf(
    UOrgan("bobrek", -48f, 16f, 15f, 16f, 'k', 0f, false, -12f, 14f), UOrgan("bobrek", 48f, 16f, 15f, 16f, 'k', 0f, true, 12f, 14f),
    UOrgan("pankreas", 6f, 6f, 18f, 15f, 'k', -8f, false, 0f, 14f), UOrgan("dalak", 52f, -10f, 12f, 14f, 'k', 20f, false, 36f, -6f),
    UOrgan("mide", 28f, -14f, 21f, 22f, 'k', 10f, false, 10f, -26f), UOrgan("karaciger", -30f, -16f, 33f, 28f, 'k', 0f, false, -8f, -20f),
    UOrgan("safra", -12f, 4f, 8f, 10f, 'k', 20f, false, -6f, -4f), UOrgan("mesane", 0f, 78f, 13f, 15f, 'k', 0f, false, 0f, 96f),
    UOrgan("akciger", -42f, -92f, 26f, 24f, 'g', 0f, false, -10f, -100f), UOrgan("akciger", 42f, -92f, 26f, 24f, 'g', 0f, true, 10f, -100f),
    UOrgan("kalp", 10f, -90f, 19f, 20f, 'g', 15f, false, 4f, -124f),
)
private fun orgKopya() = ORG_U.map { UOrgan(it.tur, it.x, it.y, it.b, it.r, it.bolge, it.aci, it.ayna, it.ax, it.ay) }
private val KOLON = listOf(Offset(-56f, 80f), Offset(-60f, 50f), Offset(-60f, 14f), Offset(-40f, 6f), Offset(0f, 12f), Offset(40f, 6f), Offset(60f, 14f), Offset(62f, 50f), Offset(56f, 76f), Offset(34f, 90f), Offset(14f, 92f))
private fun bolgeOf(b: Char) = if (b == 'k') floatArrayOf(0f, 22f, 62f, 66f) else floatArrayOf(0f, -90f, 66f, 40f)
private const val TX = 62f; private const val TY = 110f; private const val TW = 50f; private const val TH = 21f
private fun otOf(t: String) = when (t) { "kalp" -> OT.Kalp; "akciger" -> OT.Akciger; "karaciger" -> OT.Karaciger; "mide" -> OT.Mide; "pankreas" -> OT.Pankreas; "bobrek" -> OT.Bobrek; else -> OT.Mesane }

private class Sedye(val g: Float, val h: Float, val kadin: Boolean, var gor: Gorunum = Gorunum()) {
    val ust = 94f
    val k = min(g / 335f, (h - ust - 6) / 362f)
    val cx = g / 2; val cy = ust + 222 * k
    val kafaR = 38f; val HY = -180f; val s = 1.25f
    var sesli: ((String, Boolean) -> Unit)? = null
    var olay: ((String) -> Unit)? = null
    var foto: ImageBitmap? = null; var selamMetni: String? = null
    var olumsuz = false; var kansiz = false
    var isX = cx; var isY = cy
    var puan = 0
    private val rnd = Random(System.nanoTime())
    private fun R() = rnd.nextFloat()

    var zaman = 0f; var giris = 0f; var agri = 0f; var kanKaybi = 0f; var kafaHasar = 0f; var olu = false; var oluT = 0f; var nefesYok = 0f
    var hr = 78f; var faz = 0f; var nefesF = 0f; val ekg = ArrayDeque<Float>(); var ekgT = 0f
    var acK = 0f; var acKH = 0f; var acG = 0f; var acGH = 0f
    val kesikler = ArrayList<UKesik>(); val lekeler = ArrayList<ULeke>(); var par = ArrayList<UPar>(); val tepsi = ArrayList<UTepsi>()
    var tutOrg: UOrgan? = null; var tutInc = false; var tutH = Offset.Zero
    var soz: Soz? = null; private val sozSon = HashMap<String, Float>(); var bosT = 0f; var sokT = 0f
    var kafaA = 0f; var kafaV = 0f; val kafaIz = ArrayList<UZaman>(); val fiskir = ArrayList<UFis>(); val sizinti = ArrayList<USiz>()
    var koku = 0f; val kokuY = ArrayList<UZaman>(); val efk = ArrayList<UEfk>(); var havuz = 0f; var kes: UKes? = null; var sars = 0f
    private var bitkinDedi = false; private var olumsuzDedi = false; private var nefesDedi = false
    var org = orgKopya()
    var kolon = UOrgan("kalin", 0f, 45f, 1f, 11f, 'k', 0f, false, 0f, 40f)
    val A = Offset(0f, 48f); val L = 8f
    val inc = ArrayList<UNok>(); val incKop = HashSet<Int>(); var kopA = false; var tutI = -1; var incGer = 0f

    init { kur() }

    fun kur() {
        zaman = 0f; giris = 0f; agri = 0f; kanKaybi = 0f; kafaHasar = 0f; olu = false; oluT = 0f; nefesYok = 0f; hr = 78f; faz = 0f; nefesF = 0f
        ekg.clear(); repeat(120) { ekg.addLast(0f) }; ekgT = 0f
        acK = 0f; acKH = 0f; acG = 0f; acGH = 0f; kesikler.clear(); lekeler.clear(); par.clear(); tepsi.clear(); tutOrg = null; tutInc = false
        soz = null; sozSon.clear(); bosT = 0f; sokT = 0f; kafaA = 0f; kafaV = 0f; kafaIz.clear(); fiskir.clear(); sizinti.clear(); koku = 0f; kokuY.clear(); efk.clear()
        havuz = 0f; kes = null; sars = 0f; bitkinDedi = false; olumsuzDedi = false; nefesDedi = false; puan = 0
        org = orgKopya(); kolon = UOrgan("kalin", 0f, 45f, 1f, 11f, 'k', 0f, false, 0f, 40f); org = org + kolon
        inc.clear(); incKop.clear(); kopA = false; tutI = -1; incGer = 0f
        for (i in 0 until 56) {
            val a = i * .9f; val r = 4 + (i % 7) * 3.4f
            inc += UNok(A.x + cos(a) * r, A.y + sin(a) * r * .7f).also { it.ic = i > 0 }
        }
    }

    fun zoomZ() = .58f + .42f * yumusak(min(1f, giris / 1.3f))
    fun yerel(x: Float, y: Float): Offset { val z = zoomZ(); return Offset((x - cx) / (k * z), (y - cy) / (k * z)) }

    fun ifade(): Ifade = when {
        olu -> Ifade.Olu
        sokT > 0 -> Ifade.Sok
        tutOrg != null || tutInc || agri > .9f -> Ifade.Aci
        agri > .35f -> Ifade.Korku
        kanKaybi > .5f || nefesYok > 0 || acK > .3f || acG > .3f -> Ifade.Bitkin
        else -> Ifade.Normal
    }
    fun yuzVeri() = YuzVeri(s, kadin, ifade(), soz, kanKaybi, kafaHasar, kansiz, gor.tenR(), kasRengi(gor, kadin))

    fun konus(kat: String, onc: Int = 0, organ: String? = null) {
        if (olu && kat != "olum") return
        val z = soz; if (z != null && z.t < z.sure && z.onc > onc) return
        if (zaman - (sozSon[kat] ?: -99f) < (if (onc >= 2) .6f else 2.5f)) return
        val liste = (if (kat == "organ") SOZ_U["o_$organ"] else SOZ_U[kat]) ?: return
        var m = liste[rnd.nextInt(liste.size)]
        if (organ != null) { val iy = IYELIK_U[organ] ?: "organım"; m = m.replace("{o}", iy).replace("{O}", iy.replaceFirstChar { it.uppercase(java.util.Locale("tr")) }) }
        sozSon[kat] = zaman; soz = Soz(m, 1.5f + m.length * .06f, onc); bosT = 0f
        sesli?.invoke(m, kadin)
    }
    private fun yazi(x: Float, y: Float, m: String, renk: Color) { efk += UEfk(0, x, y, m, renk, 1.2f, 1.2f) }
    private fun kanSin() = if (olumsuz) .6f else 1f
    private fun kanat(x: Float, y: Float, n: Int, guc: Float = 1f, tur: Int = 0) {
        if (kansiz) return
        repeat(n) {
            val a = R() * PI.toFloat() * 2; val v = (8 + R() * 42) * guc
            par += UPar(x, y, 2 + R() * 4, cos(a) * v, sin(a) * v, (40 + R() * 110) * guc, tur, if (tur == 1) 2.5f + R() * 2.5f else 1 + R() * 1.6f)
            if (tur == 0) kanKaybi = min(kanSin(), kanKaybi + .0007f)
        }
    }
    fun delikte(x: Float, y: Float): Char? {
        for ((bl, a) in listOf('k' to acK, 'g' to acG)) {
            if (a < .15f) continue
            val q = bolgeOf(bl)
            if (((x - q[0]) / (q[2] * a)).pow(2) + ((y - q[1]) / q[3]).pow(2) < 1) return bl
        }
        return null
    }
    private fun deride(x: Float, y: Float) = y > -142 && y < 100 && abs(x) < (if (y < -60) 92 else 80)
    private fun acikMi(bl: Char) = (if (bl == 'k') acK else acG) > .5f
    fun bagli(q: UOrgan) = q.durum == "ic" || q.durum == "geri" || (q.durum == "tut" && !q.kop)
    private fun kolonMes(q: UOrgan, x: Float, y: Float): Float {
        val dx = q.px - q.x; val dy = q.py - q.y; var en = 1e9f
        for (i in 0 until KOLON.size - 1) { val a = KOLON[i]; val b = KOLON[i + 1]; en = min(en, KuklaOyun.segMesafe(x - dx, y - dy, a.x, a.y, b.x, b.y)) }
        return en
    }
    private fun agrit(m: Float) { agri = min(1.6f, agri + m); puan += (m * 20).roundToInt() }
    private fun siz(tur: Int, q: UOrgan?, x: Float, y: Float, t: Float) { sizinti += USiz(tur, q, x - (q?.px ?: 0f), y - (q?.py ?: 0f), t) }

    private fun kopar(q: UOrgan) {
        if (q.kop) return; q.kop = true; q.ger = 0f
        fiskir += UFis(q.ax, q.ay, 3.2f); kanat(q.ax, q.ay, 24, 1.4f); agrit(.9f); sars = .5f
        yazi(q.px, q.py - q.b - 6, "KOPTU!", Color(0xFFFF6B6B)); konus("kopar", 3); olay?.invoke("organ"); kanKaybi = min(kanSin(), kanKaybi + .05f)
    }
    private fun damarKes(q: UOrgan) {
        if (q.kop) return; q.kop = true
        fiskir += UFis(q.ax, q.ay, 2.6f); kanat(q.ax, q.ay, 14, 1.1f); agrit(.5f)
        yazi(q.ax, q.ay - 10, "DAMAR KESİLDİ", Color(0xFFFF8FA3)); konus("damar", 2)
    }
    private fun organKes(q: UOrgan, x: Float, y: Float, a: Float) {
        if (q.kesik.size < 7) q.kesik += floatArrayOf((x - q.px) / q.b, (y - q.py) / q.b, a)
        agrit(.45f); kanat(x, y, 6, .7f)
        when (q.tur) {
            "mide" -> { siz(2, q, x, y, 4f); konus("mide", 2) }
            "safra" -> { siz(3, q, x, y, 3f); konus("safra", 2) }
            "mesane" -> { siz(4, q, x, y, 3.5f); konus("idrar", 2) }
            else -> { siz(0, q, x, y, if (q.tur == "kalp" || q.tur == "karaciger") 5f else 2.5f); konus("kesik", 2, q.tur) }
        }
    }
    private fun kolonKes(q: UOrgan, x: Float, y: Float, a: Float) {
        if (q.kesik.size < 8) q.kesik += floatArrayOf(x - (q.px - q.x), y - (q.py - q.y), a)
        siz(1, q, x, y, 6f); kanat(x, y, 4, .6f); agrit(.5f); koku = min(12f, koku + 7); konus("diski", 3)
        yazi(x, y - 12, "💩", Color(0xFFC8A060))
    }
    private fun tepsiyeKoy(q: UOrgan) {
        q.durum = "tepsi"; q.kop = true
        val n = tepsi.size
        tepsi += UTepsi(q, q.tur, q.ayna, (R() - .5f) * 50, TX - 34 + (n % 5) * 17, TY - 6 + ((n / 5) % 2) * 10, if (q.tur == "kalp") 7f else 0f)
        puan += 50; yazi(TX, TY - 30, (ORGAN_U[q.tur] ?: "") + " ÇIKARILDI", Color(0xFFFFD34D))
        konus("tepsi", 2, q.tur)
        if (q.tur == "karaciger") kanKaybi = min(kanSin(), kanKaybi + .2f)
    }

    // ---------------------------------------------------------------- dokunma
    fun basla(alet: UAlet, sx: Float, sy: Float) {
        val l = yerel(sx, sy); val x = l.x; val y = l.y; tutH = l; bosT = 0f
        when (alet) {
            UAlet.Nester -> kes = UKes(l)
            UAlet.Tut -> {
                for (i in tepsi.indices.reversed()) {
                    val t = tepsi[i]; val q = t.q ?: continue
                    if (hypot(t.x - x, t.y - y) < 12) { tepsi.removeAt(i); q.durum = "tut"; q.px = x; q.py = y; tutOrg = q; return }
                }
                var en: UOrgan? = null; var enI = -1; var ed = 1e9f
                for (q in org) {
                    if (q.durum == "tepsi" || q.durum == "ic") continue
                    val d = if (q === kolon) kolonMes(q, x, y) else hypot(q.px - x, q.py - y)
                    if (d < q.r && d < ed) { ed = d; en = q }
                }
                if (en == null) for (i in inc.indices) {
                    val p = inc[i]; if (p.ic || p.gizli || (i == 0 && !kopA)) continue
                    val d = hypot(p.x - x, p.y - y); if (d < 13 && d < ed) { ed = d; enI = i }
                }
                val bl = delikte(x, y)
                if (en == null && enI < 0 && bl != null && acikMi(bl)) for (q in org) {
                    if (q.durum != "ic" || q.bolge != bl) continue
                    val d = if (q === kolon) kolonMes(q, x, y) else hypot(q.px - x, q.py - y)
                    if (d < q.r && d / q.r < ed) { ed = d / q.r; en = q }
                }
                if (en == null && enI < 0 && bl == 'k' && acikMi('k') && hypot(x - A.x, y - A.y) < 30 && inc.any { it.ic }) {
                    var i = inc.size - 1; while (i > 0 && (inc[i].gizli || !inc[i].ic)) i--
                    if (i > 0) { enI = i; inc[i].ic = false }
                }
                if (enI >= 0 && en == null) { tutI = enI; tutInc = true; konus("organ", 2, "ince"); agrit(.25f); return }
                val q = en ?: return
                if (q.durum == "ic") { konus("organ", 2, q.tur); agrit(.35f); kanat(q.px, q.py, 4, .5f) }
                q.durum = "tut"; tutOrg = q
            }
            UAlet.Sok -> {
                sokT = .5f; sars = .6f; kafaV += (R() - .5f) * 400; efk += UEfk(1, x, y, "", Color.White, .45f, .45f); puan += 10
                if (olu) {
                    val kalp = org.first { it.tur == "kalp" }
                    if (bagli(kalp) || olumsuz) { olu = false; oluT = 0f; kanKaybi = min(kanKaybi, .7f); nefesYok = 0f; hr = 140f; konus("canlan", 3); yazi(x, y - 20, "CANLANDI!", Color(0xFF7FFFA0)) }
                    else yazi(x, y - 20, "KALP YOK!", Color(0xFFFF6B6B))
                } else { agrit(.35f); hr = min(190f, hr + 40); konus("sok", 2) }
            }
            UAlet.Tokat -> {
                if (hypot(x, y - HY) < kafaR * 1.3f) {
                    kafaV += (if (x < 0) 1 else -1) * 220f; kafaIz += UZaman(x, y - HY, 3f); if (kafaIz.size > 6) kafaIz.removeAt(0)
                    agrit(.25f); kafaHasar += 4; efk += UEfk(2, x, y, "", Color.White, .3f, .3f); konus("tokat", 2); puan += 5
                } else if (deride(x, y)) { agrit(.12f); efk += UEfk(2, x, y, "", Color.White, .3f, .3f); konus("tokat", 1) }
            }
        }
    }

    fun tasi(sx: Float, sy: Float): Boolean {
        val l = yerel(sx, sy); tutH = l
        val ks = kes ?: return true
        val x1 = ks.son.x; val y1 = ks.son.y; val x = l.x; val y = l.y
        val Ls = hypot(x - x1, y - y1); if (Ls < 1.5f) return false
        ks.son = l
        val mx = (x1 + x) / 2; val my = (y1 + y) / 2; val a = atan2(y - y1, x - x1)
        for (q in org) {
            if (q.durum == "tepsi") continue
            if (!q.kop && (q.durum != "ic" || acikMi(q.bolge)) && KuklaOyun.kesisir(x1, y1, x, y, q.ax, q.ay, q.px, q.py)) damarKes(q)
            if (q in ks.org || (q.durum == "ic" && !acikMi(q.bolge))) continue
            if (q === kolon) { if (kolonMes(q, mx, my) < 8) { ks.org += q; kolonKes(q, mx, my, a) } }
            else if (KuklaOyun.segMesafe(q.px, q.py, x1, y1, x, y) < q.b * .55f) { ks.org += q; organKes(q, mx, my, a) }
        }
        for (i in 0 until inc.size - 1) {
            val p = inc[i]; val r = inc[i + 1]
            if (i in incKop || p.ic || r.ic || p.gizli || r.gizli) continue
            if (KuklaOyun.kesisir(x1, y1, x, y, p.x, p.y, r.x, r.y)) { incKop += i; kanat(p.x, p.y, 6, .7f); siz(2, null, p.x, p.y, 1.5f); agrit(.4f); konus("bagirsakKes", 2) }
        }
        if (deride(mx, my) && delikte(mx, my) == null) {
            val d = ks.deri ?: UKesik().also { it.pts += Offset(x1, y1); ks.deri = it; kesikler += it; if (kesikler.size > 40) kesikler.removeAt(0) }
            if (d.pts.size < 80) d.pts += l
            if (my > -40) ks.uzK += Ls else ks.uzG += Ls
            agrit(.035f); if (R() < .4f) kanat(mx, my, 1, .35f)
            konus("nester", 1)
        } else ks.deri = null
        return true
    }

    fun bitir() {
        val ks = kes; kes = null
        if (ks != null) {
            if (ks.uzK >= 55 && acKH < 1) { acKH = 1f; konus("karin", 3); puan += 40 }
            if (ks.uzG >= 45 && acGH < 1) { acGH = 1f; konus("gogus", 3); puan += 40 }
            return
        }
        val x = tutH.x; val y = tutH.y
        val tepside = abs(x - TX) < TW + 6 && abs(y - TY) < TH + 8
        if (tutInc) {
            tutInc = false; val i0 = tutI; tutI = -1
            var lo = i0; var hi = i0
            while (lo > 0 && (lo - 1) !in incKop) lo--
            while (hi < inc.size - 1 && hi !in incKop) hi++
            val bagliP = lo == 0 && !kopA
            if (!bagliP && tepside) {
                for (i in lo..hi) inc[i].gizli = true
                val n = tepsi.size
                tepsi += UTepsi(null, "ince", false, (R() - .5f) * 50, TX - 34 + (n % 5) * 17, TY - 6 + ((n / 5) % 2) * 10, 0f)
                puan += 50; konus("tepsi", 2, "ince")
            }
            return
        }
        val q = tutOrg ?: return; tutOrg = null
        when {
            tepside && q.kop -> tepsiyeKoy(q)
            delikte(x, y) == q.bolge -> { if (q.kop) { q.kop = false; konus("geriTak", 2); puan += 20 }; q.durum = "geri" }
            !q.kop -> q.durum = "geri"
            else -> q.durum = "ucus"
        }
    }

    private fun olum(m: String) { if (olu || olumsuz) return; konus("olum", 3); olu = true; olay?.invoke("olum"); oluT = 0f; yazi(0f, HY + 50, m, Color(0xFFFF4D4D)) }
    private fun ekgV(p: Float): Float {
        fun gs(m: Float, w: Float, a: Float) = a * exp(-((p - m) / w).pow(2))
        return gs(.1f, .03f, .12f) + gs(.2f, .008f, -.12f) + gs(.23f, .012f, 1f) + gs(.26f, .01f, -.28f) + gs(.45f, .05f, .22f)
    }

    // ---------------------------------------------------------------- güncelle
    fun guncelle(dt: Float) {
        if (dt <= 0) return
        zaman += dt; giris += dt
        if (zaman > .9f && "selam" !in sozSon) {
            val sm = selamMetni
            if (sm != null) { selamMetni = null; sozSon["selam"] = zaman; soz = Soz(sm, 1.6f + sm.length * .06f, 1); bosT = 0f; sesli?.invoke(sm, kadin) } else konus("selam", 1)
        }
        bosT += dt; if (bosT > 12 && tutOrg == null && !tutInc && kes == null) konus("bos")
        agri = max(0f, agri - dt * .22f); sokT = max(0f, sokT - dt); sars = max(0f, sars - dt * 1.6f); koku = max(0f, koku - dt * .5f)
        acK += (acKH - acK) * min(1f, dt * .9f); acG += (acGH - acG) * min(1f, dt * .9f)
        for (d in kesikler) d.ac = min(1f, d.ac + dt * 1.4f)
        soz?.let { it.t += dt; if (it.t > it.sure) soz = null }
        kafaV += (-kafaA * 60 - kafaV * 7) * dt; kafaA += kafaV * dt
        kafaIz.forEach { it.t -= dt }; kafaIz.removeAll { it.t <= 0 }
        val kalp = org.first { it.tur == "kalp" }; val kalpVar = bagli(kalp)
        val cigerVar = org.any { it.tur == "akciger" && bagli(it) }
        if (!olu) {
            val hedef = 74 + agri * 70 + (if (kanKaybi > .4f) (kanKaybi - .4f) * 120 else 0f) + (if (tutOrg != null || tutInc) 20 else 0)
            hr += (min(200f, hedef) - hr) * min(1f, dt * 1.5f)
            if (!kalpVar && !olumsuz) { oluT += dt; if (oluT > .4f) olum("KALBİ SÖKÜLDÜ!") }
            if (!cigerVar) { nefesYok += dt; if (!nefesDedi) { nefesDedi = true; konus("nefes", 3) }; if (nefesYok > 4 && !olumsuz) olum("NEFESSİZ KALDI") }
            if (kanKaybi >= 1 && !olumsuz) olum("KAN KAYBI")
            if (olumsuz && (!kalpVar || !cigerVar) && !olumsuzDedi) { olumsuzDedi = true; konus("olumsuz", 3) }
            if (kanKaybi > .5f && !bitkinDedi) { bitkinDedi = true; konus("bitkin", 1) }
        } else hr += (0 - hr) * min(1f, dt * 3)
        val bpm = if (kalpVar || olumsuz) hr else 0f
        faz += bpm / 60 * dt; if (!olu && cigerVar) nefesF += dt * (1.5f + agri * 1.3f)
        ekgT += dt
        while (ekgT > 1 / 45f) { ekgT -= 1 / 45f; ekg.removeFirst(); ekg.addLast(if (bpm > 5) ekgV(faz % 1f) else (R() - .5f) * .03f) }
        for (q in org) {
            if (q.durum == "tut" && tutOrg === q) {
                var tx = tutH.x; var ty = tutH.y
                if (!q.kop) {
                    val dx = tx - q.x; val dy = ty - q.y; val d = hypot(dx, dy); val Lm = if (q === kolon) 40f else 55f
                    if (d > Lm) { val f = Lm + (d - Lm) * .3f; tx = q.x + dx / d * f; ty = q.y + dy / d * f; q.ger += dt * (d - Lm) / 70 } else q.ger = max(0f, q.ger - dt)
                    if (q.ger > 1.3f || d > 240) kopar(q)
                    agri = min(1.6f, agri + dt * min(1f, d / 110) * .9f)
                }
                val sp = if (q.kop) 18f else 12f
                q.px += (tx - q.px) * min(1f, dt * sp); q.py += (ty - q.py) * min(1f, dt * sp)
            } else if (q.durum == "geri") {
                q.px += (q.x - q.px) * min(1f, dt * 9); q.py += (q.y - q.py) * min(1f, dt * 9)
                if (hypot(q.x - q.px, q.y - q.py) < 1) { q.px = q.x; q.py = q.y; q.durum = "ic" }
            } else if (q.durum == "ucus") {
                q.px += (TX - q.px) * min(1f, dt * 7); q.py += (TY - q.py) * min(1f, dt * 7)
                if (hypot(TX - q.px, TY - q.py) < 8) tepsiyeKoy(q)
            }
            if (q.kop && q.durum == "ic" && R() < dt * 6) kanat(q.px, q.py, 1, .3f)
        }
        tepsi.forEach { it.atis = max(0f, it.atis - dt) }
        // ince bağırsak zinciri
        val N = inc.size
        fun sabit(i: Int) = i == tutI || (i == 0 && !kopA)
        repeat(2) {
            for (i in 0 until N) {
                val p = inc[i]; if (p.gizli) continue
                if (i == tutI) { p.x += (tutH.x - p.x) * .6f; p.y += (tutH.y - p.y) * .6f; p.ox = p.x; p.oy = p.y; continue }
                if (i == 0 && !kopA) { p.x = A.x; p.y = A.y; continue }
                if (p.ic) continue
                val vx = (p.x - p.ox) * .78f; val vy = (p.y - p.oy) * .78f; p.ox = p.x; p.oy = p.y; p.x += vx; p.y += vy
            }
            repeat(8) {
                for (i in 0 until N - 1) {
                    if (i in incKop) continue
                    val a = inc[i]; val b = inc[i + 1]; if (a.gizli || b.gizli || (a.ic && b.ic)) continue
                    val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); if (d <= L) continue
                    val sa = if (sabit(i)) 0 else 1; val sb = if (sabit(i + 1)) 0 else 1; if (sa + sb == 0) continue
                    val f = (d - L) / d / (sa + sb)
                    if (sa == 1) { a.x += dx * f; a.y += dy * f }; if (sb == 1) { b.x -= dx * f; b.y -= dy * f }
                }
            }
            for (p in inc) if (p.ic && hypot(p.x - A.x, p.y - A.y) > 26) p.ic = false
        }
        if (tutI >= 0) {
            agri = min(1.6f, agri + dt * .25f)
            var lo = tutI; while (lo > 0 && (lo - 1) !in incKop) lo--
            val p = inc[tutI]
            if (lo == 0 && !kopA && inc.none { it.ic && !it.gizli } && hypot(p.x - A.x, p.y - A.y) > tutI * L * 1.04f) {
                incGer += dt
                if (incGer > .7f) { kopA = true; fiskir += UFis(A.x, A.y, 2.5f); kanat(A.x, A.y, 20, 1.2f); agrit(.8f); konus("kopar", 3); yazi(A.x, A.y - 14, "KOPTU!", Color(0xFFFF6B6B)) }
            } else incGer = max(0f, incGer - dt)
        }
        for (f in fiskir) {
            f.t -= dt; val at = max(0f, sin(faz * PI.toFloat() * 2)).pow(2)
            if (!olu && R() < (.4f + at) * f.t * .6f) kanat(f.x, f.y, 1, .4f + at * .8f)
        }
        fiskir.removeAll { it.t <= 0 }
        for (z in sizinti) {
            z.t -= dt
            if (z.q != null && z.q.durum == "tepsi") { z.t = 0f; continue }
            val x = (z.q?.px ?: 0f) + z.u; val y = (z.q?.py ?: 0f) + z.v
            if (!kansiz && R() < dt * (if (z.tur == 1) 9 else 7)) {
                val a = R() * PI.toFloat() * 2; val v = if (z.tur == 1) 10 + R() * 18 else 12 + R() * 30
                par += UPar(x, y, 1f, cos(a) * v, sin(a) * v + (if (z.tur == 1) 8 else 0), 20 + R() * 40, z.tur, if (z.tur == 1) 2.6f + R() * 2.6f else 1.2f + R() * 1.4f)
            }
        }
        sizinti.removeAll { it.t <= 0 }
        if (koku > 0 && R() < dt * 4) kokuY += UZaman(kolon.px - 30 + R() * 60, kolon.py - 10 + R() * 30, 2f)
        kokuY.forEach { it.t -= dt }; kokuY.removeAll { it.t <= 0 }
        for (p in par) { p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt; p.vz -= 520 * dt }
        val kalan = ArrayList<UPar>(par.size)
        for (p in par) {
            if (p.z > 0) { kalan += p; continue }
            val ic = delikte(p.x, p.y)
            if (ic != null && p.tur == 0) havuz = min(1f, havuz + .0025f)
            else { lekeler += ULeke(p.x, p.y, p.b * (1.3f + R() * .8f), p.tur, ic != null); if (lekeler.size > 260) lekeler.removeAt(0) }
        }
        par = if (kalan.size > 500) ArrayList(kalan.takeLast(500)) else kalan
        efk.forEach { it.t -= dt }; efk.removeAll { it.t <= 0 }
    }
}

// ---------------------------------------------------------------- ulti çizim
private fun DrawScope.safraCiz(b: Float) {
    cizgi(0f, -b * .9f, b * .2f, -b * 1.6f, b * .25f, Color(0xFF5E7A2E))
    val p = Path().apply { moveTo(0f, -b); cubicTo(b * .9f, -b * .8f, b * .8f, b * 1.1f, 0f, b * 1.1f); cubicTo(-b * .8f, b * 1.1f, -b * .9f, -b * .8f, 0f, -b); close() }
    drawPath(p, rg(Offset(-b * .3f, -b * .3f), b * 1.4f, Color(0xFFB6D46A), Color(0xFF6F9A32), Color(0xFF3E5C18))); drawPath(p, Color(0xFF2E4410), style = Stroke(b * .08f))
    oval(-b * .25f, -b * .3f, b * .2f, b * .35f, Color(0x4DFFFFFF))
}
private fun DrawScope.dalakCiz(b: Float) {
    val p = Path().apply { moveTo(-b * .2f, -b * 1.2f); cubicTo(b * 1.1f, -b * 1.1f, b * 1.2f, b * 1.1f, 0f, b * 1.25f); cubicTo(-b * .5f, b * .7f, -b * .2f, b * .2f, -b * .45f, 0f); cubicTo(-b * .2f, -b * .3f, -b * .7f, -b * .8f, -b * .2f, -b * 1.2f); close() }
    drawPath(p, rg(Offset(-b * .2f, -b * .4f), b * 1.5f, Color(0xFF9A4A78), Color(0xFF6A2050), Color(0xFF3A0C2C))); drawPath(p, Color(0xFF2A0820), style = Stroke(b * .08f))
    oval(b * .2f, -b * .5f, b * .2f, b * .4f, Color(0x38FFFFFF))
}
private fun kolonYol(dx: Float, dy: Float) = Path().apply {
    moveTo(KOLON[0].x + dx, KOLON[0].y + dy)
    for (i in 1 until KOLON.size - 1) { val a = KOLON[i]; val b = KOLON[i + 1]; quadraticTo(a.x + dx, a.y + dy, (a.x + b.x) / 2 + dx, (a.y + b.y) / 2 + dy) }
    lineTo(KOLON.last().x + dx, KOLON.last().y + dy)
}
private fun DrawScope.kolonCiz(q: UOrgan, dx: Float = q.px - q.x, dy: Float = q.py - q.y) {
    yol(Path().apply { moveTo(KOLON[0].x + dx, KOLON[0].y + dy); quadraticTo(-58 + dx, 92 + dy, -50 + dx, 98 + dy) }, 4f, Color(0xFFC98E80))
    val f = kolonYol(dx, dy)
    yol(f, 18f, Color(0xFF6E3A32)); yol(f, 15f, Color(0xFFC98E80)); yol(f, 4f, Color(0x38FFFFFF))
    for (i in 0 until KOLON.size - 1) {
        val a = KOLON[i]; val b = KOLON[i + 1]; val L = hypot(b.x - a.x, b.y - a.y); val nx = -(b.y - a.y) / L; val ny = (b.x - a.x) / L
        var j = 1; while (j < L / 7) { val t = j * 7 / L; val x = a.x + (b.x - a.x) * t + dx; val y = a.y + (b.y - a.y) * t + dy; cizgi(x + nx * 7, y + ny * 7, x - nx * 7, y - ny * 7, 1.2f, Color(0x8C6E3A32)); j++ }
    }
    for (z in q.kesik) yer(z[0] + dx, z[1] + dy, Math.toDegrees(z[2].toDouble()).toFloat() + 90) { oval(0f, 0f, 4.5f, 7.5f, Color(0xFF3A0A06)); oval(0f, 0f, 3.4f, 6f, Color(0xFF5A3A1A)); oval(-.6f, -1f, 1.4f, 2.2f, Color(0xFF7A5230)) }
}
private fun DrawScope.ulOrgan(U: Sedye, q: UOrgan, olc: Float = 1f) {
    if (q === U.kolon) { kolonCiz(q); return }
    val nefes = if (q.tur == "akciger" && U.bagli(q) && !U.olu) 1 + sin(U.nefesF) * .05f else 1f
    yer(q.px, q.py, q.aci, q.ayna, olc * nefes) {
        when (q.tur) {
            "safra" -> safraCiz(q.b)
            "dalak" -> dalakCiz(q.b)
            else -> organSekil(otOf(q.tur), q.b, if (q.tur == "kalp") U.faz * PI.toFloat() * 2 / 7.5f else U.zaman, q.tur == "kalp" && U.bagli(q) && !U.olu)
        }
        for (kk in q.kesik) yer(kk[0] * q.b, kk[1] * q.b, Math.toDegrees(kk[2].toDouble()).toFloat()) {
            cizgi(-q.b * .3f, 0f, q.b * .3f, 0f, 3.4f, Color(0xFF3A0404))
            cizgi(-q.b * .25f, 0f, q.b * .25f, 0f, 1.4f, when (q.tur) { "mide" -> Color(0xFFC8B040); "safra" -> Color(0xFF4A7A10); "mesane" -> Color(0xFFE8D060); else -> Color(0xFFB01818) })
        }
    }
}
private fun elipsYol(bl: Char, a: Float, ek: Float) = Path().apply { val q = bolgeOf(bl); val rx = max(1.2f, q[2] * a + ek * a); val ry = q[3] + ek * .35f; addOval(Rect(q[0] - rx, q[1] - ry, q[0] + rx, q[1] + ry)) }
private val LEKE_U = listOf(Color(0xCC780808), Color(0xEB5C3A1A), Color(0xBFB2A83C), Color(0xBF5A8C1E), Color(0x80E6CD50))
private val PAR_U = listOf(KAN, Color(0xFF6B4423), Color(0xFFC8B850), Color(0xFF6F9A32), Color(0xCCF0D75A))
private val SAC_KU = Color(0xFF5A3420)

private fun DrawScope.sedyeCiz(U: Sedye, olcer: TextMeasurer) {
    val t = U.zaman; val K = U.kadin; val z = U.zoomZ()
    val tenB = lerp(U.gor.tenR(), SOLGUN, U.kanKaybi * .7f); val tc = tenB; val foto = U.foto; val stil = U.gor.stil(K); val sc = U.gor.sacR(K); val tk = lerp(tenB, Color.Black, .4f)
    val sx = if (U.sars > 0) sin(t * 90) * 4 * U.sars else 0f; val sy = if (U.sars > 0) cos(t * 110) * 4 * U.sars else 0f
    withTransform({ translate(U.cx + sx, U.cy + sy); scale(U.k * z, U.k * z, Offset.Zero) }) {
        drawRect(Color(0xFF1B262B), Offset(-600f, -700f), Size(1200f, 1400f))
        for (i in -12..12) { cizgi(i * 50f, -700f, i * 50f, 700f, 1f, Color(0x0AFFFFFF)); cizgi(-600f, i * 50f, 600f, i * 50f, 1f, Color(0x0AFFFFFF)) }
        drawRect(Color(0x59000000), Offset(-138f, -282f), Size(284f, 900f))
        for (x in listOf(-140f, 140f)) { cizgi(x, -280f, x, 700f, 9f, Color(0xFF6E7780)); cizgi(x - 1.5f, -280f, x - 1.5f, 700f, 3f, Color(0xFFC3CAD1)) }
        drawRoundRect(Color(0xFFD7E0E7), Offset(-132f, -275f), Size(264f, 1000f), CornerRadius(18f))
        for (i in 0 until 6) yol(Path().apply { moveTo(-128f, -250f + i * 80); quadraticTo(-100f, -230f + i * 80, -118f, -200f + i * 80) }, 2f, Color(0x40788C9B))
        oval(0f, -186f, 74f, 36f, Color(0xFFF2F5F8)); drawArc(Color(0x668CA0AF), 20f, 140f, false, Offset(-74f, -222f), Size(148f, 72f), style = Stroke(3f))
        val HY = U.HY; val r = U.kafaR
        if (foto == null && stil == 1) {
            drawPath(Path().apply { moveTo(-r * .95f, HY + r * .55f); quadraticTo(-r * 1.4f, HY - r * .2f, -r * 1.05f, HY - r * 1.45f); quadraticTo(0f, HY - r * 1.85f, r * 1.05f, HY - r * 1.45f); quadraticTo(r * 1.4f, HY - r * .2f, r * .95f, HY + r * .55f); close() }, sc)
            for (i in 0 until 7) { val a = PI.toFloat() * (1.1f + i * .13f); yol(Path().apply { moveTo(cos(a) * r * .8f, HY + sin(a) * r * .8f); quadraticTo(cos(a + .1f) * r * 1.15f, HY + sin(a + .1f) * r * 1.15f, cos(a) * r * 1.3f, HY + sin(a) * r * 1.4f) }, 1.4f, Color(0x40000000)) }
        } else if (foto == null && stil != 0 && stil != 2 && stil != 3) yer(0f, HY) { sacCiz(stil, sc, r, 1f, true) }
        for (sxx in listOf(-1f, 1f)) {
            cizgi(sxx * 96, -122f, sxx * 112, -20f, 32f, tk); cizgi(sxx * 96, -122f, sxx * 112, -20f, 28f, tc)
            cizgi(sxx * 112, -20f, sxx * 114, 80f, 27f, tk); cizgi(sxx * 112, -20f, sxx * 114, 80f, 23f, tc)
            oval(sxx * 114, 96f, 14f, 18f, tk); oval(sxx * 114, 96f, 12.5f, 16.5f, tc)
            for (i in 0 until 4) cizgi(sxx * (108 + i * 3.2f), 104f, sxx * (107 + i * 3.6f), 114f + (if (i == 1 || i == 2) 3 else 0), 4.4f, tc)
            if (K) for (i in 0 until 4) daire(sxx * (107 + i * 3.6f), 116f + (if (i == 1 || i == 2) 3 else 0), 1.3f, Color(0xFFC8506A))
        }
        drawRect(tk, Offset(-21f, -164f), Size(42f, 34f)); drawRect(tc, Offset(-19f, -164f), Size(38f, 34f))
        val nf = if (U.olu || U.org.none { it.tur == "akciger" && U.bagli(it) }) 0f else sin(U.nefesF)
        val gov = Path().apply {
            moveTo(-30f, -146f); quadraticTo(-88f, -146 - nf, -98 - nf, -120f); lineTo(-94 - nf, -60f); quadraticTo(-80f, -10f, -80f, 20f); quadraticTo(-86f, 70f, -92f, 104f)
            lineTo(92f, 104f); quadraticTo(86f, 70f, 80f, 20f); quadraticTo(80f, -10f, 94 + nf, -60f); lineTo(98 + nf, -120f); quadraticTo(88f, -146 - nf, 30f, -146f); close()
        }
        drawPath(gov, rg(Offset(-20f, -40f), 170f, lerp(tenB, Color.White, .12f), tenB, lerp(tenB, Color.Black, .22f))); drawPath(gov, tk, style = Stroke(2.4f))
        val gl = lerp(tenB, Color.Black, .3f).copy(alpha = if (K) .3f else .45f)
        for (sxx in listOf(-1f, 1f)) yol(Path().apply { moveTo(sxx * 8, -138f); quadraticTo(sxx * 40, -132f, sxx * 78, -138f) }, 2f, gl)
        cizgi(0f, -130f, 0f, -50f, 1.4f, gl)
        if (!K) {
            for (sxx in listOf(-1f, 1f)) drawArc(gl, 15f, 150f, false, Offset(sxx * 34 - 36, -124f), Size(72f, 52f), style = Stroke(2.2f))
            for (yy in listOf(-30f, -8f, 14f)) for (sxx in listOf(-1f, 1f)) cizgi(sxx * 4, yy, sxx * 22, yy + 2, 1.6f, gl)
        }
        for (sxx in listOf(-1f, 1f)) yol(Path().apply { moveTo(sxx * 62, 64f); quadraticTo(sxx * 40, 86f, sxx * 22, 100f) }, 1.6f, gl)
        oval(0f, 34f, 3f, 4f, lerp(tenB, Color.Black, .5f))
        if (K) {
            val ust = Color(0xFFC2365A)
            for (sxx in listOf(-1f, 1f)) cizgi(sxx * 60, -134f, sxx * 72, -146f, 7f, ust)
            val p = Path().apply { moveTo(-86f, -132f); quadraticTo(-40f, -110f, 0f, -116f); quadraticTo(40f, -110f, 86f, -132f); lineTo(92f, -86f); quadraticTo(90f, -70f, 86f, -62f); lineTo(-86f, -62f); quadraticTo(-90f, -70f, -92f, -86f); close() }
            drawPath(p, ust); drawPath(p, Color(0xFF7E1C38), style = Stroke(2f))
            cizgi(-86f, -68f, 86f, -68f, 4f, Color(0x2EFFFFFF))
        }
        // kafa
        val ka = U.kafaA + (if (U.agri > 1) sin(t * 32) * U.agri * 2 else 0f); val ifd = U.ifade()
        val lx = (U.isX - U.cx) / (U.k * z); val ly = (U.isY - U.cy) / (U.k * z)
        val ddx = lx; val ddy = ly - HY; val dl = max(hypot(ddx, ddy), 1f); val rad = Math.toRadians(-ka.toDouble()).toFloat()
        val bx = (ddx * cos(rad) - ddy * sin(rad)) / dl; val by = (ddx * sin(rad) + ddy * cos(rad)) / dl
        yer(0f, HY, ka) {
            for (sxx in listOf(-1f, 1f)) { daire(sxx * r * .9f, r * .05f, r * .2f, lerp(tenB, Color.Black, .3f)); daire(sxx * r * .9f, r * .05f, r * .11f, lerp(tenB, Color.Black, .45f)) }
            oval(0f, 0f, r * .9f + 2, r + 2, lerp(tenB, Color.Black, .45f))
            oval(0f, 0f, r * .9f, r, rg(Offset(-r * .3f, -r * .3f), r * 1.4f, lerp(tenB, Color.White, .15f), tenB, lerp(tenB, Color.Black, .2f)))
            if (!K) drawArc(Color(0x22301A10), 20f, 140f, false, Offset(-r * .75f, r * .1f), Size(r * 1.5f, r * .85f), style = Stroke(r * .14f))
            if (foto != null) fotoYuz(foto, U.yuzVeri(), r, t)
            else { sacCiz(stil, sc, r, 1f, false); yuz(U.yuzVeri(), r, t, bx, by) }
            for (zz in U.kafaIz) oval(zz.x, zz.y, 9f, 11f, Color(0xFFE63C3C).copy(alpha = min(.45f, zz.t * .2f)))
            if (ifd == Ifade.Sok) for (i in 0..10) { val a = Math.toRadians(200.0 + i * 14).toFloat(); val l = r * (1.5f + sin(t * 40 + i) * .12f); cizgi(cos(a) * r * .8f, sin(a) * r * .8f, cos(a) * l, sin(a) * l, 3.5f, sc) }
            if (U.nefesYok > 0 && !U.olu) oval(0f, 0f, r * .9f, r, Color(0xFF466EC8).copy(alpha = min(.35f, U.nefesYok * .1f)))
        }
        // örtü
        drawPath(Path().apply { moveTo(-134f, 100f); quadraticTo(0f, 90f, 134f, 100f); lineTo(134f, 700f); lineTo(-134f, 700f); close() }, Color(0xFF2E7D6B))
        cizgi(-134f, 100f, 134f, 100f, 6f, Color(0xFF3E9B86)); cizgi(-134f, 98f, 134f, 98f, 1.5f, Color(0x40FFFFFF))
        for (i in 0 until 5) yol(Path().apply { moveTo(-100f + i * 50, 110f); quadraticTo(-90f + i * 50, 170f, -104f + i * 50, 260f) }, 2.2f, Color(0x24000000))
        for (l in U.lekeler) if (!l.ic) daire(l.x, l.y, l.r, LEKE_U[l.tur])
        for (d in U.kesikler) {
            if (d.pts.size < 2) continue
            val p = Path().apply { moveTo(d.pts[0].x, d.pts[0].y); for (q in d.pts) lineTo(q.x, q.y) }
            yol(p, 2.4f + 3 * d.ac, tk); yol(p, 1.5f + 2.4f * d.ac, if (U.kansiz) Color(0xFF8A8A95) else Color(0xFFB0303A)); yol(p, .5f + d.ac, if (U.kansiz) Color(0xFF55555F) else Color(0xFF2A0000))
        }
        // açılan boşluklar
        val bos = listOf('g' to U.acG, 'k' to U.acK).filter { it.second > .02f }
        for ((bl, a) in bos) {
            drawPath(elipsYol(bl, a, 14f), Color(0x4D000000))
            val kn = elipsYol(bl, a, 10f); drawPath(kn, Color(0xFFD9A07E)); drawPath(kn, tk, style = Stroke(2f))
            drawPath(elipsYol(bl, a, 5.5f), YAG); drawPath(elipsYol(bl, a, 2.4f), KASR)
        }
        if (bos.isNotEmpty()) {
            val klip = Path(); for ((bl, a) in bos) klip.addPath(elipsYol(bl, a, 0f))
            clipPath(klip) {
                drawRect(rg(Offset(0f, -20f), 150f, Color(0xFF6A1410), Color(0xFF3E0606), Color(0xFF1E0202)), Offset(-120f, -150f), Size(240f, 260f))
                cizgi(5f, -130f, 5f, 96f, 7f, Color(0xFF9A1E1E)); cizgi(-6f, -130f, -6f, 96f, 8f, Color(0xFF2E4682)); cizgi(5f, 70f, 30f, 100f, 5f, Color(0xFF9A1E1E)); cizgi(5f, 70f, -20f, 100f, 5f, Color(0xFF9A1E1E))
                for (yy in listOf(-120f, -70f)) for (sxx in listOf(-1f, 1f)) cizgi(sxx * 4, yy, sxx * 80, yy + 8, 3f, Color(0x4DF2EBDD))
                fun ic(tur: String) = U.org.filter { it.tur == tur && (it.durum == "ic" || it.durum == "geri") }
                for (q in ic("bobrek")) { cizgi(q.x, q.y + 10, 0f, 86f, 2.4f, Color(0xFFE8D19A)); ulOrgan(U, q) }
                for (tur in listOf("pankreas", "dalak", "mide")) for (q in ic(tur)) ulOrgan(U, q)
                for (i in 0 until 7) oval(-30f + i * 10, 22f + (i % 2) * 3, 7f, 5f, Color(0xBFF1D27A))
                for (q in ic("kalin")) ulOrgan(U, q)
                val kalan = U.inc.count { it.ic && !it.gizli }
                if (kalan > 0) {
                    val rr = 30 * sqrt(kalan / U.inc.size.toFloat())
                    oval(U.A.x, U.A.y, rr * 1.15f, rr * .85f, Color(0xFFA85A60))
                    for (i in 0 until (kalan + 2) / 3) {
                        val a = i * 2.4f; val d = rr * .55f * ((i % 4) / 4f + .2f); val ox = U.A.x + cos(a) * d - 7; val oy = U.A.y + sin(a) * d * .75f - 5
                        drawArc(Color(0xFFEBA9AE), i * 47 + t * 4, 290f, false, Offset(ox, oy), Size(14f, 10f), style = Stroke(4.2f, cap = StrokeCap.Round))
                        drawArc(Color(0x4DFFFFFF), i * 47 + t * 4, 120f, false, Offset(ox, oy), Size(14f, 10f), style = Stroke(1.2f, cap = StrokeCap.Round))
                    }
                }
                for (q in ic("mesane")) ulOrgan(U, q)
                for (tur in listOf("karaciger", "safra")) for (q in ic(tur)) ulOrgan(U, q)
                drawArc(Color(0xFFB0505C), 190f, 160f, false, Offset(-70f, -58f), Size(140f, 28f), style = Stroke(4f, cap = StrokeCap.Round))
                for (tur in listOf("akciger", "kalp")) for (q in ic(tur)) ulOrgan(U, q)
                for (l in U.lekeler) if (l.ic) daire(l.x, l.y, l.r, LEKE_U[l.tur])
                if (U.havuz > 0) for ((bl, a) in bos) {
                    val q = bolgeOf(bl)
                    oval(q[0], q[1] + q[3] * .25f, q[2] * a * (.3f + U.havuz * .8f), q[3] * (.25f + U.havuz * .7f), Color(0xFF5A0404).copy(alpha = .35f + U.havuz * .4f))
                    oval(q[0] - q[2] * a * .2f, q[1], q[2] * a * .25f * U.havuz, 3 * U.havuz, Color(0x2EFFFFFF))
                }
                if (U.acG > .02f) {
                    val q = bolgeOf('g')
                    for (sxx in listOf(-1f, 1f)) for (i in 0 until 6) {
                        val yy = q[1] - q[3] * .85f + i * q[3] * .34f; val xx = q[0] + sxx * (q[2] * U.acG * sqrt(max(0f, 1 - ((yy - q[1]) / q[3]).pow(2))))
                        cizgi(xx + sxx * 3, yy, xx - sxx * 8, yy + 2, 5f, Color(0xFFE8DFCC)); cizgi(xx - sxx * 8, yy + 2, xx - sxx * 9.5f, yy + 2.2f, 4f, Color(0xFFC0392B))
                    }
                }
            }
            for ((bl, a) in bos) if (a > .6f) {
                val q = bolgeOf(bl)
                for (sxx in listOf(-1f, 1f)) {
                    val x0 = q[0] + sxx * q[2] * a
                    cizgi(x0 - sxx * 2, q[1] - 10, x0 - sxx * 2, q[1] + 10, 5f, Color(0xFF9AA3AD)); cizgi(x0, q[1], x0 + sxx * 34, q[1], 6f, Color(0xFFB8C0C8)); cizgi(x0, q[1] - 1.5f, x0 + sxx * 34, q[1] - 1.5f, 1.5f, Color(0x99FFFFFF))
                }
                if (bl == 'g') {
                    cizgi(q[0] - q[2] * a - 34, q[1] - q[3] - 10, q[0] + q[2] * a + 34, q[1] - q[3] - 10, 6f, Color(0xFF8E97A1))
                    for (sxx in listOf(-1f, 1f)) cizgi(q[0] + sxx * (q[2] * a + 30), q[1] - q[3] - 10, q[0] + sxx * (q[2] * a + 30), q[1], 5f, Color(0xFF8E97A1))
                }
            }
        }
        // tepsi
        oval(TX + 4, TY + 5, TW, TH, Color(0x4D000000))
        oval(TX, TY, TW, TH, rg(Offset(TX - 20, TY - 8), TW * 1.3f, Color(0xFFF2F5F8), Color(0xFFB9C2CA), Color(0xFF7E8890)))
        oval(TX, TY, TW * .86f, TH * .72f, rg(Offset(TX, TY), TW, Color(0xFFA9B3BC), Color(0xFFC9D1D8), Color(0xFF8E99A3)))
        for (tp in U.tepsi) yer(tp.x, tp.y, tp.aci, tp.ayna, .5f) {
            val q = tp.q
            when {
                tp.tur == "ince" -> { val p = Path().apply { moveTo(-14f, 0f); cubicTo(-6f, -14f, 6f, 14f, 14f, 0f) }; yol(p, 7f, Color(0xFFA45460)); yol(p, 5f, Color(0xFFEBA9AE)) }
                q == null -> {}
                tp.tur == "kalin" -> yer(0f, 0f, 0f, false, .45f) { kolonCiz(q, 0f, -45f) }
                tp.tur == "safra" -> safraCiz(q.b)
                tp.tur == "dalak" -> dalakCiz(q.b)
                else -> organSekil(otOf(tp.tur), q.b, U.zaman, tp.atis > 0)
            }
        }
        // dışarıdaki organlar
        for (q in U.org) {
            if (q.durum == "ic" || q.durum == "tepsi") continue
            if (!q.kop) {
                val d = hypot(q.px - q.ax, q.py - q.ay); val th = max(.35f, 1 - d / 220); val nx = -(q.py - q.ay) / max(d, 1f); val ny = (q.px - q.ax) / max(d, 1f)
                val mx = (q.ax + q.px) / 2; val my = (q.ay + q.py) / 2 + 10 * th
                for ((off, w, col) in listOf(Triple(0f, 7f, Color(0xFF4A0A0A)), Triple(-2f, 3.6f, Color(0xFFB02A2A)), Triple(2.2f, 3.2f, Color(0xFF34509A)), Triple(0f, 1.2f, Color(0x4DFFFFFF))))
                    yol(Path().apply { moveTo(q.ax + nx * off, q.ay + ny * off); quadraticTo(mx + nx * off, my + ny * off, q.px + nx * off, q.py + ny * off) }, w * th, col)
            }
            if (q !== U.kolon) oval(q.px + 5, q.py + 8, q.b * 1.1f, q.b * .8f, Color(0x47000000))
            ulOrgan(U, q, if (q.durum == "tut") 1.06f else 1f)
        }
        for (f in U.fiskir) daire(f.x, f.y, 3.5f, KAN_KOYU)
        // ince bağırsak
        val parca = ArrayList<UNok>()
        fun parcaCiz() {
            if (parca.size >= 2) {
                val ps = parca
                val p = Path().apply { moveTo(ps[0].x, ps[0].y); for (i in 1 until ps.size - 1) quadraticTo(ps[i].x, ps[i].y, (ps[i].x + ps[i + 1].x) / 2, (ps[i].y + ps[i + 1].y) / 2); lineTo(ps.last().x, ps.last().y) }
                translate(3f, 5f) { yol(p, 11f, Color(0x40000000)) }
                yol(p, 11f, Color(0xFF9A4A55)); yol(p, 8.6f, Color(0xFFEBA9AE)); yol(p, 2.4f, Color(0x66FFFFFF))
            }
            parca.clear()
        }
        val I = U.inc
        for (i in I.indices) {
            val p = I[i]
            if (p.gizli || (p.ic && !(i + 1 < I.size && !I[i + 1].ic && i !in U.incKop))) { parcaCiz(); continue }
            parca += p
            if (i in U.incKop) { parcaCiz(); daire(p.x, p.y, 4.5f, KAN_KOYU); if (i + 1 < I.size) daire(I[i + 1].x, I[i + 1].y, 4.5f, KAN_KOYU) }
        }
        parcaCiz()
        if (U.kopA) daire(U.A.x, U.A.y, 4f, KAN_KOYU)
        for (y in U.kokuY) {
            val f = y.t / 2; val yy = y.y - (1 - f) * 40
            yol(Path().apply { moveTo(y.x, yy + 14); quadraticTo(y.x + 6, yy + 7, y.x, yy); quadraticTo(y.x - 6, yy - 7, y.x, yy - 14) }, 2.2f, Color(0xFF82AA32).copy(alpha = f * .7f))
        }
        for (p in U.par) { daire(p.x + p.z * .15f, p.y + p.z * .25f, p.b * .8f, Color(0x2E000000)); daire(p.x, p.y - p.z * .35f, p.b * (1 + p.z * .004f), PAR_U[p.tur]) }
        for (e in U.efk) {
            val f = e.t / e.t0
            when (e.tur) {
                0 -> {
                    val m = olcer.measure(e.m, TextStyle(color = e.renk.copy(alpha = min(1f, f * 2)), fontSize = 13.sp, fontWeight = FontWeight.Black))
                    val sc = 1 / (U.k * z)
                    yer(e.x, e.y - (1 - f) * 30, 0f, false, sc) { drawText(m, topLeft = Offset(-m.size.width / 2f, -m.size.height / 2f)) }
                }
                1 -> {
                    for (sxx in listOf(-1f, 1f)) { drawRect(Color(0xFF30343C), Offset(e.x + sxx * 24 - 9, e.y - 13), Size(18f, 26f)); drawRect(Color(0xFFC8CDD4), Offset(e.x + sxx * 24 - 8, e.y - 12), Size(16f, 6f)) }
                    repeat(2) { val p = Path().apply { moveTo(e.x - 16, e.y); for (i in 1..5) lineTo(e.x - 16 + i * 6.4f, e.y + (Random.nextFloat() - .5f) * 18) }; yol(p, 2.2f, Color(0xFFB4E6FF).copy(alpha = f)) }
                    daire(e.x, e.y, 40 * (1 - f) + 5, Color(0xFFB4E6FF).copy(alpha = f * .3f))
                }
                else -> {
                    val m = olcer.measure("✋", TextStyle(fontSize = (30 + (1 - f) * 10).sp))
                    val sc = 1 / (U.k * z)
                    yer(e.x, e.y, 0f, false, sc) { drawText(m, alpha = f, topLeft = Offset(-m.size.width / 2f, -m.size.height / 2f)) }
                }
            }
        }
    }
    drawRect(Brush.radialGradient(0f to Color(0x1AFFFAE1), .5f to Color.Transparent, 1f to Color(0x73000000), center = Offset(U.cx, U.cy), radius = max(U.g, U.h) * .75f))
    if (U.olu) drawRect(Color(0x40280000))
    // EKG
    val ex = 8f; val ey = U.h - 70; val ew = 132f; val eh = 62f
    drawRoundRect(Color(0xE0060C0A), Offset(ex, ey), Size(ew, eh), CornerRadius(10f))
    drawRoundRect(Color(0x1FFFFFFF), Offset(ex, ey), Size(ew, eh), CornerRadius(10f), style = Stroke(1f))
    val renk = if (U.olu) Color(0xFFFF4D4D) else if (U.hr > 140) Color(0xFFFFD34D) else Color(0xFF3DFF8A)
    val ep = Path(); U.ekg.forEachIndexed { i, v -> val x = ex + 6 + i * (ew - 52) / U.ekg.size; val y = ey + 40 - v * 22; if (i == 0) ep.moveTo(x, y) else ep.lineTo(x, y) }
    drawPath(ep, renk, style = Stroke(1.6f))
    fun yaz(m: String, x: Float, y: Float, c: Color, fs: Float, fw: FontWeight) { val l = olcer.measure(m, TextStyle(color = c, fontSize = fs.sp, fontWeight = fw)); drawText(l, topLeft = Offset(x - l.size.width, y - l.size.height)) }
    yaz("${if (U.olu) 0 else U.hr.roundToInt()}", ex + ew - 7, ey + 30, renk, 17f, FontWeight.Black)
    yaz("♥ BPM", ex + ew - 7, ey + 14, renk, 9f, FontWeight.Bold)
    val spo = if (U.olu) 0 else max(40f, 99 - U.kanKaybi * 25 - min(40f, U.nefesYok * 10)).roundToInt()
    yaz("SpO₂ $spo", ex + ew - 7, ey + 45, Color(0xFF6FD3FF), 9f, FontWeight.Bold)
    yaz("KAN ${((1 - U.kanKaybi) * 100).roundToInt()}%", ex + ew - 7, ey + 58, Color(0x8CFFFFFF), 9f, FontWeight.Bold)
    if ((U.olu || U.hr > 150) && (U.zaman * 3).toInt() % 2 == 1) drawRect(Color(0xFFFF4D4D), Offset(ex + 1, ey + 1), Size(ew - 2, eh - 2), style = Stroke(2f))
    if (U.giris < 2.2f) {
        val f = min(1f, (2.2f - U.giris) / .6f)
        val a = olcer.measure("ULTİ MOD", TextStyle(color = Color(0xFFFF3C3C).copy(alpha = f), fontSize = 30.sp, fontWeight = FontWeight.Black))
        drawText(a, topLeft = Offset(U.g / 2 - a.size.width / 2, U.h * .5f - a.size.height))
        val b = olcer.measure("Neşterle kes, organları çıkar", TextStyle(color = Color.White.copy(alpha = f * .8f), fontSize = 12.sp, fontWeight = FontWeight.Bold))
        drawText(b, topLeft = Offset(U.g / 2 - b.size.width / 2, U.h * .5f + 4))
    }
}

private fun DrawScope.balonCizU(U: Sedye, olcer: TextMeasurer) {
    val z = U.soz ?: return
    val zz = U.zoomZ(); val hx = U.cx; val hy = U.cy + U.HY * U.k * zz; val r = U.kafaR * U.k * zz
    val stil = TextStyle(color = Color(0xFF15171D), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    val enFazla = max(90.dp.toPx(), min(180.dp.toPx(), U.g - (hx + r) - 30.dp.toPx())).toInt()
    val tam = olcer.measure(z.m, stil, constraints = Constraints(maxWidth = enFazla))
    val pad = 10.dp.toPx()
    val bw = tam.size.width + pad * 2; val bh = tam.size.height + pad * 1.3f
    val bx = min(U.g - bw - 6, hx + r * .85f + 10); val by = max(U.ust - 4, hy - r * .6f - bh / 2)
    val pop = min(1f, z.t / .16f); val sol = if (z.t > z.sure - .3f) max(0f, (z.sure - z.t) / .3f) else 1f; val sc = .6f + .4f * yumusak(pop)
    withTransform({ scale(sc, sc, Offset(bx, by + bh / 2)) }) {
        drawRoundRect(Color.Black.copy(alpha = .35f * sol), Offset(bx + 2, by + 3), Size(bw, bh), CornerRadius(13.dp.toPx()))
        drawRoundRect(Color.White.copy(alpha = sol), Offset(bx, by), Size(bw, bh), CornerRadius(13.dp.toPx()))
        drawPath(Path().apply { moveTo(bx + 1, by + bh * .45f); lineTo(bx + 1, by + bh * .45f + 12); lineTo(hx + r * .45f, hy + r * .3f); close() }, Color.White.copy(alpha = sol))
        val n = min(z.m.length, (z.t * 34).toInt())
        if (n > 0) drawText(olcer.measure(z.m.substring(0, n), stil.copy(color = stil.color.copy(alpha = sol)), constraints = Constraints(maxWidth = enFazla)), topLeft = Offset(bx + pad, by + pad * .65f))
    }
}

// ============================================================================
//  Ekran
// ============================================================================
// ================================================================ görünüm: ten, saç, kıyafet, kask/zırh, fotoğraflı yüz
private val TENLER = listOf(Color(0xFFF6D7C3), Color(0xFFE6B593), Color(0xFFC98E62), Color(0xFF8F5B3A), Color(0xFF5C3A24))
private val SAC_STILLER = listOf("Kısa", "Uzun", "Kel", "Mohawk", "Kıvırcık", "At kuyruğu")
private val SAC_RENKLER = listOf(Color(0xFF3A2618), Color(0xFF6A3E22), Color(0xFF17120F), Color(0xFFD9B565), Color(0xFFB4492A), Color(0xFFBDBDBD), Color(0xFFE0559A), Color(0xFF3A7BD5))
private val UST_TURLER = listOf("Yok", "Tişört", "Gömlek", "Takım", "Kapüşonlu")
private val UST_RENKLER = listOf(Color(0xFFC2365A), Color(0xFF2F6FD0), Color(0xFF2E8B57), Color(0xFF2A2A30), Color(0xFFEDEDED), Color(0xFFE0A93A), Color(0xFF7A4FC0))
private val ALT_RENKLER = listOf(Color(0xFF2C4A7A), Color(0xFF3B3552), Color(0xFF1E1E24), Color(0xFF5A5F6A), Color(0xFF5A4030), Color(0xFF4F5B33))

private data class Gorunum(
    val ten: Int = 1, val sac: Int = -1, val sacRenk: Int = -1, val ust: Int = 0, val ustRenk: Int = 0, val alt: Int = -1,
    val kask: Boolean = false, val zirh: Boolean = false,
) {
    fun stil(k: Boolean) = if (sac >= 0) sac else if (k) 1 else 0
    fun sacR(k: Boolean) = SAC_RENKLER[if (sacRenk >= 0) sacRenk else if (k) 1 else 0]
    fun altR(k: Boolean) = ALT_RENKLER[if (alt >= 0) alt else if (k) 1 else 0]
    fun tenR() = TENLER[ten]
    fun kumas() = UST_RENKLER[ustRenk]
    fun yaz() = listOf(ten, sac, sacRenk, ust, ustRenk, alt, if (kask) 1 else 0, if (zirh) 1 else 0).joinToString(",")
    companion object {
        fun oku(s: String?): Gorunum = runCatching {
            val p = s!!.split(",").map { it.trim().toInt() }
            Gorunum(p[0].coerceIn(0, 4), p[1].coerceIn(-1, 5), p[2].coerceIn(-1, 7), p[3].coerceIn(0, 4), p[4].coerceIn(0, 6), p[5].coerceIn(-1, 5), p[6] == 1, p[7] == 1)
        }.getOrDefault(Gorunum())
    }
}

private class Ucan(var x: Float, var y: Float, var vx: Float, var vy: Float, var a: Float, var va: Float, val tur: Int) { var omur = 9f }

/** Saç, kafa yerel çerçevesinde. arka = kafanın arkasında kalan kısım (uzun saç, afro, at kuyruğu). */
private fun DrawScope.sacCiz(stil: Int, c: Color, r: Float, s: Float, arka: Boolean) {
    val koyu = lerp(c, Color.Black, .35f); val parlak = lerp(c, Color.White, .4f).copy(alpha = .45f)
    if (arka) {
        when (stil) {
            1 -> {
                drawPath(Path().apply {
                    moveTo(-r * .95f, -r * .2f); quadraticTo(-r * 1.28f, r * .9f, -r * .9f, r * 1.6f); quadraticTo(-r * .4f, r * 1.25f, 0f, r * 1.3f)
                    quadraticTo(r * .4f, r * 1.25f, r * .9f, r * 1.6f); quadraticTo(r * 1.28f, r * .9f, r * .95f, -r * .2f); quadraticTo(0f, -r * 1.4f, -r * .95f, -r * .2f); close()
                }, c)
                for (i in 0..5) { val x = -r * .95f + i * r * .38f; yol(Path().apply { moveTo(x, r * .1f); quadraticTo(x - r * .1f, r * .8f, x + r * .05f, r * 1.4f) }, 1.3f * s, koyu.copy(alpha = .5f)) }
            }
            4 -> {
                oval(0f, -r * .2f, r * 1.3f, r * 1.16f, koyu)
                for (i in 0 until 16) { val a = (150 + i * 15) * PI.toFloat() / 180; daire(cos(a) * r * 1.06f, -r * .2f + sin(a) * r * .96f, r * .34f, if (i % 2 == 0) c else lerp(c, koyu, .4f)) }
            }
            5 -> {
                drawPath(Path().apply { moveTo(r * .55f, -r * .75f); cubicTo(r * 1.6f, -r * .6f, r * 1.5f, r * .7f, r * 1.05f, r * 1.3f); cubicTo(r * 1.2f, r * .5f, r * 1.05f, -r * .2f, r * .6f, -r * .35f); close() }, c)
                yol(Path().apply { moveTo(r * .8f, -r * .55f); cubicTo(r * 1.3f, -r * .3f, r * 1.25f, r * .5f, r * 1.05f, r * 1.05f) }, 1.3f * s, koyu)
                daire(r * .74f, -r * .62f, r * .13f, Color(0xFFE0559A))
            }
            else -> {}
        }
        return
    }
    when (stil) {
        0 -> {
            drawPath(Path().apply {
                moveTo(-r * .93f, -r * .05f); cubicTo(-r * 1.02f, -r * 1.3f, r * 1.02f, -r * 1.3f, r * .93f, -r * .05f)
                lineTo(r * .84f, -r * .3f); quadraticTo(r * .5f, -r * .66f, r * .05f, -r * .55f); quadraticTo(-r * .45f, -r * .68f, -r * .84f, -r * .32f); close()
            }, c)
            for (i in 0..6) { val x = -r * .6f + i * r * .2f; yol(Path().apply { moveTo(x, -r * .95f); quadraticTo(x + r * .12f, -r * .75f, x + r * .02f, -r * .6f) }, 1.2f * s, koyu) }
            drawArc(parlak, 205f, 70f, false, Offset(-r * .8f, -r * 1.08f), Size(r * 1.6f, r * 1.2f), style = Stroke(r * .08f, cap = StrokeCap.Round))
        }
        1 -> {
            drawPath(Path().apply {
                moveTo(-r * .94f, -r * .1f); quadraticTo(-r * .62f, -r * .68f, -r * .1f, -r * .64f); quadraticTo(r * .45f, -r * .52f, r * .93f, -r * .18f)
                lineTo(r * .96f, -r * .55f); cubicTo(r * .85f, -r * 1.3f, -r * .85f, -r * 1.3f, -r * .96f, -r * .55f); close()
            }, c)
            for (sx in listOf(-1f, 1f)) drawPath(Path().apply {
                moveTo(sx * r * .93f, -r * .4f); quadraticTo(sx * r * 1.05f, r * .2f, sx * r * .86f, r * .7f); lineTo(sx * r * .74f, r * .45f); quadraticTo(sx * r * .84f, 0f, sx * r * .8f, -r * .3f); close()
            }, c)
            for (i in 0..4) { val x = -r * .7f + i * r * .3f; yol(Path().apply { moveTo(x + r * .3f, -r * 1.0f); quadraticTo(x, -r * .85f, x - r * .1f, -r * .62f) }, 1.1f * s, koyu) }
            drawArc(parlak, 210f, 60f, false, Offset(-r * .75f, -r * 1.1f), Size(r * 1.5f, r * 1.2f), style = Stroke(r * .08f, cap = StrokeCap.Round))
        }
        2 -> {
            oval(-r * .3f, -r * .64f, r * .28f, r * .13f, Color.White.copy(alpha = .22f))
            drawArc(Color.Black.copy(alpha = .12f), 150f, 50f, false, Offset(-r * .95f, -r * .9f), Size(r * 1.9f, r * 1.6f), style = Stroke(r * .14f))
            drawArc(Color.Black.copy(alpha = .12f), -20f, 50f, false, Offset(-r * .95f, -r * .9f), Size(r * 1.9f, r * 1.6f), style = Stroke(r * .14f))
        }
        3 -> {
            drawArc(koyu.copy(alpha = .35f), 170f, 70f, false, Offset(-r * .92f, -r * .98f), Size(r * 1.84f, r * 1.5f), style = Stroke(r * .16f))
            drawArc(koyu.copy(alpha = .35f), 300f, 70f, false, Offset(-r * .92f, -r * .98f), Size(r * 1.84f, r * 1.5f), style = Stroke(r * .16f))
            val p = Path()
            for (i in 0..7) {
                val a = (215 + i * 15.7f) * PI.toFloat() / 180; val uz = r * (1.42f + (if (i in 2..5) .16f else 0f))
                p.moveTo(cos(a - .13f) * r * .8f, sin(a - .13f) * r * .95f); p.lineTo(cos(a) * uz * .9f, sin(a) * uz); p.lineTo(cos(a + .13f) * r * .8f, sin(a + .13f) * r * .95f); p.close()
            }
            drawPath(p, c); drawPath(p, koyu, style = Stroke(1.2f * s))
        }
        4 -> {
            drawPath(Path().apply { moveTo(-r * .93f, -r * .1f); cubicTo(-r * 1.02f, -r * 1.3f, r * 1.02f, -r * 1.3f, r * .93f, -r * .1f); lineTo(r * .8f, -r * .45f); lineTo(-r * .8f, -r * .45f); close() }, c)
            for (i in 0..7) daire(-r * .78f + i * r * .223f, -r * (.5f + (i % 2) * .08f), r * .17f, if (i % 2 == 0) c else lerp(c, koyu, .3f))
            for (i in 0..5) daire(-r * .5f + i * r * .2f, -r * .86f, r * .16f, lerp(c, Color.White, .08f))
        }
        5 -> {
            drawPath(Path().apply {
                moveTo(-r * .93f, -r * .1f); cubicTo(-r * 1.02f, -r * 1.3f, r * 1.02f, -r * 1.3f, r * .93f, -r * .1f)
                lineTo(r * .86f, -r * .4f); quadraticTo(0f, -r * .82f, -r * .86f, -r * .4f); close()
            }, c)
            for (i in 0..5) { val x = -r * .55f + i * r * .22f; yol(Path().apply { moveTo(x, -r * .66f); quadraticTo(x + r * .25f, -r * .95f, r * .6f, -r * .72f) }, 1.1f * s, koyu) }
            drawArc(parlak, 210f, 60f, false, Offset(-r * .75f, -r * 1.1f), Size(r * 1.5f, r * 1.2f), style = Stroke(r * .08f, cap = StrokeCap.Round))
        }
    }
}

/** Çelik kask (kafa yerel çerçevesinde). can azaldıkça çatlar; izler: göçükler (r biriminde). */
private fun DrawScope.kaskCiz(r: Float, s: Float, can: Float, izler: List<Offset>, kayis: Boolean = true) {
    if (kayis) yol(Path().apply { moveTo(-r * .95f, -r * .1f); quadraticTo(-r * .85f, r * .55f, 0f, r * .98f); quadraticTo(r * .85f, r * .55f, r * .95f, -r * .1f) }, 2.2f * s, Color(0xFF2A2A2A))
    val p = Path().apply { moveTo(-r * 1.0f, -r * .1f); cubicTo(-r * 1.08f, -r * 1.42f, r * 1.08f, -r * 1.42f, r * 1.0f, -r * .1f); close() }
    drawPath(p, rg(Offset(-r * .35f, -r * .8f), r * 1.6f, Color(0xFFA9B3BF), Color(0xFF5B6470), Color(0xFF2B3138)))
    drawPath(p, Color(0xFF1A1E23), style = Stroke(2f * s))
    cizgi(-r * 1.1f, -r * .1f, r * 1.1f, -r * .1f, 5f * s, Color(0xFF262B31)); cizgi(-r * 1.06f, -r * .14f, r * 1.06f, -r * .14f, 1.2f * s, Color(0x66FFFFFF))
    cizgi(0f, -r * 1.05f, 0f, -r * .2f, 3f * s, Color(0x26000000))
    drawArc(Color.White.copy(alpha = .35f), 205f, 55f, false, Offset(-r * .8f, -r * 1.12f), Size(r * 1.6f, r * 1.6f), style = Stroke(r * .1f, cap = StrokeCap.Round))
    for (d in izler) {
        oval(d.x * r, d.y * r, r * .1f, r * .07f, Color(0x66000000))
        drawArc(Color(0x55FFFFFF), 200f, 120f, false, Offset(d.x * r - r * .1f, d.y * r - r * .07f), Size(r * .2f, r * .14f), style = Stroke(1f * s))
    }
    if (can < 45) yol(Path().apply { moveTo(-r * .2f, -r * 1.0f); lineTo(-r * .05f, -r * .75f); lineTo(-r * .25f, -r * .55f); lineTo(-r * .1f, -r * .3f) }, 1.6f * s, Color(0xFF111111))
    if (can < 20) yol(Path().apply { moveTo(r * .5f, -r * .85f); lineTo(r * .35f, -r * .6f); lineTo(r * .55f, -r * .4f) }, 1.6f * s, Color(0xFF111111))
}

/** Taktik çelik yelek (gövde yerel çerçevesinde). */
private fun DrawScope.zirhCiz(s: Float, can: Float, izler: List<Offset>) {
    val zr = Color(0xFF3E4632)
    val p = Path().apply {
        moveTo(-36 * s, -52 * s); lineTo(-15 * s, -54 * s); quadraticTo(0f, -38 * s, 15 * s, -54 * s); lineTo(36 * s, -52 * s)
        lineTo(37 * s, 30 * s); quadraticTo(0f, 36 * s, -37 * s, 30 * s); close()
    }
    drawPath(p, Brush.verticalGradient(listOf(lerp(zr, Color.White, .14f), zr, lerp(zr, Color.Black, .3f)), -54 * s, 34 * s))
    drawPath(p, Color(0xFF1C2018), style = Stroke(2.2f * s))
    for (x0 in listOf(-30f, 4f)) {
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF5E6950), Color(0xFF444D38)), -38 * s, -10 * s), Offset(x0 * s, -38 * s), Size(26 * s, 28 * s), CornerRadius(4 * s))
        drawRoundRect(Color(0xFF262B20), Offset(x0 * s, -38 * s), Size(26 * s, 28 * s), CornerRadius(4 * s), style = Stroke(1.2f * s))
        for (cx in listOf(x0 + 3f, x0 + 23f)) for (cy in listOf(-35f, -13f)) daire(cx * s, cy * s, 1.2f * s, Color(0xFFB8BDA8))
    }
    for (yy in listOf(-3f, 5f)) { cizgi(-35 * s, yy * s, 35 * s, yy * s, 2.4f * s, Color(0xFF2A3022)); for (x in -3..3) cizgi(x * 10f * s, (yy - 1.5f) * s, x * 10f * s, (yy + 1.5f) * s, 1f * s, Color(0xFF5E6950)) }
    for (x in listOf(-27f, -8f, 11f)) {
        drawRoundRect(Color(0xFF4A533C), Offset(x * s, 12 * s), Size(16 * s, 16 * s), CornerRadius(2.5f * s))
        drawRoundRect(Color(0xFF262B20), Offset(x * s, 12 * s), Size(16 * s, 16 * s), CornerRadius(2.5f * s), style = Stroke(1f * s))
        cizgi(x * s, 16 * s, (x + 16) * s, 16 * s, 1.2f * s, Color(0xFF2A3022))
    }
    for (d in izler) { daire(d.x * s, d.y * s, 2.8f * s, Color(0xFF9AA08E)); daire(d.x * s, d.y * s, 1.5f * s, Color(0xFF222222)) }
    if (can < 70) yol(Path().apply { moveTo(-20 * s, -30 * s); lineTo(-14 * s, -20 * s); lineTo(-22 * s, -12 * s); lineTo(-16 * s, 0f) }, 1.4f * s, Color(0xFF151812))
    if (can < 35) yol(Path().apply { moveTo(18 * s, -34 * s); lineTo(12 * s, -24 * s); lineTo(20 * s, -16 * s); lineTo(14 * s, -2 * s) }, 1.4f * s, Color(0xFF151812))
}

/** Gövdeye giydirilen üst (gövde yerel çerçevesinde; gövde şekliyle kırpılmış olarak çağrılır). */
private fun DrawScope.giysiDetay(tur: Int, c: Color, ten: Color, s: Float, kadin: Boolean) {
    val koyu = lerp(c, Color.Black, .35f); val acik = lerp(c, Color.White, .3f)
    when (tur) {
        1 -> {
            oval(0f, -62 * s, 13 * s, 9 * s, ten)
            drawArc(koyu, 0f, 180f, false, Offset(-13 * s, -71 * s), Size(26 * s, 18 * s), style = Stroke(3 * s))
            for (sx in listOf(-1f, 1f)) yol(Path().apply { moveTo(sx * 22 * s, -30 * s); quadraticTo(sx * 14 * s, -10 * s, sx * 20 * s, 10 * s) }, 1.2f * s, koyu.copy(alpha = .5f))
            cizgi(-40 * s, 34 * s, 40 * s, 34 * s, 2 * s, koyu.copy(alpha = .6f))
        }
        2, 3 -> {
            val gomlek = if (tur == 3) Color(0xFFF2F2F2) else c
            val kravat = if (tur == 3) Color(0xFF9E1B2A) else if (c.red > .6f && c.green < .4f) Color(0xFF1D2A4A) else Color(0xFF8E1B2A)
            if (tur == 3) drawPath(Path().apply { moveTo(-15 * s, -60 * s); lineTo(15 * s, -60 * s); lineTo(0f, -14 * s); close() }, gomlek)
            drawPath(Path().apply { moveTo(-8 * s, -62 * s); lineTo(8 * s, -62 * s); lineTo(0f, -50 * s); close() }, ten)
            for (sx in listOf(-1f, 1f)) {
                val yaka = Path().apply { moveTo(sx * 9 * s, -62 * s); lineTo(sx * 1 * s, -49 * s); lineTo(sx * 13 * s, -50 * s); close() }
                drawPath(yaka, lerp(gomlek, Color.White, .25f)); drawPath(yaka, lerp(gomlek, Color.Black, .3f), style = Stroke(1f * s))
            }
            drawPath(Path().apply { moveTo(-3.5f * s, -51 * s); lineTo(3.5f * s, -51 * s); lineTo(2.5f * s, -46 * s); lineTo(-2.5f * s, -46 * s); close() }, lerp(kravat, Color.Black, .15f))
            val kp = Path().apply { moveTo(-2.5f * s, -46 * s); lineTo(2.5f * s, -46 * s); lineTo(5.5f * s, -10 * s); lineTo(0f, -4 * s); lineTo(-5.5f * s, -10 * s); close() }
            drawPath(kp, kravat); for (i in 0..3) cizgi(-4 * s, (-40 + i * 8) * s, 4 * s, (-36 + i * 8) * s, 1.2f * s, lerp(kravat, Color.White, .25f))
            if (tur == 2) {
                for (i in 0..5) daire(0f, (2 + i * 7) * s, 1.3f * s, lerp(c, Color.White, .6f))
                cizgi(0f, -4 * s, 0f, 40 * s, 1f * s, koyu)
                drawRect(koyu, Offset(-26 * s, -34 * s), Size(11 * s, 10 * s), style = Stroke(1f * s))
            } else {
                for (sx in listOf(-1f, 1f)) {
                    val pa = Path().apply { moveTo(sx * 15 * s, -62 * s); lineTo(sx * 2 * s, -14 * s); lineTo(sx * 9 * s, -28 * s); lineTo(sx * 22 * s, -40 * s); lineTo(sx * 19 * s, -60 * s); close() }
                    drawPath(pa, lerp(c, Color.White, .08f)); drawPath(pa, koyu, style = Stroke(1.2f * s))
                }
                cizgi(0f, -14 * s, 0f, 40 * s, 1.4f * s, koyu)
                for (yy in listOf(2f, 16f)) { daire(2.5f * s, yy * s, 2 * s, Color(0xFF111111)); daire(2f * s, yy * s - .5f * s, .7f * s, Color(0x66FFFFFF)) }
                cizgi(-30 * s, 18 * s, -14 * s, 18 * s, 1.6f * s, koyu); cizgi(14 * s, 18 * s, 30 * s, 18 * s, 1.6f * s, koyu)
                drawPath(Path().apply { moveTo(-27 * s, -34 * s); lineTo(-20 * s, -38 * s); lineTo(-17 * s, -34 * s); close() }, Color.White)
            }
        }
        4 -> {
            drawArc(koyu, 0f, 180f, true, Offset(-18 * s, -74 * s), Size(36 * s, 26 * s))
            drawArc(lerp(koyu, Color.Black, .3f), 0f, 180f, false, Offset(-12 * s, -70 * s), Size(24 * s, 16 * s), style = Stroke(2 * s))
            oval(0f, -63 * s, 9 * s, 6 * s, ten)
            for (sx in listOf(-1f, 1f)) { cizgi(sx * 5 * s, -56 * s, sx * 6 * s, -34 * s, 1.4f * s, Color(0xFFEEEEEE)); daire(sx * 6 * s, -33 * s, 1.6f * s, Color(0xFFCCCCCC)) }
            val cep = Path().apply { moveTo(-20 * s, 6 * s); lineTo(20 * s, 6 * s); lineTo(26 * s, 28 * s); lineTo(-26 * s, 28 * s); close() }
            drawPath(cep, lerp(c, Color.Black, .1f)); drawPath(cep, koyu, style = Stroke(1.4f * s))
            for (i in 0..8) cizgi((-36 + i * 9) * s, 31 * s, (-36 + i * 9) * s, 37 * s, 1f * s, koyu)
            yol(Path().apply { moveTo(-30 * s, -20 * s); quadraticTo(-20 * s, -26 * s, -10 * s, -18 * s) }, 1.2f * s, acik.copy(alpha = .4f))
        }
    }
    if (kadin && tur > 0) for (sx in listOf(-1f, 1f)) drawArc(koyu.copy(alpha = .5f), 20f, 140f, false, Offset(sx * 14 * s - 12 * s, -46 * s), Size(24 * s, 16 * s), style = Stroke(1.4f * s))
}

/** Fotoğraflı yüz: fotoğraf kafa ovaline oturur, konuşurken çene açılır, ifadeye göre gözyaşı/morluk/renk eklenir. */
private fun DrawScope.fotoYuz(foto: ImageBitmap, o: YuzVeri, r: Float, t: Float) {
    val s = o.s; val ifade = o.ifade(); val rx = r * .9f; val ry = r
    val z = o.soz
    val ac = when {
        ifade == Ifade.Olu -> .15f
        z != null && z.t < z.m.length / 34f + .1f -> .3f + .7f * abs(sin(z.t * 17))
        ifade == Ifade.Aci -> .45f + .15f * abs(sin(t * 22))
        ifade == Ifade.Korku || ifade == Ifade.Sok -> .35f
        else -> 0f
    }
    val jaw = ac * r * .17f; val y0 = r * .36f
    val ov = Path().apply { addOval(Rect(-rx, -ry, rx, ry)) }
    val ovAlt = Path().apply { addOval(Rect(-rx, -ry, rx, ry + jaw)) }
    val dst = IntSize((rx * 2).roundToInt(), (ry * 2).roundToInt())
    fun resim() = drawImage(foto, IntOffset.Zero, IntSize(foto.width, foto.height), IntOffset((-rx).roundToInt(), (-ry).roundToInt()), dst, filterQuality = FilterQuality.Medium)
    clipPath(ovAlt) {
        if (jaw > .5f) {
            drawRect(Color(0xFF2A0606), Offset(-rx, y0 - 1), Size(rx * 2, jaw + 2))
            drawRect(Color(0xFFF2EDE4), Offset(-rx * .35f, y0 - 1), Size(rx * .7f, min(jaw * .3f, 3 * s)))
            clipRect(-rx, -ry, rx, y0) { resim() }
            translate(0f, jaw) { clipRect(-rx, y0, rx, ry) { clipPath(ov) { resim() } } }
        } else clipPath(ov) { resim() }
        val tumu = Offset(-rx, -ry); val boy = Size(rx * 2, ry * 2 + jaw)
        drawOval(Brush.radialGradient(0f to Color.Transparent, .74f to Color.Transparent, 1f to o.ten.copy(alpha = .6f), center = Offset(0f, jaw / 2), radius = ry + jaw / 2), tumu, boy)
        if (o.kanKaybi > .05f) drawRect(SOLGUN.copy(alpha = (o.kanKaybi * .5f).coerceIn(0f, .5f)), tumu, boy)
        when (ifade) {
            Ifade.Ofke -> drawRect(Color(0x40FF1E1E), tumu, boy)
            Ifade.Olu -> drawRect(Color(0x806E7680), tumu, boy)
            Ifade.Sok -> if (sin(t * 50) > 0) drawRect(Color(0x553C8CFF), tumu, boy)
            else -> {}
        }
    }
    drawOval(lerp(o.ten, Color.Black, .45f), Offset(-rx, -ry), Size(rx * 2, ry * 2 + jaw), style = Stroke(2f * s))
    val ex = r * .33f
    when (ifade) {
        Ifade.Aci, Ifade.Korku -> for (sx in listOf(-1f, 1f)) { val d = (t * 1.3f + (if (sx < 0) 0f else .5f)) % 1f; oval(sx * ex, r * .08f + d * r * .55f, r * .05f, r * .08f, Color(0xCC9FD3FF)) }
        Ifade.Olu -> for (sx in listOf(-1f, 1f)) { val q = r * .12f; cizgi(sx * ex - q, -q, sx * ex + q, q, 3.4f * s, Color(0xDD000000)); cizgi(sx * ex - q, q, sx * ex + q, -q, 3.4f * s, Color(0xDD000000)) }
        Ifade.Ofke -> for (k in 0..3) {
            val a = k * PI.toFloat() / 2 + PI.toFloat() / 4; val cx = r * .55f + cos(a) * r * .1f; val cy = -r * .62f + sin(a) * r * .1f
            drawArc(Color(0xFFE02020), Math.toDegrees(a.toDouble()).toFloat() + 135f, 90f, false, Offset(cx - r * .08f, cy - r * .08f), Size(r * .16f, r * .16f), style = Stroke(2.4f * s, cap = StrokeCap.Round))
        }
        else -> {}
    }
    if (o.kafaHasar > 25 && !o.kansiz) cizgi(-r * .05f, r * .28f, -r * .03f, r * .5f + jaw, 2.6f * s, KAN)
}

/** Yüz fotoğrafını kafa ovaline göre kırpar (216x240). ox/oy: kaydırma (çerçeve genişliği biriminde). */
private fun yuzKirp(src: ImageBitmap, ox: Float, oy: Float, zoom: Float): ImageBitmap {
    val w = 216; val h = 240
    val out = ImageBitmap(w, h)
    val c = androidx.compose.ui.graphics.Canvas(out)
    val sc = max(w / src.width.toFloat(), h / src.height.toFloat()) * zoom
    c.save(); c.translate(w / 2f + ox * w, h / 2f + oy * w); c.scale(sc, sc)
    c.drawImage(src, Offset(-src.width / 2f, -src.height / 2f), Paint().apply { filterQuality = FilterQuality.High })
    c.restore()
    return out
}

// ================================================================ hafıza: kukla seni hatırlar
private object Hafiza {
    private val ANAHTAR = listOf("ziyaret", "son", "olum", "kafa", "uzuv", "organ", "yanik", "bomba", "tokat", "ulti", "puan", "kask")
    fun oku(k: String) = runCatching { Api.depo.sayi("kukla_h_$k") }.getOrDefault(0L)
    fun koy(k: String, v: Long) { runCatching { Api.depo.sayiKoy("kukla_h_$k", v) } }
    fun ekle(k: String, n: Long = 1) = koy(k, oku(k) + n)
    fun sonOlay() = runCatching { Api.depo.yazi("kukla_h_olay") }.getOrNull()
    fun alet(a: String) { runCatching { Api.depo.yaziKoy("kukla_h_alet", a) } }
    fun sifirla() { for (k in ANAHTAR) koy(k, 0); runCatching { Api.depo.yaziKoy("kukla_h_olay", null); Api.depo.yaziKoy("kukla_h_alet", null) } }

    /** Oyundan gelen olayı kaydeder; açılışta bu son olay hatırlanır. */
    fun olay(e: String) {
        runCatching { Api.depo.yaziKoy("kukla_h_olay", e) }
        if (e in ANAHTAR) ekle(e)
    }

    /** Açılış sözü; ziyaret sayısını da günceller. */
    fun selam(isim: String, ulti: Boolean): String {
        val z = oku("ziyaret"); val ad = isim.trim(); val r = Random(System.nanoTime())
        val gecen = (System.currentTimeMillis() - oku("son")) / 1000
        ekle("ziyaret"); koy("son", System.currentTimeMillis())
        if (z == 0L) return if (ad.isNotEmpty()) "Merhaba! Ben $ad. Bana iyi davranacaksın, değil mi?" else "Merhaba! Ben senin stres kuklanım."
        val bas = if (ulti) listOf("Yine mi sen?! Yine mi ameliyat?!", "Yine mi sen?! Narkoz falan yok mu?!", "Ah hayır... doktor yine sensin!")
        else listOf("Yine mi sen?!", "Ah hayır... yine sen!", "Yine mi sen?! Daha yeni iyileşmiştim!", "Sen mi geldin? Saklanacak yer yok mu?!")
        val ek = ArrayList<String>()
        when (sonOlay()) {
            "kafa" -> ek += "Geçen sefer kafamı patlattın, hâlâ başım ağrıyor!"
            "organ" -> ek += "Organlarımı yerine dikmeleri üç gün sürdü!"
            "uzuv" -> ek += "Kolumu bacağımı yeni taktırdım, sakın!"
            "yanik" -> ek += "Yanıklarım daha yeni iyileşti!"
            "bomba" -> ek += "Bomba yok, değil mi? Söz ver!"
            "olum" -> ek += "Geçen sefer beni öldürdün, hatırlıyor musun?!"
            "tokat" -> ek += "Yanağım hâlâ kıpkırmızı!"
            "ulti" -> ek += "Dikişlerim daha yeni alındı!"
            "kask" -> ek += "Bu sefer kaskımı sıkı bağladım!"
        }
        val sonOlayVar = ek.isNotEmpty()
        val alet = runCatching { Api.depo.yazi("kukla_h_alet") }.getOrNull()
        if (!alet.isNullOrBlank()) ek += "Bugün ${alet.lowercase(java.util.Locale("tr"))} yok, tamam mı?!"
        if (gecen in 0..119) ek += "Daha yeni gittin, geri mi döndün?!"
        else if (gecen > 3 * 86400) ek += "${gecen / 86400} gündür yoktun, tam iyileşmiştim!"
        val olum = oku("olum"); if (olum >= 3) ek += "Beni tam $olum kez öldürdün!"
        if (z >= 9) ek += "Bu ${z + 1}. gelişin! Bir terapiste görün!"
        if (ad.isNotEmpty()) ek += "Ben $ad değilim, yanlış kişi!"
        if (ek.isEmpty()) return bas[r.nextInt(bas.size)]
        val secim = if (sonOlayVar && r.nextFloat() < .55f) ek[0] else ek[r.nextInt(ek.size)]
        return bas[r.nextInt(bas.size)] + " " + secim
    }

    fun ultiSelam(): String? {
        if (oku("ulti") == 0L) return null
        val n = oku("organ")
        return listOf(
            if (n > 0) "Yine mi ameliyat?! Geçen sefer $n organımı aldın!" else "Yine mi ameliyat?!",
            "Yine mi sen?! Narkoz falan yok mu?!", "Ah hayır... doktor yine sensin!", "Dikişlerim daha yeni alındı, yine mi?!",
        ).random()
    }

    fun ozet(): List<Pair<String, Long>> = listOf(
        "👋 Ziyaret" to oku("ziyaret"), "💀 Öldürme" to oku("olum"), "🧠 Kafa patlatma" to oku("kafa"), "🦴 Kopan uzuv" to oku("uzuv"),
        "🫀 Sökülen organ" to oku("organ"), "💣 Bomba" to oku("bomba"), "🔥 Yakma" to oku("yanik"), "👋 Tokat serisi" to oku("tokat"),
        "⛑️ Uçan kask" to oku("kask"), "☠️ Ameliyat" to oku("ulti"), "💥 Toplam puan" to oku("puan"),
    )
}

@Composable
fun KuklaEkrani() {
    var onay by remember { mutableStateOf(runCatching { Api.depo.mantik("kukla_onay", false) }.getOrDefault(false)) }
    var kansiz by remember { mutableStateOf(runCatching { Api.depo.mantik("kukla_kansiz", false) }.getOrDefault(false)) }
    if (!onay) {
        YasUyarisi(
            devam = { onay = true; kansiz = false; runCatching { Api.depo.mantikKoy("kukla_onay", true); Api.depo.mantikKoy("kukla_kansiz", false) } },
            kansizDevam = { onay = true; kansiz = true; runCatching { Api.depo.mantikKoy("kukla_onay", true); Api.depo.mantikKoy("kukla_kansiz", true) } },
        )
        return
    }
    // gerçekçi 3D kukla varsayılan; istenirse klasik 2D
    var uc by remember { mutableStateOf(runCatching { Api.depo.mantik("kukla_3d", true) }.getOrDefault(true)) }
    if (uc) {
        Kukla3DKart(kansiz) { uc = false; runCatching { Api.depo.mantikKoy("kukla_3d", false) } }
        return
    }
    KuklaOyunu(kansiz, uceGec = { uc = true; runCatching { Api.depo.mantikKoy("kukla_3d", true) } }) { kansiz = it; runCatching { Api.depo.mantikKoy("kukla_kansiz", it) } }
}

@Composable
private fun Kukla3DKart(kansiz: Boolean, ikiDe: () -> Unit) {
    var acik by remember { mutableStateOf(!UC_TARAYICIDA) }
    if (acik) Kukla3D(kansiz) { acik = false }
    Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 460.dp).clip(RoundedCornerShape(24.dp)).background(Yuzey).border(1.dp, Cizgi, RoundedCornerShape(24.dp)).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("🧊", fontSize = 44.sp)
            Spacer(Modifier.height(6.dp))
            Text("Gerçekçi 3D Kukla", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                "Gerçek fizik, gerçekçi insan modeli, kıyafet, saç ve yüz fotoğrafı." +
                    if (UC_TARAYICIDA) " Bilgisayarda tarayıcıda açılır." else "",
                color = Soluk, textAlign = TextAlign.Center, fontSize = 14.sp,
            )
            Spacer(Modifier.height(16.dp))
            Button({ acik = true }, Modifier.fillMaxWidth().height(50.dp)) { Text("3D kuklayı aç", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(ikiDe, Modifier.fillMaxWidth().height(48.dp)) { Text("Klasik 2D kuklaya geç") }
        }
    }
}

@Composable
private fun YasUyarisi(devam: () -> Unit, kansizDevam: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 460.dp).clip(RoundedCornerShape(24.dp)).background(Yuzey).border(1.5.dp, Kirmizi.copy(alpha = .6f), RoundedCornerShape(24.dp)).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(72.dp).clip(CircleShape).background(Kirmizi.copy(alpha = .15f)), contentAlignment = Alignment.Center) {
                Text("18+", color = Kirmizi, fontSize = 26.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(14.dp))
            Text("Yetişkin içerik uyarısı", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                "Bu mod kan, kopan uzuvlar ve iç organlar gibi grafik şiddet içerir. Sadece 18 yaşından büyükler için uygundur. " +
                    "Kansız modda kan ve organlar gösterilmez.",
                color = Soluk, textAlign = TextAlign.Center, fontSize = 14.sp,
            )
            Spacer(Modifier.height(18.dp))
            Button(devam, Modifier.fillMaxWidth().height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = Kirmizi)) {
                Text("18 yaşından büyüğüm, devam et", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(kansizDevam, Modifier.fillMaxWidth().height(48.dp)) { Text("Kansız modda oyna") }
        }
    }
}

@Composable
private fun KuklaOyunu(kansiz: Boolean, uceGec: () -> Unit, kansizAyarla: (Boolean) -> Unit) {
    var oyun by remember { mutableStateOf<KuklaOyun?>(null) }
    var kare by remember { mutableIntStateOf(0) }
    var alet by remember { mutableStateOf(Alet.El) }
    var kadin by remember { mutableStateOf(runCatching { Api.depo.yazi("kukla_cins") == "k" }.getOrDefault(false)) }
    var ses by remember { mutableStateOf(runCatching { Api.depo.mantik("kukla_ses", true) }.getOrDefault(true)) }
    var ulti by remember { mutableStateOf(false) }
    var olumsuz by remember { mutableStateOf(runCatching { Api.depo.mantik("kukla_olumsuz", false) }.getOrDefault(false)) }
    var sedye by remember { mutableStateOf<Sedye?>(null) }
    var ualet by remember { mutableStateOf(UAlet.Nester) }
    var boyut by remember { mutableStateOf(Size.Zero) }
    var gor by remember { mutableStateOf(Gorunum.oku(runCatching { Api.depo.yazi("kukla_gorunum") }.getOrNull())) }
    var isim by remember { mutableStateOf(runCatching { Api.depo.yazi("kukla_isim") }.getOrNull() ?: "") }
    var foto by remember { mutableStateOf(runCatching { resimYukle("kukla_yuz") }.getOrNull()) }
    var menu by remember { mutableStateOf(false) }
    var panel by remember { mutableIntStateOf(0) }
    var hamFoto by remember { mutableStateOf<ImageBitmap?>(null) }
    var acilisSelami by remember { mutableStateOf<String?>(runCatching { Hafiza.selam(isim, false) }.getOrNull()) }
    var ultiSelami by remember { mutableStateOf<String?>(null) }
    val fotoSec = rememberResimSecici { if (it != null) { hamFoto = it; menu = false } }
    val titresim = LocalHapticFeedback.current
    val olcer = rememberTextMeasurer()
    val sesRef = rememberUpdatedState(ses)
    val seslendir: (String, Boolean) -> Unit = remember { { m, k -> if (sesRef.value) runCatching { Platform.konus(m, k) } } }
    val olayF: (String) -> Unit = remember { { e -> runCatching { Hafiza.olay(e) } } }
    oyun?.let { it.kansiz = kansiz; it.sesli = seslendir; it.olumsuz = olumsuz; it.foto = foto; it.olay = olayF }
    sedye?.let { it.olumsuz = olumsuz; it.kansiz = kansiz; it.sesli = seslendir; it.foto = foto; it.gor = gor; it.olay = olayF }
    if (kansiz && ulti) ulti = false
    DisposableEffect(Unit) {
        onDispose {
            runCatching { Platform.sustur() }
            runCatching { Hafiza.ekle("puan", ((oyun?.puan ?: 0) + (sedye?.puan ?: 0)).toLong()) }
        }
    }

    fun yeniOyun(w: Float, h: Float, k: Boolean) = KuklaOyun(w, h, k, gor).also { y ->
        y.kansiz = kansiz; y.sesli = seslendir; y.olay = olayF; y.foto = foto; y.olumsuz = olumsuz
        y.selamMetni = acilisSelami; acilisSelami = null
    }
    fun gorAyarla(y: Gorunum) {
        val eski = gor; gor = y
        runCatching { Api.depo.yaziKoy("kukla_gorunum", y.yaz()) }
        oyun?.let { o ->
            o.gor = y
            if (eski.kask != y.kask) { o.kaskCan = if (y.kask) 100f else 0f; o.kaskIz.clear(); if (y.kask) o.soyle("Kaskımı taktım, artık vuramazsın!") }
            if (eski.zirh != y.zirh) { o.zirhCan = if (y.zirh) 150f else 0f; o.zirhIz.clear(); if (y.zirh) o.soyle("Çelik yelek! Hadi bakalım şimdi!") }
        }
    }
    fun cinsAyarla(k: Boolean) {
        if (kadin == k) return
        kadin = k; runCatching { Api.depo.yaziKoy("kukla_cins", if (k) "k" else "e") }
        oyun?.let { eski -> oyun = yeniOyun(eski.g, eski.h, k).also { it.lekeler = eski.lekeler } }
        sedye = null
    }
    fun yenile() {
        runCatching { Hafiza.ekle("puan", ((if (ulti) sedye?.puan else oyun?.puan) ?: 0).toLong()) }
        if (ulti) sedye = null else oyun?.let { it.kur(); it.lekeler.clear(); it.puan = 0 }
    }
    fun ultiDegis() {
        if (kansiz && !ulti) kansizAyarla(false)
        ulti = !ulti; sedye = null; runCatching { Platform.sustur() }
        if (ulti) { ultiSelami = runCatching { Hafiza.ultiSelam() }.getOrNull(); olayF("ulti") }
    }

    LaunchedEffect(Unit) {
        var son = 0L
        while (true) {
            withFrameNanos { t ->
                val o = oyun
                val dt = if (son != 0L) ((t - son) / 1e9f).coerceIn(0f, .05f) else 0f
                if (ulti) {
                    val sd = sedye
                    if (boyut.width > 0 && (sd == null || abs(sd.g - boyut.width) > 2 || abs(sd.h - boyut.height) > 2 || sd.kadin != kadin))
                        sedye = Sedye(boyut.width, boyut.height, kadin, gor).also { y ->
                            y.kansiz = kansiz; y.sesli = seslendir; y.olumsuz = olumsuz; y.foto = foto; y.olay = olayF
                            y.selamMetni = ultiSelami; ultiSelami = null
                        }
                    else sd?.guncelle(dt)
                } else if (o != null && son != 0L) o.guncelle(dt)
                son = t
                kare++
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2A2F3A), Color(0xFF15171D))))
            .border(1.dp, Cizgi, RoundedCornerShape(22.dp))
            .onSizeChanged {
                boyut = Size(it.width.toFloat(), it.height.toFloat())
                val o = oyun
                if (it.width > 0 && (o == null || abs(o.g - it.width) > 2 || abs(o.h - it.height) > 2 || o.kadin != kadin))
                    oyun = yeniOyun(it.width.toFloat(), it.height.toFloat(), kadin).also { y -> if (o != null) y.lekeler = o.lekeler }
            }
            .pointerInput(alet, ulti, ualet) {
                if (ulti) awaitEachGesture {
                    val ilk = awaitFirstDown()
                    if (panel != 0) return@awaitEachGesture
                    val sd = sedye ?: return@awaitEachGesture
                    sd.isX = ilk.position.x; sd.isY = ilk.position.y
                    sd.basla(ualet, ilk.position.x, ilk.position.y)
                    if (ualet == UAlet.Sok || ualet == UAlet.Tokat) titresim.performHapticFeedback(HapticFeedbackType.LongPress)
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val d = ev.changes.firstOrNull() ?: break
                            sd.isX = d.position.x; sd.isY = d.position.y
                            sd.tasi(d.position.x, d.position.y)
                            d.consume()
                            if (!d.pressed) break
                        }
                    } finally { sd.bitir() }
                } else awaitEachGesture {
                    val o = oyun ?: return@awaitEachGesture
                    val ilk = awaitFirstDown()
                    if (panel != 0) return@awaitEachGesture
                    var x = ilk.position.x; var y = ilk.position.y
                    o.isaretX = x; o.isaretY = y
                    when (alet) {
                        Alet.El -> o.tutBasla(x, y)
                        Alet.Balyoz -> { o.balyoz(x, y); titresim.performHapticFeedback(HapticFeedbackType.LongPress) }
                        Alet.Tabanca -> { o.ates(x, y); titresim.performHapticFeedback(HapticFeedbackType.LongPress) }
                        Alet.Bomba -> o.bombaKoy(x, y)
                        Alet.Bicak -> o.bicakBasla()
                        else -> o.basla(alet, x, y)
                    }
                    val basla = System.currentTimeMillis()
                    var hareket = 0f
                    var govdeTutuldu = true
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val d = ev.changes.firstOrNull() ?: break
                            val nx = d.position.x; val ny = d.position.y
                            hareket += hypot(nx - x, ny - y)
                            val ilerle = when (alet) {
                                Alet.Bicak -> o.kes(x, y, nx, ny)
                                Alet.El -> { o.tutTasi(nx, ny); true }
                                else -> { o.tasi(alet, x, y, nx, ny); true }
                            }
                            if (ilerle) { x = nx; y = ny }
                            o.isaretX = nx; o.isaretY = ny
                            d.consume()
                            if (!d.pressed) break
                        }
                    } finally {
                        when (alet) {
                            Alet.El -> { govdeTutuldu = o.tut == null || o.tut in o.noktalar; o.tutBirak() }
                            Alet.Bicak -> o.bicakBitir()
                            else -> o.bitir()
                        }
                    }
                    val kisa = hareket < 10 && System.currentTimeMillis() - basla < 280
                    if (kisa && alet == Alet.El && govdeTutuldu) { o.tokat(x, y); titresim.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    if (kisa && alet == Alet.Bicak) { o.sapla(x, y); titresim.performHapticFeedback(HapticFeedbackType.LongPress) }
                }
            }
        ) {
            val o = oyun
            Canvas(Modifier.fillMaxSize()) {
                @Suppress("UNUSED_EXPRESSION") kare
                val onizle = panel == 1; val ust = 46.dp.toPx()
                withTransform({ if (onizle) { val sc = .62f; translate(0f, ust - size.height * .13f * sc); scale(sc, sc, Offset(size.width / 2, 0f)) } }) {
                if (ulti) { sedye?.let { sedyeCiz(it, olcer); balonCizU(it, olcer) }; return@withTransform }
                if (o == null) return@withTransform
                val t = o.zaman
                val sx = if (o.sarsinti > 0) sin(t * 90) * 7 * o.sarsinti * o.s else 0f
                val sy = if (o.sarsinti > 0) cos(t * 110) * 7 * o.sarsinti * o.s else 0f
                val rontgen = o.sokP != null && o.sokHedef != null && (t * 16).toInt() % 2 == 0
                withTransform({ translate(sx, sy) }) {
                    for (i in 1..6) drawLine(Color.White.copy(alpha = .03f), Offset(0f, size.height * i / 7), Offset(size.width, size.height * i / 7), 2f)
                    drawRect(Color(0xFF1C1F27), Offset(0f, o.zemin), Size(size.width, size.height - o.zemin))
                    drawLine(Color.White.copy(alpha = .12f), Offset(0f, o.zemin), Offset(size.width, o.zemin), 3f)
                    kuklaCiz(o, t)
                    if (rontgen) { drawRect(Color(0x99061020)); iskeletCiz(o) }
                    parcaCiz(o)
                    efektCiz(o, olcer)
                }
                if (o.flas > 0) drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF2B0).copy(alpha = o.flas.coerceIn(0f, 1f)), Color.Transparent), Offset(o.flasX, o.flasY), 220 * o.s), 220 * o.s, Offset(o.flasX, o.flasY))
                if (o.yavas > 0) drawRect(Brush.radialGradient(listOf(Color.Transparent, Color(0x77000000)), Offset(size.width / 2, size.height / 2), size.maxDimension * .7f))
                balonCiz(o, olcer)
                }
            }
            Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val sd = sedye
                        Text("💥 ${kare.let { if (ulti) sd?.puan ?: 0 else o?.puan ?: 0 }}", fontWeight = FontWeight.Black, fontSize = 22.sp, color = Color.White)
                        val kb = o?.kombo ?: 0
                        if (olumsuz) Text("  ♾️", fontSize = 14.sp)
                        if (!ulti && kb >= 3) Text("  x$kb KOMBO", fontWeight = FontWeight.Black, fontSize = 13.sp, color = Color(0xFFFFD34D))
                    }
                    if (isim.isNotBlank()) Text("🎯 ${isim.trim()}", color = Color(0xFFFFB4B4), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(
                        if (ulti) (if (sedye?.olu == true) "Hasta öldü. ⚡ Şok ile canlandır ya da 🔄 yenile." else ualet.ipucu)
                        else if (o?.olu == true) "Kukla öldü. 🔄 ile baştan başla." else alet.ipucu,
                        color = Soluk, fontSize = 12.sp, maxLines = 2,
                    )
                }
                KuklaDugme("🔄") { yenile() }
                Spacer(Modifier.width(6.dp))
                KuklaDugme(if (menu) "✕ Kapat" else "☰ Menü", if (menu) Kirmizi else Color.Black.copy(alpha = .45f)) { menu = !menu; panel = 0 }
            }
            if (menu) {
                Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { menu = false } })
                Column(
                    Modifier.align(Alignment.TopEnd).padding(top = 54.dp, end = 12.dp).width(232.dp).clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF171A21)).border(1.dp, Cizgi, RoundedCornerShape(18.dp)).padding(6.dp),
                ) {
                    MenuSatir(if (ulti) "🔙 Normal moda dön" else "☠️ ULTİ MOD", vurgu = !ulti) { ultiDegis(); menu = false }
                    MenuSatir("♾️ Ölümsüz", if (olumsuz) "AÇIK" else "KAPALI", olumsuz) { olumsuz = !olumsuz; runCatching { Api.depo.mantikKoy("kukla_olumsuz", olumsuz) } }
                    MenuSatir("🩸 Kan", if (kansiz) "KAPALI" else "AÇIK", !kansiz) { kansizAyarla(!kansiz) }
                    MenuSatir("🔊 Ses", if (ses) "AÇIK" else "KAPALI", ses) { ses = !ses; runCatching { Api.depo.mantikKoy("kukla_ses", ses) }; if (!ses) runCatching { Platform.sustur() } }
                    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(Cizgi))
                    MenuSatir("🧊 Gerçekçi 3D kukla", "YENİ", true) { menu = false; uceGec() }
                    MenuSatir("👕 Görünüm ve isim") { panel = 1; menu = false }
                    MenuSatir("📷 Yüz fotoğrafı", if (foto != null) "VAR" else null) { fotoSec() }
                    MenuSatir("📒 Kuklanın hafızası") { panel = 2; menu = false }
                }
            }
            if (panel == 1) GorunumPaneli(
                Modifier.align(Alignment.BottomCenter), gor, kadin, isim, foto,
                gorAyarla = { gorAyarla(it) }, cinsAyarla = { cinsAyarla(it) },
                isimAyarla = { isim = it.take(20); runCatching { Api.depo.yaziKoy("kukla_isim", isim) } },
                fotoSec = fotoSec, fotoSil = { foto = null; runCatching { resimKaydet("kukla_yuz", null) } }, kapat = { panel = 0 },
            )
            if (panel == 2) HafizaPaneli(Modifier.align(Alignment.BottomCenter)) { panel = 0 }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (ulti) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (a in UAlet.entries) AletDugme(a.emoji, a.ad, a == ualet, Modifier.weight(1f)) { ualet = a }
            } else for (satir in Alet.entries.chunked(4)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (a in satir) AletDugme(a.emoji, a.ad, a == alet, Modifier.weight(1f)) { alet = a; if (a != Alet.El) Hafiza.alet(a.ad) }
            }
        }
    }
    hamFoto?.let { h -> FotoDuzenleyici(h, iptal = { hamFoto = null }) { img -> foto = img; runCatching { resimKaydet("kukla_yuz", img) }; hamFoto = null; oyun?.soyle("Bu yüz de ne? Ben o değilim!") } }
    }
}

@Composable
private fun AletDugme(emoji: String, ad: String, secili: Boolean, mod: Modifier, tikla: () -> Unit) {
    Row(
        mod.clip(RoundedCornerShape(14.dp)).background(if (secili) Kirmizi.copy(alpha = .22f) else Yuzey)
            .border(1.5.dp, if (secili) Kirmizi else Cizgi, RoundedCornerShape(14.dp)).clickable(onClick = tikla).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(emoji, fontSize = 18.sp)
        Spacer(Modifier.width(3.dp))
        Text(ad, fontSize = 11.sp, color = if (secili) Color.White else Soluk, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun MenuSatir(yazi: String, sag: String? = null, vurgu: Boolean = false, tikla: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (vurgu && sag == null) Color(0xFFC81E1E) else Color.Transparent)
            .clickable(onClick = tikla).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(yazi, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
        if (sag != null) Text(sag, fontSize = 11.sp, fontWeight = FontWeight.Black, color = if (vurgu) Color(0xFF7CE38B) else Soluk)
    }
}

@Composable
private fun PanelBaslik(baslik: String, kapat: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(baslik, fontWeight = FontWeight.Black, fontSize = 17.sp, color = Color.White, modifier = Modifier.weight(1f))
        KuklaDugme("✔ Bitti", Kirmizi) { kapat() }
    }
}

@Composable
private fun Bolum(ad: String) = Text(ad, color = Soluk, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))

@Composable
private fun Cip(yazi: String, secili: Boolean, tikla: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(12.dp)).background(if (secili) Kirmizi.copy(alpha = .25f) else Yuzey)
            .border(1.5.dp, if (secili) Kirmizi else Cizgi, RoundedCornerShape(12.dp)).clickable(onClick = tikla).padding(horizontal = 12.dp, vertical = 8.dp),
    ) { Text(yazi, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (secili) Color.White else Soluk) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RenkSec(renkler: List<Color>, secili: Int, sec: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        renkler.forEachIndexed { i, c ->
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(c).border(if (i == secili) 3.dp else 1.dp, if (i == secili) Color.White else Color.White.copy(alpha = .2f), CircleShape)
                    .clickable { sec(i) },
                contentAlignment = Alignment.Center,
            ) { if (i == secili) Text("✓", color = if (c.red + c.green + c.blue > 2.2f) Color.Black else Color.White, fontWeight = FontWeight.Black) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GorunumPaneli(
    mod: Modifier, gor: Gorunum, kadin: Boolean, isim: String, foto: ImageBitmap?,
    gorAyarla: (Gorunum) -> Unit, cinsAyarla: (Boolean) -> Unit, isimAyarla: (String) -> Unit, fotoSec: () -> Unit, fotoSil: () -> Unit, kapat: () -> Unit,
) {
    Column(
        mod.fillMaxWidth().fillMaxHeight(.55f).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(Color(0xFA121418))
            .pointerInput(Unit) { detectTapGestures { } }.verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        PanelBaslik("👕 Kuklanı hazırla", kapat)
        Bolum("İSİM (kime sinirlisin?)")
        OutlinedTextField(isim, isimAyarla, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Örn. Patron, Hoca…") }, shape = RoundedCornerShape(14.dp))
        Bolum("YÜZ FOTOĞRAFI")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (foto != null) Image(foto, null, Modifier.size(width = 46.dp, height = 52.dp).clip(RoundedCornerShape(50)), contentScale = ContentScale.Crop)
            KuklaDugme(if (foto == null) "📷 Galeriden seç" else "📷 Değiştir", Color(0xFF2F6FD0)) { fotoSec() }
            if (foto != null) KuklaDugme("🗑️ Kaldır") { fotoSil() }
        }
        Text("Fotoğraf sadece bu cihazda kalır, hiçbir yere gönderilmez.", color = Soluk, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        Bolum("CİNSİYET")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Cip("👨 Erkek", !kadin) { cinsAyarla(false) }; Cip("👩 Kadın", kadin) { cinsAyarla(true) } }
        Bolum("TEN RENGİ")
        RenkSec(TENLER, gor.ten) { gorAyarla(gor.copy(ten = it)) }
        Bolum("SAÇ")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SAC_STILLER.forEachIndexed { i, ad -> Cip(ad, gor.stil(kadin) == i) { gorAyarla(gor.copy(sac = i)) } }
        }
        Spacer(Modifier.height(10.dp))
        RenkSec(SAC_RENKLER, if (gor.sacRenk >= 0) gor.sacRenk else if (kadin) 1 else 0) { gorAyarla(gor.copy(sacRenk = it)) }
        Bolum("ÜST")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UST_TURLER.forEachIndexed { i, ad -> Cip(if (i == 0 && kadin) "Spor üstü" else ad, gor.ust == i) { gorAyarla(gor.copy(ust = i)) } }
        }
        if (gor.ust > 0) { Spacer(Modifier.height(10.dp)); RenkSec(UST_RENKLER, gor.ustRenk) { gorAyarla(gor.copy(ustRenk = it)) } }
        Bolum("ALT")
        RenkSec(ALT_RENKLER, if (gor.alt >= 0) gor.alt else if (kadin) 1 else 0) { gorAyarla(gor.copy(alt = it)) }
        Bolum("KORUMA (darbeleri emer, hasar alınca uçar)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Cip("⛑️ Çelik kask", gor.kask) { gorAyarla(gor.copy(kask = !gor.kask)) }
            Cip("🦺 Çelik yelek", gor.zirh) { gorAyarla(gor.copy(zirh = !gor.zirh)) }
        }
        Spacer(Modifier.height(16.dp))
        KuklaDugme("↺ Varsayılana dön") { gorAyarla(Gorunum()) }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun HafizaPaneli(mod: Modifier, kapat: () -> Unit) {
    var yenile by remember { mutableIntStateOf(0) }
    Column(
        mod.fillMaxWidth().fillMaxHeight(.64f).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(Color(0xF7121418))
            .pointerInput(Unit) { detectTapGestures { } }.verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        PanelBaslik("📒 Kuklanın hafızası", kapat)
        Text("Kukla ona yaptıklarını unutmaz. Bir dahaki gelişinde hatırlayıp sana söyleyecek.", color = Soluk, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        key(yenile) {
            for ((ad, n) in Hafiza.ozet()) Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ad, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("$n", color = Color(0xFFFFD34D), fontSize = 15.sp, fontWeight = FontWeight.Black)
            }
        }
        Spacer(Modifier.height(12.dp))
        KuklaDugme("🧽 Hafızasını sil (her şeyi unutsun)") { Hafiza.sifirla(); yenile++ }
    }
}

@Composable
private fun FotoDuzenleyici(src: ImageBitmap, iptal: () -> Unit, kaydet: (ImageBitmap) -> Unit) {
    var ox by remember { mutableFloatStateOf(0f) }
    var oy by remember { mutableFloatStateOf(0f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var cerceve by remember { mutableFloatStateOf(1f) }
    Box(Modifier.fillMaxSize().background(Color(0xF2080A0E)).pointerInput(Unit) { detectTapGestures { } }, contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("📷 Yüzü ayarla", fontWeight = FontWeight.Black, fontSize = 19.sp, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text("Sürükleyip kaydır, iki parmakla ya da alttaki çubukla yakınlaştır. Gözler halkalara, ağız çizgiye gelsin.", color = Soluk, fontSize = 12.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Canvas(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(Color.Black)
                    .pointerInput(Unit) { detectTransformGestures { _, pan, z, _ -> ox += pan.x; oy += pan.y; zoom = (zoom * z).coerceIn(.4f, 8f) } },
            ) {
                val p = size.width; val fw = p * .62f; val fh = p * .69f; cerceve = fw
                val sc = max(fw / src.width, fh / src.height) * zoom
                withTransform({ translate(p / 2 + ox, p / 2 + oy); scale(sc, sc, Offset.Zero) }) { drawImage(src, Offset(-src.width / 2f, -src.height / 2f)) }
                drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(0f, 0f, p, p)); addOval(Rect(p / 2 - fw / 2, p / 2 - fh / 2, p / 2 + fw / 2, p / 2 + fh / 2)) }, Color(0xB3000000))
                drawOval(Color.White, Offset(p / 2 - fw / 2, p / 2 - fh / 2), Size(fw, fh), style = Stroke(2.dp.toPx()))
                for (sx in listOf(-1f, 1f)) drawCircle(Color.White.copy(alpha = .45f), fw * .07f, Offset(p / 2 + sx * fw * .18f, p / 2 + fh * .01f), style = Stroke(1.5.dp.toPx()))
                drawLine(Color.White.copy(alpha = .4f), Offset(p / 2 - fw * .14f, p / 2 + fh * .26f), Offset(p / 2 + fw * .14f, p / 2 + fh * .26f), 1.5.dp.toPx())
            }
            Slider(zoom, { zoom = it }, valueRange = .4f..8f, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(iptal, Modifier.weight(1f).height(48.dp)) { Text("İptal") }
                Button({ kaydet(yuzKirp(src, ox / cerceve, oy / cerceve, zoom)) }, Modifier.weight(1f).height(48.dp), colors = ButtonDefaults.buttonColors(containerColor = Kirmizi)) {
                    Text("✔ Kuklaya yapıştır", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun KuklaDugme(yazi: String, zemin: Color = Color.Black.copy(alpha = .4f), renk: Color = Color.White, tikla: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(zemin).border(1.dp, Cizgi, RoundedCornerShape(12.dp)).clickable(onClick = tikla).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Text(yazi, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = renk)
    }
}
