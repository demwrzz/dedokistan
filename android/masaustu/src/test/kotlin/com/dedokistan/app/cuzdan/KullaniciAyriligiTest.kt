package com.dedokistan.app.cuzdan

import com.dedokistan.app.Depo
import kotlinx.coroutines.runBlocking
import kotlin.test.*

/** Her hesabın cüzdanı ayrıdır: aynı cihazda bile başka kullanıcı göremez. */
class KullaniciAyriligiTest {
    private val ham = HashMap<String, Any?>()
    private val depo = object : Depo {
        override fun yazi(k: String) = ham[k] as String?
        override fun yaziKoy(k: String, v: String?) { if (v == null) ham.remove(k) else ham[k] = v }
        override fun mantik(k: String, v: Boolean) = ham[k] as Boolean? ?: v
        override fun mantikKoy(k: String, v: Boolean) { ham[k] = v }
        override fun sayi(k: String) = ham[k] as Long? ?: 0L
        override fun sayiKoy(k: String, v: Long) { ham[k] = v }
    }

    @Test fun cuzdanlar_ayri() = runBlocking {
        // Eski sürümden kalma, cihaz geneline kaydedilmiş cüzdan
        val eski = "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about"
        ham["kasa"] = Kasa.kilitle(eski, "sifre123", null)
        ham["hesap"] = Cuzdan.Hesap.anahtarlardan(Anahtar.turet(eski)).json()
        Cuzdan.baslat(depo, null)
        assertNull(Cuzdan.hesap, "giriş yapılmadan cüzdan görünmemeli")

        Cuzdan.kullaniciAyarla(1)   // güncellemeden sonra ilk giren: eski cüzdan ona taşınır
        val birinci = Cuzdan.hesap?.btc
        assertEquals("bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu", birinci)
        assertNull(ham["kasa"], "cihaz geneli kopya silinmeli")

        Cuzdan.kullaniciAyarla(2)
        assertNull(Cuzdan.hesap, "2. kullanıcı 1.'nin cüzdanını görmemeli")
        assertFalse(Cuzdan.varMi)
        assertTrue(Cuzdan.bekleyenler.isEmpty())
        Cuzdan.olustur(Anahtar.yeniKelimeler(), "baska123")
        val ikinci = Cuzdan.hesap!!.btc
        assertNotEquals(birinci, ikinci)
        assertFailsWith<Exception> { Cuzdan.kelimeler("sifre123") }

        Cuzdan.kullaniciAyarla(null)
        assertNull(Cuzdan.hesap, "çıkışta cüzdan bellekten silinmeli")
        Cuzdan.kullaniciAyarla(1)
        assertEquals(birinci, Cuzdan.hesap?.btc)
        assertEquals(eski, Cuzdan.kelimeler("sifre123"))
        Cuzdan.kullaniciAyarla(2)
        assertEquals(ikinci, Cuzdan.hesap?.btc)
    }
}
