package com.dedokistan.app.cuzdan

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Solana anahtarı: 32 baytlık ed25519 tohumu. */
class SolAnahtar(private val tohum: ByteArray) {
    private val ozel = Ed25519PrivateKeyParameters(tohum, 0)
    val acik: ByteArray = ozel.generatePublicKey().encoded
    val adres: String get() = Base58.kodla(acik)

    fun imzala(mesaj: ByteArray): ByteArray {
        val s = Ed25519Signer()
        s.init(true, ozel)
        s.update(mesaj, 0, mesaj.size)
        return s.generateSignature()
    }
}

/**
 * Solana: SLIP-10 anahtar türetme, işlem kurma/imzalama ve RPC.
 * SOL ve tüm SPL tokenleri (meme coinler dahil) gönderip alabilir.
 */
object Solana {
    /** Phantom / Solflare ile aynı yol: m/44'/501'/0'/0' */
    val YOL = intArrayOf(44, 501, 0, 0)

    val SISTEM = ByteArray(32)
    val TOKEN = Base58.coz("TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA")!!
    val TOKEN_2022 = Base58.coz("TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb")!!
    val ATA = Base58.coz("ATokenGPvbdGVxr1b2hvZbsiqW5xWH25efTNsLJA8knL")!!
    val BUTCE = Base58.coz("ComputeBudget111111111111111111111111111111")!!

    const val LAMPORT = 1_000_000_000L
    private const val IMZA_UCRETI = 5_000L
    private const val MIKRO_LAMPORT = 100_000L        // öncelik ücreti (yoğunlukta da işlem geçsin)

    // ------------------------------ anahtar ------------------------------ //
    private fun hmac(anahtar: ByteArray, veri: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA512").apply { init(SecretKeySpec(anahtar, "HmacSHA512")) }.doFinal(veri)

    /** SLIP-10 (ed25519): yalnız sertleştirilmiş adımlar. 32 baytlık özel anahtar döner. */
    fun slip10(tohum: ByteArray, yol: IntArray): ByteArray {
        var i = hmac("ed25519 seed".toByteArray(), tohum)
        var k = i.copyOfRange(0, 32); var c = i.copyOfRange(32, 64)
        for (adim in yol) {
            val n = adim or Int.MIN_VALUE
            val veri = byteArrayOf(0) + k + byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte())
            i = hmac(c, veri)
            k = i.copyOfRange(0, 32); c = i.copyOfRange(32, 64)
        }
        return k
    }

    fun gecerliAdres(a: String): Boolean = a.trim().let { it.length in 32..44 && Base58.coz(it)?.size == 32 }

    // ------------------------ eğri kontrolü / PDA ------------------------ //
    private val P = BigInteger.ONE.shiftLeft(255) - BigInteger.valueOf(19)
    private val D = BigInteger.valueOf(-121665).mod(P) * BigInteger.valueOf(121666).modInverse(P) % P

    /** 32 bayt, ed25519 eğrisi üzerinde geçerli bir nokta mı? (PDA'lar eğri dışında olmalı) */
    fun egriUzerinde(b: ByteArray): Boolean {
        val le = b.reversedArray(); le[0] = (le[0].toInt() and 0x7F).toByte()
        val y = BigInteger(1, le).mod(P)
        val y2 = y * y % P
        val u = (y2 - BigInteger.ONE).mod(P)
        val v = (D * y2 + BigInteger.ONE) % P
        val x2 = u * v.modInverse(P) % P
        return x2.signum() == 0 || x2.modPow((P - BigInteger.ONE).shiftRight(1), P) == BigInteger.ONE
    }

    fun pda(tohumlar: List<ByteArray>, program: ByteArray): ByteArray {
        for (bump in 255 downTo 0) {
            val o = ByteArrayOutputStream()
            tohumlar.forEach { o.write(it) }
            o.write(bump); o.write(program); o.write("ProgramDerivedAddress".toByteArray())
            val h = Bitcoin.sha256(o.toByteArray())
            if (!egriUzerinde(h)) return h
        }
        throw CuzdanHata("Token hesabı adresi bulunamadı.")
    }

    /** Sahibin, o token için ilişkili hesap adresi (ATA). */
    fun tokenHesabi(sahip: ByteArray, mint: ByteArray, program: ByteArray = TOKEN) = pda(listOf(sahip, program, mint), ATA)

    // ------------------------------ mesaj ------------------------------ //
    class Hesap(val anahtar: ByteArray, val imzaci: Boolean, val yazilabilir: Boolean)
    class Talimat(val program: ByteArray, val hesaplar: List<Hesap>, val veri: ByteArray)

    private fun ByteArrayOutputStream.kompakt(n: Int) {
        var v = n
        while (true) {
            val b = v and 0x7F; v = v ushr 7
            if (v == 0) { write(b); return }
            write(b or 0x80)
        }
    }
    private fun le(v: Long, n: Int) = ByteArray(n) { ((v ushr (8 * it)) and 0xFF).toByte() }

    /** Eski (legacy) biçimde işlem mesajı. Ödeyen ilk hesap ve tek imzacıdır. */
    fun mesaj(odeyen: ByteArray, talimatlar: List<Talimat>, blockhash: ByteArray): ByteArray {
        class H(val k: ByteArray, var imzaci: Boolean, var yaz: Boolean)
        val liste = mutableListOf(H(odeyen, true, true))
        fun ekle(k: ByteArray, imzaci: Boolean, yaz: Boolean) {
            val v = liste.firstOrNull { it.k.contentEquals(k) }
            if (v == null) liste += H(k, imzaci, yaz) else { v.imzaci = v.imzaci || imzaci; v.yaz = v.yaz || yaz }
        }
        talimatlar.forEach { t -> t.hesaplar.forEach { ekle(it.anahtar, it.imzaci, it.yazilabilir) }; ekle(t.program, false, false) }
        val sirali = listOf(liste[0]) + liste.drop(1).sortedBy { (if (it.imzaci) 0 else 2) + (if (it.yaz) 0 else 1) }
        if (sirali.count { it.imzaci } != 1) throw CuzdanHata("Desteklenmeyen işlem.")
        val o = ByteArrayOutputStream()
        o.write(1)                                                    // imza sayısı
        o.write(sirali.count { it.imzaci && !it.yaz })                // salt okunur imzacı
        o.write(sirali.count { !it.imzaci && !it.yaz })               // salt okunur diğer
        o.kompakt(sirali.size); sirali.forEach { o.write(it.k) }
        o.write(blockhash)
        o.kompakt(talimatlar.size)
        fun idx(k: ByteArray) = sirali.indexOfFirst { it.k.contentEquals(k) }
        talimatlar.forEach { t ->
            o.write(idx(t.program))
            o.kompakt(t.hesaplar.size); t.hesaplar.forEach { o.write(idx(it.anahtar)) }
            o.kompakt(t.veri.size); o.write(t.veri)
        }
        return o.toByteArray()
    }

    fun islem(mesaj: ByteArray, imza: ByteArray): ByteArray =
        ByteArrayOutputStream().apply { kompakt(1); write(imza); write(mesaj) }.toByteArray()

    // ---------------------------- talimatlar ---------------------------- //
    fun solGonder(kimden: ByteArray, kime: ByteArray, lamport: Long) =
        Talimat(SISTEM, listOf(Hesap(kimden, true, true), Hesap(kime, false, true)), le(2, 4) + le(lamport, 8))

    fun hesapOlustur(odeyen: ByteArray, ata: ByteArray, sahip: ByteArray, mint: ByteArray, program: ByteArray) = Talimat(
        ATA,
        listOf(Hesap(odeyen, true, true), Hesap(ata, false, true), Hesap(sahip, false, false),
            Hesap(mint, false, false), Hesap(SISTEM, false, false), Hesap(program, false, false)),
        byteArrayOf(1),  // CreateIdempotent: hesap zaten varsa hata vermez
    )

    fun tokenGonder(kaynak: ByteArray, mint: ByteArray, hedef: ByteArray, sahip: ByteArray, miktar: BigInteger, ondalik: Int, program: ByteArray) = Talimat(
        program,
        listOf(Hesap(kaynak, false, true), Hesap(mint, false, false), Hesap(hedef, false, true), Hesap(sahip, true, false)),
        byteArrayOf(12) + le(miktar.toLong(), 8) + byteArrayOf(ondalik.toByte()),  // TransferChecked
    )

    fun cuLimiti(birim: Int) = Talimat(BUTCE, emptyList(), byteArrayOf(2) + le(birim.toLong(), 4))
    fun cuFiyati(mikroLamport: Long) = Talimat(BUTCE, emptyList(), byteArrayOf(3) + le(mikroLamport, 8))

    // ------------------------------- RPC ------------------------------- //
    private suspend fun rpc(yontem: String, vararg p: Any?) = Evm.rpc(Zincir.SOL, yontem, *p)
    private fun parsed() = JSONObject().put("encoding", "jsonParsed").put("commitment", "confirmed")

    suspend fun bakiye(adres: String): Long =
        (rpc("getBalance", adres, JSONObject().put("commitment", "confirmed")) as JSONObject).getLong("value")

    class TokenHesap(val adres: String, val mint: String, val miktar: BigInteger, val ondalik: Int, val program: String)

    /** Adresin tüm SPL token hesapları (Token ve Token-2022). */
    suspend fun tokenHesaplari(sahip: String): List<TokenHesap> {
        val sonuc = mutableListOf<TokenHesap>()
        for (prog in listOf(TOKEN, TOKEN_2022)) {
            val p = Base58.kodla(prog)
            val r = rpc("getTokenAccountsByOwner", sahip, JSONObject().put("programId", p), parsed()) as JSONObject
            val a = r.getJSONArray("value")
            for (i in 0 until a.length()) {
                val h = a.getJSONObject(i)
                val info = h.getJSONObject("account").getJSONObject("data").getJSONObject("parsed").getJSONObject("info")
                val ta = info.getJSONObject("tokenAmount")
                sonuc += TokenHesap(h.getString("pubkey"), info.getString("mint"), BigInteger(ta.getString("amount")), ta.getInt("decimals"), p)
            }
        }
        return sonuc
    }

    /** Hesap bilgisi (yoksa null): sahibi olan program ve (token hesabıysa) ayrıştırılmış veri. */
    suspend fun hesapBilgisi(adres: String): JSONObject? = (rpc("getAccountInfo", adres, parsed()) as JSONObject).optJSONObject("value")

    /** Mint (token) bilgisi: ondalık ve token programı. */
    suspend fun mintBilgisi(mint: String): Pair<Int, String> {
        val v = hesapBilgisi(mint) ?: throw CuzdanHata("Bu adreste Solana'da bir token bulunamadı.")
        val prog = v.getString("owner")
        if (prog != Base58.kodla(TOKEN) && prog != Base58.kodla(TOKEN_2022)) throw CuzdanHata("Bu adres bir token (mint) adresi değil.")
        val info = v.getJSONObject("data").getJSONObject("parsed").getJSONObject("info")
        return info.getInt("decimals") to prog
    }

    private suspend fun kira(boyut: Int): Long = (rpc("getMinimumBalanceForRentExemption", boyut) as Number).toLong()

    // ------------------------------ gönder ------------------------------ //
    class Hazirlik(val talimatlar: (ByteArray) -> List<Talimat>, val gonderilen: BigInteger, val ucret: BigInteger, val not: String?)

    /** Gönderimi hazırlar. miktar == null ise MAX. ucret: lamport (ağ ücreti + gerekirse yeni hesap kirası). */
    suspend fun hazirla(v: Varlik, gonderen: String, alici: String, miktar: BigInteger?): Hazirlik {
        val ben = Base58.coz(gonderen)!!
        val o = Base58.coz(alici.trim()) ?: throw CuzdanHata("Geçersiz Solana adresi.")
        if (o.size != 32) throw CuzdanHata("Geçersiz Solana adresi.")
        if (o.contentEquals(ben)) throw CuzdanHata("Kendi adresine gönderemezsin.")
        val solBakiye = bakiye(gonderen)
        val aliciHesap = hesapBilgisi(alici.trim())
        val aliciSahibi = aliciHesap?.optString("owner").orEmpty()
        if (aliciSahibi == Base58.kodla(TOKEN) || aliciSahibi == Base58.kodla(TOKEN_2022))
            throw CuzdanHata("Bu bir token hesabı adresi. Karşı tarafın normal Solana cüzdan adresini gir.")

        if (v.yerel) {
            val cu = 1_000
            val ucret = IMZA_UCRETI + (cu.toLong() * MIKRO_LAMPORT + 999_999) / 1_000_000
            val tutar = miktar?.toLong() ?: (solBakiye - ucret)
            if (tutar <= 0) throw CuzdanHata("Bakiye, ağ ücretini karşılamıyor.")
            if (tutar + ucret > solBakiye) throw CuzdanHata("Yetersiz bakiye (ağ ücreti dahil).")
            val kiraMin = kira(0)
            val kalan = solBakiye - tutar - ucret
            if (kalan in 1 until kiraMin)
                throw CuzdanHata("Hesapta en az ${BigInteger.valueOf(kiraMin).birim(9).toPlainString()} SOL kalmalı ya da tamamını (MAX) gönder.")
            if ((aliciHesap == null || aliciHesap.optLong("lamports") == 0L) && tutar < kiraMin)
                throw CuzdanHata("Boş bir Solana adresine en az ${BigInteger.valueOf(kiraMin).birim(9).toPlainString()} SOL gönderebilirsin.")
            return Hazirlik({ listOf(cuLimiti(cu), cuFiyati(MIKRO_LAMPORT), solGonder(ben, o, tutar)) }, BigInteger.valueOf(tutar), BigInteger.valueOf(ucret), null)
        }

        val mintS = v.sozlesme!!
        val mint = Base58.coz(mintS)!!
        val (ondalik, progS) = mintBilgisi(mintS)
        val prog = Base58.coz(progS)!!
        val kaynak = tokenHesaplari(gonderen).filter { it.mint == mintS }.maxByOrNull { it.miktar }
            ?: throw CuzdanHata("Gönderilecek ${v.sembol} yok.")
        val tutar = miktar ?: kaynak.miktar
        if (tutar.signum() <= 0) throw CuzdanHata("Gönderilecek ${v.sembol} yok.")
        if (tutar > kaynak.miktar) throw CuzdanHata("Yetersiz ${v.sembol} bakiyesi.")
        val hedef = tokenHesabi(o, mint, prog)
        val hedefVar = hesapBilgisi(Base58.kodla(hedef)) != null
        val cu = if (hedefVar) 20_000 else 60_000
        val kiraUcreti = if (hedefVar) 0L else kira(if (progS == Base58.kodla(TOKEN)) 165 else 182)
        val ucret = IMZA_UCRETI + (cu.toLong() * MIKRO_LAMPORT + 999_999) / 1_000_000 + kiraUcreti
        if (ucret > solBakiye) throw CuzdanHata("Ağ ücreti için yeterli SOL yok. Solana'da en az ${BigInteger.valueOf(ucret).birim(9).toPlainString()} SOL olmalı.")
        val kaynakK = Base58.coz(kaynak.adres)!!
        return Hazirlik({
            listOfNotNull(
                cuLimiti(cu), cuFiyati(MIKRO_LAMPORT),
                if (hedefVar) null else hesapOlustur(ben, hedef, o, mint, prog),
                tokenGonder(kaynakK, mint, hedef, ben, tutar, ondalik, prog),
            )
        }, tutar, BigInteger.valueOf(ucret), if (hedefVar) null else "Alıcının bu token için hesabı yok; açılış kirası (geri alınabilir) ücrete dahil.")
    }

    /** İmzalayıp ağa gönderir. İşlem imzasını (kimliğini) döner. */
    suspend fun gonder(h: Hazirlik, k: SolAnahtar): String {
        val bh = (rpc("getLatestBlockhash", JSONObject().put("commitment", "confirmed")) as JSONObject).getJSONObject("value").getString("blockhash")
        val m = mesaj(k.acik, h.talimatlar(k.acik), Base58.coz(bh)!!)
        val tx = islem(m, k.imzala(m))
        return try {
            rpc("sendTransaction", Base64.getEncoder().encodeToString(tx),
                JSONObject().put("encoding", "base64").put("preflightCommitment", "confirmed")) as String
        } catch (e: Evm.RpcHata) {
            val s = e.message.orEmpty()
            throw CuzdanHata(when {
                "insufficient" in s.lowercase() -> "Yetersiz bakiye (ağ ücreti dahil)."
                "rent" in s.lowercase() -> "Hesapta kira için yeterli SOL kalmıyor."
                else -> "Ağ işlemi reddetti: ${s.take(200)}"
            })
        }
    }

    // ------------------------------ geçmiş ------------------------------ //
    suspend fun gecmis(v: Varlik, adres: String): List<Islem> {
        // Gelen token transferleri cüzdan adresine değil token hesabına dokunur; o hesabı sorgula.
        val sorgu = if (v.yerel) adres else tokenHesaplari(adres).filter { it.mint == v.sozlesme }.maxByOrNull { it.miktar }?.adres ?: return emptyList()
        val imzalar = rpc("getSignaturesForAddress", sorgu, JSONObject().put("limit", 12)) as JSONArray
        val liste = (0 until imzalar.length()).map { imzalar.getJSONObject(it) }
        val txler = Evm.toplu(Zincir.SOL, liste.map {
            "getTransaction" to JSONArray(listOf(it.getString("signature"),
                JSONObject().put("encoding", "jsonParsed").put("maxSupportedTransactionVersion", 0).put("commitment", "confirmed")))
        })
        return liste.mapIndexedNotNull { i, s ->
            val t = txler[i] as? JSONObject ?: return@mapIndexedNotNull null
            val meta = t.optJSONObject("meta") ?: return@mapIndexedNotNull null
            val anahtarlar = t.getJSONObject("transaction").getJSONObject("message").getJSONArray("accountKeys")
            val adresler = (0 until anahtarlar.length()).map { anahtarlar.getJSONObject(it).getString("pubkey") }
            val (fark, karsi) = if (v.yerel) {
                val j = adresler.indexOf(adres); if (j < 0) return@mapIndexedNotNull null
                val pre = meta.getJSONArray("preBalances"); val post = meta.getJSONArray("postBalances")
                val d = post.getLong(j) - pre.getLong(j)
                val k = adresler.indices.firstOrNull { it != j && (post.getLong(it) - pre.getLong(it)).let { x -> x != 0L && (x > 0) != (d > 0) } }
                BigInteger.valueOf(d) to (k?.let { adresler[it] } ?: "")
            } else {
                fun topla(k: String): Map<String, BigInteger> {
                    val a = meta.optJSONArray(k) ?: return emptyMap()
                    return (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optString("mint") == v.sozlesme }
                        .groupBy { it.optString("owner") }
                        .mapValues { (_, l) -> l.fold(BigInteger.ZERO) { acc, o -> acc + BigInteger(o.getJSONObject("uiTokenAmount").getString("amount")) } }
                }
                val pre = topla("preTokenBalances"); val post = topla("postTokenBalances")
                val d = (post[adres] ?: BigInteger.ZERO) - (pre[adres] ?: BigInteger.ZERO)
                if (d.signum() == 0) return@mapIndexedNotNull null
                val karsi = (pre.keys + post.keys).firstOrNull { it != adres }.orEmpty()
                d to karsi
            }
            Islem(s.getString("signature"), fark, karsi, s.optLong("blockTime", t.optLong("blockTime")),
                s.isNull("err"), s.optString("confirmationStatus") == "finalized" || s.optString("confirmationStatus") == "confirmed")
        }
    }
}
