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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.Api
import kotlin.math.*
import kotlin.random.Random

// ============================================================================
//  Stres Kuklası: Verlet fizikli bir ragdoll. Tut-fırlat, bıçakla kes, balyozla ez,
//  vur, bombala. Eklemler kopar, kan sıçrar, gövde açılınca organlar çıkar.
//  (+18 uyarısı ve kansız mod var.)
// ============================================================================

private class Nokta(var x: Float, var y: Float, val r: Float) {
    var ox = x; var oy = y
    var tutulu = false
}

private class Cubuk(val a: Nokta, val b: Nokta, var boy: Float, val sert: Float = 1f, val grup: String? = null) {
    var kopuk = false
}

private class Kas(val a: Nokta, val b: Nokta, val boy: Float, val sert: Float, val bag: List<Cubuk>)

private class Kemik(val c: Cubuk, val kalinlik: Float, val renk: Color, val ad: String)

private class Parcacik(var x: Float, var y: Float, var vx: Float, var vy: Float, var omur: Float, val boy: Float, val tur: Int)
private class Leke(val x: Float, val y: Float, val r: Float, val tur: Int, val aci: Float)
private class Yerel(val u: Float, val v: Float, val tur: Int, val aci: Float, val boy: Float)

enum class Alet(val emoji: String, val ad: String) {
    El("✋", "Tut"), Bicak("🔪", "Bıçak"), Balyoz("🔨", "Balyoz"), Tabanca("🔫", "Tabanca"), Bomba("💣", "Bomba")
}

private enum class OrganTur { Kalp, Akciger, Karaciger, Mide, Bobrek, Bagirsak, Beyin, Goz, Kemik }

private class Organ(val tur: OrganTur, val pts: List<Nokta>, val zincir: List<Cubuk>, val boy: Float, val aci: Float)

private class Bomba(val x: Float, var y: Float, var sure: Float) { var vy = 0f }

private class KuklaOyun(val g: Float, val h: Float) {
    val s = min(g / 380f, h / 590f)
    val zemin = h - 24 * s
    val noktalar = mutableListOf<Nokta>()
    val cubuklar = mutableListOf<Cubuk>()
    val kemikler = mutableListOf<Kemik>()
    val kaslar = mutableListOf<Kas>()
    val parcaciklar = ArrayList<Parcacik>()
    val lekeler = ArrayList<Leke>()
    val organlar = mutableListOf<Organ>()
    val bombalar = mutableListOf<Bomba>()
    val govdeIzleri = mutableListOf<Yerel>()
    val kafaIzleri = mutableListOf<Yerel>()
    val kanayan = HashMap<Nokta, Float>()
    var kansiz = false
    var govdeHasar = 0f
    var kafaHasar = 0f
    var kafaYok = false
    var organlarCikti = false
    var aciSure = 0f
    var sersem = 0f
    lateinit var solAyakN: Nokta; lateinit var sagAyakN: Nokta
    var sarsinti = 0f
    var flas = 0f
    var flasX = 0f; var flasY = 0f
    var puan = 0
    var olu = false
    val kemikVurus = HashMap<Cubuk, Int>()
    private val rnd = Random(System.nanoTime())

    lateinit var kafa: Nokta; lateinit var boyun: Nokta; lateinit var orta: Nokta; lateinit var kalca: Nokta
    lateinit var solOmuz: Nokta; lateinit var sagOmuz: Nokta; lateinit var solKalca: Nokta; lateinit var sagKalca: Nokta
    val kafaR = 30 * s

    init { kur() }

    fun kur() {
        noktalar.clear(); cubuklar.clear(); kemikler.clear(); kaslar.clear(); organlar.clear(); bombalar.clear()
        govdeIzleri.clear(); kafaIzleri.clear(); kanayan.clear(); parcaciklar.clear(); kemikVurus.clear()
        govdeHasar = 0f; kafaHasar = 0f; kafaYok = false; organlarCikti = false; olu = false
        val cx = g / 2
        fun n(x: Float, y: Float, r: Float = 9f) = Nokta(cx + x * s, zemin + y * s, r * s).also { noktalar += it }
        fun c(a: Nokta, b: Nokta, sert: Float = 1f, grup: String? = null) =
            Cubuk(a, b, hypot(a.x - b.x, a.y - b.y), sert, grup).also { cubuklar += it }
        kafa = n(0f, -330f, 30f); boyun = n(0f, -293f)
        solOmuz = n(-38f, -284f); sagOmuz = n(38f, -284f)
        orta = n(0f, -232f, 14f); kalca = n(0f, -176f, 12f)
        solKalca = n(-20f, -170f); sagKalca = n(20f, -170f)
        val solDirsek = n(-50f, -222f); val solEl = n(-54f, -162f, 8f)
        val sagDirsek = n(50f, -222f); val sagEl = n(54f, -162f, 8f)
        val solDiz = n(-24f, -94f); val solAyak = n(-26f, -10f, 10f)
        val sagDiz = n(24f, -94f); val sagAyak = n(26f, -10f, 10f)
        solAyakN = solAyak; sagAyakN = sagAyak; sersem = 0f
        val boyunC = c(kafa, boyun, 1f, "boyun")
        c(kafa, solOmuz, .35f, "boyun"); c(kafa, sagOmuz, .35f, "boyun")
        // gövde (kesilmez, sert)
        c(boyun, solOmuz); c(boyun, sagOmuz); c(solOmuz, sagOmuz); c(solOmuz, orta); c(sagOmuz, orta)
        c(boyun, orta); c(orta, kalca); c(kalca, solKalca); c(kalca, sagKalca); c(solKalca, sagKalca)
        c(solKalca, orta); c(sagKalca, orta); c(solOmuz, kalca, .6f); c(sagOmuz, kalca, .6f)
        c(solOmuz, sagKalca, .5f); c(sagOmuz, solKalca, .5f)
        val ten = Color(0xFFE8B897); val gomlek = Color(0xFFB0283A); val kot = Color(0xFF2C4A7A)
        kemikler += Kemik(boyunC, 20 * s, ten, "boyun")
        kemikler += Kemik(c(solOmuz, solDirsek, 1f, "solOmuz"), 19 * s, gomlek, "solUstKol")
        kemikler += Kemik(c(solDirsek, solEl, 1f, "solDirsek"), 15 * s, ten, "solOnKol")
        kemikler += Kemik(c(sagOmuz, sagDirsek, 1f, "sagOmuz"), 19 * s, gomlek, "sagUstKol")
        kemikler += Kemik(c(sagDirsek, sagEl, 1f, "sagDirsek"), 15 * s, ten, "sagOnKol")
        kemikler += Kemik(c(solKalca, solDiz, 1f, "solKalca"), 24 * s, kot, "solUyluk")
        kemikler += Kemik(c(solDiz, solAyak, 1f, "solDiz"), 19 * s, kot, "solBaldir")
        kemikler += Kemik(c(sagKalca, sagDiz, 1f, "sagKalca"), 24 * s, kot, "sagUyluk")
        kemikler += Kemik(c(sagDiz, sagAyak, 1f, "sagDiz"), 19 * s, kot, "sagBaldir")
        // kaslar: uzuvlar tamamen bükülüp yayılmasın (kukla canlıyken)
        fun kemikC(ad: String) = kemikler.first { it.ad == ad }.c
        fun kas(a: Nokta, b: Nokta, sert: Float, vararg bag: String) =
            kaslar.add(Kas(a, b, hypot(a.x - b.x, a.y - b.y), sert, bag.map { kemikC(it) }))
        kas(solKalca, solAyak, .06f, "solUyluk", "solBaldir"); kas(sagKalca, sagAyak, .06f, "sagUyluk", "sagBaldir")
        kas(orta, solDiz, .03f, "solUyluk"); kas(orta, sagDiz, .03f, "sagUyluk")
        kas(solDiz, sagDiz, .02f, "solUyluk", "sagUyluk")
        kas(solOmuz, solEl, .03f, "solUstKol", "solOnKol"); kas(sagOmuz, sagEl, .03f, "sagUstKol", "sagOnKol")
        kas(kafa, orta, .05f, "boyun")
        for (p in noktalar) { p.ox = p.x; p.oy = p.y }
    }

    // ------------------------------------------------------------------ gövde koordinatları
    fun govdeEksen(): FloatArray {
        val ux = boyun.x - kalca.x; val uy = boyun.y - kalca.y
        val l = max(hypot(ux, uy), 1f)
        // yukarı birim, sağ birim, merkez
        return floatArrayOf(ux / l, uy / l, -uy / l, ux / l, (boyun.x + kalca.x) / 2, (boyun.y + kalca.y) / 2)
    }
    fun govdeDunya(u: Float, v: Float): Offset {
        val e = govdeEksen()
        return Offset(e[4] + e[2] * u * s + e[0] * v * s, e[5] + e[3] * u * s + e[1] * v * s)
    }
    fun govdeYerel(x: Float, y: Float): Offset {
        val e = govdeEksen(); val dx = x - e[4]; val dy = y - e[5]
        return Offset((dx * e[2] + dy * e[3]) / s, (dx * e[0] + dy * e[1]) / s)
    }
    fun govdeIcinde(x: Float, y: Float): Boolean {
        val l = govdeYerel(x, y); return abs(l.x) < 42 && abs(l.y) < 62
    }
    fun kafaIcinde(x: Float, y: Float) = !kafaYok && hypot(x - kafa.x, y - kafa.y) < kafaR * 1.15f

    // ------------------------------------------------------------------ fizik
    fun guncelle(dt0: Float) {
        val adim = 3
        val dt = dt0 / adim
        repeat(adim) { fizik(dt) }
        // kan ve parçacıklar
        val it = parcaciklar.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.vy += 1400 * s * dt0; p.x += p.vx * dt0; p.y += p.vy * dt0; p.omur -= dt0
            var carpti = false
            if (p.y > zemin) { p.y = zemin; carpti = true }
            if (p.x < 0) { p.x = 0f; carpti = true }
            if (p.x > g) { p.x = g; carpti = true }
            if (carpti && p.tur == 0) {
                if (lekeler.size > 420) lekeler.removeAt(0)
                lekeler += Leke(p.x, p.y, p.boy * (1.2f + rnd.nextFloat() * 1.6f), if (p.y >= zemin - 1) 0 else 1, rnd.nextFloat() * 6.28f)
                it.remove()
            } else if (carpti || p.omur <= 0) it.remove()
        }
        // kopan yerlerden kan fışkırır
        val kit = kanayan.entries.iterator()
        while (kit.hasNext()) {
            val e = kit.next(); val p = e.key
            e.setValue(e.value - dt0)
            if (e.value <= 0) { kit.remove(); continue }
            val kuvvet = min(1f, e.value / 2f)
            if (rnd.nextFloat() < .35f + kuvvet * .5f)
                kan(p.x, p.y, (rnd.nextFloat() - .5f) * 220 * s, (-120 - rnd.nextFloat() * 320 * kuvvet) * s, 1, 1.6f)
        }
        // bombalar
        val bit = bombalar.iterator()
        while (bit.hasNext()) {
            val b = bit.next()
            b.vy += 1400 * s * dt0; b.y += b.vy * dt0
            if (b.y > zemin - 14 * s) { b.y = zemin - 14 * s; b.vy = -b.vy * .3f }
            b.sure -= dt0
            if (b.sure <= 0) { bit.remove(); patlat(b.x, b.y) }
        }
        aciSure = max(0f, aciSure - dt0)
        sersem = max(0f, sersem - dt0)
        sarsinti = max(0f, sarsinti - dt0 * 3)
        flas = max(0f, flas - dt0 * 3)
    }

    private fun tumNoktalar(): Sequence<Nokta> = noktalar.asSequence() + organlar.asSequence().flatMap { it.pts }

    private fun fizik(dt: Float) {
        val yer = 1500 * s
        for (p in tumNoktalar()) {
            if (p.tutulu) continue
            val vx = (p.x - p.ox) * .995f; val vy = (p.y - p.oy) * .995f
            p.ox = p.x; p.oy = p.y
            p.x += vx; p.y += vy + yer * dt * dt
        }
        repeat(8) {
            for (c in cubuklar) if (!c.kopuk) coz(c)
            denge()
            val gevsek = if (olu) .25f else 1f
            for (k in kaslar) if (!kafaYok && k.bag.none { it.kopuk }) kasCoz(k, gevsek)
            for (o in organlar) for (c in o.zincir) coz(c)
            for (p in tumNoktalar()) sinir(p)
        }
    }

    private fun coz(c: Cubuk) {
        val dx = c.b.x - c.a.x; val dy = c.b.y - c.a.y
        val d = max(hypot(dx, dy), .001f)
        val f = (d - c.boy) / d * .5f * c.sert
        val ox = dx * f; val oy = dy * f
        if (!c.a.tutulu) { c.a.x += ox; c.a.y += oy }
        if (!c.b.tutulu) { c.b.x -= ox; c.b.y -= oy }
    }

    // canlıyken ve sersem değilken kukla yavaşça doğrulur
    private fun denge() {
        if (olu || sersem > 0 || kafaYok || noktalar.any { it.tutulu }) return
        if (cubuklar.any { it.kopuk && (it.grup == "solKalca" || it.grup == "sagKalca" || it.grup == "solDiz" || it.grup == "sagDiz") }) return
        val k = .012f
        val ayakX = (solAyakN.x + sagAyakN.x) / 2
        kafa.x += (ayakX - kafa.x) * k; kafa.y += (zemin - 330 * s - kafa.y) * k
        kalca.x += (ayakX - kalca.x) * k; kalca.y += (zemin - 176 * s - kalca.y) * k
        solAyakN.x += (ayakX - 24 * s - solAyakN.x) * k; sagAyakN.x += (ayakX + 24 * s - sagAyakN.x) * k
    }

    private fun kasCoz(k: Kas, gevsek: Float) {
        val dx = k.b.x - k.a.x; val dy = k.b.y - k.a.y
        val d = max(hypot(dx, dy), .001f)
        val f = (d - k.boy) / d * .5f * k.sert * gevsek
        if (!k.a.tutulu) { k.a.x += dx * f; k.a.y += dy * f }
        if (!k.b.tutulu) { k.b.x -= dx * f; k.b.y -= dy * f }
    }

    private fun sinir(p: Nokta) {
        if (p.y > zemin - p.r) {
            p.y = zemin - p.r
            val vx = p.x - p.ox
            p.ox = p.x - vx * .82f // sürtünme
            if (p.oy < p.y) p.oy = p.y + (p.y - p.oy) * .25f
        }
        if (p.y < p.r) { p.y = p.r }
        if (p.x < p.r) { p.x = p.r; p.ox = p.x + (p.x - p.ox) * .4f }
        if (p.x > g - p.r) { p.x = g - p.r; p.ox = p.x + (p.x - p.ox) * .4f }
    }

    fun it(p: Nokta, vx: Float, vy: Float) { p.ox = p.x - vx; p.oy = p.y - vy }

    fun enYakin(x: Float, y: Float, menzil: Float): Nokta? =
        tumNoktalar().filter { hypot(it.x - x, it.y - y) < menzil + it.r }.minByOrNull { hypot(it.x - x, it.y - y) - it.r }

    fun kan(x: Float, y: Float, vx: Float, vy: Float, n: Int, boy: Float = 2.6f) {
        if (parcaciklar.size > 900) return
        repeat(n) {
            parcaciklar += Parcacik(x, y, vx + (rnd.nextFloat() - .5f) * 160 * s, vy + (rnd.nextFloat() - .5f) * 160 * s,
                2.5f, (boy * .75f + rnd.nextFloat() * 1.8f) * s, if (kansiz) 2 else 0)
        }
    }

    private fun aci(sure: Float = .6f) { aciSure = sure; sersem = max(sersem, sure * 2f) }

    // Bir eklem grubunu kopar (boyun, solOmuz, ...)
    fun kopar(grup: String) {
        var oldu = false
        for (c in cubuklar) if (c.grup == grup && !c.kopuk) {
            c.kopuk = true; oldu = true
            kanayan[c.a] = 2.6f; kanayan[c.b] = 2.6f
        }
        if (oldu) {
            puan += 50; aci(1f); sarsinti = .6f
            val k = cubuklar.first { it.grup == grup }
            kan((k.a.x + k.b.x) / 2, (k.a.y + k.b.y) / 2, 0f, -300 * s, 22, 3f)
            if (grup == "boyun") olu = true
        }
    }

    private fun hasarGovde(m: Float, x: Float, y: Float) {
        govdeHasar += m; puan += m.roundToInt()
        if (govdeHasar >= 150 && !organlarCikti) organlariCikar(x, y)
        if (govdeHasar >= 250) olu = true
    }

    private fun hasarKafa(m: Float) {
        if (kafaYok) return
        kafaHasar += m; puan += m.roundToInt()
        if (kafaHasar >= 120) kafaPatlat()
    }

    private fun kafaPatlat() {
        kafaYok = true; olu = true; puan += 200
        for (c in cubuklar) if (c.grup == "boyun") c.kopuk = true
        kanayan[boyun] = 4f
        sarsinti = 1f
        kan(kafa.x, kafa.y, 0f, -400 * s, 120, 4f)
        if (!kansiz) {
            organEkle(OrganTur.Beyin, kafa.x, kafa.y - 6 * s, 0f, -500 * s)
            organEkle(OrganTur.Goz, kafa.x - 10 * s, kafa.y, -300 * s, -400 * s)
            organEkle(OrganTur.Goz, kafa.x + 10 * s, kafa.y, 300 * s, -400 * s)
            repeat(5) { organEkle(OrganTur.Kemik, kafa.x, kafa.y, (rnd.nextFloat() - .5f) * 900 * s, -300 * s - rnd.nextFloat() * 500 * s) }
        }
        // kafa noktası artık serbest değil; boyunda gizlenir
        kafa.x = boyun.x; kafa.y = boyun.y; kafa.ox = kafa.x; kafa.oy = kafa.y
    }

    private fun organlariCikar(x: Float, y: Float) {
        organlarCikti = true; puan += 150; sarsinti = .8f
        kanayan[orta] = 4f
        kan(x, y, 0f, -300 * s, 90, 4f)
        if (kansiz) return
        fun yerinden(t: OrganTur, u: Float, v: Float) {
            val w = govdeDunya(u, v)
            organEkle(t, w.x, w.y, (w.x - orta.x) * 9 + (rnd.nextFloat() - .5f) * 300 * s, -300 * s - rnd.nextFloat() * 400 * s)
        }
        yerinden(OrganTur.Kalp, 8f, 26f)
        yerinden(OrganTur.Akciger, -18f, 32f); yerinden(OrganTur.Akciger, 20f, 32f)
        yerinden(OrganTur.Karaciger, 14f, 2f); yerinden(OrganTur.Mide, -12f, 0f)
        yerinden(OrganTur.Bobrek, -16f, -22f); yerinden(OrganTur.Bobrek, 16f, -22f)
        // bağırsak: gövdeye bağlı bir zincir olarak sarkar
        val bas = govdeDunya(0f, -28f)
        val pts = (0 until 14).map { Nokta(bas.x + (rnd.nextFloat() - .5f) * 10 * s, bas.y + it * 7 * s, 6 * s) }
        pts.forEach { it.ox = it.x; it.oy = it.y - 4 * s }
        val zincir = pts.zipWithNext { a, b -> Cubuk(a, b, 9 * s, .9f) }.toMutableList()
        zincir += Cubuk(orta, pts[0], 18 * s, .8f)
        organlar += Organ(OrganTur.Bagirsak, pts, zincir, 12 * s, 0f)
    }

    fun organEkle(t: OrganTur, x: Float, y: Float, vx: Float, vy: Float) {
        val boy = when (t) {
            OrganTur.Kalp -> 15f; OrganTur.Akciger -> 18f; OrganTur.Karaciger -> 18f; OrganTur.Mide -> 15f
            OrganTur.Bobrek -> 9f; OrganTur.Beyin -> 22f; OrganTur.Goz -> 7f; OrganTur.Kemik -> 6f; OrganTur.Bagirsak -> 12f
        } * s
        val p = Nokta(x, y, boy * .8f)
        it(p, vx / 120, vy / 120)
        organlar += Organ(t, listOf(p), emptyList(), boy, rnd.nextFloat() * 360)
    }

    // ------------------------------------------------------------------ aletler
    fun tokat(x: Float, y: Float) {
        val p = enYakin(x, y, 50 * s) ?: return
        val dx = p.x - x; val dy = p.y - y; val l = max(hypot(dx, dy), 1f)
        val k = 26 * s
        it(p, dx / l * k + (rnd.nextFloat() - .5f) * 10 * s, dy / l * k - 14 * s)
        puan += 5; aci(); sarsinti = .2f
        if (p in noktalar) {
            if (p == kafa) hasarKafa(6f) else if (govdeIcinde(x, y)) hasarGovde(5f, x, y)
            kan(p.x, p.y, dx / l * 200 * s, -200 * s, 4)
        }
    }

    fun balyoz(x: Float, y: Float) {
        val p = enYakin(x, y, 60 * s) ?: return
        val k = 60 * s
        it(p, (rnd.nextFloat() - .5f) * 30 * s, k)
        for (q in noktalar) if (q !== p && hypot(q.x - p.x, q.y - p.y) < 50 * s) it(q, 0f, k * .5f)
        puan += 20; aci(1f); sarsinti = 1f
        flas = .5f; flasX = x; flasY = y
        kan(p.x, p.y, 0f, -450 * s, 30, 3.5f)
        when {
            p == kafa -> { hasarKafa(45f); kafaIzleri += Yerel((x - kafa.x) / s, (y - kafa.y) / s, 1, rnd.nextFloat() * 360, 1f) }
            govdeIcinde(x, y) -> {
                val l = govdeYerel(x, y); govdeIzleri += Yerel(l.x, l.y, 1, rnd.nextFloat() * 360, 1.2f); hasarGovde(40f, x, y)
            }
            else -> uzuvVur(x, y, 2)
        }
    }

    fun ates(x: Float, y: Float) {
        flas = .25f; flasX = x; flasY = y; sarsinti = .3f
        val p = enYakin(x, y, 22 * s) ?: return
        it(p, (p.x - x) * .3f, -8 * s)
        puan += 15; aci()
        kan(x, y, (rnd.nextFloat() - .5f) * 300 * s, -350 * s, 24, 3f)
        when {
            kafaIcinde(x, y) -> { kafaIzleri += Yerel((x - kafa.x) / s, (y - kafa.y) / s, 0, 0f, 1f); hasarKafa(40f); kanayan[kafa] = 1.2f }
            govdeIcinde(x, y) -> {
                val l = govdeYerel(x, y); govdeIzleri += Yerel(l.x, l.y, 0, 0f, 1f); hasarGovde(30f, x, y); kanayan[orta] = (kanayan[orta] ?: 0f) + .8f
            }
            else -> uzuvVur(x, y, 3)
        }
    }

    // uzuvlara gelen darbeler: birkaç vuruşta eklem kopar
    private fun uzuvVur(x: Float, y: Float, gereken: Int) {
        val k = kemikler.filter { !it.c.kopuk }.minByOrNull { segMesafe(x, y, it.c.a.x, it.c.a.y, it.c.b.x, it.c.b.y) } ?: return
        if (segMesafe(x, y, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y) > 30 * s) return
        val n = (kemikVurus[k.c] ?: 0) + 1
        kemikVurus[k.c] = n
        if (n >= gereken) k.c.grup?.let { kopar(it) }
    }

    fun kes(x1: Float, y1: Float, x2: Float, y2: Float) {
        if (hypot(x2 - x1, y2 - y1) < 3 * s) return
        for (k in kemikler) {
            if (k.c.kopuk) continue
            if (kesisir(x1, y1, x2, y2, k.c.a.x, k.c.a.y, k.c.b.x, k.c.b.y)) k.c.grup?.let { kopar(it) }
        }
        // gövdeyi kesen hızlı bir çizgi: yarık + hasar
        val mx = (x1 + x2) / 2; val my = (y1 + y2) / 2
        if (govdeIcinde(mx, my) && hypot(x2 - x1, y2 - y1) > 8 * s) {
            val l = govdeYerel(mx, my)
            govdeIzleri += Yerel(l.x, l.y, 2, Math.toDegrees(atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())).toFloat(), min(2.2f, hypot(x2 - x1, y2 - y1) / (18 * s)))
            if (govdeIzleri.size > 60) govdeIzleri.removeAt(0)
            hasarGovde(12f, mx, my); aci()
            kan(mx, my, (x2 - x1) * 3, -150 * s, 10)
        }
        if (kafaIcinde(mx, my)) {
            kafaIzleri += Yerel((mx - kafa.x) / s, (my - kafa.y) / s, 2, Math.toDegrees(atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())).toFloat(), 1f)
            hasarKafa(10f); kan(mx, my, 0f, -150 * s, 8); aci()
        }
    }

    fun bombaKoy(x: Float, y: Float) { if (bombalar.size < 6) bombalar += Bomba(x, y, 1.6f) }

    private fun patlat(x: Float, y: Float) {
        val R = 170 * s
        flas = 1f; flasX = x; flasY = y; sarsinti = 1.4f; aci(1.5f); puan += 100
        for (p in tumNoktalar()) {
            val dx = p.x - x; val dy = p.y - y; val d = max(hypot(dx, dy), 1f)
            if (d < R) {
                val k = (1 - d / R) * 90 * s
                it(p, dx / d * k, dy / d * k - k * .5f)
            }
        }
        for (k in kemikler) {
            val mx = (k.c.a.x + k.c.b.x) / 2; val my = (k.c.a.y + k.c.b.y) / 2
            if (!k.c.kopuk && hypot(mx - x, my - y) < R * .55f && rnd.nextFloat() < .75f) k.c.grup?.let { kopar(it) }
        }
        if (hypot(orta.x - x, orta.y - y) < R * .7f) hasarGovde(160f, orta.x, orta.y)
        if (hypot(kafa.x - x, kafa.y - y) < R * .6f) hasarKafa(130f)
        repeat(26) {
            parcaciklar += Parcacik(x, y, (rnd.nextFloat() - .5f) * 700 * s, -rnd.nextFloat() * 600 * s, .9f, (8 + rnd.nextFloat() * 14) * s, 1)
        }
        if (lekeler.size > 420) lekeler.removeAt(0)
        lekeler += Leke(x, zemin, 40 * s, 2, 0f)
    }

    companion object {
        fun segMesafe(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
            val dx = bx - ax; val dy = by - ay
            val t = (((px - ax) * dx + (py - ay) * dy) / max(dx * dx + dy * dy, .001f)).coerceIn(0f, 1f)
            return hypot(px - (ax + dx * t), py - (ay + dy * t))
        }
        fun kesisir(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float): Boolean {
            fun yon(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float) = (qx - px) * (ry - py) - (qy - py) * (rx - px)
            val d1 = yon(cx, cy, dx, dy, ax, ay); val d2 = yon(cx, cy, dx, dy, bx, by)
            val d3 = yon(ax, ay, bx, by, cx, cy); val d4 = yon(ax, ay, bx, by, dx, dy)
            return d1 * d2 < 0 && d3 * d4 < 0
        }
    }
}

// ============================================================================
//  Çizim
// ============================================================================
private val KAN = Color(0xFF8E0A0A)
private val KAN_ACIK = Color(0xFFC81E1E)
private val KAN_KOYU = Color(0xFF4A0303)
private val TEN = Color(0xFFE8B897)
private val TEN_KOYU = Color(0xFFB5805F)
private val KEMIK = Color(0xFFF2EBDD)

private fun DrawScope.kapsul(a: Offset, b: Offset, w: Float, renk: Color) {
    drawLine(renk.copy(red = renk.red * .55f, green = renk.green * .55f, blue = renk.blue * .55f), a, b, w + 4f, StrokeCap.Round)
    drawLine(renk, a, b, w, StrokeCap.Round)
    // ışık: kenarda ince açık çizgi
    val dx = b.x - a.x; val dy = b.y - a.y; val l = max(hypot(dx, dy), 1f)
    val nx = -dy / l * w * .22f; val ny = dx / l * w * .22f
    drawLine(Color.White.copy(alpha = .18f), Offset(a.x + nx, a.y + ny), Offset(b.x + nx, b.y + ny), w * .22f, StrokeCap.Round)
}

private fun DrawScope.guduk(p: Offset, w: Float, kansiz: Boolean) {
    drawCircle(if (kansiz) Color(0xFF9A9AA8) else KAN_KOYU, w * .55f, p)
    drawCircle(if (kansiz) Color(0xFFBDBDC8) else KAN, w * .45f, p)
    drawCircle(KEMIK, w * .18f, p)
}

private fun DrawScope.organCiz(o: Organ, t: Float) {
    if (o.tur == OrganTur.Bagirsak) {
        val path = Path()
        o.pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
        drawPath(path, Color(0xFF8C3A44), style = Stroke(o.boy * 1.05f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(path, Color(0xFFD9848C), style = Stroke(o.boy * .8f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(path, Color.White.copy(alpha = .25f), style = Stroke(o.boy * .2f, cap = StrokeCap.Round))
        return
    }
    val p = o.pts[0]; val c = Offset(p.x, p.y); val b = o.boy
    rotate(o.aci + (p.x - p.ox) * 2, c) {
        when (o.tur) {
            OrganTur.Kalp -> {
                val atis = 1f + sin(t * 9) * .05f
                val path = Path().apply {
                    moveTo(c.x, c.y + b * .9f * atis)
                    cubicTo(c.x - b * 1.4f * atis, c.y - b * .1f, c.x - b * .7f, c.y - b * 1.1f * atis, c.x, c.y - b * .35f)
                    cubicTo(c.x + b * .7f, c.y - b * 1.1f * atis, c.x + b * 1.4f * atis, c.y - b * .1f, c.x, c.y + b * .9f * atis)
                }
                drawPath(path, Color(0xFF7A0D12)); drawPath(path, Color(0xFFB0202A), style = Stroke(2f))
                drawCircle(Color.White.copy(alpha = .3f), b * .18f, Offset(c.x - b * .4f, c.y - b * .4f))
                drawLine(Color(0xFF3A6EA8), Offset(c.x + b * .1f, c.y - b * .5f), Offset(c.x + b * .2f, c.y - b * 1.1f), b * .25f, StrokeCap.Round)
            }
            OrganTur.Akciger -> {
                drawOval(Color(0xFFC96A7A), Offset(c.x - b * .55f, c.y - b), Size(b * 1.1f, b * 2f))
                drawOval(Color(0xFFE59AA6), Offset(c.x - b * .35f, c.y - b * .8f), Size(b * .5f, b * 1.2f))
                for (i in 0..3) drawCircle(Color(0xFFA24C5C), b * .08f, Offset(c.x + (i - 1.5f) * b * .2f, c.y + b * .3f))
            }
            OrganTur.Karaciger -> {
                val path = Path().apply { moveTo(c.x - b, c.y - b * .4f); quadraticTo(c.x, c.y - b * .9f, c.x + b * 1.1f, c.y - b * .3f); quadraticTo(c.x + b * .2f, c.y + b * .8f, c.x - b, c.y - b * .4f) }
                drawPath(path, Color(0xFF6B1A18)); drawPath(path, Color(0xFF9A2F28), style = Stroke(2f))
                drawCircle(Color.White.copy(alpha = .2f), b * .15f, Offset(c.x - b * .3f, c.y - b * .4f))
            }
            OrganTur.Mide -> {
                drawOval(Color(0xFFD99A8A), Offset(c.x - b, c.y - b * .6f), Size(b * 2f, b * 1.3f))
                drawArc(Color(0xFFB0705F), 20f, 140f, false, Offset(c.x - b * .6f, c.y - b * .4f), Size(b * 1.2f, b * .9f), style = Stroke(2f))
            }
            OrganTur.Bobrek -> {
                drawOval(Color(0xFF7E2424), Offset(c.x - b * .6f, c.y - b), Size(b * 1.2f, b * 2f))
                drawCircle(Color(0xFF4A1010), b * .3f, Offset(c.x + b * .5f, c.y))
            }
            OrganTur.Beyin -> {
                drawOval(Color(0xFFE7A7AE), Offset(c.x - b, c.y - b * .7f), Size(b * 2f, b * 1.4f))
                for (i in 0..5) drawArc(Color(0xFFB46C76), 180f + i * 25, 120f, false, Offset(c.x - b * .8f + i * b * .2f, c.y - b * .5f), Size(b * .6f, b * .7f), style = Stroke(2.2f))
                drawLine(Color(0xFFB46C76), Offset(c.x, c.y - b * .7f), Offset(c.x, c.y + b * .6f), 2.5f)
            }
            OrganTur.Goz -> {
                drawCircle(Color.White, b, c); drawCircle(Color(0xFF3B6EA5), b * .5f, Offset(c.x + b * .3f, c.y))
                drawCircle(Color.Black, b * .25f, Offset(c.x + b * .35f, c.y))
                drawLine(KAN, Offset(c.x - b, c.y), Offset(c.x - b * 2.2f, c.y + b * .4f), b * .35f, StrokeCap.Round)
            }
            OrganTur.Kemik -> {
                drawLine(KEMIK, Offset(c.x - b, c.y), Offset(c.x + b, c.y), b * .7f, StrokeCap.Round)
                drawCircle(KEMIK, b * .45f, Offset(c.x - b, c.y - b * .2f)); drawCircle(KEMIK, b * .45f, Offset(c.x + b, c.y + b * .2f))
            }
            OrganTur.Bagirsak -> {}
        }
    }
}

private fun DrawScope.kuklaCiz(o: KuklaOyun, t: Float) {
    val s = o.s
    fun P(n: Nokta) = Offset(n.x, n.y)
    val kansiz = o.kansiz

    // lekeler (zemin ve duvar)
    for (l in o.lekeler) {
        when (l.tur) {
            2 -> drawOval(Color.Black.copy(alpha = .45f), Offset(l.x - l.r * 1.4f, l.y - l.r * .25f), Size(l.r * 2.8f, l.r * .5f))
            else -> {
                val r = if (kansiz) Color(0xFF7FB2FF).copy(alpha = .35f) else KAN.copy(alpha = .85f)
                if (l.tur == 0) drawOval(r, Offset(l.x - l.r * 1.6f, l.y - l.r * .35f), Size(l.r * 3.2f, l.r * .7f))
                else drawCircle(r, l.r, Offset(l.x, l.y))
            }
        }
    }

    val e = o.govdeEksen()
    fun G(u: Float, v: Float) = o.govdeDunya(u, v)
    // arka uzuvlar: sol kol/bacak
    fun kemik(ad: String) = o.kemikler.first { it.ad == ad }
    fun kemikCiz(k: Kemik) {
        if (k.c.kopuk) return
        kapsul(P(k.c.a), P(k.c.b), k.kalinlik, k.renk)
    }
    kemikCiz(kemik("solUyluk")); kemikCiz(kemik("solBaldir"))
    kemikCiz(kemik("solUstKol")); kemikCiz(kemik("solOnKol"))
    // ayakkabı ve el (sol)
    fun ayak(k: Kemik) { if (!k.c.kopuk) { val b = P(k.c.b); drawOval(Color(0xFF1C1C22), Offset(b.x - 13 * s, b.y - 6 * s), Size(26 * s, 13 * s)) } }
    fun el(k: Kemik) { if (!k.c.kopuk) drawCircle(TEN_KOYU, 9 * s, P(k.c.b)).also { drawCircle(TEN, 7.5f * s, P(k.c.b)) } }
    ayak(kemik("solBaldir")); el(kemik("solOnKol"))

    // gövde: gömlek + kot
    val omuzSol = P(o.solOmuz); val omuzSag = P(o.sagOmuz); val kalcaSol = P(o.solKalca); val kalcaSag = P(o.sagKalca)
    val bel1 = G(-34f, -38f); val bel2 = G(34f, -38f)
    val gomlek = Path().apply {
        moveTo(omuzSol.x, omuzSol.y); quadraticTo(G(0f, 70f).x, G(0f, 70f).y, omuzSag.x, omuzSag.y)
        quadraticTo(G(42f, 0f).x, G(42f, 0f).y, bel2.x, bel2.y); lineTo(bel1.x, bel1.y)
        quadraticTo(G(-42f, 0f).x, G(-42f, 0f).y, omuzSol.x, omuzSol.y); close()
    }
    val pantolon = Path().apply {
        moveTo(bel1.x, bel1.y); lineTo(bel2.x, bel2.y); lineTo(kalcaSag.x + (kalcaSag.x - kalcaSol.x) * .35f, kalcaSag.y)
        lineTo(kalcaSol.x - (kalcaSag.x - kalcaSol.x) * .35f, kalcaSol.y); close()
    }
    drawPath(pantolon, Color(0xFF2C4A7A)); drawPath(pantolon, Color(0xFF1A2E50), style = Stroke(3f))
    drawPath(gomlek, Color(0xFFB0283A)); drawPath(gomlek, Color(0xFF6E1522), style = Stroke(3f))
    // kemer
    drawLine(Color(0xFF3B2A1E), bel1, bel2, 7 * s)
    drawCircle(Color(0xFFD4B04A), 4 * s, Offset((bel1.x + bel2.x) / 2, (bel1.y + bel2.y) / 2))

    // açık gövde: boşluk, kaburgalar, yerindeki organlar
    if (o.govdeHasar >= 60) {
        val acik = ((o.govdeHasar - 60) / 90f).coerceIn(0f, 1f)
        val m = G(0f, 6f)
        rotate(Math.toDegrees(atan2(e[3].toDouble(), e[2].toDouble())).toFloat(), m) {
            val w = 54 * s * (.5f + acik * .5f); val h = 92 * s * (.5f + acik * .5f)
            drawOval(if (kansiz) Color(0xFF55555F) else KAN_KOYU, Offset(m.x - w / 2, m.y - h / 2), Size(w, h))
            drawOval(if (kansiz) Color(0xFF6A6A75) else Color(0xFF5E0A0A), Offset(m.x - w / 2 + 4, m.y - h / 2 + 4), Size(w - 8, h - 8))
            if (!o.organlarCikti && !kansiz) {
                drawOval(Color(0xFFC96A7A), Offset(m.x - w * .42f, m.y - h * .42f), Size(w * .36f, h * .38f))
                drawOval(Color(0xFFC96A7A), Offset(m.x + w * .06f, m.y - h * .42f), Size(w * .36f, h * .38f))
                drawCircle(Color(0xFF7A0D12), w * .13f * (1 + sin(t * 9) * .06f), Offset(m.x + w * .05f, m.y - h * .12f))
                drawOval(Color(0xFF6B1A18), Offset(m.x - w * .05f, m.y), Size(w * .4f, h * .18f))
                for (i in 0..3) drawCircle(Color(0xFFD9848C), w * .1f, Offset(m.x - w * .2f + i * w * .13f, m.y + h * .3f))
            }
            for (i in 0..4) {
                val y = m.y - h * .38f + i * h * .13f
                drawArc(KEMIK.copy(alpha = .9f), 200f, 140f, false, Offset(m.x - w * .48f, y - h * .05f), Size(w * .96f, h * .14f), style = Stroke(3.2f * s, cap = StrokeCap.Round))
            }
        }
    }
    // gövde izleri: kurşun deliği, ezik, kesik
    for (iz in o.govdeIzleri) {
        val w = G(iz.u, iz.v)
        izCiz(w, iz, s, kansiz)
    }

    // boyun ve kafa
    kemikCiz(kemik("boyun"))
    if (!o.kafaYok) {
        val k = P(o.kafa)
        val aci = Math.toDegrees(atan2((o.kafa.y - o.boyun.y).toDouble(), (o.kafa.x - o.boyun.x).toDouble())).toFloat() + 90f
        val r = o.kafaR
        rotate(aci, k) {
            drawCircle(TEN_KOYU, r + 2.5f, k)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFF2C9A8), TEN), Offset(k.x - r * .3f, k.y - r * .3f), r * 1.2f), r, k)
            // saç
            drawArc(Color(0xFF3A2618), 180f, 180f, true, Offset(k.x - r, k.y - r), Size(r * 2, r * 1.3f))
            // kulaklar
            drawCircle(TEN_KOYU, r * .18f, Offset(k.x - r * .98f, k.y + r * .05f)); drawCircle(TEN_KOYU, r * .18f, Offset(k.x + r * .98f, k.y + r * .05f))
            val gy = k.y + r * .05f
            if (o.olu) {
                for (sx in listOf(-1f, 1f)) {
                    val c = Offset(k.x + sx * r * .35f, gy)
                    drawLine(Color.Black, Offset(c.x - r * .13f, c.y - r * .13f), Offset(c.x + r * .13f, c.y + r * .13f), 3f * s)
                    drawLine(Color.Black, Offset(c.x - r * .13f, c.y + r * .13f), Offset(c.x + r * .13f, c.y - r * .13f), 3f * s)
                }
                drawLine(Color(0xFF5A2A20), Offset(k.x - r * .25f, k.y + r * .5f), Offset(k.x + r * .25f, k.y + r * .45f), 3f * s, StrokeCap.Round)
            } else if (o.aciSure > 0) {
                for (sx in listOf(-1f, 1f)) {
                    val c = Offset(k.x + sx * r * .35f, gy)
                    drawLine(Color.Black, Offset(c.x - r * .15f, c.y - r * .06f * sx), Offset(c.x + r * .15f, c.y + r * .06f * sx), 3f * s, StrokeCap.Round)
                }
                drawOval(Color(0xFF4A1410), Offset(k.x - r * .18f, k.y + r * .32f), Size(r * .36f, r * .42f))
                drawCircle(Color(0xFF9FD3FF).copy(alpha = .8f), r * .08f, Offset(k.x + r * .55f, gy + r * .25f)) // gözyaşı
            } else {
                for (sx in listOf(-1f, 1f)) {
                    val c = Offset(k.x + sx * r * .35f, gy)
                    drawCircle(Color.White, r * .17f, c); drawCircle(Color(0xFF3B6EA5), r * .1f, c); drawCircle(Color.Black, r * .05f, c)
                    drawLine(Color(0xFF3A2618), Offset(c.x - r * .17f, c.y - r * .27f), Offset(c.x + r * .17f, c.y - r * .23f), 2.5f * s, StrokeCap.Round)
                }
                drawArc(Color(0xFF5A2A20), 20f, 140f, false, Offset(k.x - r * .3f, k.y + r * .2f), Size(r * .6f, r * .4f), style = Stroke(2.5f * s, cap = StrokeCap.Round))
            }
            drawLine(TEN_KOYU, Offset(k.x, gy + r * .05f), Offset(k.x - r * .06f, gy + r * .28f), 2.4f * s, StrokeCap.Round) // burun
        }
        // kafa izleri (dünya koordinatında, kafa merkezine göre)
        for (iz in o.kafaIzleri) izCiz(Offset(k.x + iz.u * s, k.y + iz.v * s), iz, s, kansiz)
        if (o.kafaHasar >= 60 && !kansiz) {
            // çatlak kafatası
            val p = Path().apply { moveTo(k.x - r * .1f, k.y - r); lineTo(k.x + r * .1f, k.y - r * .6f); lineTo(k.x - r * .05f, k.y - r * .3f); lineTo(k.x + r * .15f, k.y) }
            drawPath(p, KAN_KOYU, style = Stroke(3f * s))
        }
    }

    // ön uzuvlar: sağ kol/bacak
    kemikCiz(kemik("sagUyluk")); kemikCiz(kemik("sagBaldir")); ayak(kemik("sagBaldir"))
    kemikCiz(kemik("sagUstKol")); kemikCiz(kemik("sagOnKol")); el(kemik("sagOnKol"))
    // kopuk eklem güdükleri
    for (k in o.kemikler) if (k.c.kopuk) { guduk(P(k.c.a), k.kalinlik, kansiz); guduk(P(k.c.b), k.kalinlik, kansiz) }
    if (o.kafaYok) guduk(P(o.boyun), 22 * s, kansiz)

    // organlar
    for (org in o.organlar) organCiz(org, t)

    // bombalar
    for (b in o.bombalar) {
        val c = Offset(b.x, b.y)
        drawCircle(Color(0xFF1B1B20), 14 * s, c); drawCircle(Color.White.copy(alpha = .25f), 4 * s, Offset(c.x - 5 * s, c.y - 5 * s))
        drawLine(Color(0xFF8A6A3A), Offset(c.x + 6 * s, c.y - 10 * s), Offset(c.x + 12 * s, c.y - 20 * s), 3 * s)
        val k = sin(t * 40) > 0
        drawCircle(if (k) Color(0xFFFFD34D) else Color(0xFFFF6A00), 5 * s, Offset(c.x + 12 * s, c.y - 21 * s))
        if (b.sure < .6f && sin(t * 60) > 0) drawCircle(Color.Red.copy(alpha = .4f), 20 * s, c)
    }

    // parçacıklar
    for (p in o.parcaciklar) {
        when (p.tur) {
            0 -> { drawCircle(KAN, p.boy, Offset(p.x, p.y)); drawCircle(KAN_ACIK.copy(alpha = .6f), p.boy * .45f, Offset(p.x - p.boy * .2f, p.y - p.boy * .2f)) }
            1 -> drawCircle(Color(0xFF3A3A40).copy(alpha = (p.omur / .9f).coerceIn(0f, 1f) * .7f), p.boy * (2 - p.omur), Offset(p.x, p.y))
            else -> drawCircle(Color(0xFFFFE680), p.boy * .8f, Offset(p.x, p.y))
        }
    }
}

private fun DrawScope.izCiz(w: Offset, iz: Yerel, s: Float, kansiz: Boolean) {
    when (iz.tur) {
        0 -> { // kurşun deliği
            drawCircle(if (kansiz) Color(0xFF55555F) else KAN_KOYU, 5.5f * s, w)
            drawCircle(Color.Black, 3 * s, w)
            if (!kansiz) drawLine(KAN, w, Offset(w.x + 1, w.y + 14 * s), 3 * s, StrokeCap.Round)
        }
        1 -> drawCircle(Color(0xFF5B2A4A).copy(alpha = .5f), 14 * s * iz.boy, w) // morluk
        else -> rotate(iz.aci, w) { // kesik
            val l = 18 * s * iz.boy
            drawLine(if (kansiz) Color(0xFF55555F) else KAN_KOYU, Offset(w.x - l, w.y), Offset(w.x + l, w.y), 5 * s, StrokeCap.Round)
            drawLine(if (kansiz) Color(0xFF8A8A95) else KAN_ACIK, Offset(w.x - l * .8f, w.y), Offset(w.x + l * .8f, w.y), 2 * s, StrokeCap.Round)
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
                    var tutulan: Nokta? = null
                    when (alet) {
                        Alet.El -> tutulan = o.enYakin(x, y, 40 * o.s)?.also { it.tutulu = true }
                        Alet.Balyoz -> { o.balyoz(x, y); titresim.performHapticFeedback(HapticFeedbackType.LongPress) }
                        Alet.Tabanca -> { o.ates(x, y); titresim.performHapticFeedback(HapticFeedbackType.LongPress) }
                        Alet.Bomba -> o.bombaKoy(x, y)
                        Alet.Bicak -> {}
                    }
                    val basla = System.currentTimeMillis()
                    var hareket = 0f
                    while (true) {
                        val ev = awaitPointerEvent()
                        val d = ev.changes.firstOrNull() ?: break
                        val nx = d.position.x; val ny = d.position.y
                        hareket += hypot(nx - x, ny - y)
                        if (alet == Alet.Bicak) o.kes(x, y, nx, ny)
                        tutulan?.let { p -> p.ox = p.x; p.oy = p.y; p.x = nx; p.y = ny }
                        x = nx; y = ny
                        d.consume()
                        if (!d.pressed) break
                    }
                    tutulan?.let { p ->
                        p.tutulu = false; o.sersem = 1.5f
                        // bırakınca fırlat: son hareketi hız olarak koru
                        p.ox = p.x - (p.x - p.ox) * 1.4f; p.oy = p.y - (p.y - p.oy) * 1.4f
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
                val t = System.nanoTime() / 1e9f
                val sx = if (o.sarsinti > 0) (Random.nextFloat() - .5f) * 16 * o.sarsinti * o.s else 0f
                val sy = if (o.sarsinti > 0) (Random.nextFloat() - .5f) * 16 * o.sarsinti * o.s else 0f
                translate(sx, sy) {
                    // oda: arka duvar çizgileri ve zemin
                    for (i in 1..6) drawLine(Color.White.copy(alpha = .03f), Offset(0f, size.height * i / 7), Offset(size.width, size.height * i / 7), 2f)
                    drawRect(Color(0xFF1C1F27), Offset(0f, o.zemin), Size(size.width, size.height - o.zemin))
                    drawLine(Color.White.copy(alpha = .12f), Offset(0f, o.zemin), Offset(size.width, o.zemin), 3f)
                    kuklaCiz(o, t)
                }
                if (o.flas > 0) drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF2B0).copy(alpha = o.flas), Color.Transparent), Offset(o.flasX, o.flasY), 220 * o.s), 220 * o.s, Offset(o.flasX, o.flasY))
            }
            // üst bilgi
            Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("💥 ${kare.let { o?.puan ?: 0 }}", fontWeight = FontWeight.Black, fontSize = 22.sp, color = Color.White)
                    Text(if (o?.olu == true) "Kukla öldü. Yenile ile baştan başla." else alet.ipucu(), color = Soluk, fontSize = 12.sp)
                }
                KuklaDugme(if (kansiz) "🩸 Kapalı" else "🩸 Açık") { kansizAyarla(!kansiz) }
                Spacer(Modifier.width(6.dp))
                KuklaDugme("🔄 Yenile") { oyun?.let { it.kur(); it.lekeler.clear(); it.puan = 0 } }
            }
        }
        // aletler
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (a in Alet.entries) {
                val secili = a == alet
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (secili) Kirmizi.copy(alpha = .22f) else Yuzey)
                        .border(1.5.dp, if (secili) Kirmizi else Cizgi, RoundedCornerShape(16.dp)).clickable { alet = a }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(a.emoji, fontSize = 24.sp)
                    Text(a.ad, fontSize = 11.sp, color = if (secili) Color.White else Soluk, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun Alet.ipucu() = when (this) {
    Alet.El -> "Sürükle ve fırlat, dokun: tokat"
    Alet.Bicak -> "Uzuvların üstünden kaydır: kes"
    Alet.Balyoz -> "Dokun: ez, kır"
    Alet.Tabanca -> "Dokun: ateş et"
    Alet.Bomba -> "Dokun: bomba bırak"
}

@Composable
private fun KuklaDugme(yazi: String, tikla: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = .4f)).border(1.dp, Cizgi, RoundedCornerShape(12.dp)).clickable(onClick = tikla).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Text(yazi, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}
