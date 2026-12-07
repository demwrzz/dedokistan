package com.dedokistan.app.cuzdan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dedokistan.app.Depo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.BigInteger

/**
 * Kendi anahtarın senin olan (non-custodial) cüzdan.
 * Kurtarma kelimeleri yalnızca bu cihazda, şifreyle kilitli durur; sunucuya hiçbir şey gitmez.
 */
object Cuzdan {
    private lateinit var depo: Depo
    private var cihaz: CihazKasasi? = null

    data class Hesap(val evm: String, val btc: String)

    var hesap by mutableStateOf<Hesap?>(null); private set
    var ozelTokenler by mutableStateOf<List<Varlik>>(emptyList()); private set
    var bakiyeler by mutableStateOf<Map<String, BigInteger>>(emptyMap()); private set
    var fiyatlar by mutableStateOf<Map<String, Fiyat>>(emptyMap()); private set
    var yukleniyor by mutableStateOf(false); private set
    var hata by mutableStateOf<String?>(null); private set
    private val tlD = mutableStateOf(true)
    private val gizliD = mutableStateOf(false)
    var tl: Boolean
        get() = tlD.value
        set(v) { tlD.value = v; depo.mantikKoy("tl", v) }
    var gizli: Boolean
        get() = gizliD.value
        set(v) { gizliD.value = v; depo.mantikKoy("gizli", v) }

    /** Kurtarma kelimeleri kullanıcıya gösterilip doğrulandı mı? (Yeni cüzdanda "sonra" denebilir.) */
    var yedeklendi by mutableStateOf(true); private set

    val varliklar: List<Varlik> get() = VARSAYILAN_VARLIKLAR + ozelTokenler

    fun baslat(d: Depo, c: CihazKasasi?) {
        if (::depo.isInitialized) return
        depo = d; cihaz = c
        yedeklendi = d.mantik("yedeklendi", true)
        hesap = d.yazi("hesap")?.let { runCatching { JSONObject(it).let { o -> Hesap(o.getString("evm"), o.getString("btc")) } }.getOrNull() }
        ozelTokenler = d.yazi("tokenler")?.let { s ->
            runCatching {
                val a = JSONArray(s)
                (0 until a.length()).map { a.getJSONObject(it) }.map {
                    Varlik(it.getString("id"), it.getString("ad"), it.getString("sembol"), Zincir.valueOf(it.getString("zincir")),
                        it.getInt("ondalik"), it.getString("sozlesme"), null, it.optString("logo"), ozel = true)
                }
            }.getOrNull()
        } ?: emptyList()
        tlD.value = d.mantik("tl", true); gizliD.value = d.mantik("gizli", false)
    }

    val hazirMi get() = ::depo.isInitialized
    val varMi get() = hesap != null && depo.yazi("kasa") != null

    fun adres(v: Varlik) = hesap?.let { if (v.zincir == Zincir.BTC) it.btc else it.evm } ?: ""

    // --------------------------- oluştur / aç / sil --------------------------- //
    suspend fun olustur(kelimeler: String, sifre: String, yedekli: Boolean = true) = withContext(Dispatchers.Default) {
        val k = Anahtar.duzenle(kelimeler)
        if (!Anahtar.gecerliMi(k)) throw CuzdanHata("Kurtarma kelimeleri geçersiz. Yazımı ve sırayı kontrol et.")
        val a = Anahtar.turet(k)
        val kasa = Kasa.kilitle(k, sifre, cihaz)
        check(Kasa.ac(kasa, sifre, cihaz) == k)  // kaydetmeden önce geri açılabildiğinden emin ol
        val h = Hesap(a.evmAdres, a.btcAdres)
        depo.yaziKoy("kasa", kasa)
        depo.yaziKoy("hesap", JSONObject().put("evm", h.evm).put("btc", h.btc).toString())
        depo.mantikKoy("yedeklendi", yedekli)
        depo.sayiKoy("son_hatirlatma", System.currentTimeMillis())
        yedeklendi = yedekli
        bakiyeler = emptyMap()
        hesap = h
    }

    // ---------------------------- yedek hatırlatma ---------------------------- //
    private const val HATIRLATMA_ARALIGI = 6 * 60 * 60 * 1000L  // en fazla 6 saatte bir açılır pencere

    fun yedeklendiIsaretle() { depo.mantikKoy("yedeklendi", true); yedeklendi = true }

    /** Yedeklenmemiş cüzdanda ara ara (6 saatte bir) uyarı penceresi gösterilsin mi? */
    fun hatirlatmaZamani(): Boolean =
        !yedeklendi && System.currentTimeMillis() - depo.sayi("son_hatirlatma") >= HATIRLATMA_ARALIGI

    fun hatirlatildi() = depo.sayiKoy("son_hatirlatma", System.currentTimeMillis())

    suspend fun kelimeler(sifre: String): String = withContext(Dispatchers.Default) {
        Kasa.ac(depo.yazi("kasa") ?: throw CuzdanHata("Cüzdan bulunamadı."), sifre, cihaz)
    }

    /** Şifreyi doğrular ve imzalama anahtarlarını üretir; adreslerin kayıtlıyla aynı olduğunu kontrol eder. */
    suspend fun anahtarlar(sifre: String): Anahtar.Anahtarlar = withContext(Dispatchers.Default) {
        val a = Anahtar.turet(kelimeler(sifre))
        if (a.evmAdres != hesap?.evm || a.btcAdres != hesap?.btc) throw CuzdanHata("Cüzdan verisi tutarsız. 12 kelimeyle geri yükle.")
        a
    }

    suspend fun sifreDegistir(eski: String, yeni: String) = withContext(Dispatchers.Default) {
        val k = kelimeler(eski)
        depo.yaziKoy("kasa", Kasa.kilitle(k, yeni, cihaz))
    }

    fun sil() {
        depo.yaziKoy("kasa", null); depo.yaziKoy("hesap", null); depo.yaziKoy("tokenler", null)
        depo.mantikKoy("yedeklendi", true); yedeklendi = true
        hesap = null; ozelTokenler = emptyList(); bakiyeler = emptyMap()
    }

    // ------------------------------- veriler ------------------------------- //
    suspend fun yenile() {
        val h = hesap ?: return
        if (yukleniyor) return
        yukleniyor = true; hata = null
        try {
            coroutineScope {
                val f = async { runCatching { Fiyatlar.getir(varliklar) }.getOrNull() }
                val isler = varliklar.groupBy { it.zincir }.map { (z, l) ->
                    async {
                        runCatching {
                            if (z == Zincir.BTC) mapOf("btc" to BtcAg.bakiye(h.btc)) else Evm.bakiyeler(z, h.evm, l)
                        }
                    }
                }
                val yeni = HashMap(bakiyeler)
                var hatali = 0
                isler.forEach { it.await().onSuccess { m -> yeni.putAll(m) }.onFailure { hatali++ } }
                bakiyeler = yeni
                f.await()?.let { fiyatlar = it }
                if (hatali > 0) hata = "Bazı ağlara ulaşılamadı, bakiyeler eksik olabilir."
            }
        } finally { yukleniyor = false }
    }

    fun miktar(v: Varlik): BigDecimal = (bakiyeler[v.id] ?: BigInteger.ZERO).birim(v.ondalik)
    fun fiyat(v: Varlik): Double? = fiyatlar[v.id]?.let { if (tl) it.tl else it.usd }
    fun deger(v: Varlik): Double = (fiyat(v) ?: 0.0) * miktar(v).toDouble()
    val toplam: Double get() = varliklar.sumOf { deger(it) }

    /** 24 saatlik portföy değişimi (yaklaşık, yüzde). */
    val toplamDegisim: Double? get() {
        var simdi = 0.0; var once = 0.0
        for (v in varliklar) {
            val f = fiyatlar[v.id] ?: continue
            val d = deger(v); if (d <= 0) continue
            simdi += d; once += d / (1 + (f.degisim ?: 0.0) / 100)
        }
        return if (once > 0) (simdi / once - 1) * 100 else null
    }

    // ------------------------------ özel token ------------------------------ //
    suspend fun tokenEkle(z: Zincir, sozlesme: String): Varlik {
        val s = sozlesme.trim()
        if (!Regex("^0x[0-9a-fA-F]{40}$").matches(s)) throw CuzdanHata("Geçersiz sözleşme adresi.")
        if (varliklar.any { it.zincir == z && it.sozlesme.equals(s, true) }) throw CuzdanHata("Bu token zaten listede.")
        val (sembol, ad, ondalik) = Evm.tokenBilgisi(z, s)
        val logo = Fiyatlar.tokenLogosu(z, s).orEmpty()
        val v = Varlik("ozel-${z.name.lowercase()}-${s.lowercase()}", ad, sembol, z, ondalik, s, null, logo, ozel = true)
        ozelTokenler = ozelTokenler + v
        tokenleriKaydet()
        return v
    }

    fun tokenSil(v: Varlik) { ozelTokenler = ozelTokenler - v; tokenleriKaydet() }

    private fun tokenleriKaydet() {
        val a = JSONArray()
        ozelTokenler.forEach {
            a.put(JSONObject().put("id", it.id).put("ad", it.ad).put("sembol", it.sembol).put("zincir", it.zincir.name)
                .put("ondalik", it.ondalik).put("sozlesme", it.sozlesme).put("logo", it.logo))
        }
        depo.yaziKoy("tokenler", a.toString())
    }

    // ------------------------------- gönder ------------------------------- //
    /** Hazırlanmış (henüz imzalanmamış) gönderim. */
    sealed class Taslak(val varlik: Varlik, val alici: String, val gonderilen: BigInteger, val ucret: BigInteger) {
        class Btc(v: Varlik, alici: String, val plan: Bitcoin.Plan) : Taslak(v, alici, BigInteger.valueOf(plan.gonderilen), BigInteger.valueOf(plan.ucret))
        class Evm_(v: Varlik, alici: String, val h: Evm.Hazirlik) : Taslak(v, alici, h.gonderilen, h.tahminiUcret)
        val ucretOndalik get() = if (varlik.zincir == Zincir.BTC) 8 else 18
    }

    fun adresGecerli(v: Varlik, a: String): Boolean =
        if (v.zincir == Zincir.BTC) Bitcoin.gecerliAdres(a)
        else Regex("^0x[0-9a-fA-F]{40}$").matches(a.trim()) && (a.trim().drop(2).let { it == it.lowercase() || it == it.uppercase() } ||
            runCatching { org.web3j.crypto.Keys.toChecksumAddress(a.trim()) == a.trim() }.getOrDefault(false))

    suspend fun taslak(v: Varlik, alici: String, miktar: BigInteger?, btcHiz: Long = 0): Taslak {
        val h = hesap ?: throw CuzdanHata("Cüzdan yok.")
        val a = alici.trim()
        if (!adresGecerli(v, a)) throw CuzdanHata(if (v.zincir == Zincir.BTC) "Geçersiz Bitcoin adresi." else "Geçersiz adres (0x ile başlayan 42 karakter olmalı).")
        if (miktar != null && miktar.signum() <= 0) throw CuzdanHata("Tutar 0'dan büyük olmalı.")
        return if (v.zincir == Zincir.BTC) {
            val utxo = BtcAg.utxolar(h.btc)
            val oran = if (btcHiz > 0) btcHiz else BtcAg.ucretler().normal
            val plan = withContext(Dispatchers.Default) {
                Bitcoin.planla(utxo, Bitcoin.cikisBetigi(a)!!, miktar?.toLong(), oran, Bitcoin.cikisBetigi(h.btc)!!)
            }
            Taslak.Btc(v, a, plan)
        } else {
            if (a.equals(v.sozlesme, true)) throw CuzdanHata("Token sözleşmesinin kendisine gönderemezsin; paran kaybolur.")
            val yerel = varliklar.first { it.zincir == v.zincir && it.yerel }
            val b = Evm.bakiyeler(v.zincir, h.evm, listOfNotNull(yerel, v.takeIf { !it.yerel }))
            Taslak.Evm_(v, a, Evm.hazirla(v, h.evm, a, miktar, b[yerel.id] ?: BigInteger.ZERO, b[v.id] ?: BigInteger.ZERO))
        }
    }

    /** Şifreyle imzalar ve ağa yollar. İşlem kimliğini (hash) döner. */
    suspend fun gonder(t: Taslak, sifre: String): String {
        val a = anahtarlar(sifre)
        val hash = when (t) {
            is Taslak.Btc -> {
                val tx = withContext(Dispatchers.Default) { Bitcoin.islemOlustur(a.btc, t.plan.girisler, t.plan.cikislar) }
                BtcAg.yayinla(tx.hex).ifBlank { tx.txid }
            }
            is Taslak.Evm_ -> Evm.yayinla(t.varlik.zincir, withContext(Dispatchers.Default) { Evm.imzala(t.h, a.evm) })
        }
        runCatching { yenile() }
        return hash
    }
}
