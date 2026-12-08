package com.dedokistan.app.cuzdan

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.math.BigInteger
import java.util.Base64
import kotlin.test.*

/** Yeni ağlar için salt-okunur canlı test (para gönderilmez). Çalıştırmak için: CANLI=1 */
class YeniCanliTest {
    private val canli = System.getenv("CANLI") == "1"
    private val ABANDON = "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about"
    private val SOL_ZENGIN = "9WzDXwBbmkg8ZTbNMqUxvQRAyrZzDsGYdLVL9zYtAWWM"

    private suspend fun simule(tx: ByteArray, imzaKontrol: Boolean): JSONObject =
        (Evm.rpc(Zincir.SOL, "simulateTransaction", Base64.getEncoder().encodeToString(tx),
            JSONObject().put("encoding", "base64").put("sigVerify", imzaKontrol).put("replaceRecentBlockhash", !imzaKontrol)) as JSONObject)
            .getJSONObject("value")

    @Test fun canli() = runBlocking {
        if (!canli) return@runBlocking
        val a = Anahtar.turet(ABANDON)
        println("LTC ${a.ltcAdres}: bakiye=${LtcAg.bakiye(a.ltcAdres)} ücret=${LtcAg.ucretler()} geçmiş=${LtcAg.gecmis(a.ltcAdres).take(1)}")
        println("DOGE ${a.dogeAdres}: bakiye=${DogeAg.bakiye(a.dogeAdres)} ücret=${DogeAg.ucretler()} utxo=${DogeAg.utxolar(a.dogeAdres).size}")
        println("SOL ${a.solAdres}: bakiye=${Solana.bakiye(a.solAdres)}")

        for (z in listOf(Zincir.OPTIMISM, Zincir.AVAX)) {
            val l = VARSAYILAN_VARLIKLAR.filter { it.zincir == z }
            val b = Evm.bakiyeler(z, "0x28C6c06298d514Db089934071355E5743bf21d60", l)
            println("${z.ad}: " + l.joinToString { "${it.sembol}=${b[it.id]?.birim(it.ondalik)?.toPlainString()?.take(14)}" })
            assertEquals(l.size, b.size)
        }

        // Token hesapları ve ATA türetme gerçek zincirle eşleşmeli
        val th = Solana.tokenHesaplari(SOL_ZENGIN)
        println("Zengin SOL cüzdanı token hesabı sayısı: ${th.size}")
        val usdc = VARSAYILAN_VARLIKLAR.first { it.id == "usdc-sol" }
        val ata = Base58.kodla(Solana.tokenHesabi(Base58.coz(SOL_ZENGIN)!!, Base58.coz(usdc.sozlesme!!)!!))
        assertTrue(th.any { it.adres == ata && it.mint == usdc.sozlesme }, "ATA eşleşmedi: $ata")

        // Simülasyon: SOL ve USDC gönderimi (imza kontrolü kapalı, zengin hesaptan)
        val ben = Base58.coz(SOL_ZENGIN)!!
        for (v in listOf(VARSAYILAN_VARLIKLAR.first { it.id == "sol" }, usdc)) {
            val h = Solana.hazirla(v, SOL_ZENGIN, a.solAdres, BigInteger.valueOf(if (v.yerel) 5_000_000 else 1_000_000))
            val m = Solana.mesaj(ben, h.talimatlar(ben), ByteArray(32))
            val r = simule(Solana.islem(m, ByteArray(64)), false)
            println("${v.sembol} simülasyon: hata=${r.opt("err")} cu=${r.opt("unitsConsumed")} ücret=${h.ucret} not=${h.not}")
            assertTrue(r.isNull("err"), r.toString())
        }

        // İmza doğrulama: abandon cüzdanından gerçek blockhash ile imzalı işlem — imza hatası olmamalı
        val bh = (Evm.rpc(Zincir.SOL, "getLatestBlockhash", JSONObject()) as JSONObject).getJSONObject("value").getString("blockhash")
        val m = Solana.mesaj(a.sol.acik, listOf(Solana.solGonder(a.sol.acik, ben, 1000)), Base58.coz(bh)!!)
        val r = simule(Solana.islem(m, a.sol.imzala(m)), true)
        println("İmzalı simülasyon: hata=${r.opt("err")}")
        assertFalse(r.opt("err").toString().contains("Signature", true), r.toString())

        println("Jupiter 'bonk': " + Jupiter.ara("bonk").take(3).map { "${it.sembol} ${it.mint.take(8)} ${it.dogrulanmis}" })
        println("tokenAra 'pepe': " + Cuzdan.tokenAra("pepe").take(6).map { "${it.sembol}@${it.zincir.ad} ${it.dogrulanmis}" })
        println("tokenAra 'shiba': " + Cuzdan.tokenAra("shiba").take(4).map { "${it.sembol}@${it.zincir.ad}" })
        println("SOL fiyat: " + Fiyatlar.getir(VARSAYILAN_VARLIKLAR.filter { it.zincir == Zincir.SOL || it.zincir == Zincir.LTC || it.zincir == Zincir.DOGE }))
    }
}

class SolanaBosGecmisTest {
    @Test fun bos_adres_gecmisi() = kotlinx.coroutines.runBlocking {
        if (System.getenv("CANLI") != "1") return@runBlocking
        // Hiç işlemi olmayan, rastgele üretilmiş adres
        val adres = Base58.kodla(java.security.SecureRandom().let { r -> ByteArray(32).also { r.nextBytes(it) } })
        assertEquals(emptyList(), Solana.gecmis(VARSAYILAN_VARLIKLAR.first { it.id == "sol" }, adres))
    }
}
