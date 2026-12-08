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
    /** Cihazın ham deposu; cüzdan verisi bunun içinde her kullanıcı için ayrı bir önekle tutulur. */
    private lateinit var kok: Depo
    private var cihaz: CihazKasasi? = null

    /** Giriş yapan kullanıcı (null: kimse giriş yapmamış → cüzdan yok). */
    var kullanici: Int? = null; private set

    /** Yalnızca o anki kullanıcının anahtarlarını gören depo: "cuzdan:<id>:<anahtar>". */
    private val depo: Depo = object : Depo {
        private fun k(a: String) = "cuzdan:${kullanici ?: "yok"}:$a"
        override fun yazi(k: String) = if (kullanici == null) null else kok.yazi(k(k))
        override fun yaziKoy(k: String, v: String?) { if (kullanici != null) kok.yaziKoy(k(k), v) }
        override fun mantik(k: String, v: Boolean) = if (kullanici == null) v else kok.mantik(k(k), v)
        override fun mantikKoy(k: String, v: Boolean) { if (kullanici != null) kok.mantikKoy(k(k), v) }
        override fun sayi(k: String) = if (kullanici == null) 0L else kok.sayi(k(k))
        override fun sayiKoy(k: String, v: Long) { if (kullanici != null) kok.sayiKoy(k(k), v) }
    }

    /** Adresler. ltc/doge/sol: eski sürümde oluşturulan cüzdanlarda şifreyle bir kez etkinleştirilene kadar null. */
    data class Hesap(val evm: String, val btc: String, val ltc: String? = null, val doge: String? = null, val sol: String? = null) {
        val eksik: Boolean get() = ltc == null || doge == null || sol == null
        fun json(): String = JSONObject().put("evm", evm).put("btc", btc).put("ltc", ltc).put("doge", doge).put("sol", sol).toString()
        companion object {
            fun oku(s: String) = JSONObject(s).let { o ->
                fun n(k: String) = o.optString(k).takeIf { it.isNotBlank() && !o.isNull(k) }
                Hesap(o.getString("evm"), o.getString("btc"), n("ltc"), n("doge"), n("sol"))
            }
            fun anahtarlardan(a: Anahtar.Anahtarlar) = Hesap(a.evmAdres, a.btcAdres, a.ltcAdres, a.dogeAdres, a.solAdres)
        }
    }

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

    /** Adresi olan ağlardaki varlıklar (eski cüzdanda yeni ağlar etkinleşene kadar gizli). */
    val varliklar: List<Varlik> get() = (VARSAYILAN_VARLIKLAR + ozelTokenler).filter { adres(it).isNotEmpty() }

    /** Kullanıcının listeden kaldırdığı (otomatik bulunsa da gösterilmeyecek) tokenler. */
    private var gizlenenler: Set<String> = emptySet()

    fun baslat(d: Depo, c: CihazKasasi?) {
        if (::kok.isInitialized) return
        kok = d; cihaz = c
    }

    /**
     * Giriş/çıkışta çağrılır. Her hesabın cüzdanı ayrıdır: başka bir hesapla giriş yapan,
     * aynı cihazda olsa bile önceki kullanıcının cüzdanını, adreslerini ve bakiyesini göremez.
     */
    fun kullaniciAyarla(id: Int?) {
        if (!::kok.isInitialized || id == kullanici) return
        kullanici = id
        hesap = null; ozelTokenler = emptyList(); bakiyeler = emptyMap(); bekleyenler = emptyList()
        gizlenenler = emptySet(); sonKesif = 0L; hata = null; yedeklendi = true
        tlD.value = true; gizliD.value = false
        if (id == null) return
        eskiCuzdaniTasi()
        val d = depo
        yedeklendi = d.mantik("yedeklendi", true)
        hesap = d.yazi("hesap")?.let { runCatching { Hesap.oku(it) }.getOrNull() }
        gizlenenler = d.yazi("gizlenen_tokenler")?.let { runCatching { JSONArray(it).let { a -> (0 until a.length()).map(a::getString).toSet() } }.getOrNull() } ?: emptySet()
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
        bekleyenler = bekleyenleriOku()
    }

    /** Eski sürümlerde cüzdan cihaz geneline kaydediliyordu: güncellemeden sonra ilk giriş yapan hesaba taşınır. */
    private fun eskiCuzdaniTasi() {
        val kasa = kok.yazi("kasa") ?: return
        if (depo.yazi("kasa") == null) {
            depo.yaziKoy("kasa", kasa)
            for (a in listOf("hesap", "tokenler", "gizlenen_tokenler")) depo.yaziKoy(a, kok.yazi(a))
            depo.mantikKoy("yedeklendi", kok.mantik("yedeklendi", true))
            depo.mantikKoy("tl", kok.mantik("tl", true)); depo.mantikKoy("gizli", kok.mantik("gizli", false))
            depo.sayiKoy("son_hatirlatma", kok.sayi("son_hatirlatma"))
        }
        for (a in listOf("kasa", "hesap", "tokenler", "gizlenen_tokenler")) kok.yaziKoy(a, null)
    }

    val hazirMi get() = ::kok.isInitialized && kullanici != null
    val varMi get() = hesap != null && depo.yazi("kasa") != null

    fun adres(v: Varlik) = adres(v.zincir)
    fun adres(z: Zincir): String = hesap?.let {
        when (z) {
            Zincir.BTC -> it.btc
            Zincir.LTC -> it.ltc
            Zincir.DOGE -> it.doge
            Zincir.SOL -> it.sol
            else -> it.evm
        }
    }.orEmpty()

    // --------------------------- oluştur / aç / sil --------------------------- //
    suspend fun olustur(kelimeler: String, sifre: String, yedekli: Boolean = true) = withContext(Dispatchers.Default) {
        val k = Anahtar.duzenle(kelimeler)
        if (!Anahtar.gecerliMi(k)) throw CuzdanHata("Kurtarma kelimeleri geçersiz. Yazımı ve sırayı kontrol et.")
        val a = Anahtar.turet(k)
        val kasa = Kasa.kilitle(k, sifre, cihaz)
        check(Kasa.ac(kasa, sifre, cihaz) == k)  // kaydetmeden önce geri açılabildiğinden emin ol
        val h = Hesap.anahtarlardan(a)
        depo.yaziKoy("kasa", kasa)
        depo.yaziKoy("hesap", h.json())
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
        val h = hesap
        if (h == null || a.evmAdres != h.evm || a.btcAdres != h.btc) throw CuzdanHata("Cüzdan verisi tutarsız. 12 kelimeyle geri yükle.")
        val yeni = Hesap.anahtarlardan(a)
        if (h.eksik) { depo.yaziKoy("hesap", yeni.json()); hesap = yeni }   // eski cüzdan: yeni ağları etkinleştir
        else if (yeni != h) throw CuzdanHata("Cüzdan verisi tutarsız. 12 kelimeyle geri yükle.")
        a
    }

    /** Eski sürümde oluşturulmuş cüzdanda Solana, Litecoin ve Dogecoin adreslerini üretir. */
    suspend fun aglariEtkinlestir(sifre: String) {
        anahtarlar(sifre)
        runCatching { yenile() }
    }

    suspend fun sifreDegistir(eski: String, yeni: String) = withContext(Dispatchers.Default) {
        val k = kelimeler(eski)
        depo.yaziKoy("kasa", Kasa.kilitle(k, yeni, cihaz))
    }

    fun sil() {
        depo.yaziKoy("kasa", null); depo.yaziKoy("hesap", null); depo.yaziKoy("tokenler", null); depo.yaziKoy("gizlenen_tokenler", null)
        gizlenenler = emptySet(); sonKesif = 0L
        depo.mantikKoy("yedeklendi", true); yedeklendi = true
        hesap = null; ozelTokenler = emptyList(); bakiyeler = emptyMap()
        bekleyenler = emptyList(); depo.yaziKoy("bekleyen", null)
    }

    // ------------------------------- veriler ------------------------------- //
    suspend fun yenile() {
        val h = hesap ?: return
        if (yukleniyor) return
        yukleniyor = true; hata = null
        try {
            if (System.currentTimeMillis() - sonKesif > KESIF_ARALIGI) {
                sonKesif = System.currentTimeMillis()
                runCatching { tokenleriKesfet() }
            }
            coroutineScope {
                val liste = varliklar
                val f = async { runCatching { Fiyatlar.getir(liste) }.getOrNull() }
                val isler = liste.groupBy { it.zincir }.map { (z, l) ->
                    async {
                        runCatching {
                            when (z.tur) {
                                Tur.UTXO -> mapOf(l.first { it.yerel }.id to UtxoKaynak.icin(z).bakiye(adres(z)))
                                Tur.SOLANA -> solBakiyeleri(adres(z), l)
                                Tur.EVM -> Evm.bakiyeler(z, h.evm, l)
                            }
                        }
                    }
                }
                val yeni = HashMap(bakiyeler)
                var hatali = 0
                isler.forEach { it.await().onSuccess { m -> yeni.putAll(m) }.onFailure { hatali++ } }
                if (hesap !== h) return@coroutineScope   // bu arada hesap değişti (çıkış/başka kullanıcı)
                bakiyeler = yeni
                f.await()?.let { fiyatlar = it }
                if (hatali > 0) hata = "Bazı ağlara ulaşılamadı, bakiyeler eksik olabilir."
                runCatching { bekleyenleriDenetle() }
            }
        } finally { yukleniyor = false }
    }

    private suspend fun solBakiyeleri(adres: String, l: List<Varlik>): Map<String, BigInteger> = coroutineScope {
        val sol = async { Solana.bakiye(adres) }
        val tokenler = Solana.tokenHesaplari(adres).groupBy { it.mint }.mapValues { (_, h) -> h.fold(BigInteger.ZERO) { a, t -> a + t.miktar } }
        l.associate { v -> v.id to if (v.yerel) BigInteger.valueOf(sol.await()) else (tokenler[v.sozlesme] ?: BigInteger.ZERO) }
    }

    // --------------------------- token keşfi --------------------------- //
    private const val KESIF_ARALIGI = 10 * 60 * 1000L
    private var sonKesif = 0L

    /**
     * Adreste bulunan tokenleri kendiliğinden listeye ekler:
     *  - Solana: tüm SPL token hesapları (Jupiter'de kayıtlı olanlar; meme coinler dahil)
     *  - EVM: Blockscout'un fiyatını bildiği ERC-20'ler (sahte "airdrop" tokenler elenir)
     */
    suspend fun tokenleriKesfet() = coroutineScope {
        val h0 = hesap
        val h = hesap ?: return@coroutineScope
        val mevcut = (VARSAYILAN_VARLIKLAR + ozelTokenler).map { it.zincir to it.sozlesme?.lowercase() }.toSet()
        fun yeniMi(z: Zincir, s: String) = (z to s.lowercase()) !in mevcut && "${z.name}:${s.lowercase()}" !in gizlenenler

        val sol = async {
            val solAdres = h.sol ?: return@async emptyList()
            val hesaplar = runCatching { Solana.tokenHesaplari(solAdres) }.getOrDefault(emptyList())
                .filter { it.miktar.signum() > 0 && yeniMi(Zincir.SOL, it.mint) }
            if (hesaplar.isEmpty()) return@async emptyList()
            val bilgi = Jupiter.bilgi(hesaplar.map { it.mint })
            hesaplar.distinctBy { it.mint }.mapNotNull { t ->
                val j = bilgi[t.mint] ?: return@mapNotNull null
                Varlik("ozel-sol-${t.mint.lowercase()}", j.ad.ifBlank { j.sembol }.take(40), j.sembol.take(12), Zincir.SOL, t.ondalik, t.mint, null, j.logo, ozel = true)
            }
        }
        val evm = Zincir.entries.filter { it.evm && it.gecmisApi != null }.map { z ->
            async {
                runCatching {
                    val a = JSONArray(Ag.getir("${z.gecmisApi}/api/v2/addresses/${h.evm}/token-balances"))
                    (0 until a.length()).map { a.getJSONObject(it) }.mapNotNull { o ->
                        val t = o.optJSONObject("token") ?: return@mapNotNull null
                        val s = t.optString("address_hash").ifBlank { t.optString("address") }
                        if (t.optString("type") != "ERC-20" || t.isNull("exchange_rate") || !yeniMi(z, s)) return@mapNotNull null
                        if (BigInteger(o.optString("value", "0").ifBlank { "0" }).signum() <= 0) return@mapNotNull null
                        val ondalik = t.optString("decimals").toIntOrNull() ?: return@mapNotNull null
                        Varlik("ozel-${z.name.lowercase()}-${s.lowercase()}", t.optString("name").take(40), t.optString("symbol").take(12), z,
                            ondalik, s, null, t.optString("icon_url").takeIf { it.startsWith("http") }.orEmpty(), ozel = true)
                    }
                }.getOrDefault(emptyList())
            }
        }
        val bulunan = (sol.await() + evm.flatMap { it.await() }).distinctBy { it.id }
        if (bulunan.isNotEmpty() && hesap === h0) {
            ozelTokenler = ozelTokenler + bulunan.filter { b -> ozelTokenler.none { it.id == b.id } }
            tokenleriKaydet()
        }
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
        if (z == Zincir.SOL) {
            if (!Solana.gecerliAdres(s)) throw CuzdanHata("Geçersiz token (mint) adresi.")
        } else if (!z.evm || !Regex("^0x[0-9a-fA-F]{40}$").matches(s)) throw CuzdanHata("Geçersiz sözleşme adresi.")
        if ((VARSAYILAN_VARLIKLAR + ozelTokenler).any { it.zincir == z && it.sozlesme.equals(s, true) }) throw CuzdanHata("Bu token zaten listede.")
        val v = if (z == Zincir.SOL) {
            val (ondalik, _) = Solana.mintBilgisi(s)
            val j = runCatching { Jupiter.bilgi(listOf(s))[s] }.getOrNull()
            Varlik("ozel-sol-${s.lowercase()}", (j?.ad ?: "Token").take(40), (j?.sembol ?: s.take(4)).take(12), z, ondalik, s, null, j?.logo.orEmpty(), ozel = true)
        } else {
            val (sembol, ad, ondalik) = Evm.tokenBilgisi(z, s)
            val logo = Fiyatlar.tokenLogosu(z, s).orEmpty()
            Varlik("ozel-${z.name.lowercase()}-${s.lowercase()}", ad, sembol, z, ondalik, s, null, logo, ozel = true)
        }
        gizlenenler = gizlenenler - "${z.name}:${s.lowercase()}"; gizlenenleriKaydet()
        ozelTokenler = ozelTokenler + v
        tokenleriKaydet()
        return v
    }

    fun tokenSil(v: Varlik) {
        ozelTokenler = ozelTokenler - v; tokenleriKaydet()
        v.sozlesme?.let { gizlenenler = gizlenenler + "${v.zincir.name}:${it.lowercase()}"; gizlenenleriKaydet() }
    }

    private fun gizlenenleriKaydet() = depo.yaziKoy("gizlenen_tokenler", JSONArray(gizlenenler.toList()).toString())

    /** "Token ekle" aramasında bir sonuç. */
    data class Aday(val ad: String, val sembol: String, val zincir: Zincir, val sozlesme: String, val logo: String, val dogrulanmis: Boolean, val piyasa: Double?)

    private val cgCoinOnbellek = java.util.concurrent.ConcurrentHashMap<String, JSONObject>()

    /** Adla token arar: EVM ağları için CoinGecko, Solana için Jupiter (yeni meme coinler dahil). */
    suspend fun tokenAra(q: String): List<Aday> = coroutineScope {
        val sorgu = q.trim()
        if (sorgu.length < 2) return@coroutineScope emptyList()
        val solana = async {
            runCatching { Jupiter.ara(sorgu) }.getOrDefault(emptyList())
                .sortedWith(compareByDescending<Jupiter.Token> { it.dogrulanmis }.thenByDescending { it.piyasa ?: 0.0 })
                .take(10).map { Aday(it.ad, it.sembol, Zincir.SOL, it.mint, it.logo, it.dogrulanmis, it.piyasa) }
        }
        val evm = async {
            runCatching {
                val coins = JSONObject(Ag.getir("https://api.coingecko.com/api/v3/search?query=${java.net.URLEncoder.encode(sorgu, "UTF-8")}"))
                    .getJSONArray("coins").let { a -> (0 until minOf(a.length(), 4)).map { a.getJSONObject(it) } }
                var anaAg: String? = null
                coins.mapIndexed { i, c ->
                    async {
                        runCatching {
                            val id = c.getString("id")
                            val d = cgCoinOnbellek[id] ?: JSONObject(Ag.getir("https://api.coingecko.com/api/v3/coins/$id?localization=false&tickers=false&market_data=false&community_data=false&developer_data=false"))
                                .also { cgCoinOnbellek[id] = it }
                            val pl = d.optJSONObject("platforms") ?: JSONObject()
                            if (i == 0) anaAg = d.optString("asset_platform_id").ifEmpty { null }
                            Fiyatlar.PLATFORM.filterKeys { it.evm }.mapNotNull { (z, p) ->
                                val s = pl.optString(p).takeIf { Regex("^0x[0-9a-fA-F]{40}$").matches(it) } ?: return@mapNotNull null
                                Aday(d.optString("name"), d.optString("symbol").uppercase(), z, s,
                                    d.optJSONObject("image")?.optString("large").orEmpty(), true, null)
                            }
                        }.getOrDefault(emptyList())
                    }
                }.flatMap { it.await() } to anaAg
            }.getOrDefault(emptyList<Aday>() to null)
        }
        val mevcut = (VARSAYILAN_VARLIKLAR + ozelTokenler).map { it.zincir to it.sozlesme?.lowercase() }.toSet()
        val (e, anaAg) = evm.await()
        // Coinin asıl ağı başta: önce o ağdaki sonuç, Solana coiniyse Solana sonuçları önce.
        val sirali = if (anaAg == "solana") solana.await() + e
            else e.sortedByDescending { Fiyatlar.PLATFORM[it.zincir] == anaAg && it.ad == e.firstOrNull()?.ad } + solana.await()
        sirali.filter { (it.zincir to it.sozlesme.lowercase()) !in mevcut }
    }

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
    sealed class Taslak(val varlik: Varlik, val alici: String, val gonderilen: BigInteger, val ucret: BigInteger, val not: String? = null) {
        /** degistirilen: RBF ile yerine geçilen işlem • iptal: para kendi adresimize geri çekiliyor. */
        class Utxo(v: Varlik, alici: String, val plan: Bitcoin.Plan, val degistirilen: String? = null, val iptal: Boolean = false) :
            Taslak(v, alici, BigInteger.valueOf(plan.gonderilen), BigInteger.valueOf(plan.ucret))
        class Evm_(v: Varlik, alici: String, val h: Evm.Hazirlik) : Taslak(v, alici, h.gonderilen, h.tahminiUcret)
        class Sol(v: Varlik, alici: String, val h: Solana.Hazirlik) : Taslak(v, alici, h.gonderilen, h.ucret, h.not)
        val ucretOndalik get() = when (varlik.zincir.tur) { Tur.UTXO -> 8; Tur.SOLANA -> 9; Tur.EVM -> 18 }
    }

    fun adresGecerli(v: Varlik, a: String): Boolean = when (v.zincir.tur) {
        Tur.UTXO -> Bitcoin.gecerliAdres(a, UtxoAgi.icin(v.zincir))
        Tur.SOLANA -> Solana.gecerliAdres(a)
        Tur.EVM -> Regex("^0x[0-9a-fA-F]{40}$").matches(a.trim()) && (a.trim().drop(2).let { it == it.lowercase() || it == it.uppercase() } ||
            runCatching { org.web3j.crypto.Keys.toChecksumAddress(a.trim()) == a.trim() }.getOrDefault(false))
    }

    /** Adres kutusundaki örnek. */
    fun adresOrnegi(z: Zincir) = when (z) {
        Zincir.BTC -> "bc1… / 1… / 3…"
        Zincir.LTC -> "ltc1… / L… / M…"
        Zincir.DOGE -> "D…"
        Zincir.SOL -> "Solana adresi"
        else -> "0x…"
    }

    suspend fun taslak(v: Varlik, alici: String, miktar: BigInteger?, btcHiz: Double = 0.0): Taslak {
        val h = hesap ?: throw CuzdanHata("Cüzdan yok.")
        val a = alici.trim()
        if (!adresGecerli(v, a)) throw CuzdanHata(when (v.zincir.tur) {
            Tur.EVM -> "Geçersiz adres (0x ile başlayan 42 karakter olmalı)."
            else -> "Geçersiz ${v.zincir.ad} adresi."
        })
        if (miktar != null && miktar.signum() <= 0) throw CuzdanHata("Tutar 0'dan büyük olmalı.")
        return when (v.zincir.tur) {
            Tur.UTXO -> {
                val ag = UtxoAgi.icin(v.zincir)
                val kaynak = UtxoKaynak.icin(v.zincir)
                val ben = adres(v)
                val utxo = kaynak.utxolar(ben)
                val oran = if (btcHiz > 0) btcHiz else kaynak.ucretler().normal
                val plan = withContext(Dispatchers.Default) {
                    Bitcoin.planla(utxo, Bitcoin.cikisBetigi(a, ag)!!, miktar?.toLong(), oran, Bitcoin.cikisBetigi(ben, ag)!!, ag)
                }
                Taslak.Utxo(v, a, plan)
            }
            Tur.SOLANA -> Taslak.Sol(v, a, Solana.hazirla(v, adres(v), a, miktar))
            Tur.EVM -> {
                if (a.equals(v.sozlesme, true)) throw CuzdanHata("Token sözleşmesinin kendisine gönderemezsin; paran kaybolur.")
                val yerel = VARSAYILAN_VARLIKLAR.first { it.zincir == v.zincir && it.yerel }
                val b = Evm.bakiyeler(v.zincir, h.evm, listOfNotNull(yerel, v.takeIf { !it.yerel }))
                Taslak.Evm_(v, a, Evm.hazirla(v, h.evm, a, miktar, b[yerel.id] ?: BigInteger.ZERO, b[v.id] ?: BigInteger.ZERO))
            }
        }
    }

    /**
     * Bekleyen giden işlemi daha yüksek ücretle yeniden hazırlar (RBF).
     * Aynı alıcıya aynı tutar gider; ek ücret para üstünden (yetmezse yeni girişlerden) çıkar.
     */
    suspend fun hizlandirTaslak(v: Varlik, txid: String, oran: Double): Taslak.Utxo {
        if (v.zincir.tur != Tur.UTXO || !UtxoAgi.icin(v.zincir).segwit) throw CuzdanHata("Bu ağda işlem hızlandırılamıyor.")
        val ag = UtxoAgi.icin(v.zincir)
        val kaynak = UtxoKaynak.icin(v.zincir)
        val ben = adres(v)
        val eski = kaynak.islem(txid)
        if (eski.onayli) throw CuzdanHata("Bu işlem zaten onaylandı. 🎉")
        if (eski.girisAdresleri.any { it != ben }) throw CuzdanHata("Bu işlemi sen göndermediğin için hızlandıramazsın.")
        val ekler = runCatching { kaynak.utxolar(ben) }.getOrDefault(emptyList())
        val kendi = Bitcoin.cikisBetigi(ben, ag)!!
        val plan = withContext(Dispatchers.Default) { Bitcoin.rbfPlanla(eski, oran, kendi, ekler, ag) }
        val alici = plan.cikislar.firstOrNull { !it.betik.contentEquals(kendi) }?.let { c -> betiktenAdres(c.betik, ag) } ?: ben
        return Taslak.Utxo(v, alici, plan, degistirilen = txid)
    }

    /** Bekleyen giden işlemi iptal eder: aynı girişlerle parayı (ücret hariç) kendi adresimize geri gönderir. */
    suspend fun iptalTaslak(v: Varlik, txid: String, oran: Double): Taslak.Utxo {
        if (v.zincir.tur != Tur.UTXO || !UtxoAgi.icin(v.zincir).segwit) throw CuzdanHata("Bu ağda işlem geri çekilemiyor.")
        val ag = UtxoAgi.icin(v.zincir)
        val kaynak = UtxoKaynak.icin(v.zincir)
        val ben = adres(v)
        val eski = kaynak.islem(txid)
        if (eski.onayli) throw CuzdanHata("Bu işlem zaten onaylandı; artık geri çekilemez.")
        if (eski.girisAdresleri.any { it != ben }) throw CuzdanHata("Bu işlemi sen göndermediğin için geri çekemezsin.")
        val ekler = runCatching { kaynak.utxolar(ben) }.getOrDefault(emptyList())
        val plan = withContext(Dispatchers.Default) { Bitcoin.iptalPlanla(eski, oran, Bitcoin.cikisBetigi(ben, ag)!!, ekler, ag) }
        return Taslak.Utxo(v, ben, plan, degistirilen = txid, iptal = true)
    }

    // ------------------------------ bekleyen işlemler ------------------------------ //
    /** Bu cihazdan (ya da ağda görülen) henüz onaylanmamış giden BTC/LTC işlemi. */
    data class Bekleyen(
        val zincir: Zincir, val txid: String, val miktar: Long, val ucret: Long, val alici: String, val zaman: Long,
        /** "gonder" • "hizlandir" • "iptal" */
        val tur: String = "gonder",
    ) {
        val varlik: Varlik get() = VARSAYILAN_VARLIKLAR.first { it.zincir == zincir && it.yerel }
        fun json(): JSONObject = JSONObject().put("z", zincir.name).put("tx", txid).put("m", miktar).put("u", ucret)
            .put("a", alici).put("t", zaman).put("tur", tur)
        companion object {
            fun oku(o: JSONObject) = Bekleyen(Zincir.valueOf(o.getString("z")), o.getString("tx"), o.getLong("m"), o.optLong("u"),
                o.optString("a"), o.optLong("t"), o.optString("tur", "gonder"))
        }
    }

    var bekleyenler by mutableStateOf<List<Bekleyen>>(emptyList()); private set

    private fun bekleyenleriOku(): List<Bekleyen> = depo.yazi("bekleyen")?.let { s ->
        runCatching { JSONArray(s).let { a -> (0 until a.length()).map { Bekleyen.oku(a.getJSONObject(it)) } } }.getOrNull()
    } ?: emptyList()

    private fun bekleyenleriKaydet(l: List<Bekleyen>) {
        bekleyenler = l.sortedByDescending { it.zaman }
        depo.yaziKoy("bekleyen", JSONArray().also { a -> bekleyenler.forEach { a.put(it.json()) } }.toString())
    }

    fun bekleyen(txid: String) = bekleyenler.firstOrNull { it.txid == txid }

    /** Bekleyenlerin durumunu ağdan kontrol eder; onaylanan/düşenleri çıkarır, ağda görülen yenileri ekler. */
    suspend fun bekleyenleriDenetle() {
        val h = hesap ?: return
        val l = bekleyenler.toMutableList()
        val simdi = System.currentTimeMillis() / 1000
        for (b in bekleyenler) {
            val d = try { UtxoKaynak.icin(b.zincir).durum(b.txid) } catch (e: Exception) { continue }
            // Ağda yoksa: yeni yayınlanmış olabilir, 15 dk bekle; sonra değiştirilmiş/düşmüş say
            if (d == true || (d == null && simdi - b.zaman > 15 * 60)) l.removeAll { it.txid == b.txid }
        }
        for (z in listOf(Zincir.BTC, Zincir.LTC)) {
            val a = adres(z)
            if (a.isEmpty()) continue
            val gecmis = try { UtxoKaynak.icin(z).gecmis(a) } catch (e: Exception) { continue }
            gecmis.filter { it.hizlandirilabilir && l.none { b -> b.txid == it.hash } }.forEach {
                l += Bekleyen(z, it.hash, -it.miktar.toLong(), 0, it.karsi.ifBlank { a }, if (it.zaman > 0) it.zaman else simdi,
                    if (it.karsi == a || it.karsi.isBlank()) "iptal" else "gonder")
            }
        }
        if (hesap === h) bekleyenleriKaydet(l)
    }

    /** Hızlandırma ekranı için eski işlemin ücret bilgisi. */
    suspend fun bekleyenIslem(v: Varlik, txid: String): Bitcoin.HamIslem = UtxoKaynak.icin(v.zincir).islem(txid)

    private fun betiktenAdres(b: ByteArray, ag: UtxoAgi): String = when {
        ag.hrp != null && b.size >= 4 && (b[0].toInt() == 0 || b[0].toInt() in 0x51..0x60) && b[1].toInt() == b.size - 2 ->
            Bech32.segwitKodla(ag.hrp, if (b[0].toInt() == 0) 0 else b[0] - 0x50, b.copyOfRange(2, b.size))
        b.size == 25 && b[0] == 0x76.toByte() -> Base58.kontrolluKodla(byteArrayOf(ag.p2pkh.toByte()) + b.copyOfRange(3, 23))
        b.size == 23 && b[0] == 0xA9.toByte() -> Base58.kontrolluKodla(byteArrayOf(ag.p2sh.first().toByte()) + b.copyOfRange(2, 22))
        else -> "?"
    }

    /** Şifreyle imzalar ve ağa yollar. İşlem kimliğini (hash) döner. */
    suspend fun gonder(t: Taslak, sifre: String): String {
        val a = anahtarlar(sifre)
        val hash = when (t) {
            is Taslak.Utxo -> {
                val z = t.varlik.zincir
                val tx = withContext(Dispatchers.Default) { Bitcoin.islemOlustur(a.utxo(z), t.plan.girisler, t.plan.cikislar, UtxoAgi.icin(z)) }
                val h = try { UtxoKaynak.icin(z).yayinla(tx.hex).ifBlank { tx.txid } }
                catch (e: CuzdanHata) { throw CuzdanHata(yayinHatasi(e.message.orEmpty())) }
                if (UtxoAgi.icin(z).segwit) {
                    val tur = if (t.iptal) "iptal" else if (t.degistirilen != null) "hizlandir" else "gonder"
                    bekleyenleriKaydet(bekleyenler.filterNot { it.txid == t.degistirilen || it.txid == h } +
                        Bekleyen(z, h, t.plan.gonderilen, t.plan.ucret, t.alici, System.currentTimeMillis() / 1000, tur))
                }
                h
            }
            is Taslak.Evm_ -> Evm.yayinla(t.varlik.zincir, withContext(Dispatchers.Default) { Evm.imzala(t.h, a.evm) })
            is Taslak.Sol -> Solana.gonder(t.h, a.sol)
        }
        runCatching { yenile() }
        return hash
    }

    /** Düğümden gelen ham hata metnini anlaşılır hale getirir. */
    private fun yayinHatasi(m: String): String {
        val k = m.lowercase()
        return when {
            "min relay fee not met" in k || "mempool min fee not met" in k -> "Ağ bu kadar düşük ücreti şu an kabul etmiyor. Biraz daha yüksek bir ücret seç."
            "insufficient fee" in k && "replacement" in k -> "Yeni ücret, eski işlemi değiştirmeye yetmiyor. Daha yüksek bir hız seç."
            "txn-mempool-conflict" in k || "bad-txns-inputs-missingorspent" in k -> "İşlem zaten onaylanmış ya da değiştirilmiş olabilir. Geçmişi yenile."
            "too many potential replacements" in k -> "Bu işleme bağlı çok fazla bekleyen işlem var; hızlandırılamıyor."
            else -> m
        }
    }

    /** İşlem geçmişi (null: bu ağda geçmiş okunamıyor → gezginde aç). */
    suspend fun gecmis(v: Varlik): List<Islem>? = when (v.zincir.tur) {
        Tur.UTXO -> UtxoKaynak.icin(v.zincir).gecmis(adres(v))
        Tur.SOLANA -> Solana.gecmis(v, adres(v))
        Tur.EVM -> Evm.gecmis(v, adres(v))
    }
}
