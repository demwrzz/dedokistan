package com.dedokistan.app.cuzdan

import kotlin.test.*

/** En düşük ücret (ondalıklı sat/vB) ve RBF (ücret artırma) planı. */
class RbfTest {
    private val a = Anahtar.turet("abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about")
    private val ben = Bitcoin.cikisBetigi(a.btcAdres)!!
    private val hedef = Bitcoin.cikisBetigi("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4")!!

    @Test fun ondalikli_oran() {
        val utxo = listOf(Bitcoin.Utxo("aa".repeat(32), 0, 50_000))
        val p = Bitcoin.planla(utxo, hedef, 20_000, 0.1, ben)
        // 141 vB × 0,1 = 14,1 → 15 sat (yukarı yuvarlanır)
        assertEquals(Bitcoin.ucret(0.1, p.vboyut), p.ucret)
        assertTrue(p.ucret < 30)
        val t = Bitcoin.islemOlustur(a.btc, p.girisler, p.cikislar)
        assertTrue(p.ucret >= 0.1 * t.vboyut, "gerçek oran 0,1 sat/vB altına düşmemeli")
        assertEquals(15, Bitcoin.ucret(0.1, 141))
        assertEquals(141, Bitcoin.ucret(1.0, 141))
        assertFailsWith<CuzdanHata> { Bitcoin.planla(utxo, hedef, 20_000, 0.0, ben) }
    }

    private fun eskiIslem(plan: Bitcoin.Plan): Bitcoin.HamIslem {
        val t = Bitcoin.islemOlustur(a.btc, plan.girisler, plan.cikislar)
        return Bitcoin.HamIslem(t.txid, plan.girisler.map { it.copy(onayli = false) }, plan.girisler.map { a.btcAdres },
            plan.cikislar, plan.ucret, t.vboyut, false)
    }

    @Test fun rbf_para_ustunden_oder() {
        val p = Bitcoin.planla(listOf(Bitcoin.Utxo("aa".repeat(32), 0, 50_000)), hedef, 20_000, 0.1, ben)
        val eski = eskiIslem(p)
        val r = Bitcoin.rbfPlanla(eski, 5.0, ben, emptyList())
        assertEquals(eski.girisler.map { it.txid to it.vout }, r.girisler.map { it.txid to it.vout })
        assertEquals(20_000, r.cikislar.first { it.betik.contentEquals(hedef) }.deger, "alıcıya giden değişmemeli")
        assertEquals(50_000, r.cikislar.sumOf { it.deger } + r.ucret)
        assertTrue(r.ucret >= eski.ucret + r.vboyut, "BIP125: eski ücret + 1 sat/vB × boyut")
        assertTrue(r.oran > eski.oran)
        assertTrue(r.ucret >= 5 * r.vboyut)
        assertFalse(r.alicidanDusuldu)
        assertEquals(eski.ucret, r.eskiUcret)
        val t = Bitcoin.islemOlustur(a.btc, r.girisler, r.cikislar)
        assertNotEquals(eski.txid, t.txid)
        assertTrue(r.ucret.toDouble() / t.vboyut >= 5.0)
        // En az önerilen oran eskisinden yüksek
        assertTrue(Bitcoin.rbfEnDusukOran(eski) >= eski.oran + Bitcoin.RBF_ARTIS - 1e-9)
    }

    @Test fun rbf_yeni_giris_ekler() {
        // Para üstü küçük: ek ücret için onaylı yeni giriş eklenmeli; onaysız ve eski işlemin çıktısı eklenmemeli
        val p = Bitcoin.planla(listOf(Bitcoin.Utxo("aa".repeat(32), 0, 21_000)), hedef, 20_000, 1.0, ben)
        val eski = eskiIslem(p)
        val ekler = listOf(
            Bitcoin.Utxo(eski.txid, 1, 900_000, onayli = false),       // eski işlemin kendi para üstü
            Bitcoin.Utxo("cc".repeat(32), 0, 800_000, onayli = false), // onaysız
            Bitcoin.Utxo("dd".repeat(32), 2, 30_000, onayli = true),
        )
        val r = Bitcoin.rbfPlanla(eski, 20.0, ben, ekler)
        assertEquals(2, r.girisler.size)
        assertEquals("dd".repeat(32), r.girisler[1].txid)
        assertEquals(20_000, r.cikislar[0].deger)
        assertEquals(51_000, r.cikislar.sumOf { it.deger } + r.ucret)
    }

    @Test fun rbf_max_gonderimde_alicidan_duser() {
        val utxo = listOf(Bitcoin.Utxo("aa".repeat(32), 0, 50_000))
        val p = Bitcoin.planla(utxo, hedef, null, 0.5, ben)
        val eski = eskiIslem(p)
        val r = Bitcoin.rbfPlanla(eski, 3.0, ben, emptyList())
        assertTrue(r.alicidanDusuldu)
        assertEquals(1, r.cikislar.size)
        assertEquals(50_000 - r.ucret, r.cikislar[0].deger)
        assertTrue(r.ucret > eski.ucret)
    }

    @Test fun rbf_hatalar() {
        val p = Bitcoin.planla(listOf(Bitcoin.Utxo("aa".repeat(32), 0, 21_000)), hedef, 20_000, 1.0, ben)
        val eski = eskiIslem(p)
        assertFailsWith<CuzdanHata> { Bitcoin.rbfPlanla(eski, 50.0, ben, emptyList()) }
        val onayli = Bitcoin.HamIslem(eski.txid, eski.girisler, eski.girisAdresleri, eski.cikislar, eski.ucret, eski.vboyut, true)
        assertFailsWith<CuzdanHata> { Bitcoin.rbfPlanla(onayli, 5.0, ben, emptyList()) }
        assertFailsWith<CuzdanHata> { Bitcoin.rbfPlanla(eski, 5.0, ben, emptyList(), UtxoAgi.DOGE) }
    }

    @Test fun iptal_parayi_geri_ceker() {
        val p = Bitcoin.planla(listOf(Bitcoin.Utxo("aa".repeat(32), 0, 50_000)), hedef, 20_000, 0.1, ben)
        val eski = eskiIslem(p)
        val r = Bitcoin.iptalPlanla(eski, 3.0, ben, emptyList())
        assertEquals(1, r.cikislar.size)
        assertTrue(r.cikislar[0].betik.contentEquals(ben), "tüm para kendi adresimize dönmeli")
        assertTrue(r.cikislar.none { it.betik.contentEquals(hedef) })
        assertEquals(eski.girisler.map { it.txid to it.vout }, r.girisler.map { it.txid to it.vout }, "aynı girişler harcanmalı (çakışma)")
        assertEquals(50_000, r.cikislar[0].deger + r.ucret)
        assertTrue(r.ucret >= eski.ucret + r.vboyut && r.oran > eski.oran && r.ucret >= 3 * r.vboyut)
        // MAX gönderimin de iptali mümkün
        val m = eskiIslem(Bitcoin.planla(listOf(Bitcoin.Utxo("bb".repeat(32), 0, 50_000)), hedef, null, 0.5, ben))
        assertEquals(50_000 - Bitcoin.iptalPlanla(m, 2.0, ben, emptyList()).ucret, Bitcoin.iptalPlanla(m, 2.0, ben, emptyList()).cikislar[0].deger)
        // Onaylanmış işlem geri çekilemez
        assertFailsWith<CuzdanHata> {
            Bitcoin.iptalPlanla(Bitcoin.HamIslem(eski.txid, eski.girisler, eski.girisAdresleri, eski.cikislar, eski.ucret, eski.vboyut, true), 3.0, ben, emptyList())
        }
    }

    @Test fun ucret_cozumleme() {
        val u = BtcAg.ucretCoz("""{"fastestFee":1,"halfHourFee":0.5,"hourFee":0.165,"economyFee":0.165,"minimumFee":0.1}""")
        assertEquals(0.1, u.enDusuk); assertEquals(0.165, u.yavas); assertEquals(0.5, u.normal); assertEquals(1.0, u.hizli)
        val e = BtcAg.ucretCoz("""{"fastestFee":12,"halfHourFee":8,"hourFee":5,"minimumFee":1}""")
        assertEquals(1.0, e.enDusuk); assertEquals(12.0, e.hizli)
        // LTC tabanı 1
        val l = LtcAg.ucretCoz("""{"fastestFee":1,"halfHourFee":1,"hourFee":1,"minimumFee":1}""")
        assertEquals(1.0, l.enDusuk)
    }
}

/** Canlı: mempool.space'ten ücretler ve bekleyen bir işlemin okunması. CANLI=1 */
class RbfCanliTest {
    @Test fun canli() = kotlinx.coroutines.runBlocking {
        if (System.getenv("CANLI") != "1") return@runBlocking
        val u = BtcAg.ucretler()
        println("BTC ücretler: $u")
        assertTrue(u.enDusuk >= Bitcoin.EN_DUSUK_ORAN && u.enDusuk <= u.yavas && u.normal <= u.hizli)
        println("LTC ücretler: ${LtcAg.ucretler()}")
        val bekleyen = org.json.JSONArray(Ag.getir("https://mempool.space/api/mempool/recent")).getJSONObject(0).getString("txid")
        val t = BtcAg.islem(bekleyen)
        println("Bekleyen $bekleyen: giriş=${t.girisler.size} çıkış=${t.cikislar.size} ücret=${t.ucret} boyut=${t.vboyut} oran=${t.oran} onaylı=${t.onayli}")
        assertTrue(t.vboyut > 0 && t.girisler.isNotEmpty())
        println("Önerilen en az RBF oranı: ${Bitcoin.rbfEnDusukOran(t)}")
    }
}
