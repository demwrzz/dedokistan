package com.dedokistan.app.cuzdan

import org.json.JSONObject
import org.web3j.crypto.Bip32ECKeyPair
import org.web3j.crypto.ECKeyPair
import org.web3j.crypto.Keys
import org.web3j.crypto.MnemonicUtils
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class CuzdanHata(mesaj: String) : Exception(mesaj)

/** Kurtarma kelimelerinden (BIP39) türetilen anahtarlar. */
object Anahtar {
    private const val H = Bip32ECKeyPair.HARDENED_BIT
    /** Trust Wallet / Exodus / MetaMask ile aynı yollar: aynı 12 kelime orada da aynı adresleri verir. */
    val EVM_YOLU = intArrayOf(44 or H, 60 or H, 0 or H, 0, 0)
    val BTC_YOLU = intArrayOf(84 or H, 0 or H, 0 or H, 0, 0)
    val LTC_YOLU = intArrayOf(84 or H, 2 or H, 0 or H, 0, 0)
    val DOGE_YOLU = intArrayOf(44 or H, 3 or H, 0 or H, 0, 0)

    /** Kullanıcının yazdığı kelimeleri tek biçime getirir (küçük harf, tek boşluk). */
    fun duzenle(kelimeler: String): String =
        kelimeler.trim().lowercase(java.util.Locale.ROOT).split(Regex("[\\s,]+")).filter { it.isNotEmpty() }.joinToString(" ")

    fun yeniKelimeler(kelimeSayisi: Int = 12): String {
        val entropi = ByteArray(if (kelimeSayisi == 24) 32 else 16)
        SecureRandom().nextBytes(entropi)
        return MnemonicUtils.generateMnemonic(entropi)
    }

    fun gecerliMi(kelimeler: String): Boolean {
        val k = duzenle(kelimeler)
        val n = k.split(" ").size
        if (n !in setOf(12, 15, 18, 21, 24)) return false
        return try { MnemonicUtils.validateMnemonic(k) } catch (e: Exception) { false }
    }

    fun ingilizceKelimeler(): List<String> = MnemonicUtils.getWords()

    class Anahtarlar(val evm: ECKeyPair, val btc: ECKeyPair, val ltc: ECKeyPair, val doge: ECKeyPair, val sol: SolAnahtar) {
        val evmAdres: String get() = Keys.toChecksumAddress(Keys.getAddress(evm))
        val btcAdres: String get() = Bitcoin.adres(btc)
        val ltcAdres: String get() = Bitcoin.adres(ltc, UtxoAgi.LTC)
        val dogeAdres: String get() = Bitcoin.adres(doge, UtxoAgi.DOGE)
        val solAdres: String get() = sol.adres

        /** Bu UTXO ağının anahtarı. */
        fun utxo(z: Zincir) = when (z) { Zincir.LTC -> ltc; Zincir.DOGE -> doge; else -> btc }
    }

    fun turet(kelimeler: String): Anahtarlar {
        val tohum = MnemonicUtils.generateSeed(duzenle(kelimeler), "")
        val m = Bip32ECKeyPair.generateKeyPair(tohum)
        return Anahtarlar(
            Bip32ECKeyPair.deriveKeyPair(m, EVM_YOLU), Bip32ECKeyPair.deriveKeyPair(m, BTC_YOLU),
            Bip32ECKeyPair.deriveKeyPair(m, LTC_YOLU), Bip32ECKeyPair.deriveKeyPair(m, DOGE_YOLU),
            SolAnahtar(Solana.slip10(tohum, Solana.YOL)),
        )
    }
}

/** Telefonda donanım destekli ikinci kilit (Android Keystore). PC'de yok. */
interface CihazKasasi {
    fun sifrele(veri: ByteArray): ByteArray
    fun coz(veri: ByteArray): ByteArray
}

/**
 * Kurtarma kelimelerini şifreli saklar:
 *   kelimeler --AES-256-GCM(PBKDF2(şifre))--> --(varsa) cihaz kasası--> depo
 * Şifre ve kelimeler hiçbir zaman sunucuya gönderilmez.
 */
object Kasa {
    private const val TUR = 150_000
    private val b64 = Base64.getEncoder()
    private val b64c = Base64.getDecoder()

    private fun anahtar(sifre: String, tuz: ByteArray, tur: Int): SecretKeySpec {
        val spec = PBEKeySpec(sifre.toCharArray(), tuz, tur, 256)
        try {
            val k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(k, "AES")
        } finally { spec.clearPassword() }
    }

    fun kilitle(kelimeler: String, sifre: String, cihaz: CihazKasasi?): String {
        val r = SecureRandom()
        val tuz = ByteArray(16).also(r::nextBytes)
        val iv = ByteArray(12).also(r::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, anahtar(sifre, tuz, TUR), GCMParameterSpec(128, iv))
        var veri = iv + c.doFinal(Anahtar.duzenle(kelimeler).toByteArray(Charsets.UTF_8))
        if (cihaz != null) veri = cihaz.sifrele(veri)
        return JSONObject()
            .put("v", 1).put("tur", TUR).put("tuz", b64.encodeToString(tuz))
            .put("cihaz", cihaz != null).put("veri", b64.encodeToString(veri))
            .toString()
    }

    /** Yanlış şifrede CuzdanHata("Şifre yanlış") fırlatır. */
    fun ac(kasa: String, sifre: String, cihaz: CihazKasasi?): String {
        val o = JSONObject(kasa)
        var veri = b64c.decode(o.getString("veri"))
        if (o.optBoolean("cihaz")) {
            if (cihaz == null) throw CuzdanHata("Bu cüzdan başka bir cihazda oluşturulmuş. 12 kelimeyle geri yükle.")
            veri = try { cihaz.coz(veri) } catch (e: Exception) {
                throw CuzdanHata("Cüzdan bu cihazda açılamadı (cihaz kilidi değişmiş olabilir). 12 kelimeyle geri yükle.")
            }
        }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, anahtar(sifre, b64c.decode(o.getString("tuz")), o.getInt("tur")), GCMParameterSpec(128, veri, 0, 12))
        return try {
            String(c.doFinal(veri, 12, veri.size - 12), Charsets.UTF_8)
        } catch (e: AEADBadTagException) {
            throw CuzdanHata("Şifre yanlış.")
        }
    }
}
