package com.dedokistan.app.cuzdan

import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.web3j.crypto.ECKeyPair
import java.math.BigInteger
import kotlin.test.*

/** Litecoin, Dogecoin ve Solana: resmi test vektörleri ve diğer cüzdanlarla uyum. */
class YeniAglarTest {
    private val ABANDON = "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about"

    @Test fun adresler_diger_cuzdanlarla_ayni() {
        val a = Anahtar.turet(ABANDON)
        assertEquals("ltc1qjmxnz78nmc8nq77wuxh25n2es7rzm5c2rkk4wh", a.ltcAdres)        // Trust Wallet
        assertEquals("DBus3bamQjgJULBJtYXpEzDWQRwF5iwxgC", a.dogeAdres)                  // Trust Wallet
        assertEquals("HAgk14JpMQLgt6rVgv7cBQFJWFto5Dqxi472uT3DKpqk", a.solAdres)       // Phantom
    }

    @Test fun slip10_ed25519_vektoru() {
        // SLIP-0010 test vektörü 1 (ed25519), tohum 000102…0f
        val tohum = hex("000102030405060708090a0b0c0d0e0f")
        assertEquals("2b4be7f19ee27bbf30c667b642d5f4aa69fd169872f8fc3059c08ebae2eb19e7", hex(Solana.slip10(tohum, intArrayOf())))
        assertEquals("68e0fe46dfb67e368c75379acec591dad19df3cde26e63b93a8e704f1dade7a3", hex(Solana.slip10(tohum, intArrayOf(0))))
        assertEquals("8c8a13df77a28f3445213a0f432fde644acaa215fc72dcdf300d5efaa85d350c",
            hex(SolAnahtar(Solana.slip10(tohum, intArrayOf(0))).acik))
    }

    @Test fun base58_gidis_donus() {
        for (s in listOf("11111111111111111111111111111111", "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA", "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa")) {
            assertEquals(s, Base58.kodla(Base58.coz(s)!!))
        }
        assertEquals(32, Solana.SISTEM.size)
        assertEquals("11111111111111111111111111111111", Base58.kodla(Solana.SISTEM))
    }

    @Test fun adres_dogrulama() {
        val ltc = UtxoAgi.LTC; val doge = UtxoAgi.DOGE
        assertTrue(Bitcoin.gecerliAdres("ltc1qjmxnz78nmc8nq77wuxh25n2es7rzm5c2rkk4wh", ltc))
        val lAdres = Base58.kontrolluKodla(byteArrayOf(0x30) + ByteArray(20) { 0x11 })
        assertTrue(lAdres.startsWith("L"))
        assertTrue(Bitcoin.gecerliAdres(lAdres, ltc))                                            // L… (P2PKH)
        assertFalse(Bitcoin.gecerliAdres("bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu", ltc)) // BTC adresi LTC'ye gönderilemez
        assertTrue(Bitcoin.gecerliAdres("DBus3bamQjgJULBJtYXpEzDWQRwF5iwxgC", doge))
        assertFalse(Bitcoin.gecerliAdres("ltc1qjmxnz78nmc8nq77wuxh25n2es7rzm5c2rkk4wh", doge))
        assertFalse(Bitcoin.gecerliAdres("DBus3bamQjgJULBJtYXpEzDWQRwF5iwxgC", UtxoAgi.BTC))
        assertTrue(Solana.gecerliAdres("HAgk14JpMQLgt6rVgv7cBQFJWFto5Dqxi472uT3DKpqk"))
        assertFalse(Solana.gecerliAdres("0x9858EfFD232B4033E47d90003D41EC34EcaEda94"))
        assertFalse(Solana.gecerliAdres("HAgk14JpMQLgt6rVgv7cBQFJWFto5Dqxi472uT3DKpq0"))
    }

    @Test fun ata_turetme() {
        // USDC mint'inin bilinen bir sahipteki ATA'sı (Solana belgelerindeki örnek değil; zincirde doğrulanan değer canlı testte)
        val sahip = Base58.coz("HAgk14JpMQLgt6rVgv7cBQFJWFto5Dqxi472uT3DKpqk")!!
        val mint = Base58.coz("EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v")!!
        val ata = Solana.tokenHesabi(sahip, mint)
        assertEquals(32, ata.size)
        assertFalse(Solana.egriUzerinde(ata), "PDA eğri dışında olmalı")
        assertTrue(Solana.egriUzerinde(sahip), "normal adres eğri üzerinde olmalı")
    }

    @Test fun solana_islem_imzasi_dogrulanir() {
        val k = Anahtar.turet(ABANDON).sol
        val alici = Base58.coz("9WzDXwBbmkg8ZTbNMqUxvQRAyrZzDsGYdLVL9zYtAWWM")!!
        val m = Solana.mesaj(k.acik, listOf(Solana.cuLimiti(1000), Solana.cuFiyati(100_000), Solana.solGonder(k.acik, alici, 1_000_000)), ByteArray(32) { 7 })
        // başlık: 1 imzacı, 0 salt-okunur imzacı, 2 salt-okunur (Sistem + ComputeBudget)
        assertEquals(listOf(1, 0, 2), m.take(3).map { it.toInt() })
        assertEquals(4, m[3].toInt())                     // 4 hesap
        assertContentEquals(k.acik, m.copyOfRange(4, 36))  // ödeyen ilk sırada
        val tx = Solana.islem(m, k.imzala(m))
        assertEquals(1 + 64 + m.size, tx.size)
        val v = Ed25519Signer(); v.init(false, Ed25519PublicKeyParameters(k.acik, 0)); v.update(m, 0, m.size)
        assertTrue(v.verifySignature(tx.copyOfRange(1, 65)))
    }

    @Test fun doge_islemi_imzalanir() {
        val k = Anahtar.turet(ABANDON).doge
        val kendi = Bitcoin.cikisBetigi("DBus3bamQjgJULBJtYXpEzDWQRwF5iwxgC", UtxoAgi.DOGE)!!
        val hedefAdres = Base58.kontrolluKodla(byteArrayOf(0x1E) + ByteArray(20) { 0x22 })
        assertTrue(hedefAdres.startsWith("D"))
        val hedef = Bitcoin.cikisBetigi(hedefAdres, UtxoAgi.DOGE)!!
        val utxo = listOf(Bitcoin.Utxo("a".repeat(64), 0, 500_000_000L), Bitcoin.Utxo("b".repeat(64), 1, 300_000_000L))
        val plan = Bitcoin.planla(utxo, hedef, 600_000_000L, 1000.0, kendi, UtxoAgi.DOGE)
        assertEquals(2, plan.girisler.size)
        assertEquals(2, plan.cikislar.size)
        val tx = Bitcoin.islemOlustur(k, plan.girisler, plan.cikislar, UtxoAgi.DOGE)
        assertTrue(tx.hex.startsWith("01000000"))     // klasik işlem (segwit işareti yok)
        assertFalse(tx.hex.startsWith("0100000000"))
        // Dış doğrulama için (python-bitcoinlib ile betik kontrolü)
        System.getenv("DOGE_CIKTI")?.let { java.io.File(it).writeText(tx.hex + "\n" + hex(kendi)) }
        // Toz sınırı: 0,01 DOGE altı gönderilemez
        assertFailsWith<CuzdanHata> { Bitcoin.planla(utxo, hedef, 500_000L, 1000.0, kendi, UtxoAgi.DOGE) }
    }

    @Test fun ltc_islemi_segwit() {
        val k = Anahtar.turet(ABANDON).ltc
        val kendi = Bitcoin.cikisBetigi(Bitcoin.adres(k, UtxoAgi.LTC), UtxoAgi.LTC)!!
        val tx = Bitcoin.islemOlustur(k, listOf(Bitcoin.Utxo("c".repeat(64), 0, 100_000)), listOf(Bitcoin.Cikis(kendi, 90_000)), UtxoAgi.LTC)
        assertTrue(tx.hex.startsWith("020000000001"))  // segwit işareti
    }

    @Test fun eski_hesap_yukseltilir() {
        val eski = Cuzdan.Hesap.oku("""{"evm":"0xabc","btc":"bc1q"}""")
        assertTrue(eski.eksik)
        val yeni = Cuzdan.Hesap.anahtarlardan(Anahtar.turet(ABANDON))
        assertFalse(yeni.eksik)
        assertEquals(yeni, Cuzdan.Hesap.oku(yeni.json()))
    }
}
