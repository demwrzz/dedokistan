package com.dedokistan.app.cuzdan

import org.bouncycastle.crypto.digests.RIPEMD160Digest
import org.web3j.crypto.ECKeyPair
import org.web3j.crypto.Sign
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.MessageDigest

/**
 * UTXO tabanlı bir ağın kuralları.
 * segwit: native SegWit (bc1q…/ltc1q…, BIP84) • değilse klasik P2PKH (Dogecoin D…).
 */
class UtxoAgi(
    val ad: String, val sembol: String, val hrp: String?, val p2pkh: Int, val p2sh: Set<Int>,
    val segwit: Boolean, val toz: Long, val uri: String,
) {
    companion object {
        val BTC = UtxoAgi("Bitcoin", "BTC", "bc", 0x00, setOf(0x05), true, 546, "bitcoin")
        val LTC = UtxoAgi("Litecoin", "LTC", "ltc", 0x30, setOf(0x32, 0x05), true, 546, "litecoin")
        /** Dogecoin'de 0,01 DOGE altındaki çıktılar "toz" sayılır ve aktarılmaz. */
        val DOGE = UtxoAgi("Dogecoin", "DOGE", null, 0x1E, setOf(0x16), false, 1_000_000, "dogecoin")

        fun icin(z: Zincir) = when (z) {
            Zincir.LTC -> LTC
            Zincir.DOGE -> DOGE
            else -> BTC
        }
    }
}

/** Bitcoin, Litecoin ve Dogecoin adresleri ve işlem imzalama. */
object Bitcoin {
    const val TOZ_SINIRI = 546L          // bunun altındaki çıktılar ağda kabul edilmez
    const val SAT = 100_000_000L

    // ------------------------------- hash ------------------------------- //
    fun sha256(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)
    fun sha256d(b: ByteArray): ByteArray = sha256(sha256(b))
    fun hash160(b: ByteArray): ByteArray {
        val s = sha256(b)
        val d = RIPEMD160Digest(); d.update(s, 0, s.size)
        return ByteArray(20).also { d.doFinal(it, 0) }
    }

    fun sikistirilmisAcikAnahtar(k: ECKeyPair): ByteArray = Sign.publicPointFromPrivate(k.privateKey).getEncoded(true)

    fun adres(k: ECKeyPair, ag: UtxoAgi = UtxoAgi.BTC): String {
        val h = hash160(sikistirilmisAcikAnahtar(k))
        return if (ag.segwit) Bech32.segwitKodla(ag.hrp!!, 0, h)
        else Base58.kontrolluKodla(byteArrayOf(ag.p2pkh.toByte()) + h)
    }

    private fun p2pkhBetigi(h: ByteArray) = byteArrayOf(0x76, 0xA9.toByte(), 0x14) + h + byteArrayOf(0x88.toByte(), 0xAC.toByte())

    // ------------------------------ adres → script ------------------------------ //
    /** Gönderilecek adresin çıktı betiği (scriptPubKey). Geçersizse (ya da başka ağın adresiyse) null. */
    fun cikisBetigi(adres: String, ag: UtxoAgi = UtxoAgi.BTC): ByteArray? {
        val a = adres.trim()
        if (ag.hrp != null && a.lowercase().startsWith(ag.hrp + "1")) {
            val (ver, prog) = Bech32.segwitCoz(ag.hrp, a) ?: return null
            val op = if (ver == 0) 0x00 else 0x50 + ver
            return byteArrayOf(op.toByte(), prog.size.toByte()) + prog
        }
        val b = Base58.kontrolluCoz(a) ?: return null
        if (b.size != 21) return null
        val h = b.copyOfRange(1, 21)
        val surum = b[0].toInt() and 0xFF
        return when (surum) {
            ag.p2pkh -> p2pkhBetigi(h)                                                    // P2PKH (1… / L… / D…)
            in ag.p2sh -> byteArrayOf(0xA9.toByte(), 0x14) + h + byteArrayOf(0x87.toByte())  // P2SH (3… / M… / A…)
            else -> null
        }
    }

    fun gecerliAdres(adres: String, ag: UtxoAgi = UtxoAgi.BTC) = cikisBetigi(adres, ag) != null

    // ------------------------------- işlem ------------------------------- //
    /** onayli: blokta mı (RBF'de yeni eklenen girişler onaylı olmak zorunda). */
    data class Utxo(val txid: String, val vout: Int, val deger: Long, val onayli: Boolean = true)
    data class Cikis(val betik: ByteArray, val deger: Long)

    /** İşlemin sanal boyutu (vbyte) — ücret hesabı için. P2WPKH ya da (segwit değilse) P2PKH girişler. */
    fun tahminiBoyut(giris: Int, cikislar: List<ByteArray>, segwit: Boolean = true): Int {
        if (!segwit) return 4 + 1 + giris * (32 + 4 + 1 + 107 + 4) + 1 + cikislar.sumOf { 8 + 1 + it.size } + 4
        val temel = 4 + 1 + giris * (32 + 4 + 1 + 4) + 1 + cikislar.sumOf { 8 + 1 + it.size } + 4
        val tanik = 2 + giris * (1 + 1 + 72 + 1 + 33)
        return (temel * 4 + tanik + 3) / 4
    }

    private fun ByteArrayOutputStream.le32(v: Long) { for (i in 0 until 4) write(((v shr (8 * i)) and 0xFF).toInt()) }
    private fun ByteArrayOutputStream.le64(v: Long) { for (i in 0 until 8) write(((v shr (8 * i)) and 0xFF).toInt()) }
    private fun ByteArrayOutputStream.varint(v: Int) {
        when {
            v < 0xFD -> write(v)
            v <= 0xFFFF -> { write(0xFD); write(v and 0xFF); write(v shr 8) }
            else -> { write(0xFE); le32(v.toLong()) }
        }
    }
    private fun ByteArrayOutputStream.bytes(b: ByteArray) = write(b, 0, b.size)
    private fun ByteArrayOutputStream.betik(b: ByteArray) { varint(b.size); bytes(b) }
    private fun txidBayt(txid: String) = hex(txid).reversedArray()

    /** BIP143 imza özeti (P2WPKH girişi için). */
    fun imzaOzeti(
        surum: Long, girisler: List<Utxo>, siralar: List<Long>, cikislar: List<Cikis>, kilit: Long,
        index: Int, pubKeyHash: ByteArray, sighash: Int = 1,
    ): ByteArray {
        val onceki = ByteArrayOutputStream().apply { girisler.forEach { bytes(txidBayt(it.txid)); le32(it.vout.toLong()) } }.toByteArray()
        val sira = ByteArrayOutputStream().apply { siralar.forEach { le32(it) } }.toByteArray()
        val cik = ByteArrayOutputStream().apply { cikislar.forEach { le64(it.deger); betik(it.betik) } }.toByteArray()
        val kod = byteArrayOf(0x76, 0xA9.toByte(), 0x14) + pubKeyHash + byteArrayOf(0x88.toByte(), 0xAC.toByte())
        val g = girisler[index]
        val o = ByteArrayOutputStream().apply {
            le32(surum)
            bytes(sha256d(onceki)); bytes(sha256d(sira))
            bytes(txidBayt(g.txid)); le32(g.vout.toLong())
            betik(kod); le64(g.deger); le32(siralar[index])
            bytes(sha256d(cik)); le32(kilit); le32(sighash.toLong())
        }
        return sha256d(o.toByteArray())
    }

    /** ECDSA imzası (RFC6979, düşük-S) DER biçiminde. */
    fun imzala(ozet: ByteArray, k: ECKeyPair): ByteArray {
        val s = k.sign(ozet)
        fun tam(x: BigInteger): ByteArray = x.toByteArray().let { if (it.size > 1 && it[0] == 0.toByte() && it[1] >= 0) it.copyOfRange(1, it.size) else it }
        val r = tam(s.r); val ss = tam(s.s)
        val ic = byteArrayOf(0x02, r.size.toByte()) + r + byteArrayOf(0x02, ss.size.toByte()) + ss
        return byteArrayOf(0x30, ic.size.toByte()) + ic
    }

    class Imzali(val hex: String, val txid: String, val vboyut: Int)

    /** Klasik (SegWit öncesi) imza özeti: P2PKH girişi için SIGHASH_ALL. */
    fun eskiImzaOzeti(surum: Long, girisler: List<Utxo>, siralar: List<Long>, cikislar: List<Cikis>, kilit: Long, index: Int, kendiBetik: ByteArray): ByteArray {
        val o = ByteArrayOutputStream().apply {
            le32(surum)
            varint(girisler.size)
            girisler.forEachIndexed { i, g ->
                bytes(txidBayt(g.txid)); le32(g.vout.toLong())
                betik(if (i == index) kendiBetik else ByteArray(0)); le32(siralar[i])
            }
            varint(cikislar.size)
            cikislar.forEach { le64(it.deger); betik(it.betik) }
            le32(kilit); le32(1)
        }
        return sha256d(o.toByteArray())
    }

    /** Tüm girişleri bu anahtara ait P2PKH olan klasik işlem (Dogecoin). */
    private fun eskiIslemOlustur(k: ECKeyPair, girisler: List<Utxo>, cikislar: List<Cikis>): Imzali {
        val surum = 1L; val kilit = 0L
        val siralar = girisler.map { 0xFFFFFFFFL }
        val pub = sikistirilmisAcikAnahtar(k)
        val kendi = p2pkhBetigi(hash160(pub))
        val imzaBetikleri = girisler.indices.map { i ->
            val imza = imzala(eskiImzaOzeti(surum, girisler, siralar, cikislar, kilit, i, kendi), k) + byteArrayOf(0x01)
            byteArrayOf(imza.size.toByte()) + imza + byteArrayOf(pub.size.toByte()) + pub
        }
        val tam = ByteArrayOutputStream().apply {
            le32(surum)
            varint(girisler.size)
            girisler.forEachIndexed { i, g -> bytes(txidBayt(g.txid)); le32(g.vout.toLong()); betik(imzaBetikleri[i]); le32(siralar[i]) }
            varint(cikislar.size)
            cikislar.forEach { le64(it.deger); betik(it.betik) }
            le32(kilit)
        }.toByteArray()
        return Imzali(hex(tam), hex(sha256d(tam).reversedArray()), tam.size)
    }

    /** Tüm girişleri bu anahtara ait olan işlemi oluşturup imzalar (SegWit ya da klasik). */
    fun islemOlustur(k: ECKeyPair, girisler: List<Utxo>, cikislar: List<Cikis>, ag: UtxoAgi = UtxoAgi.BTC): Imzali {
        if (!ag.segwit) return eskiIslemOlustur(k, girisler, cikislar)
        val surum = 2L; val kilit = 0L
        val siralar = girisler.map { 0xFFFFFFFDL }  // RBF açık: gerekirse ücret artırılabilir
        val pub = sikistirilmisAcikAnahtar(k)
        val pkh = hash160(pub)
        val taniklar = girisler.indices.map { i ->
            val ozet = imzaOzeti(surum, girisler, siralar, cikislar, kilit, i, pkh)
            listOf(imzala(ozet, k) + byteArrayOf(0x01), pub)
        }
        fun govde(o: ByteArrayOutputStream) {
            o.varint(girisler.size)
            girisler.forEachIndexed { i, g -> o.bytes(txidBayt(g.txid)); o.le32(g.vout.toLong()); o.varint(0); o.le32(siralar[i]) }
            o.varint(cikislar.size)
            cikislar.forEach { o.le64(it.deger); o.betik(it.betik) }
        }
        val tam = ByteArrayOutputStream().apply {
            le32(surum); write(0); write(1); govde(this)
            taniklar.forEach { t -> varint(t.size); t.forEach { betik(it) } }
            le32(kilit)
        }.toByteArray()
        val yalin = ByteArrayOutputStream().apply { le32(surum); govde(this); le32(kilit) }.toByteArray()
        val txid = hex(sha256d(yalin).reversedArray())
        val vboyut = (yalin.size * 3 + tam.size + 3) / 4
        return Imzali(hex(tam), txid, vboyut)
    }

    /** eskiUcret / alicidanDusuldu yalnızca RBF (hızlandırma) planlarında dolu. */
    class Plan(
        val girisler: List<Utxo>, val cikislar: List<Cikis>, val ucret: Long, val gonderilen: Long,
        val vboyut: Int = 0, val eskiUcret: Long = 0, val alicidanDusuldu: Boolean = false,
    ) {
        val oran: Double get() = if (vboyut > 0) ucret.toDouble() / vboyut else 0.0
    }

    /** Ondalıklı oran (sat/vB) × boyut → yukarı yuvarlanmış ücret. */
    fun ucret(satPerVb: Double, vboyut: Int): Long = kotlin.math.ceil(satPerVb * vboyut - 1e-9).toLong()

    /** Bitcoin Core 29+'ın kabul ettiği en düşük aktarım ücreti. */
    const val EN_DUSUK_ORAN = 0.1

    /**
     * Para seçimi: büyükten küçüğe UTXO ekler. tutar == null ise hepsini (MAX) gönderir.
     * Para üstü aynı adrese geri döner. satPerVb ondalıklı olabilir (ör. 0,1 sat/vB).
     */
    fun planla(utxolar: List<Utxo>, hedef: ByteArray, tutar: Long?, satPerVb: Double, kendiBetik: ByteArray, ag: UtxoAgi = UtxoAgi.BTC): Plan {
        val sirali = utxolar.sortedByDescending { it.deger }
        val toz = ag.toz
        if (satPerVb <= 0) throw CuzdanHata("Ücret oranı 0'dan büyük olmalı.")
        if (sirali.isEmpty()) throw CuzdanHata("Bu adreste harcanabilir ${ag.sembol} yok.")
        if (sirali.size > 400) throw CuzdanHata("Adreste çok fazla küçük giriş var; tek işlemde gönderilemiyor.")
        if (tutar == null) {
            val toplam = sirali.sumOf { it.deger }
            val boyut = tahminiBoyut(sirali.size, listOf(hedef), ag.segwit)
            val ucret = ucret(satPerVb, boyut)
            val gonder = toplam - ucret
            if (gonder < toz) throw CuzdanHata("Bakiye, ağ ücretini karşılamıyor.")
            return Plan(sirali, listOf(Cikis(hedef, gonder)), ucret, gonder, boyut)
        }
        if (tutar < toz) throw CuzdanHata("En az ${java.math.BigDecimal.valueOf(toz).movePointLeft(8).stripTrailingZeros().toPlainString()} ${ag.sembol} gönderebilirsin.")
        val secilen = mutableListOf<Utxo>()
        var toplam = 0L
        for (u in sirali) {
            secilen += u; toplam += u.deger
            val boyutUstlu = tahminiBoyut(secilen.size, listOf(hedef, kendiBetik), ag.segwit)
            val ucretUstlu = ucret(satPerVb, boyutUstlu)
            val ustu = toplam - tutar - ucretUstlu
            if (ustu >= toz) return Plan(secilen.toList(), listOf(Cikis(hedef, tutar), Cikis(kendiBetik, ustu)), ucretUstlu, tutar, boyutUstlu)
            val boyutUstsuz = tahminiBoyut(secilen.size, listOf(hedef), ag.segwit)
            if (toplam - tutar - ucret(satPerVb, boyutUstsuz) >= 0) {
                // Para üstü toz kadar küçükse ücrete eklenir
                return Plan(secilen.toList(), listOf(Cikis(hedef, tutar)), toplam - tutar, tutar, boyutUstsuz)
            }
        }
        throw CuzdanHata("Yetersiz bakiye (ağ ücreti dahil).")
    }

    // ------------------------------- RBF ------------------------------- //
    /** Ağdan okunan, henüz onaylanmamış kendi işlemimiz. */
    class HamIslem(
        val txid: String, val girisler: List<Utxo>, val girisAdresleri: List<String>, val cikislar: List<Cikis>,
        val ucret: Long, val vboyut: Int, val onayli: Boolean,
    ) {
        val oran: Double get() = if (vboyut > 0) ucret.toDouble() / vboyut else 0.0
    }

    /** BIP125: yeni işlem, eskisinin ücretine ek olarak (artış × kendi boyutu) kadar fazla ödemeli. */
    const val RBF_ARTIS = 1.0

    /** Hızlandırma için önerilecek en düşük oran: eski oran + artış (bir alt basamağa yuvarlanmış). */
    fun rbfEnDusukOran(eski: HamIslem): Double = kotlin.math.ceil((eski.oran + RBF_ARTIS) * 10) / 10

    /**
     * Replace-by-fee: aynı girişleri harcayıp aynı alıcılara aynı tutarları gönderen,
     * ama daha yüksek ücretli yeni işlem planı. Ek ücret önce para üstünden düşülür;
     * yetmezse onaylı yeni girişler eklenir. Para üstü yoksa (MAX gönderim) ve ekleyecek giriş
     * kalmadıysa ücret alıcıya giden tutardan düşülür.
     */
    fun rbfPlanla(eski: HamIslem, yeniOran: Double, kendiBetik: ByteArray, ekUtxolar: List<Utxo>, ag: UtxoAgi = UtxoAgi.BTC): Plan {
        if (!ag.segwit) throw CuzdanHata("${ag.ad} işlemleri hızlandırılamıyor.")
        if (eski.onayli) throw CuzdanHata("Bu işlem zaten onaylandı.")
        if (eski.girisler.isEmpty()) throw CuzdanHata("İşlem okunamadı.")
        val toz = ag.toz
        val hedefler = eski.cikislar.filterNot { it.betik.contentEquals(kendiBetik) }
        val kendiCikis = eski.cikislar.filter { it.betik.contentEquals(kendiBetik) }.sumOf { it.deger }
        val eskiGirisler = eski.girisler.map { it.txid to it.vout }.toSet()
        // Yeni girişler: onaylı, eski işlemde olmayan ve eski işlemin kendi çıktısı olmayanlar
        val ekler = ekUtxolar.filter { it.onayli && (it.txid to it.vout) !in eskiGirisler && it.txid != eski.txid }
            .sortedByDescending { it.deger }
        val hedefToplam = hedefler.sumOf { it.deger }

        fun gereken(boyut: Int): Long {
            val mutlak = eski.ucret + ucret(RBF_ARTIS, boyut)
            val oransal = ucret(yeniOran, boyut)
            return maxOf(mutlak, oransal, (kotlin.math.floor(eski.oran * boyut).toLong() + 1))
        }

        if (hedefler.isEmpty()) {
            // Kendine gönderim / birleştirme: tek çıktı, hepsi bize döner
            val boyut = tahminiBoyut(eski.girisler.size, listOf(kendiBetik), true)
            val u = gereken(boyut)
            val kalan = eski.girisler.sumOf { it.deger } - u
            if (kalan < toz) throw CuzdanHata("Bakiye, yeni ağ ücretini karşılamıyor.")
            return Plan(eski.girisler, listOf(Cikis(kendiBetik, kalan)), u, kalan, boyut, eski.ucret)
        }

        val girisler = eski.girisler.toMutableList()
        var i = 0
        while (true) {
            val toplam = girisler.sumOf { it.deger }
            val boyutUstlu = tahminiBoyut(girisler.size, hedefler.map { it.betik } + listOf(kendiBetik), true)
            val uUstlu = gereken(boyutUstlu)
            val ustu = toplam - hedefToplam - uUstlu
            if (ustu >= toz) return Plan(girisler.toList(), hedefler + Cikis(kendiBetik, ustu), uUstlu, hedefToplam, boyutUstlu, eski.ucret)
            val boyutUstsuz = tahminiBoyut(girisler.size, hedefler.map { it.betik }, true)
            if (toplam - hedefToplam - gereken(boyutUstsuz) >= 0)
                return Plan(girisler.toList(), hedefler, toplam - hedefToplam, hedefToplam, boyutUstsuz, eski.ucret)
            if (i >= ekler.size) break
            girisler += ekler[i++]
        }

        // Ekleyecek giriş kalmadı: tek alıcılı ve para üstüsüz (MAX) gönderimse ücreti alıcıdan düş
        if (hedefler.size == 1 && kendiCikis == 0L) {
            val g = eski.girisler
            val boyut = tahminiBoyut(g.size, listOf(hedefler[0].betik), true)
            val u = gereken(boyut)
            val kalan = g.sumOf { it.deger } - u
            if (kalan >= toz) return Plan(g, listOf(Cikis(hedefler[0].betik, kalan)), u, kalan, boyut, eski.ucret, alicidanDusuldu = true)
        }
        throw CuzdanHata("Hızlandırmak için yeterli bakiye yok (ek ücreti karşılayacak ${ag.sembol} gerekiyor).")
    }

    /**
     * İptal (RBF ile geri çekme): aynı girişleri harcayıp parayı tamamen kendi adresimize
     * gönderen, daha yüksek ücretli işlem. Madenciler bunu seçerse ilk gönderim hiç gerçekleşmez.
     */
    fun iptalPlanla(eski: HamIslem, yeniOran: Double, kendiBetik: ByteArray, ekUtxolar: List<Utxo>, ag: UtxoAgi = UtxoAgi.BTC): Plan {
        if (!ag.segwit) throw CuzdanHata("${ag.ad} işlemleri geri çekilemiyor.")
        if (eski.onayli) throw CuzdanHata("Bu işlem zaten onaylandı; artık geri çekilemez.")
        if (eski.girisler.isEmpty()) throw CuzdanHata("İşlem okunamadı.")
        val eskiGirisler = eski.girisler.map { it.txid to it.vout }.toSet()
        val ekler = ekUtxolar.filter { it.onayli && (it.txid to it.vout) !in eskiGirisler && it.txid != eski.txid }
            .sortedByDescending { it.deger }
        val girisler = eski.girisler.toMutableList()
        var i = 0
        while (true) {
            val boyut = tahminiBoyut(girisler.size, listOf(kendiBetik), true)
            val u = maxOf(eski.ucret + ucret(RBF_ARTIS, boyut), ucret(yeniOran, boyut), kotlin.math.floor(eski.oran * boyut).toLong() + 1)
            val kalan = girisler.sumOf { it.deger } - u
            if (kalan >= ag.toz) return Plan(girisler.toList(), listOf(Cikis(kendiBetik, kalan)), u, kalan, boyut, eski.ucret)
            if (i >= ekler.size) throw CuzdanHata("Geri çekmek için ağ ücretini karşılayacak bakiye yok.")
            girisler += ekler[i++]
        }
    }
}

// ------------------------------- kodlamalar ------------------------------- //
fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }
fun hex(s: String): ByteArray {
    val t = s.removePrefix("0x")
    require(t.length % 2 == 0)
    return ByteArray(t.length / 2) { t.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}

object Base58 {
    private const val ALFABE = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"

    fun coz(s: String): ByteArray? {
        var n = BigInteger.ZERO
        for (c in s) {
            val i = ALFABE.indexOf(c); if (i < 0) return null
            n = n * BigInteger.valueOf(58) + BigInteger.valueOf(i.toLong())
        }
        var b = n.toByteArray()
        if (b.size > 1 && b[0] == 0.toByte()) b = b.copyOfRange(1, b.size)
        if (n == BigInteger.ZERO) b = ByteArray(0)
        val sifir = s.takeWhile { it == '1' }.length
        return ByteArray(sifir) + b
    }

    fun kodla(b: ByteArray): String {
        var n = BigInteger(1, b)
        val sb = StringBuilder()
        val elli8 = BigInteger.valueOf(58)
        while (n.signum() > 0) { val (q, r) = n.divideAndRemainder(elli8); sb.append(ALFABE[r.toInt()]); n = q }
        repeat(b.takeWhile { it == 0.toByte() }.size) { sb.append('1') }
        return sb.reverse().toString()
    }

    fun kontrolluKodla(veri: ByteArray): String = kodla(veri + Bitcoin.sha256d(veri).copyOfRange(0, 4))

    fun kontrolluCoz(s: String): ByteArray? {
        val b = coz(s) ?: return null
        if (b.size < 5) return null
        val veri = b.copyOfRange(0, b.size - 4)
        val kontrol = Bitcoin.sha256d(veri).copyOfRange(0, 4)
        return if (kontrol.contentEquals(b.copyOfRange(b.size - 4, b.size))) veri else null
    }
}

/** BIP173 (bech32) ve BIP350 (bech32m). */
object Bech32 {
    private const val ALFABE = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"
    private const val BECH32 = 1
    private const val BECH32M = 0x2bc830a3

    private fun polymod(v: IntArray): Int {
        val g = intArrayOf(0x3b6a57b2, 0x26508e6d, 0x1ea119fa, 0x3d4233dd, 0x2a1462b3)
        var chk = 1
        for (x in v) {
            val b = chk ushr 25
            chk = ((chk and 0x1ffffff) shl 5) xor x
            for (i in 0 until 5) if ((b ushr i) and 1 == 1) chk = chk xor g[i]
        }
        return chk
    }

    private fun hrpGenislet(hrp: String): IntArray =
        (hrp.map { it.code ushr 5 } + 0 + hrp.map { it.code and 31 }).toIntArray()

    private fun kodla(hrp: String, veri: IntArray, sabit: Int): String {
        val v = hrpGenislet(hrp) + veri + IntArray(6)
        val pm = polymod(v) xor sabit
        val kontrol = IntArray(6) { (pm ushr (5 * (5 - it))) and 31 }
        return hrp + "1" + (veri + kontrol).joinToString("") { ALFABE[it].toString() }
    }

    private fun coz(s: String): Triple<String, IntArray, Int>? {
        if (s.length > 90 || (s.lowercase() != s && s.uppercase() != s)) return null
        val t = s.lowercase()
        val p = t.lastIndexOf('1')
        if (p < 1 || p + 7 > t.length) return null
        val hrp = t.substring(0, p)
        val veri = IntArray(t.length - p - 1)
        for (j in veri.indices) {
            val i = ALFABE.indexOf(t[p + 1 + j]); if (i < 0) return null
            veri[j] = i
        }
        val c = polymod(hrpGenislet(hrp) + veri)
        val tur = when (c) { BECH32 -> BECH32; BECH32M -> BECH32M; else -> return null }
        return Triple(hrp, veri.copyOfRange(0, veri.size - 6), tur)
    }

    private fun bitCevir(veri: IntArray, from: Int, to: Int, doldur: Boolean): IntArray? {
        var acc = 0; var bits = 0
        val out = ArrayList<Int>()
        val maxv = (1 shl to) - 1
        for (v in veri) {
            if (v < 0 || (v ushr from) != 0) return null
            acc = (acc shl from) or v; bits += from
            while (bits >= to) { bits -= to; out += (acc ushr bits) and maxv }
        }
        if (doldur) { if (bits > 0) out += (acc shl (to - bits)) and maxv }
        else if (bits >= from || ((acc shl (to - bits)) and maxv) != 0) return null
        return out.toIntArray()
    }

    fun segwitKodla(hrp: String, surum: Int, program: ByteArray): String {
        val veri = intArrayOf(surum) + bitCevir(program.map { it.toInt() and 0xFF }.toIntArray(), 8, 5, true)!!
        return kodla(hrp, veri, if (surum == 0) BECH32 else BECH32M)
    }

    /** Geçerli bir segwit adresiyse (sürüm, program) döner. */
    fun segwitCoz(hrp: String, adres: String): Pair<Int, ByteArray>? {
        val (h, veri, tur) = coz(adres) ?: return null
        if (h != hrp || veri.isEmpty()) return null
        val surum = veri[0]
        if (surum > 16) return null
        val prog = bitCevir(veri.copyOfRange(1, veri.size), 5, 8, false) ?: return null
        if (prog.size < 2 || prog.size > 40) return null
        if (surum == 0 && prog.size != 20 && prog.size != 32) return null
        if ((surum == 0 && tur != BECH32) || (surum != 0 && tur != BECH32M)) return null
        return surum to ByteArray(prog.size) { prog[it].toByte() }
    }
}
