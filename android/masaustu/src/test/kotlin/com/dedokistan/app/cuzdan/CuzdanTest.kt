package com.dedokistan.app.cuzdan

import org.web3j.crypto.ECKeyPair
import org.web3j.crypto.Keys
import org.web3j.crypto.SignedRawTransaction
import org.web3j.crypto.TransactionDecoder
import java.math.BigInteger
import kotlin.test.*

/** Resmi test vektörleriyle (BIP39/84/143/173/350) cüzdan çekirdeğinin doğruluğu. */
class CuzdanTest {
    private val ABANDON = "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about"

    @Test fun adresler_diger_cuzdanlarla_ayni() {
        val a = Anahtar.turet(ABANDON)
        assertEquals("0x9858EfFD232B4033E47d90003D41EC34EcaEda94", a.evmAdres)
        assertEquals("bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu", a.btcAdres)
        // Büyük harf / fazla boşluk ile yazılsa da aynı cüzdan
        assertEquals(a.evmAdres, Anahtar.turet("  Abandon  abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon ABOUT ").evmAdres)
    }

    @Test fun kelime_dogrulama() {
        assertTrue(Anahtar.gecerliMi(ABANDON))
        assertFalse(Anahtar.gecerliMi(ABANDON.replace("about", "abandon")))   // sağlama hatalı
        assertFalse(Anahtar.gecerliMi("merhaba dünya"))
        val y = Anahtar.yeniKelimeler()
        assertEquals(12, y.split(" ").size)
        assertTrue(Anahtar.gecerliMi(y))
        assertNotEquals(y, Anahtar.yeniKelimeler())
        assertEquals(2048, Anahtar.ingilizceKelimeler().size)
    }

    @Test fun kasa_sifreleme() {
        val k = Kasa.kilitle(ABANDON, "çok-gizli-şifre", null)
        assertFalse(k.contains("abandon"))
        assertEquals(ABANDON, Kasa.ac(k, "çok-gizli-şifre", null))
        val h = assertFailsWith<CuzdanHata> { Kasa.ac(k, "yanlis-sifre", null) }
        assertEquals("Şifre yanlış.", h.message)
        // Sahte cihaz kasası ile iki katmanlı
        val cihaz = object : CihazKasasi {
            override fun sifrele(veri: ByteArray) = veri.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
            override fun coz(veri: ByteArray) = sifrele(veri)
        }
        val k2 = Kasa.kilitle(ABANDON, "sifre1234", cihaz)
        assertEquals(ABANDON, Kasa.ac(k2, "sifre1234", cihaz))
        assertFailsWith<CuzdanHata> { Kasa.ac(k2, "sifre1234", null) }
    }

    @Test fun adres_dogrulama_ve_betikler() {
        assertEquals("0014751e76e8199196d454941c45d1b3a323f1433bd6", hex(Bitcoin.cikisBetigi("BC1QW508D6QEJXTDG4Y5R3ZARVARY0C5XW7KV8F3T4")!!))
        assertEquals("512079be667ef9dcbbac55a06295ce870b07029bfcdb2dce28d959f2815b16f81798",
            hex(Bitcoin.cikisBetigi("bc1p0xlxvlhemja6c4dqv22uapctqupfhlxm9h8z3k2e72q4k9hcz7vqzk5jj0")!!))
        assertEquals("0020", hex(Bitcoin.cikisBetigi("bc1qrp33g0q5c5txsp9arysrx4k6zdkfs4nce4xj0gdcccefvpysxf3qccfmv3")!!).take(4))
        assertNull(Bitcoin.cikisBetigi("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t5"))  // hatalı sağlama
        assertNull(Bitcoin.cikisBetigi("bc1p0xlxvlhemja6c4dqv22uapctqupfhlxm9h8z3k2e72q4k9hcz7vqzk5jj1"))
        assertNull(Bitcoin.cikisBetigi("tb1qw508d6qejxtdg4y5r3zarvary0c5xw7kxpjzsx"))  // test ağı
        assertNull(Bitcoin.cikisBetigi("0x9858EfFD232B4033E47d90003D41EC34EcaEda94"))
        assertTrue(hex(Bitcoin.cikisBetigi("1BvBMSEYstWetqTFn5Au4m4GFg7xJaNVN2")!!).startsWith("76a914"))
        assertTrue(hex(Bitcoin.cikisBetigi("3J98t1WpEZ73CNmQviecrnyiWrnqRhWNLy")!!).startsWith("a914"))
        assertNull(Bitcoin.cikisBetigi("1BvBMSEYstWetqTFn5Au4m4GFg7xJaNVN3"))
    }

    /** BIP143 "Native P2WPKH" örneği: imza özeti ve imza birebir aynı çıkmalı. */
    @Test fun bip143_imza() {
        val k = ECKeyPair.create(BigInteger("619c335025c7f4012e556c2a58b2506e30b8511b53ade95ea316fd8c3286feb9", 16))
        assertEquals("025476c2e83188368da1ff3e292e7acafcdb3566bb0ad253f62fc70f07aeee6357", hex(Bitcoin.sikistirilmisAcikAnahtar(k)))
        val pkh = Bitcoin.hash160(Bitcoin.sikistirilmisAcikAnahtar(k))
        assertEquals("1d0f172a0ecb48aee1be1f2687d2963ae33f71a1", hex(pkh))
        fun ters(s: String) = hex(hex(s).reversedArray())
        val girisler = listOf(
            Bitcoin.Utxo(ters("fff7f7881a8099afa6940d42d1e7f6362bec38171ea3edf433541db4e4ad969f"), 0, 625_000_000),
            Bitcoin.Utxo(ters("ef51e1b804cc89d182d279655c3aa89e815b1b309fe287d9b2b55d57b90ec68a"), 1, 600_000_000),
        )
        val cikislar = listOf(
            Bitcoin.Cikis(hex("76a9148280b37df378db99f66f85c95a783a76ac7a6d5988ac"), 112_340_000),
            Bitcoin.Cikis(hex("76a9143bde42dbee7e4dbe6a21b2d50ce2f0167faa815988ac"), 223_450_000),
        )
        val ozet = Bitcoin.imzaOzeti(1, girisler, listOf(0xFFFFFFEEL, 0xFFFFFFFFL), cikislar, 17, 1, pkh)
        assertEquals("c37af31116d1b27caf68aae9e3ac82f1477929014d5b917657d0eb49478cb670", hex(ozet))
        assertEquals(
            "304402203609e17b84f6a7d30c80bfa610b5b4542f32a8a0d5447a12fb1366d7f01cc44a0220573a954c4518331561406f90300e8f3358f51928d43c212a8caed02de67eebee",
            hex(Bitcoin.imzala(ozet, k)),
        )
    }

    @Test fun btc_islem_olustur() {
        val a = Anahtar.turet(ABANDON)
        val ben = Bitcoin.cikisBetigi(a.btcAdres)!!
        val hedef = Bitcoin.cikisBetigi("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4")!!
        val utxo = listOf(Bitcoin.Utxo("aa".repeat(32), 0, 50_000), Bitcoin.Utxo("bb".repeat(32), 1, 30_000))
        val p = Bitcoin.planla(utxo, hedef, 60_000, 5.0, ben)
        assertEquals(2, p.girisler.size)
        assertEquals(60_000, p.cikislar[0].deger)
        assertEquals(1, Bitcoin.planla(utxo, hedef, 40_000, 5.0, ben).girisler.size)
        assertEquals(80_000, p.cikislar.sumOf { it.deger } + p.ucret)
        val t = Bitcoin.islemOlustur(a.btc, p.girisler, p.cikislar)
        assertTrue(t.hex.startsWith("02000000" + "0001"))
        assertTrue(t.vboyut <= Bitcoin.tahminiBoyut(2, listOf(hedef, ben)), "tahmin gerçek boyuttan küçük olmamalı")
        assertTrue(p.ucret >= 5L * t.vboyut)
        // MAX: para üstü yok, ücret düşülmüş
        val m = Bitcoin.planla(utxo, hedef, null, 5.0, ben)
        assertEquals(1, m.cikislar.size); assertEquals(80_000 - m.ucret, m.cikislar[0].deger)
        assertFailsWith<CuzdanHata> { Bitcoin.planla(utxo, hedef, 79_900, 5.0, ben) }
        assertFailsWith<CuzdanHata> { Bitcoin.planla(utxo, hedef, 100, 5.0, ben) }
    }

    @Test fun evm_imza_geri_cozulur() {
        val a = Anahtar.turet(ABANDON)
        val alici = "0x000000000000000000000000000000000000dEaD"
        for ((z, eip) in listOf(Zincir.ETH to true, Zincir.BSC to false)) {
            val raw = if (eip) org.web3j.crypto.RawTransaction.createTransaction(z.chainId, BigInteger.valueOf(3), BigInteger.valueOf(21000), alici, BigInteger.TEN, "", BigInteger.ONE, BigInteger.valueOf(30_000_000_000))
            else org.web3j.crypto.RawTransaction.createTransaction(BigInteger.valueOf(3), BigInteger.valueOf(1_000_000_000), BigInteger.valueOf(21000), alici, BigInteger.TEN, "")
            val h = Evm.Hazirlik(raw, z, BigInteger.TEN, BigInteger.ONE, BigInteger.ONE)
            val imzali = Evm.imzala(h, a.evm)
            val c = TransactionDecoder.decode(imzali) as SignedRawTransaction
            assertEquals(a.evmAdres.lowercase(), c.from.lowercase())
            val cid = (c.transaction as? org.web3j.crypto.transaction.type.Transaction1559)?.chainId ?: c.chainId
            assertEquals(z.chainId, cid)
            assertEquals(BigInteger.TEN, c.value)
        }
        assertEquals("0xa9059cbb000000000000000000000000000000000000000000000000000000000000dead" + "0".repeat(62) + "64",
            Evm.transferVerisi(alici, BigInteger.valueOf(100)))
        assertTrue(Keys.toChecksumAddress(alici) == alici)
    }

    @Test fun birimler() {
        assertEquals("1.5", BigInteger("1500000000000000000").birim(18).stripTrailingZeros().toPlainString())
        assertEquals(BigInteger("1234500"), java.math.BigDecimal("1.2345").taban(6))
        assertEquals(BigInteger("1"), java.math.BigDecimal("0.0000019").taban(6))
    }
}
