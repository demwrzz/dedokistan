package com.dedokistan.app.cuzdan

import kotlinx.coroutines.runBlocking
import java.math.BigInteger
import kotlin.test.*

/** Gerçek ağlara karşı salt-okunur test (para gönderilmez). Çalıştırmak için: CANLI=1 */
class CanliAgTest {
    private val ZENGIN = "0x28C6c06298d514Db089934071355E5743bf21d60"   // Binance sıcak cüzdanı (herkese açık)
    private val canli = System.getenv("CANLI") == "1"

    @Test fun canli() = runBlocking {
        if (!canli) return@runBlocking
        for ((z, l) in VARSAYILAN_VARLIKLAR.filter { it.zincir.evm }.groupBy { it.zincir }) {
            val b = Evm.bakiyeler(z, ZENGIN, l)
            println("${z.ad}: " + l.joinToString { "${it.sembol}=${b[it.id]?.birim(it.ondalik)?.toPlainString()?.take(14)}" })
            assertEquals(l.size, b.size)
        }
        val v = VARSAYILAN_VARLIKLAR.first { it.id == "usdt-pol" }
        val b = Evm.bakiyeler(Zincir.POLYGON, ZENGIN, VARSAYILAN_VARLIKLAR.filter { it.zincir == Zincir.POLYGON })
        val h = Evm.hazirla(v, ZENGIN, "0x000000000000000000000000000000000000dEaD", BigInteger.valueOf(1_000_000), b["pol"]!!, b["usdt-pol"]!!)
        println("USDT(Polygon) gönderim: gas=${h.raw.gasLimit} tahmini ücret=${h.tahminiUcret.birim(18)} POL tip=${h.raw.type}")
        for (id in listOf("eth", "base-eth", "pol", "bnb", "arb-eth")) {
            val n = VARSAYILAN_VARLIKLAR.first { it.id == id }
            val bb = Evm.bakiyeler(n.zincir, ZENGIN, listOf(n))[id]!!
            val hz = Evm.hazirla(n, ZENGIN, "0x000000000000000000000000000000000000dEaD", null, bb, BigInteger.ZERO)
            println("${n.zincir.ad} MAX: gonderilen=${hz.gonderilen.birim(18).toPlainString().take(12)} ücret≈${hz.tahminiUcret.birim(18).toPlainString()} tip=${hz.raw.type}")
        }
        println("Token: " + Evm.tokenBilgisi(Zincir.ETH, "0x514910771AF9Ca656af840dff83E8264EcF986CA"))
        println("Fiyat: " + Fiyatlar.getir(VARSAYILAN_VARLIKLAR.take(4)))
        println("BTC: bakiye=${BtcAg.bakiye("bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu")} utxo=${BtcAg.utxolar("bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu").size} ücret=${BtcAg.ucretler()}")
        println("BTC geçmiş: " + BtcAg.gecmis("bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu").take(2))
        println("ETH geçmiş: " + Evm.gecmis(VARSAYILAN_VARLIKLAR[1], "0x9858EfFD232B4033E47d90003D41EC34EcaEda94")?.take(2))
        println("USDT geçmiş: " + Evm.gecmis(VARSAYILAN_VARLIKLAR.first { it.id == "usdt-eth" }, "0x9858EfFD232B4033E47d90003D41EC34EcaEda94")?.take(2))
    }
}
