package com.dedokistan.app.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.Api
import kotlin.math.*
import kotlin.random.Random

// ============================================================================
//  Stres Kuklası: Verlet fizikli, anatomik organları olan bir ragdoll.
//  Tut-fırlat, bıçak, testere, balyoz, tabanca, bomba, alev, şok.
//  Yüz ifadesi duruma göre değişir. +18 uyarısı ve kansız mod var.
// ============================================================================

private class Nokta(var x: Float, var y: Float, val r: Float) {
    var ox = x; var oy = y
    var tutulu = false
}

private class Cubuk(var a: Nokta, var b: Nokta, val boy: Float, val sert: Float = 1f, val grup: String? = null) { var kopuk = false; var ayrik = false }
private class Kas(val a: Nokta, val b: Nokta, val boy: Float, val sert: Float, val bag: List<Cubuk>)
private class Kemik(val c: Cubuk, val w: Float, val ad: String, val deri: Boolean) { var yanik = 0f; var testere = 0f; var vurus = 0; var kok: Nokta? = null }

// tür: 0 kan, 1 duman, 2 kıvılcım, 3 ateş, 4 kovan, 5 parıltı (kansız)
private class Parca(var x: Float, var y: Float, var vx: Float, var vy: Float, var omur: Float, val boy: Float, val tur: Int) { val omur0 = omur }
// tür: 0 zemin gölü, 1 duvar lekesi, 2 is
private class Leke(val x: Float, val y: Float, var r: Float, var hedef: Float, val tur: Int)
// tür: 0 kurşun, 1 morluk, 2 kesik
private class Iz(val u: Float, val v: Float, val tur: Int, val aci: Float, val boy: Float)

private enum class OT { Beyin, Goz, Tiroid, Kalp, Akciger, Karaciger, Mide, Pankreas, Bobrek, Mesane, Kemik, Dis, Ince, Kalin }

private class Organ(val tur: OT, val pts: List<Nokta>, val zincir: List<Cubuk>, val boy: Float, val aci: Float, val ayna: Boolean) { var atis = 0f }
private class IcOrgan(val tur: OT, val u: Float, val v: Float, val ayna: Boolean = false)
private class Bomba(val x: Float, var y: Float, var sure: Float) { var vy = 0f }
// tür: 0 kesik izi, 1 balyoz, 2 mermi izi, 3 şok halkası, 4 yazı, 5 namlu alevi
private class Efekt(val tur: Int, val x: Float, val y: Float, val x2: Float, val y2: Float, val omur0: Float, val metin: String = "", val renk: Color = Color.White) { var omur = omur0 }

private enum class Ifade { Normal, Korku, Aci, Sersem, Ofke, Sok, Olu, Bitkin }

enum class Alet(val emoji: String, val ad: String, val ipucu: String) {
    El("✋", "Tut", "Sürükle ve fırlat, dokun: tokat"),
    Bicak("🔪", "Bıçak", "Kaydır: kes"),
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

private class KuklaOyun(val g: Float, val h: Float) {
    val s = min(g / 380f, h / 590f)
    val zemin = h - 24 * s
    val noktalar = mutableListOf<Nokta>()
    val cubuklar = mutableListOf<Cubuk>()
    val kemikler = mutableListOf<Kemik>()
    val kaslar = mutableListOf<Kas>()
    val parcalar = ArrayList<Parca>()
    val lekeler = ArrayList<Leke>()
    val organlar = mutableListOf<Organ>()
    val icOrganlar = mutableListOf<IcOrgan>()
    val bombalar = mutableListOf<Bomba>()
    val govdeIz = mutableListOf<Iz>()
    val kafaIz = mutableListOf<Iz>()
    val efektler = mutableListOf<Efekt>()
    val kanayan = HashMap<Nokta, Float>()
    val segirme = HashMap<Nokta, Float>()
    var kansiz = false
    var govdeHasar = 0f; var kafaHasar = 0f
    var govdeYanik = 0f; var kafaYanik = 0f
    var kanKaybi = 0f
    var kafaYok = false; var bagirsakCikti = false; var olu = false
    var aciSure = 0f; var sersem = 0f; var sersemGoster = 0f; var ofke = 0f
    var tokatlar = 0; var tokatSure = 0f
    var sarsinti = 0f; var flas = 0f; var flasX = 0f; var flasY = 0f
    var yavas = 0f
    var puan = 0; var kombo = 0; var komboSure = 0f
    var zaman = 0f
    var sokToplam = 0f
    var isaretX = g / 2; var isaretY = h / 2
    var testereP: Offset? = null; var testereAci = 0f; var testereIz = 0f
    var alevP: Offset? = null
    var sokP: Offset? = null; var sokHedef: Nokta? = null
    private val rnd = Random(System.nanoTime())

    lateinit var kafa: Nokta; lateinit var boyun: Nokta; lateinit var orta: Nokta; lateinit var kalca: Nokta
    lateinit var solOmuz: Nokta; lateinit var sagOmuz: Nokta; lateinit var solKalca: Nokta; lateinit var sagKalca: Nokta
    lateinit var solAyak: Nokta; lateinit var sagAyak: Nokta
    val kafaR = 30 * s

    init { kur() }

    fun kur() {
        noktalar.clear(); cubuklar.clear(); kemikler.clear(); kaslar.clear(); organlar.clear(); bombalar.clear(); efektler.clear()
        govdeIz.clear(); kafaIz.clear(); kanayan.clear(); segirme.clear(); parcalar.clear()
        govdeHasar = 0f; kafaHasar = 0f; govdeYanik = 0f; kafaYanik = 0f; kanKaybi = 0f
        kafaYok = false; bagirsakCikti = false; olu = false; sokToplam = 0f
        aciSure = 0f; sersem = 0f; sersemGoster = 0f; ofke = 0f; kombo = 0
        icOrganlar.clear()
        icOrganlar += listOf(
            IcOrgan(OT.Akciger, -18f, 30f, true), IcOrgan(OT.Akciger, 18f, 30f), IcOrgan(OT.Kalp, 5f, 22f),
            IcOrgan(OT.Karaciger, -11f, 6f), IcOrgan(OT.Mide, 15f, 5f), IcOrgan(OT.Pankreas, 3f, -4f),
            IcOrgan(OT.Bobrek, -20f, -10f, true), IcOrgan(OT.Bobrek, 20f, -10f), IcOrgan(OT.Mesane, 0f, -50f),
            IcOrgan(OT.Ince, 0f, -30f), IcOrgan(OT.Kalin, 0f, -27f),
        )
        val cx = g / 2
        fun n(x: Float, y: Float, r: Float = 9f) = Nokta(cx + x * s, zemin + y * s, r * s).also { noktalar += it }
        fun c(a: Nokta, b: Nokta, sert: Float = 1f, grup: String? = null) = Cubuk(a, b, hypot(a.x - b.x, a.y - b.y), sert, grup).also { cubuklar += it }
        kafa = n(0f, -330f, 30f); boyun = n(0f, -293f)
        solOmuz = n(-38f, -284f); sagOmuz = n(38f, -284f)
        orta = n(0f, -232f, 14f); kalca = n(0f, -176f, 12f)
        solKalca = n(-20f, -170f); sagKalca = n(20f, -170f)
        val solDirsek = n(-50f, -222f); val solEl = n(-54f, -162f, 8f)
        val sagDirsek = n(50f, -222f); val sagEl = n(54f, -162f, 8f)
        val solDiz = n(-24f, -94f); solAyak = n(-26f, -10f, 10f)
        val sagDiz = n(24f, -94f); sagAyak = n(26f, -10f, 10f)
        val boyunC = c(kafa, boyun, 1f, "boyun")
        c(kafa, solOmuz, .35f, "boyun"); c(kafa, sagOmuz, .35f, "boyun")
        c(boyun, solOmuz); c(boyun, sagOmuz); c(solOmuz, sagOmuz); c(solOmuz, orta); c(sagOmuz, orta)
        c(boyun, orta); c(orta, kalca); c(kalca, solKalca); c(kalca, sagKalca); c(solKalca, sagKalca)
        c(solKalca, orta); c(sagKalca, orta); c(solOmuz, kalca, .6f); c(sagOmuz, kalca, .6f)
        c(solOmuz, sagKalca, .5f); c(sagOmuz, solKalca, .5f)
        kemikler += Kemik(boyunC, 20 * s, "boyun", true)
        kemikler += Kemik(c(solOmuz, solDirsek, 1f, "solOmuz"), 18 * s, "solUstKol", true)
        kemikler += Kemik(c(solDirsek, solEl, 1f, "solDirsek"), 14 * s, "solOnKol", true)
        kemikler += Kemik(c(sagOmuz, sagDirsek, 1f, "sagOmuz"), 18 * s, "sagUstKol", true)
        kemikler += Kemik(c(sagDirsek, sagEl, 1f, "sagDirsek"), 14 * s, "sagOnKol", true)
        kemikler += Kemik(c(solKalca, solDiz, 1f, "solKalca"), 24 * s, "solUyluk", false)
        kemikler += Kemik(c(solDiz, solAyak, 1f, "solDiz"), 19 * s, "solBaldir", false)
        kemikler += Kemik(c(sagKalca, sagDiz, 1f, "sagKalca"), 24 * s, "sagUyluk", false)
        kemikler += Kemik(c(sagDiz, sagAyak, 1f, "sagDiz"), 19 * s, "sagBaldir", false)
        fun kc(ad: String) = kemikler.first { it.ad == ad }.c
        fun kas(a: Nokta, b: Nokta, sert: Float, vararg bag: String) = kaslar.add(Kas(a, b, hypot(a.x - b.x, a.y - b.y), sert, bag.map { kc(it) }))
        kas(solKalca, solAyak, .06f, "solUyluk", "solBaldir"); kas(sagKalca, sagAyak, .06f, "sagUyluk", "sagBaldir")
        kas(orta, solDiz, .03f, "solUyluk"); kas(orta, sagDiz, .03f, "sagUyluk"); kas(solDiz, sagDiz, .02f, "solUyluk", "sagUyluk")
        kas(solOmuz, solEl, .03f, "solUstKol", "solOnKol"); kas(sagOmuz, sagEl, .03f, "sagUstKol", "sagOnKol"); kas(kafa, orta, .05f, "boyun")
    }

    fun kemik(ad: String) = kemikler.first { it.ad == ad }

    // ------------------------------------------------------------------ gövde koordinatları (u: sağ, v: yukarı)
    fun eksen(): FloatArray {
        val ux = boyun.x - kalca.x; val uy = boyun.y - kalca.y; val l = max(hypot(ux, uy), 1f)
        return floatArrayOf(ux / l, uy / l, -uy / l, ux / l, (boyun.x + kalca.x) / 2, (boyun.y + kalca.y) / 2)
    }
    fun gD(u: Float, v: Float): Offset { val e = eksen(); return Offset(e[4] + e[2] * u * s + e[0] * v * s, e[5] + e[3] * u * s + e[1] * v * s) }
    fun gY(x: Float, y: Float): Offset { val e = eksen(); val dx = x - e[4]; val dy = y - e[5]; return Offset((dx * e[2] + dy * e[3]) / s, (dx * e[0] + dy * e[1]) / s) }
    fun govdeIc(x: Float, y: Float): Boolean { val l = gY(x, y); return abs(l.x) < 42 && abs(l.y) < 62 }
    fun kafaIc(x: Float, y: Float) = !kafaYok && hypot(x - kafa.x, y - kafa.y) < kafaR * 1.15f
    fun acik() = ((govdeHasar - 60f) / 90f).coerceIn(0f, 1f)
    fun nabiz() = if (olu) 0f else max(0f, sin(zaman * 7.5f)).pow(3)

    private fun tum(): List<Nokta> { val l = ArrayList<Nokta>(noktalar); for (o in organlar) l.addAll(o.pts); return l }

    // ------------------------------------------------------------------ güncelleme
    fun guncelle(dt1: Float) {
        val dt0 = if (yavas > 0) dt1 * .3f else dt1
        yavas = max(0f, yavas - dt1)
        zaman += dt0
        repeat(3) { fizik(dt0 / 3) }
        surekli(dt0)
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
                kanKaybi = min(1f, kanKaybi + .0012f)
                if (kanKaybi >= 1f && !olu) { olu = true; yazi(kafa.x, kafa.y - 40 * s, "KAN KAYBI", Color(0xFFFF4D4D)) }
            }
        }
        // kurşun deliklerinden ve kesiklerden damla
        if (!kansiz) {
            val kanayanIz = govdeIz.filter { it.tur != 1 }
            if (kanayanIz.isNotEmpty() && rnd.nextFloat() < .08f * min(6, kanayanIz.size)) {
                val iz = kanayanIz[rnd.nextInt(kanayanIz.size)]; val w = gD(iz.u, iz.v); kan(w.x, w.y, 0f, 20 * s, 1, .9f)
            }
        }
        // kopan uzuvlar ve dışarıdaki organlar seğirir
        val sit = segirme.entries.iterator()
        while (sit.hasNext()) {
            val e = sit.next(); e.setValue(e.value - dt0)
            if (e.value <= 0) { sit.remove(); continue }
            if (rnd.nextFloat() < .12f) { val p = e.key; p.ox = p.x - (rnd.nextFloat() - .5f) * 6 * s; p.oy = p.y + rnd.nextFloat() * 5 * s }
        }
        for (o in organlar) if (o.atis > 0) {
            o.atis -= dt0
            if (o.tur == OT.Kalp && sin(zaman * 7.5f) > .97f && rnd.nextFloat() < .5f) { val p = o.pts[0]; p.oy = p.y + 3 * s }
        }
        val bit = bombalar.iterator()
        while (bit.hasNext()) {
            val b = bit.next()
            b.vy += 1400 * s * dt0; b.y += b.vy * dt0
            if (b.y > zemin - 14 * s) { b.y = zemin - 14 * s; b.vy = -b.vy * .3f }
            b.sure -= dt0
            if (rnd.nextFloat() < .5f && parcalar.size < 1000) parcalar += Parca(b.x + 12 * s, b.y - 21 * s, (rnd.nextFloat() - .5f) * 80 * s, -rnd.nextFloat() * 120 * s, .3f, 1.6f * s, 2)
            if (b.sure <= 0) { bit.remove(); patlat(b.x, b.y) }
        }
        val eit = efektler.iterator()
        while (eit.hasNext()) { val e = eit.next(); e.omur -= dt1; if (e.omur <= 0) eit.remove() }
        aciSure = max(0f, aciSure - dt0); sersem = max(0f, sersem - dt0); sersemGoster = max(0f, sersemGoster - dt0)
        ofke = max(0f, ofke - dt0); tokatSure = max(0f, tokatSure - dt0); if (tokatSure <= 0) tokatlar = 0
        komboSure = max(0f, komboSure - dt0); if (komboSure <= 0) kombo = 0
        sarsinti = max(0f, sarsinti - dt1 * 3); flas = max(0f, flas - dt1 * 3)
        if (sokP == null) sokToplam = max(0f, sokToplam - dt0 * .05f)
    }

    private fun lekeEkle(x: Float, y: Float, boy: Float) {
        if (y >= zemin - 1) {
            val l = lekeler.firstOrNull { it.tur == 0 && abs(it.x - x) < it.hedef * 1.4f }
            if (l != null) { l.hedef = min(l.hedef + boy * .18f, 90 * s); return }
            if (lekeler.size > 300) lekeler.removeAt(0)
            lekeler += Leke(x, zemin, boy * .5f, boy * (1.4f + rnd.nextFloat()), 0)
        } else {
            if (lekeler.size > 300) lekeler.removeAt(0)
            lekeler += Leke(x, y, boy, boy * (1.2f + rnd.nextFloat() * 1.4f), 1)
        }
    }

    private fun fizik(dt: Float) {
        val hepsi = tum()
        val yer = 1500 * s
        for (p in hepsi) {
            if (p.tutulu) continue
            val vx = (p.x - p.ox) * .995f; val vy = (p.y - p.oy) * .995f
            p.ox = p.x; p.oy = p.y
            p.x += vx; p.y += vy + yer * dt * dt
        }
        repeat(8) {
            for (c in cubuklar) if (!c.kopuk) coz(c.a, c.b, c.boy, c.sert)
            denge()
            val gevsek = if (olu) .25f else if (sokP != null) .3f else 1f
            for (k in kaslar) if (!kafaYok && k.bag.none { it.kopuk || it.ayrik }) coz(k.a, k.b, k.boy, k.sert * gevsek)
            for (o in organlar) for (c in o.zincir) if (!c.kopuk) coz(c.a, c.b, c.boy, c.sert)
            for (p in hepsi) sinir(p)
        }
    }

    private fun coz(a: Nokta, b: Nokta, boy: Float, sert: Float) {
        val dx = b.x - a.x; val dy = b.y - a.y
        val d = max(hypot(dx, dy), .001f)
        val f = (d - boy) / d * .5f * sert
        if (!a.tutulu) { a.x += dx * f; a.y += dy * f }
        if (!b.tutulu) { b.x -= dx * f; b.y -= dy * f }
    }

    private fun denge() {
        if (olu || sersem > 0 || kafaYok || sokP != null || noktalar.any { it.tutulu }) return
        if (cubuklar.any { (it.kopuk || it.ayrik) && (it.grup == "solKalca" || it.grup == "sagKalca" || it.grup == "solDiz" || it.grup == "sagDiz") }) return
        val k = .012f
        val ax0 = (solAyak.x + sagAyak.x) / 2
        val ax = ax0 + (g / 2 - ax0) * .01f
        kafa.x += (ax - kafa.x) * k; kafa.y += (zemin - 330 * s - kafa.y) * k
        kalca.x += (ax - kalca.x) * k; kalca.y += (zemin - 176 * s - kalca.y) * k
        solAyak.x += (ax - 24 * s - solAyak.x) * k; sagAyak.x += (ax + 24 * s - sagAyak.x) * k
    }

    private fun sinir(p: Nokta) {
        if (p.y > zemin - p.r) {
            p.y = zemin - p.r
            val vx = p.x - p.ox
            p.ox = p.x - vx * .82f
            if (p.oy < p.y) p.oy = p.y + (p.y - p.oy) * .25f
        }
        if (p.y < p.r) p.y = p.r
        if (p.x < p.r) { p.x = p.r; p.ox = p.x + (p.x - p.ox) * .4f }
        if (p.x > g - p.r) { p.x = g - p.r; p.ox = p.x + (p.x - p.ox) * .4f }
    }

    fun it(p: Nokta, vx: Float, vy: Float) { p.ox = p.x - vx; p.oy = p.y - vy }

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

    private fun kivilcim(x: Float, y: Float, n: Int, hiz: Float = 500f) {
        if (parcalar.size > 1000) return
        repeat(n) {
            val a = rnd.nextFloat() * 6.28f; val v = (.3f + rnd.nextFloat()) * hiz * s
            parcalar += Parca(x, y, cos(a) * v, sin(a) * v - 120 * s, .25f + rnd.nextFloat() * .3f, (1.2f + rnd.nextFloat()) * s, 2)
        }
    }

    private fun duman(x: Float, y: Float, n: Int) {
        if (parcalar.size > 1000) return
        repeat(n) { parcalar += Parca(x + (rnd.nextFloat() - .5f) * 10 * s, y, (rnd.nextFloat() - .5f) * 40 * s, -40 * s, 1.2f + rnd.nextFloat(), (6 + rnd.nextFloat() * 8) * s, 1) }
    }

    fun yazi(x: Float, y: Float, m: String, r: Color = Color.White) { if (efektler.count { it.tur == 4 } < 8) efektler += Efekt(4, x, y, 0f, 0f, 1.1f, m, r) }

    private fun vurus(p: Int, x: Float, y: Float) {
        kombo++; komboSure = 1.4f
        val carpan = 1 + kombo / 5
        puan += p * carpan
        if (p >= 15) yazi(x, y - 20 * s, "+${p * carpan}", Color(0xFFFFD34D))
    }

    private fun aci(sure: Float = .6f) { aciSure = max(aciSure, sure); sersem = max(sersem, sure * 2f) }

    // ------------------------------------------------------------------ hasar
    // Uzuv eklem yerinden ayrılır: gövde tarafındaki nokta kopyalanır, kemik kopyaya bağlanır ve bütün olarak düşer.
    fun kopar(grup: String) {
        val k = kemikler.firstOrNull { it.c.grup == grup && !it.c.ayrik && !it.c.kopuk } ?: return
        for (c in cubuklar) if (c.grup == grup && c !== k.c) c.kopuk = true
        val boyunMu = k.ad == "boyun"
        val kok = if (boyunMu) k.c.b else k.c.a
        val yeni = Nokta(kok.x, kok.y, kok.r).also { it.ox = kok.ox; it.oy = kok.oy }
        noktalar += yeni
        if (boyunMu) k.c.b = yeni else k.c.a = yeni
        k.c.ayrik = true; k.kok = kok
        kanayan[kok] = 2.8f; kanayan[yeni] = 2.2f
        val uc = if (boyunMu) k.c.a else k.c.b
        segirme[yeni] = 3f; segirme[uc] = 3f
        for (km in kemikler) if (km.c.a === uc) segirme[km.c.b] = 3f
        // ayrılan parçaya biraz savrulma
        it(yeni, (kok.x - orta.x) * .05f, -6 * s); it(uc, (uc.x - orta.x) * .04f, -4 * s)
        vurus(50, kok.x, kok.y); aci(1f); sarsinti = .6f
        kan(kok.x, kok.y, (kok.x - orta.x) * 4, -300 * s, 26, 3f)
        yazi(kok.x, kok.y - 30 * s, "KOPTU!", Color(0xFFFF6B6B))
        if (boyunMu) { olu = true; yavas = .6f; tiroidCikar() }
    }

    private fun tiroidCikar() { if (!kansiz) organEkle(OT.Tiroid, boyun.x, boyun.y, (rnd.nextFloat() - .5f) * 300 * s, -400 * s) }

    private fun hasarGovde(m: Float, x: Float, y: Float) {
        govdeHasar += m; vurus(m.roundToInt(), x, y)
        if (govdeHasar >= 150 && !bagirsakCikti) bagirsakDok()
        if (govdeHasar >= 110) { val l = gY(x, y); organFirlat(l.x, l.y) }
        if (govdeHasar >= 260) olu = true
    }

    private fun hasarKafa(m: Float) {
        if (kafaYok) return
        kafaHasar += m; vurus(m.roundToInt(), kafa.x, kafa.y)
        if (kafaHasar >= 120) kafaPatlat()
    }

    private fun kafaPatlat() {
        val x = kafa.x; val y = kafa.y
        kafaYok = true; olu = true; yavas = .8f; vurus(200, x, y)
        yazi(x, y - 30 * s, "KAFA GİTTİ!", Color(0xFFFF4D4D))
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
    }

    private fun bagirsakDok() {
        bagirsakCikti = true; sarsinti = .8f; yavas = .4f
        kanayan[orta] = 4f
        val m = gD(0f, -20f)
        kan(m.x, m.y, 0f, -300 * s, 90, 4f)
        yazi(m.x, m.y - 30 * s, "BAĞIRSAKLAR!", Color(0xFFFF8FA3)); vurus(150, m.x, m.y)
        if (kansiz) return
        icOrganlar.removeAll { it.tur == OT.Ince || it.tur == OT.Kalin }
        fun zincir(tur: OT, n: Int, ara: Float, r: Float, bag: Nokta, u: Float) {
            val bas = gD(u, -28f)
            val pts = (0 until n).map { Nokta(bas.x + (rnd.nextFloat() - .5f) * 14 * s, bas.y + it * ara * .7f * s, r * s) }
            pts.forEach { it.ox = it.x + (rnd.nextFloat() - .5f) * 3 * s; it.oy = it.y - 5 * s }
            val z = pts.zipWithNext { a, b -> Cubuk(a, b, ara * s, .9f) }.toMutableList()
            z += Cubuk(bag, pts[0], 16 * s, .8f)
            organlar += Organ(tur, pts, z, r * 2 * s, 0f, false).also { it.atis = 4f }
            pts.forEach { segirme[it] = 2.5f }
        }
        zincir(OT.Ince, 24, 7f, 4.2f, orta, -6f)
        zincir(OT.Kalin, 14, 9f, 6.2f, kalca, 8f)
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
        }
    }

    fun organEkle(t: OT, x: Float, y: Float, vx: Float, vy: Float, ayna: Boolean = false) {
        val boy = when (t) {
            OT.Kalp -> 13f; OT.Akciger -> 16f; OT.Karaciger -> 17f; OT.Mide -> 13f; OT.Pankreas -> 12f; OT.Bobrek -> 9f
            OT.Mesane -> 8f; OT.Beyin -> 22f; OT.Goz -> 7f; OT.Tiroid -> 8f; OT.Kemik -> 6f; OT.Dis -> 3f; else -> 6f
        } * s
        val p = Nokta(x, y, boy * .8f)
        it(p, vx / 120, vy / 120)
        val o = Organ(t, listOf(p), emptyList(), boy, rnd.nextFloat() * 360, ayna)
        if (t == OT.Kalp && !olu) o.atis = 7f else if (t != OT.Kemik && t != OT.Dis) o.atis = 2f
        organlar += o
        segirme[p] = if (t == OT.Kalp) 6f else 1.5f
        if (organlar.size > 80) organlar.removeAt(0)
    }

    private fun uzuvVur(x: Float, y: Float, gereken: Int) {
        val k = kemikler.filter { !it.c.kopuk && !it.c.ayrik }.minByOrNull { segMesafe(x, y, it.c.a.x, it.c.a.y, it.c.b.x, it.c.b.y) } ?: return
        if (segMesafe(x, y, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y) > 30 * s) return
        k.vurus++
        if (k.vurus >= gereken) k.c.grup?.let { kopar(it) }
    }

    // ------------------------------------------------------------------ aletler
    fun tokat(x: Float, y: Float) {
        val p = enYakin(x, y, 50 * s) ?: return
        val dx = p.x - x; val dy = p.y - y; val l = max(hypot(dx, dy), 1f)
        val k = 26 * s
        it(p, dx / l * k + (rnd.nextFloat() - .5f) * 10 * s, dy / l * k - 14 * s)
        vurus(5, x, y); aci(); sarsinti = .2f
        tokatlar++; tokatSure = 2f; if (tokatlar >= 4) ofke = 3f
        efektler += Efekt(3, x, y, 0f, 0f, .25f)
        if (p in noktalar) {
            if (p == kafa) hasarKafa(6f) else if (govdeIc(x, y)) hasarGovde(5f, x, y)
            kan(p.x, p.y, dx / l * 200 * s, -200 * s, 3)
        }
    }

    fun balyoz(x: Float, y: Float) {
        efektler += Efekt(1, x, y, 0f, 0f, .32f)
        val p = enYakin(x, y, 60 * s) ?: return
        val k = 60 * s
        it(p, (rnd.nextFloat() - .5f) * 30 * s, k)
        for (q in noktalar) if (q !== p && hypot(q.x - p.x, q.y - p.y) < 50 * s) it(q, 0f, k * .5f)
        vurus(20, x, y); aci(1f); sarsinti = 1f
        flas = .4f; flasX = x; flasY = y
        efektler += Efekt(3, x, y, 0f, 0f, .4f)
        kan(p.x, p.y, 0f, -450 * s, 30, 3.5f)
        when {
            p == kafa -> {
                hasarKafa(45f); sersemGoster = 2.6f
                kafaIz += Iz((x - kafa.x) / s, (y - kafa.y) / s, 1, 0f, 1f)
                if (!kansiz && rnd.nextFloat() < .6f) organEkle(OT.Dis, kafa.x, kafa.y + 10 * s, (rnd.nextFloat() - .5f) * 400 * s, -300 * s)
            }
            govdeIc(x, y) -> { val l = gY(x, y); govdeIz += Iz(l.x, l.y, 1, 0f, 1.2f); hasarGovde(40f, x, y) }
            else -> uzuvVur(x, y, 2)
        }
    }

    fun ates(x: Float, y: Float) {
        flas = .25f; flasX = x; flasY = y; sarsinti = .3f
        efektler += Efekt(2, g + 10, y - 60 * s, x, y, .12f)
        efektler += Efekt(5, g - 6 * s, y - 60 * s, 0f, 0f, .08f)
        if (parcalar.size < 1000) parcalar += Parca(g - 20 * s, y - 60 * s, -150 * s, -300 * s, 3f, 2.5f * s, 4)
        val p = enYakin(x, y, 22 * s) ?: return
        it(p, (p.x - x) * .3f - 6 * s, -8 * s)
        aci()
        kan(x, y, -200 * s + (rnd.nextFloat() - .5f) * 200 * s, -250 * s, 22, 3f)
        when {
            kafaIc(x, y) -> { kafaIz += Iz((x - kafa.x) / s, (y - kafa.y) / s, 0, 0f, 1f); hasarKafa(40f); kanayan[kafa] = 1.2f; sersemGoster = 1.5f }
            govdeIc(x, y) -> { val l = gY(x, y); govdeIz += Iz(l.x, l.y, 0, 0f, 1f); hasarGovde(30f, x, y); kanayan[orta] = (kanayan[orta] ?: 0f) + .8f }
            else -> { vurus(15, x, y); uzuvVur(x, y, 3) }
        }
    }

    fun kes(x1: Float, y1: Float, x2: Float, y2: Float, testere: Boolean = false) {
        val L = hypot(x2 - x1, y2 - y1)
        if (L < 3 * s) return
        if (!testere && L > 10 * s) efektler += Efekt(0, x1, y1, x2, y2, .3f)
        for (k in kemikler) if (!k.c.kopuk && !k.c.ayrik && kesisir(x1, y1, x2, y2, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y)) k.c.grup?.let { kopar(it) }
        for (o in organlar) for (c in o.zincir) if (!c.kopuk && kesisir(x1, y1, x2, y2, c.a.x, c.a.y, c.b.x, c.b.y)) {
            c.kopuk = true; kanayan[c.a] = 1f; kan(c.a.x, c.a.y, 0f, -100 * s, 6)
        }
        val mx = (x1 + x2) / 2; val my = (y1 + y2) / 2
        val aciD = Math.toDegrees(atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())).toFloat()
        if (govdeIc(mx, my) && L > 8 * s) {
            val l = gY(mx, my)
            govdeIz += Iz(l.x, l.y, 2, aciD, min(2.2f, L / (18 * s))); if (govdeIz.size > 60) govdeIz.removeAt(0)
            hasarGovde(12f, mx, my); aci()
            kan(mx, my, (x2 - x1) * 3, -150 * s, 10)
        }
        if (kafaIc(mx, my)) {
            kafaIz += Iz((mx - kafa.x) / s, (my - kafa.y) / s, 2, aciD, 1f); if (kafaIz.size > 30) kafaIz.removeAt(0)
            hasarKafa(10f); kan(mx, my, 0f, -150 * s, 8); aci()
        }
    }

    fun bombaKoy(x: Float, y: Float) { if (bombalar.size < 6) bombalar += Bomba(x, y, 1.6f) }

    private fun patlat(x: Float, y: Float) {
        val R = 170 * s
        flas = 1f; flasX = x; flasY = y; sarsinti = 1.4f; aci(1.5f); vurus(100, x, y); yavas = .5f; sersemGoster = 3f
        efektler += Efekt(3, x, y, 0f, 0f, .5f, "büyük")
        for (p in tum()) {
            val dx = p.x - x; val dy = p.y - y; val d = max(hypot(dx, dy), 1f)
            if (d < R) { val k = (1 - d / R) * 90 * s; it(p, dx / d * k, dy / d * k - k * .5f) }
        }
        for (k in kemikler) {
            val mx = (k.c.a.x + k.c.b.x) / 2; val my = (k.c.a.y + k.c.b.y) / 2
            val d = hypot(mx - x, my - y)
            if (d < R) k.yanik = min(1f, k.yanik + (1 - d / R) * .6f)
            if (!k.c.kopuk && !k.c.ayrik && d < R * .55f && rnd.nextFloat() < .75f) k.c.grup?.let { kopar(it) }
        }
        if (hypot(orta.x - x, orta.y - y) < R) govdeYanik = min(1f, govdeYanik + .4f)
        if (hypot(orta.x - x, orta.y - y) < R * .7f) { hasarGovde(160f, orta.x, orta.y); organFirlat(0f, 0f, true) }
        if (hypot(kafa.x - x, kafa.y - y) < R * .6f) hasarKafa(130f)
        if (parcalar.size < 900) {
            repeat(30) { parcalar += Parca(x, y, (rnd.nextFloat() - .5f) * 700 * s, -rnd.nextFloat() * 600 * s, .9f + rnd.nextFloat(), (8 + rnd.nextFloat() * 14) * s, 1) }
            repeat(24) { parcalar += Parca(x, y, (rnd.nextFloat() - .5f) * 500 * s, -rnd.nextFloat() * 500 * s, .5f, (6 + rnd.nextFloat() * 8) * s, 3) }
        }
        kivilcim(x, y, 30, 700f)
        lekeler += Leke(x, zemin, 30 * s, 46 * s, 2)
    }

    // basılı tutulan aletler
    fun basla(a: Alet, x: Float, y: Float) {
        when (a) {
            Alet.Testere -> testereP = Offset(x, y)
            Alet.Alev -> alevP = Offset(x, y)
            Alet.Sok -> { sokP = Offset(x, y); sokHedef = enYakin(x, y, 60 * s)?.takeIf { it in noktalar } }
            else -> {}
        }
    }
    fun tasi(a: Alet, x1: Float, y1: Float, x2: Float, y2: Float) {
        when (a) {
            Alet.Testere -> { testereP = Offset(x2, y2); kes(x1, y1, x2, y2, true) }
            Alet.Alev -> alevP = Offset(x2, y2)
            Alet.Sok -> { sokP = Offset(x2, y2); enYakin(x2, y2, 60 * s)?.takeIf { it in noktalar }?.let { sokHedef = it } }
            else -> {}
        }
    }
    fun bitir() { testereP = null; alevP = null; sokP = null; sokHedef = null }

    private fun surekli(dt: Float) {
        testereP?.let { t ->
            testereAci += dt * 1400
            var degdi = false
            for (k in kemikler) {
                if (k.c.kopuk || k.c.ayrik) continue
                if (segMesafe(t.x, t.y, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y) < k.w * .5f + 10 * s) {
                    degdi = true; k.testere += dt
                    kan(t.x, t.y, (rnd.nextFloat() - .5f) * 600 * s, -300 * s * rnd.nextFloat(), 2)
                    if (k.testere > .28f) k.c.grup?.let { kopar(it) }
                }
            }
            if (govdeIc(t.x, t.y)) {
                degdi = true; govdeHasar += 70 * dt; puan += 1; aci(.3f)
                testereIz += dt
                if (testereIz > .12f) { testereIz = 0f; val l = gY(t.x, t.y); govdeIz += Iz(l.x, l.y, 2, rnd.nextFloat() * 180, 1.2f); if (govdeIz.size > 60) govdeIz.removeAt(0) }
                if (govdeHasar >= 150 && !bagirsakCikti) bagirsakDok()
                if (govdeHasar >= 110 && rnd.nextFloat() < dt * 2) { val l = gY(t.x, t.y); organFirlat(l.x, l.y) }
                if (govdeHasar >= 260) olu = true
                kan(t.x, t.y, (rnd.nextFloat() - .5f) * 700 * s, -400 * s * rnd.nextFloat(), 3)
            }
            if (kafaIc(t.x, t.y)) { degdi = true; kafaHasar += 80 * dt; aci(.3f); if (kafaHasar >= 120) kafaPatlat(); kan(t.x, t.y, (rnd.nextFloat() - .5f) * 600 * s, -400 * s, 3) }
            for (o in organlar) for (c in o.zincir) if (!c.kopuk && hypot(c.a.x - t.x, c.a.y - t.y) < 12 * s) { c.kopuk = true; degdi = true }
            if (degdi) { sarsinti = max(sarsinti, .25f); kivilcim(t.x, t.y, 1, 300f) }
        }
        alevP?.let { a ->
            if (parcalar.size < 1000) repeat(3) {
                parcalar += Parca(a.x + (rnd.nextFloat() - .5f) * 16 * s, a.y, (rnd.nextFloat() - .5f) * 120 * s, (-80 - rnd.nextFloat() * 120) * s, .45f + rnd.nextFloat() * .35f, (7 + rnd.nextFloat() * 8) * s, 3)
            }
            val R = 48 * s
            var yandi = false
            for (k in kemikler) if (!k.c.kopuk && segMesafe(a.x, a.y, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y) < R) { k.yanik = min(1f, k.yanik + dt * .55f); yandi = true }
            if (hypot(a.x - orta.x, a.y - orta.y) < R * 1.6f) { govdeYanik = min(1f, govdeYanik + dt * .45f); yandi = true }
            if (!kafaYok && hypot(a.x - kafa.x, a.y - kafa.y) < R * 1.2f) { kafaYanik = min(1f, kafaYanik + dt * .5f); kafaHasar += dt * 12; yandi = true; if (kafaHasar >= 120) kafaPatlat() }
            if (yandi) { aci(.4f); puan += 1; if (rnd.nextFloat() < .3f) duman(a.x, a.y - 20 * s, 1); govdeHasar += dt * 6; if (govdeHasar > 260) olu = true }
        }
        sokP?.let { p ->
            val h = sokHedef
            if (h != null) {
                sokToplam += dt
                for (q in noktalar) { q.x += (rnd.nextFloat() - .5f) * 5 * s; q.y += (rnd.nextFloat() - .5f) * 5 * s }
                puan += 1; aci(.3f)
                if (rnd.nextFloat() < .4f) kivilcim(h.x, h.y, 2, 400f)
                if (sokToplam > 4f && !olu) { olu = true; yazi(kafa.x, kafa.y - 40 * s, "KIZARDI!", Color(0xFF7FD3FF)); kafaYanik = max(kafaYanik, .5f) }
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
        noktalar.any { it.tutulu } || bombalar.isNotEmpty() || alevP != null || testereP != null -> Ifade.Korku
        ofke > 0 -> Ifade.Ofke
        kanKaybi > .45f -> Ifade.Bitkin
        else -> Ifade.Normal
    }

    companion object {
        fun segMesafe(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
            val dx = bx - ax; val dy = by - ay
            val t = (((px - ax) * dx + (py - ay) * dy) / max(dx * dx + dy * dy, .001f)).coerceIn(0f, 1f)
            return hypot(px - (ax + dx * t), py - (ay + dy * t))
        }
        fun kesisir(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float): Boolean {
            fun yon(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float) = (qx - px) * (ry - py) - (qy - py) * (rx - px)
            return yon(cx, cy, dx, dy, ax, ay) * yon(cx, cy, dx, dy, bx, by) < 0 && yon(ax, ay, bx, by, cx, cy) * yon(ax, ay, bx, by, dx, dy) < 0
        }
    }
}

// ============================================================================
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

private fun tenRengi(o: KuklaOyun, yanik: Float) = lerp(lerp(TEN, SOLGUN, o.kanKaybi * .7f), KOMUR, yanik * .85f)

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
}

private fun DrawScope.zincirCiz(o: Organ) {
    val ince = o.tur == OT.Ince
    var p = Path(); var bos = true
    val yollar = mutableListOf<Path>()
    o.pts.forEachIndexed { i, n ->
        if (bos) { p.moveTo(n.x, n.y); bos = false } else p.lineTo(n.x, n.y)
        val sonraki = o.zincir.getOrNull(i)
        if (i < o.pts.size - 1 && sonraki != null && sonraki.kopuk) { yollar += p; p = Path(); bos = true }
    }
    if (!bos) yollar += p
    for (yp in yollar) {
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
private fun DrawScope.yuz(o: KuklaOyun, r: Float, t: Float, bakX: Float, bakY: Float) {
    val s = o.s
    val ifade = o.ifade()
    val gy = r * .02f
    val titre = if (ifade == Ifade.Sok || ifade == Ifade.Korku) (Random.nextFloat() - .5f) * r * .04f else 0f
    val kirpma = (t % 3.7f) < .12f && ifade == Ifade.Normal
    val kasRenk = Color(0xFF3A2618)
    fun kas(sx: Float, ic: Float, dis: Float) = cizgi(sx * r * .14f, gy - r * ic, sx * r * .52f, gy - r * dis, 3.2f * s, kasRenk)
    val (kIc, kDis) = when (ifade) {
        Ifade.Korku, Ifade.Sok -> .42f to .34f
        Ifade.Aci -> .36f to .22f
        Ifade.Ofke -> .17f to .32f
        Ifade.Bitkin, Ifade.Olu -> .24f to .2f
        else -> .27f to .28f
    }
    for (sx in listOf(-1f, 1f)) kas(sx, kIc, kDis)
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
                daire(ix, iy, ir, rg(Offset(ix, iy), ir, Color(0xFF7FB4E0), Color(0xFF3B6EA5), Color(0xFF1F3F66)))
                daire(ix, iy, ir * .5f, Color.Black); daire(ix - ir * .35f, iy - ir * .35f, ir * .3f, Color.White)
                val kapak = when (ifade) { Ifade.Ofke -> .55f; Ifade.Bitkin -> .6f; else -> 0f }
                if (kapak > 0) drawArc(lerp(TEN, SOLGUN, o.kanKaybi * .7f), 180f, 180f, true, Offset(ex - rx - s, ey - ry - s), Size(rx * 2 + 2 * s, ry * 4 * kapak + 2 * s))
                drawArc(Color(0xFF4A2E20), 200f, 140f, false, Offset(ex - rx, ey - ry), Size(rx * 2, ry * 2), style = Stroke(2f * s))
            }
        }
    }
    yol(Path().apply { moveTo(-r * .02f, gy + r * .02f); quadraticTo(-r * .12f, gy + r * .26f, -r * .02f, gy + r * .3f) }, 2.4f * s, TEN_KOYU)
    daire(-r * .08f, gy + r * .3f, r * .035f, Color(0x66603020)); daire(r * .06f, gy + r * .3f, r * .035f, Color(0x66603020))
    if (o.kafaHasar > 25 && !o.kansiz) cizgi(-r * .05f, gy + r * .33f, -r * .03f, gy + r * .55f, 2.6f * s, KAN)
    val my = gy + r * .52f
    when (ifade) {
        Ifade.Normal -> drawArc(Color(0xFF7A3A30), 20f, 140f, false, Offset(-r * .26f, my - r * .16f), Size(r * .52f, r * .2f), style = Stroke(2.6f * s, cap = StrokeCap.Round))
        Ifade.Korku -> { oval(0f, my, r * .13f, r * .17f, Color(0xFF3A0E0C)); cizgi(-r * .08f, my - r * .12f, r * .08f, my - r * .12f, 2.5f * s, Color.White) }
        Ifade.Aci -> {
            val w = r * (.24f + sin(t * 30) * .02f)
            val p = Path().apply { moveTo(-w, my - r * .08f); lineTo(w, my - r * .08f); lineTo(w * .7f, my + r * .15f); lineTo(-w * .7f, my + r * .15f); close() }
            drawPath(p, Color(0xFF3A0E0C)); drawRect(Color.White, Offset(-w * .9f, my - r * .08f), Size(w * 1.8f, r * .06f))
            oval(0f, my + r * .1f, w * .45f, r * .05f, Color(0xFFD06070))
        }
        Ifade.Sersem -> {
            val p = Path().apply { moveTo(-r * .22f, my); for (i in 1..6) lineTo(-r * .22f + i * r * .073f, my + (if (i % 2 == 0) 0f else r * .05f)) }
            yol(p, 2.4f * s, Color(0xFF7A3A30)); oval(r * .12f, my + r * .1f, r * .06f, r * .09f, Color(0xFFD06070))
        }
        Ifade.Ofke, Ifade.Sok -> {
            val w = r * .24f
            drawRect(Color(0xFF7A3A30), Offset(-w - s, my - r * .09f - s), Size(w * 2 + 2 * s, r * .18f + 2 * s))
            drawRect(Color(0xFFF7F2E6), Offset(-w, my - r * .09f), Size(w * 2, r * .18f))
            cizgi(-w, my, w, my, 1.2f * s, Color(0xFF9A8A78))
            for (i in 1..4) cizgi(-w + i * w * .4f, my - r * .09f, -w + i * w * .4f, my + r * .09f, 1.2f * s, Color(0xFF9A8A78))
        }
        Ifade.Olu -> { oval(0f, my, r * .14f, r * .1f, Color(0xFF3A0E0C)); oval(r * .06f, my + r * .12f, r * .07f, r * .11f, Color(0xFFD06070)) }
        Ifade.Bitkin -> drawArc(Color(0xFF7A3A30), 200f, 140f, false, Offset(-r * .2f, my - r * .02f), Size(r * .4f, r * .16f), style = Stroke(2.4f * s, cap = StrokeCap.Round))
    }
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
            if (!kansiz) cizgi(x, y, x + 1, y + 16 * s, 3 * s, KAN)
        }
        1 -> { daire(x, y, 15 * s * iz.boy, Color(0x405B2A4A)); daire(x, y, 9 * s * iz.boy, Color(0x405B2A6A)) }
        else -> yer(x, y, iz.aci) {
            val l = 18 * s * iz.boy
            cizgi(-l, 0f, l, 0f, 6 * s, if (kansiz) Color(0xFF55555F) else KAN_KOYU)
            cizgi(-l * .85f, 0f, l * .85f, 0f, 3.4f * s, if (kansiz) Color(0xFFBDBDC8) else YAG)
            cizgi(-l * .7f, 0f, l * .7f, 0f, 1.8f * s, if (kansiz) Color(0xFF8A8A95) else KAN_ACIK)
        }
    }
}

// ---------------------------------------------------------------- kukla
private fun DrawScope.kuklaCiz(o: KuklaOyun, t: Float) {
    val s = o.s
    val kansiz = o.kansiz

    for (l in o.lekeler) when (l.tur) {
        2 -> oval(l.x, l.y, l.r * 1.4f, l.r * .25f, Color.Black.copy(alpha = .5f))
        0 -> { oval(l.x, l.y, l.r * 1.6f, l.r * .32f, if (kansiz) Color(0x557FB2FF) else Color(0xE6700808)); if (!kansiz) oval(l.x - l.r * .3f, l.y - l.r * .05f, l.r * .5f, l.r * .08f, Color(0x33FFFFFF)) }
        else -> daire(l.x, l.y, l.r, if (kansiz) Color(0x557FB2FF) else Color(0xD98E0A0A))
    }

    for (org in o.organlar) if (org.tur == OT.Ince || org.tur == OT.Kalin) zincirCiz(org)
    for (org in o.organlar) if (org.tur != OT.Ince && org.tur != OT.Kalin) {
        val p = org.pts[0]
        yer(p.x, p.y, org.aci + (p.x - p.ox) * 2, org.ayna) { organSekil(org.tur, org.boy, t, org.atis > 0) }
    }

    fun kemikRenk(k: Kemik) = if (k.deri) tenRengi(o, k.yanik) else lerp(KOT, KOMUR, k.yanik * .8f)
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
        if (k.yanik > .5f) for (i in 1..3) daire(a.x + dx * i / 4f, a.y + dy * i / 4f, w * .12f, Color(0xFFFF6A00).copy(alpha = (k.yanik - .5f) * abs(sin(t * 6 + i))))
    }
    fun el(k: Kemik) {
        if (k.c.kopuk) return
        val a = k.c.a; val b = k.c.b; val dx = b.x - a.x; val dy = b.y - a.y; val l = max(hypot(dx, dy), 1f)
        val ux = dx / l; val uy = dy / l; val rnk = kemikRenk(k)
        val px = b.x + ux * 3 * s; val py = b.y + uy * 3 * s
        for (i in 0..3) {
            val ang = (i - 1.5f) * .2f; val cx = ux * cos(ang) - uy * sin(ang); val cy = ux * sin(ang) + uy * cos(ang)
            val bx = px + (-uy) * (i - 1.5f) * 2.6f * s; val by = py + ux * (i - 1.5f) * 2.6f * s
            val boyP = (if (i == 1 || i == 2) 11f else 9f) * s
            cizgi(bx, by, bx + cx * boyP, by + cy * boyP, 3.6f * s, lerp(rnk, Color.Black, .4f)); cizgi(bx, by, bx + cx * boyP, by + cy * boyP, 2.6f * s, rnk)
        }
        cizgi(px, py, px + (ux * .5f - uy * .9f) * 8 * s, py + (uy * .5f + ux * .9f) * 8 * s, 3.4f * s, rnk)
        daire(px, py, 7.5f * s, lerp(rnk, Color.Black, .35f)); daire(px, py, 6.6f * s, rnk)
    }
    fun ayak(k: Kemik) {
        if (k.c.kopuk) return
        val b = k.c.b
        oval(b.x + 3 * s, b.y + 3 * s, 14 * s, 7 * s, Color(0xFF141418)); oval(b.x + 1 * s, b.y + 1 * s, 12 * s, 5 * s, Color(0xFF26262E))
        cizgi(b.x - 9 * s, b.y + 7 * s, b.x + 16 * s, b.y + 7 * s, 2 * s, Color(0xFFD8D8D8))
    }
    kemikCiz(o.kemik("solUyluk")); kemikCiz(o.kemik("solBaldir")); ayak(o.kemik("solBaldir"))
    kemikCiz(o.kemik("solUstKol")); kemikCiz(o.kemik("solOnKol")); el(o.kemik("solOnKol"))
    if (!o.kemik("solUstKol").c.ayrik) daire(o.solOmuz.x, o.solOmuz.y, 10 * s, tenRengi(o, o.govdeYanik))

    // gövde (çıplak gövde, kot pantolon)
    val e = o.eksen()
    val ten = tenRengi(o, o.govdeYanik)
    val oS = o.solOmuz; val oG = o.sagOmuz; val kS = o.solKalca; val kG = o.sagKalca
    val b1 = o.gD(-33f, -40f); val b2 = o.gD(33f, -40f); val u70 = o.gD(0f, 66f); val r42 = o.gD(40f, 4f); val l42 = o.gD(-40f, 4f)
    val kw = (kG.x - kS.x) * .35f
    val pant = Path().apply { moveTo(b1.x, b1.y); lineTo(b2.x, b2.y); lineTo(kG.x + kw, kG.y); lineTo(kS.x - kw, kS.y); close() }
    drawPath(pant, KOT); drawPath(pant, Color(0xFF1A2E50), style = Stroke(3f))
    val govde = Path().apply {
        moveTo(oS.x, oS.y); quadraticTo(u70.x, u70.y, oG.x, oG.y); quadraticTo(r42.x, r42.y, b2.x, b2.y); lineTo(b1.x, b1.y); quadraticTo(l42.x, l42.y, oS.x, oS.y); close()
    }
    drawPath(govde, rg(o.gD(-8f, 14f), 62 * s, lerp(ten, Color.White, .12f), ten, lerp(ten, Color.Black, .25f)))
    drawPath(govde, lerp(ten, Color.Black, .45f), style = Stroke(2.4f * s))
    val ang = Math.toDegrees(atan2(e[3].toDouble(), e[2].toDouble())).toFloat()
    val mrk = o.gD(0f, 0f)
    yer(mrk.x, mrk.y, ang) {
        val gl = lerp(ten, Color.Black, .3f).copy(alpha = .5f)
        for (sx in listOf(-1f, 1f)) {
            yol(Path().apply { moveTo(sx * 5 * s, -52 * s); quadraticTo(sx * 18 * s, -48 * s, sx * 32 * s, -51 * s) }, 1.6f * s, gl)
            drawArc(gl, 20f, 140f, false, Offset(sx * 15 * s - 15 * s, -44 * s), Size(30 * s, 22 * s), style = Stroke(1.8f * s))
        }
        cizgi(0f, -30 * s, 0f, 26 * s, 1.4f * s, gl)
        for (yy in listOf(-12f, 0f, 12f)) for (sx in listOf(-1f, 1f)) cizgi(sx * 3 * s, yy * s, sx * 12 * s, yy * s + 1.5f * s, 1.3f * s, gl)
        oval(0f, 24 * s, 2 * s, 2.6f * s, lerp(ten, Color.Black, .5f))
        if (o.govdeYanik > .4f) for (i in 0..7) daire(((i * 37) % 50 - 25) * s, ((i * 53) % 80 - 40) * s, 3 * s, Color(0xFFFF7A2A).copy(alpha = (o.govdeYanik - .4f) * (.4f + .6f * abs(sin(t * 5 + i)))))
        val ac = o.acik()
        if (o.govdeHasar >= 60) {
            val w = 35 * s * (.45f + .55f * ac); val hh = 56 * s * (.45f + .55f * ac); val cy = 2 * s
            oval(0f, cy, w + 3.5f * s, hh + 3.5f * s, lerp(ten, KAN_KOYU, .5f))
            oval(0f, cy, w + 2 * s, hh + 2 * s, if (kansiz) Color(0xFF9A9AA8) else YAG)
            oval(0f, cy, w, hh, if (kansiz) Color(0xFF6A6A75) else KASR)
            val delik = Path().apply { addOval(Rect(-w + 2.5f * s, cy - hh + 2.5f * s, w - 2.5f * s, cy + hh - 2.5f * s)) }
            clipPath(delik) {
                drawRect(if (kansiz) Color(0xFF3A3A44) else Color(0xFF3A0606), Offset(-60 * s, -70 * s), Size(120 * s, 140 * s))
                if (!kansiz) govdeIci(o, t)
                else for (i in 0..6) cizgi(-30 * s, -48 * s + i * 7.5f * s, 30 * s, -46 * s + i * 7.5f * s, 3 * s, Color(0xFFBDBDC8))
                drawOval(Brush.radialGradient(listOf(Color.Transparent, Color(0x99000000)), Offset(0f, cy), max(w, hh)), Offset(-w, cy - hh), Size(w * 2, hh * 2))
            }
        }
    }
    for (iz in o.govdeIz) { val w = o.gD(iz.u, iz.v); izCiz(w.x, w.y, iz, s, kansiz) }
    cizgi(b1.x, b1.y, b2.x, b2.y, 7 * s, Color(0xFF3B2A1E))
    drawRect(Color(0xFFD4B04A), Offset((b1.x + b2.x) / 2 - 5 * s, (b1.y + b2.y) / 2 - 4 * s), Size(10 * s, 8 * s), style = Stroke(2 * s))

    // boyun ve kafa
    kemikCiz(o.kemik("boyun"))
    if (!o.kafaYok) {
        val k = o.kafa; val r = o.kafaR
        val bn = o.kemik("boyun").c.b
        val aciK = Math.toDegrees(atan2((k.y - bn.y).toDouble(), (k.x - bn.x).toDouble())).toFloat() + 90f
        val tk = tenRengi(o, o.kafaYanik)
        val ifade = o.ifade()
        val dx = o.isaretX - k.x; val dy = o.isaretY - k.y; val dl = max(hypot(dx, dy), 1f)
        val rad = Math.toRadians(-aciK.toDouble()).toFloat()
        val bx = (dx * cos(rad) - dy * sin(rad)) / dl; val by = (dx * sin(rad) + dy * cos(rad)) / dl
        yer(k.x, k.y, aciK) {
            for (sx in listOf(-1f, 1f)) { daire(sx * r * .9f, r * .05f, r * .2f, lerp(tk, Color.Black, .3f)); daire(sx * r * .9f, r * .05f, r * .11f, lerp(tk, Color.Black, .45f)) }
            oval(0f, 0f, r * .9f + 2f * s, r + 2f * s, lerp(tk, Color.Black, .45f))
            oval(0f, 0f, r * .9f, r, rg(Offset(-r * .3f, -r * .3f), r * 1.4f, lerp(tk, Color.White, .15f), tk, lerp(tk, Color.Black, .2f)))
            drawArc(Color(0x22301A10), 20f, 140f, false, Offset(-r * .75f, r * .1f), Size(r * 1.5f, r * .85f), style = Stroke(r * .14f))
            if (ifade == Ifade.Sok) for (i in 0..10) {
                val a = (200 + i * 14) * PI.toFloat() / 180; val l = r * (1.45f + Random.nextFloat() * .25f)
                cizgi(cos(a) * r * .8f, sin(a) * r * .8f, cos(a) * l, sin(a) * l, 3.5f * s, SAC)
            }
            if (o.kafaYanik < .7f) {
                drawArc(SAC, 180f, 180f, true, Offset(-r * .95f, -r * 1.08f), Size(r * 1.9f, r * 1.25f))
                for (i in 0..5) daire(-r * .7f + i * r * .28f, -r * .48f, r * .15f, SAC)
                for (i in 0..4) yol(Path().apply { moveTo(-r * .5f + i * r * .25f, -r * 1.0f); quadraticTo(-r * .4f + i * r * .25f, -r * .8f, -r * .55f + i * r * .25f, -r * .55f) }, 1.2f * s, Color(0x55FFFFFF))
            } else for (i in 0..6) daire(-r * .6f + i * r * .2f, -r * .75f, r * .08f, Color(0xFF1A1008))
            yuz(o, r, t, bx, by)
            if (o.kafaYanik > .3f) oval(0f, 0f, r * .9f, r, KOMUR.copy(alpha = (o.kafaYanik - .3f) * .6f))
            if (o.kafaHasar >= 60 && !kansiz) yol(Path().apply { moveTo(-r * .1f, -r); lineTo(r * .1f, -r * .6f); lineTo(-r * .05f, -r * .3f); lineTo(r * .15f, -r * .05f) }, 3f * s, KAN_KOYU)
            if (ifade == Ifade.Sersem) for (i in 0..2) { val a = t * 4 + i * 2.09f; yildiz(cos(a) * r * .9f, -r * 1.25f + sin(a) * r * .2f, r * .14f, Color(0xFFFFD34D)) }
        }
        for (iz in o.kafaIz) izCiz(k.x + iz.u * s, k.y + iz.v * s, iz, s, kansiz)
    }

    kemikCiz(o.kemik("sagUyluk")); kemikCiz(o.kemik("sagBaldir")); ayak(o.kemik("sagBaldir"))
    if (!o.kemik("sagUstKol").c.ayrik) daire(o.sagOmuz.x, o.sagOmuz.y, 10 * s, tenRengi(o, o.govdeYanik))
    kemikCiz(o.kemik("sagUstKol")); kemikCiz(o.kemik("sagOnKol")); el(o.kemik("sagOnKol"))
    for (k in o.kemikler) if (k.c.ayrik && !k.c.kopuk) {
        val boyunMu = k.ad == "boyun"
        val uc = if (boyunMu) k.c.b else k.c.a; val diger = if (boyunMu) k.c.a else k.c.b
        val d = Math.toDegrees(atan2((uc.y - diger.y).toDouble(), (uc.x - diger.x).toDouble())).toFloat()
        guduk(uc.x, uc.y, k.w, d, kemikRenk(k), kansiz, t)
        k.kok?.let { kk -> if (!boyunMu) guduk(kk.x, kk.y, k.w, Math.toDegrees(atan2((kk.y - o.orta.y).toDouble(), (kk.x - o.orta.x).toDouble())).toFloat(), kemikRenk(k), kansiz, t) }
    }
    if (o.kafaYok || o.kemik("boyun").c.ayrik) {
        val e2 = o.eksen()
        guduk(o.boyun.x, o.boyun.y, 22 * s, Math.toDegrees(atan2(e2[1].toDouble(), e2[0].toDouble())).toFloat() + 180f, ten, kansiz, t)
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
        val f = e.omur / e.omur0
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
//  Ekran
// ============================================================================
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
    KuklaOyunu(kansiz) { kansiz = it; runCatching { Api.depo.mantikKoy("kukla_kansiz", it) } }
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
private fun KuklaOyunu(kansiz: Boolean, kansizAyarla: (Boolean) -> Unit) {
    var oyun by remember { mutableStateOf<KuklaOyun?>(null) }
    var kare by remember { mutableIntStateOf(0) }
    var alet by remember { mutableStateOf(Alet.El) }
    val titresim = LocalHapticFeedback.current
    val olcer = rememberTextMeasurer()
    oyun?.kansiz = kansiz

    LaunchedEffect(Unit) {
        var son = 0L
        while (true) {
            withFrameNanos { t ->
                val o = oyun
                if (o != null && son != 0L) o.guncelle(((t - son) / 1e9f).coerceIn(0f, .033f))
                son = t
                kare++
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2A2F3A), Color(0xFF15171D))))
            .border(1.dp, Cizgi, RoundedCornerShape(22.dp))
            .onSizeChanged { if (it.width > 0 && (oyun == null || oyun!!.g != it.width.toFloat() || oyun!!.h != it.height.toFloat())) oyun = KuklaOyun(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(alet) {
                awaitEachGesture {
                    val o = oyun ?: return@awaitEachGesture
                    val ilk = awaitFirstDown()
                    var x = ilk.position.x; var y = ilk.position.y
                    o.isaretX = x; o.isaretY = y
                    var tutulan: Nokta? = null
                    when (alet) {
                        Alet.El -> tutulan = o.enYakin(x, y, 40 * o.s)?.also { it.tutulu = true }
                        Alet.Balyoz -> { o.balyoz(x, y); titresim.performHapticFeedback(HapticFeedbackType.LongPress) }
                        Alet.Tabanca -> { o.ates(x, y); titresim.performHapticFeedback(HapticFeedbackType.LongPress) }
                        Alet.Bomba -> o.bombaKoy(x, y)
                        Alet.Bicak -> {}
                        else -> o.basla(alet, x, y)
                    }
                    val basla = System.currentTimeMillis()
                    var hareket = 0f
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val d = ev.changes.firstOrNull() ?: break
                            val nx = d.position.x; val ny = d.position.y
                            hareket += hypot(nx - x, ny - y)
                            if (alet == Alet.Bicak) o.kes(x, y, nx, ny) else o.tasi(alet, x, y, nx, ny)
                            tutulan?.let { p -> p.ox = p.x; p.oy = p.y; p.x = nx; p.y = ny }
                            x = nx; y = ny; o.isaretX = x; o.isaretY = y
                            d.consume()
                            if (!d.pressed) break
                        }
                    } finally {
                        o.bitir()
                        tutulan?.let { p ->
                            p.tutulu = false; o.sersem = 1.5f
                            p.ox = p.x - (p.x - p.ox) * 1.4f; p.oy = p.y - (p.y - p.oy) * 1.4f
                        }
                    }
                    if (alet == Alet.El && hareket < 12 && System.currentTimeMillis() - basla < 250) {
                        o.tokat(x, y); titresim.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            }
        ) {
            val o = oyun
            Canvas(Modifier.fillMaxSize()) {
                @Suppress("UNUSED_EXPRESSION") kare
                if (o == null) return@Canvas
                val t = o.zaman
                val sx = if (o.sarsinti > 0) (Random.nextFloat() - .5f) * 16 * o.sarsinti * o.s else 0f
                val sy = if (o.sarsinti > 0) (Random.nextFloat() - .5f) * 16 * o.sarsinti * o.s else 0f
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
                if (o.flas > 0) drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF2B0).copy(alpha = o.flas), Color.Transparent), Offset(o.flasX, o.flasY), 220 * o.s), 220 * o.s, Offset(o.flasX, o.flasY))
                if (o.yavas > 0) drawRect(Brush.radialGradient(listOf(Color.Transparent, Color(0x77000000)), Offset(size.width / 2, size.height / 2), size.maxDimension * .7f))
            }
            Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("💥 ${kare.let { o?.puan ?: 0 }}", fontWeight = FontWeight.Black, fontSize = 22.sp, color = Color.White)
                        val kb = o?.kombo ?: 0
                        if (kb >= 3) Text("  x$kb KOMBO", fontWeight = FontWeight.Black, fontSize = 13.sp, color = Color(0xFFFFD34D))
                    }
                    Text(if (o?.olu == true) "Kukla öldü. Yenile ile baştan başla." else alet.ipucu, color = Soluk, fontSize = 12.sp)
                }
                KuklaDugme(if (kansiz) "🩸 Kapalı" else "🩸 Açık") { kansizAyarla(!kansiz) }
                Spacer(Modifier.width(6.dp))
                KuklaDugme("🔄 Yenile") { oyun?.let { it.kur(); it.lekeler.clear(); it.puan = 0 } }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (satir in Alet.entries.chunked(4)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (a in satir) {
                    val secili = a == alet
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (secili) Kirmizi.copy(alpha = .22f) else Yuzey)
                            .border(1.5.dp, if (secili) Kirmizi else Cizgi, RoundedCornerShape(14.dp)).clickable { alet = a }.padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(a.emoji, fontSize = 18.sp)
                        Spacer(Modifier.width(3.dp))
                        Text(a.ad, fontSize = 11.sp, color = if (secili) Color.White else Soluk, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun KuklaDugme(yazi: String, tikla: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = .4f)).border(1.dp, Cizgi, RoundedCornerShape(12.dp)).clickable(onClick = tikla).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Text(yazi, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}
