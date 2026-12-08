package com.dedokistan.app.cuzdan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.web3j.abi.FunctionEncoder
import org.web3j.abi.datatypes.DynamicBytes
import org.web3j.abi.datatypes.Function
import org.web3j.crypto.Credentials
import org.web3j.crypto.ECKeyPair
import org.web3j.crypto.RawTransaction
import org.web3j.crypto.TransactionEncoder
import java.io.IOException
import java.math.BigDecimal
import java.math.BigInteger
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Blokzincirle doğrudan konuşan ağ katmanı. Cüzdan, Dedokistan sunucusunu KULLANMAZ:
 * bakiyeler ve işlemler doğrudan herkese açık düğümlerden (RPC) okunur/gönderilir.
 */
object Ag {
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()
    private val JSON_T = "application/json".toMediaType()
    private val TEXT_T = "text/plain".toMediaType()

    suspend fun getir(url: String): String = withContext(Dispatchers.IO) {
        val r = Request.Builder().url(url).header("Accept", "application/json").header("User-Agent", "Dedokistan-Cuzdan").build()
        try {
            http.newCall(r).execute().use {
                val g = it.body?.string().orEmpty()
                if (!it.isSuccessful) throw CuzdanHata("Sunucu hatası (${it.code}): ${g.take(120)}")
                g
            }
        } catch (e: IOException) { throw CuzdanHata("Ağa bağlanılamadı. İnternetini kontrol et. 🌐") }
    }

    suspend fun gonder(url: String, govde: String, json: Boolean = true): String = withContext(Dispatchers.IO) {
        val r = Request.Builder().url(url).header("User-Agent", "Dedokistan-Cuzdan")
            .post(govde.toRequestBody(if (json) JSON_T else TEXT_T)).build()
        try {
            http.newCall(r).execute().use {
                val g = it.body?.string().orEmpty()
                if (!it.isSuccessful) throw CuzdanHata(g.take(300).ifBlank { "Sunucu hatası (${it.code})" })
                g
            }
        } catch (e: IOException) { throw CuzdanHata("Ağa bağlanılamadı. İnternetini kontrol et. 🌐") }
    }
}

// ================================ EVM ================================ //
object Evm {
    private val IKI = BigInteger.valueOf(2)

    private fun hexSayi(s: String?): BigInteger =
        if (s.isNullOrBlank() || s == "0x") BigInteger.ZERO else BigInteger(s.removePrefix("0x"), 16)
    private fun hx(b: BigInteger) = "0x" + b.toString(16)

    /** Tek RPC çağrısı; ilk düğüm cevap vermezse sıradakini dener. */
    suspend fun rpc(z: Zincir, yontem: String, vararg param: Any?): Any? {
        var son: Exception? = null
        for (url in z.rpc) {
            try {
                val g = JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", yontem).put("params", JSONArray(param.toList()))
                val o = JSONObject(Ag.gonder(url, g.toString()))
                o.optJSONObject("error")?.let { throw RpcHata(it.optString("message")) }
                return if (o.isNull("result")) null else o.get("result")
            } catch (e: RpcHata) { throw e } catch (e: Exception) { son = e }
        }
        throw CuzdanHata("${z.ad} ağına ulaşılamadı. ${son?.message ?: ""}".trim())
    }

    /** Toplu RPC (bakiyeler için). */
    suspend fun toplu(z: Zincir, cagrilar: List<Pair<String, JSONArray>>): List<Any?> {
        // Boş toplu istek geçersizdir (düğüm dizi yerine hata nesnesi döner)
        if (cagrilar.isEmpty()) return emptyList()
        var son: Exception? = null
        for (url in z.rpc) {
            try {
                val arr = JSONArray()
                cagrilar.forEachIndexed { i, (m, p) -> arr.put(JSONObject().put("jsonrpc", "2.0").put("id", i).put("method", m).put("params", p)) }
                val cevap = JSONArray(Ag.gonder(url, arr.toString()))
                val sonuc = arrayOfNulls<Any?>(cagrilar.size)
                for (i in 0 until cevap.length()) {
                    val o = cevap.getJSONObject(i)
                    val id = o.optInt("id", -1)
                    if (id in sonuc.indices && !o.has("error") && !o.isNull("result")) sonuc[id] = o.get("result")
                }
                return sonuc.toList()
            } catch (e: Exception) { son = e }
        }
        throw CuzdanHata("${z.ad} ağına ulaşılamadı. ${son?.message ?: ""}".trim())
    }

    class RpcHata(m: String) : Exception(m)

    private fun adresParam(a: String) = a.lowercase().removePrefix("0x").padStart(64, '0')

    fun balanceOfVerisi(adres: String) = "0x70a08231" + adresParam(adres)
    fun transferVerisi(alici: String, miktar: BigInteger) = "0xa9059cbb" + adresParam(alici) + miktar.toString(16).padStart(64, '0')

    suspend fun bakiyeler(z: Zincir, adres: String, varliklar: List<Varlik>): Map<String, BigInteger> {
        val cagri = varliklar.map { v ->
            if (v.yerel) "eth_getBalance" to JSONArray(listOf(adres, "latest"))
            else "eth_call" to JSONArray(listOf(JSONObject().put("to", v.sozlesme).put("data", balanceOfVerisi(adres)), "latest"))
        }
        val r = toplu(z, cagri)
        return varliklar.indices.mapNotNull { i -> (r[i] as? String)?.let { varliklar[i].id to hexSayi(it) } }.toMap()
    }

    /** Sözleşme adresinden token bilgisi (sembol, ad, ondalık). */
    suspend fun tokenBilgisi(z: Zincir, sozlesme: String): Triple<String, String, Int> {
        fun cagri(sec: String) = "eth_call" to JSONArray(listOf(JSONObject().put("to", sozlesme).put("data", sec), "latest"))
        val r = toplu(z, listOf(cagri("0x95d89b41"), cagri("0x06fdde03"), cagri("0x313ce567")))
        val ondalik = (r[2] as? String)?.let { hexSayi(it).toInt() } ?: throw CuzdanHata("Bu adreste ${z.ad} ağında bir token bulunamadı.")
        fun metin(h: Any?): String {
            val b = (h as? String)?.let { runCatching { hex(it) }.getOrNull() } ?: return ""
            if (b.size >= 96) {
                val n = BigInteger(1, b.copyOfRange(32, 64)).toInt().coerceIn(0, b.size - 64)
                return String(b, 64, n, Charsets.UTF_8).trim()
            }
            return String(b, Charsets.UTF_8).trim { it <= ' ' || it == '\u0000' }  // bytes32 dönen eski tokenler
        }
        val sembol = metin(r[0]).ifBlank { "TOKEN" }
        return Triple(sembol.take(12), metin(r[1]).ifBlank { sembol }.take(40), ondalik)
    }

    class Hazirlik(
        val raw: RawTransaction,
        val zincir: Zincir,
        val gonderilen: BigInteger,      // alıcıya gidecek miktar (token ise token birimi)
        val tahminiUcret: BigInteger,    // wei
        val azamiUcret: BigInteger,      // wei (bakiyeden ayrılan)
    )

    /**
     * Gönderim işlemini hazırlar (imzalamadan). miktar == null ise MAX.
     */
    suspend fun hazirla(v: Varlik, gonderen: String, alici: String, miktar: BigInteger?, yerelBakiye: BigInteger, tokenBakiye: BigInteger): Hazirlik {
        val z = v.zincir
        val nonce = hexSayi(rpc(z, "eth_getTransactionCount", gonderen, "pending") as String)
        val blok = rpc(z, "eth_getBlockByNumber", "latest", false) as JSONObject
        val taban = hexSayi(blok.optString("baseFeePerGas", "0x0").ifBlank { "0x0" })
        val gasFiyati = hexSayi(rpc(z, "eth_gasPrice") as String)
        val eip1559 = taban.signum() > 0

        val tip: BigInteger; val azamiFiyat: BigInteger; val tahminiFiyat: BigInteger
        if (eip1559) {
            val onerilen = try { hexSayi(rpc(z, "eth_maxPriorityFeePerGas") as String) } catch (e: Exception) { (gasFiyati - taban).max(BigInteger.ZERO) }
            tip = onerilen
            azamiFiyat = taban.multiply(IKI) + tip
            tahminiFiyat = taban + tip
        } else {
            tip = BigInteger.ZERO; azamiFiyat = gasFiyati; tahminiFiyat = gasFiyati
        }

        val tokenMiktari: BigInteger
        val gas: BigInteger
        if (v.yerel) {
            tokenMiktari = BigInteger.ZERO
            val tahmin = try {
                hexSayi(rpc(z, "eth_estimateGas", JSONObject().put("from", gonderen).put("to", alici).put("value", "0x0")) as String)
            } catch (e: RpcHata) { BigInteger.valueOf(21_000) }
            gas = if (tahmin <= BigInteger.valueOf(21_000)) BigInteger.valueOf(21_000) else tahmin * BigInteger.valueOf(13) / BigInteger.TEN
        } else {
            tokenMiktari = miktar ?: tokenBakiye
            if (tokenMiktari.signum() <= 0) throw CuzdanHata("Gönderilecek ${v.sembol} yok.")
            if (tokenMiktari > tokenBakiye) throw CuzdanHata("Yetersiz ${v.sembol} bakiyesi.")
            val tahmin = try {
                hexSayi(rpc(z, "eth_estimateGas", JSONObject().put("from", gonderen).put("to", v.sozlesme).put("data", transferVerisi(alici, tokenMiktari))) as String)
            } catch (e: RpcHata) { throw CuzdanHata("İşlem ağda başarısız olacak gibi görünüyor: ${e.message}") }
            gas = tahmin * BigInteger.valueOf(125) / BigInteger.valueOf(100)
        }

        fun olustur(deger: BigInteger): RawTransaction {
            val to = if (v.yerel) alici else v.sozlesme!!
            val data = if (v.yerel) "" else transferVerisi(alici, tokenMiktari)
            return if (eip1559) RawTransaction.createTransaction(z.chainId, nonce, gas, to, deger, data, tip, azamiFiyat)
            else RawTransaction.createTransaction(nonce, gasFiyati, gas, to, deger, data)
        }

        // Base gibi OP-Stack ağlarında ayrıca küçük bir "L1 veri ücreti" var
        var l1 = BigInteger.ZERO
        if (z.opStack) {
            l1 = try {
                val veri = TransactionEncoder.encode(olustur(BigInteger.ZERO))
                val cagri = FunctionEncoder.encode(Function("getL1Fee", listOf(DynamicBytes(veri + ByteArray(68))), emptyList()))
                hexSayi(rpc(z, "eth_call", JSONObject().put("to", "0x420000000000000000000000000000000000000F").put("data", cagri), "latest") as String) * BigInteger.valueOf(3) / IKI
            } catch (e: Exception) { BigInteger.valueOf(20_000_000_000L) }  // 0.00000002 ETH yedek pay
        }

        val tahminiUcret = gas * tahminiFiyat + l1
        val azamiUcret = gas * azamiFiyat + l1
        val deger = if (v.yerel) (miktar ?: (yerelBakiye - azamiUcret)) else BigInteger.ZERO
        if (v.yerel && deger.signum() <= 0) throw CuzdanHata("Bakiye, ağ ücretini karşılamıyor.")
        if (v.yerel && deger + azamiUcret > yerelBakiye) throw CuzdanHata("Yetersiz bakiye (ağ ücreti dahil).")
        if (!v.yerel && azamiUcret > yerelBakiye) throw CuzdanHata("Ağ ücreti için yeterli ${v.ucretSembol} yok. ${z.ad} ağında biraz ${v.ucretSembol} olmalı.")

        return Hazirlik(olustur(deger), z, if (v.yerel) deger else tokenMiktari, tahminiUcret, azamiUcret)
    }

    fun imzala(h: Hazirlik, k: ECKeyPair): String {
        val c = Credentials.create(k)
        val b = if (h.raw.type.isEip1559) TransactionEncoder.signMessage(h.raw, c) else TransactionEncoder.signMessage(h.raw, h.zincir.chainId, c)
        return "0x" + hex(b)
    }

    suspend fun yayinla(z: Zincir, imzali: String): String = try {
        rpc(z, "eth_sendRawTransaction", imzali) as String
    } catch (e: RpcHata) {
        val m = e.message.orEmpty()
        throw CuzdanHata(when {
            "insufficient funds" in m -> "Yetersiz bakiye (ağ ücreti dahil)."
            "nonce too low" in m || "already known" in m -> "Bu işlem zaten gönderilmiş."
            "underpriced" in m -> "Ağ ücreti düşük kaldı, birazdan tekrar dene."
            else -> "Ağ işlemi reddetti: $m"
        })
    }

    /** Blockscout geçmişi (yoksa null → gezgin bağlantısı gösterilir). */
    suspend fun gecmis(v: Varlik, adres: String): List<Islem>? {
        val api = v.zincir.gecmisApi ?: return null
        val ben = adres.lowercase()
        return try {
            if (v.yerel) {
                val o = JSONObject(Ag.getir("$api/api/v2/addresses/$adres/transactions"))
                val arr = o.getJSONArray("items")
                (0 until arr.length()).map { arr.getJSONObject(it) }.mapNotNull { t ->
                    val deger = BigInteger(t.optString("value", "0").ifBlank { "0" })
                    val kimden = t.optJSONObject("from")?.optString("hash").orEmpty()
                    val kime = t.optJSONObject("to")?.optString("hash").orEmpty()
                    val giden = kimden.lowercase() == ben
                    if (deger.signum() == 0 && !giden) return@mapNotNull null
                    Islem(
                        t.optString("hash"), if (giden) deger.negate() else deger, if (giden) kime else kimden,
                        zaman(t.optString("timestamp")), t.optString("status") != "error",
                        t.optString("status") == "ok" || t.optString("status") == "error",
                    )
                }
            } else {
                val o = JSONObject(Ag.getir("$api/api/v2/addresses/$adres/token-transfers?type=ERC-20&token=${v.sozlesme}"))
                val arr = o.getJSONArray("items")
                (0 until arr.length()).map { arr.getJSONObject(it) }.map { t ->
                    val deger = BigInteger(t.optJSONObject("total")?.optString("value", "0")?.ifBlank { "0" } ?: "0")
                    val kimden = t.optJSONObject("from")?.optString("hash").orEmpty()
                    val kime = t.optJSONObject("to")?.optString("hash").orEmpty()
                    val giden = kimden.lowercase() == ben
                    Islem(
                        t.optString("transaction_hash").ifBlank { t.optString("tx_hash") },
                        if (giden) deger.negate() else deger, if (giden) kime else kimden,
                        zaman(t.optString("timestamp")), true, true,
                    )
                }
            }
        } catch (e: Exception) { null }
    }

    private fun zaman(s: String): Long = runCatching { Instant.parse(s).epochSecond }.getOrDefault(0L)
}

/** Geçmişteki bir işlem. miktar < 0 ise gönderilen. */
data class Islem(
    val hash: String, val miktar: BigInteger, val karsi: String, val zaman: Long, val basarili: Boolean, val onayli: Boolean,
    /** Bekleyen, tüm girişleri bize ait giden BTC/LTC işlemi → ücreti artırılabilir (RBF). */
    val hizlandirilabilir: Boolean = false,
)

// ============================ UTXO ağları (BTC/LTC/DOGE) ============================ //
interface UtxoKaynak {
    /** Birim/vbyte oranlar; BTC'de ondalıklı olabilir (en düşük 0,1 sat/vB). */
    data class Ucretler(val enDusuk: Double, val yavas: Double, val normal: Double, val hizli: Double)
    suspend fun bakiye(adres: String): BigInteger
    suspend fun utxolar(adres: String): List<Bitcoin.Utxo>
    /** Birim/vbyte ücret oranları. */
    suspend fun ucretler(): Ucretler
    suspend fun yayinla(txHex: String): String
    suspend fun gecmis(adres: String): List<Islem>
    /** Hızlandırma (RBF) için işlemin girişleri/çıktıları. */
    suspend fun islem(txid: String): Bitcoin.HamIslem = throw CuzdanHata("Bu ağda işlem hızlandırılamıyor.")
    /** true: onaylı • false: bekliyor • null: ağda yok (değiştirildi ya da düştü). */
    suspend fun durum(txid: String): Boolean? = throw CuzdanHata("Desteklenmiyor.")

    companion object {
        fun icin(z: Zincir): UtxoKaynak = when (z) {
            Zincir.LTC -> LtcAg
            Zincir.DOGE -> DogeAg
            else -> BtcAg
        }
    }
}

/** mempool.space tarzı (Esplora) API: Bitcoin ve Litecoin. */
open class EsploraAg(
    private val apiler: List<String>, private val adi: String, private val ucretApi: String, private val yedekUcret: String?,
    /** Ağın kabul ettiği en düşük oran (birim/vB). */
    private val tabanOran: Double = 1.0,
) : UtxoKaynak {
    private suspend fun <T> dene(f: suspend (String) -> T): T {
        var son: Exception? = null
        for (a in apiler) try { return f(a) } catch (e: Exception) { son = e }
        throw (son as? CuzdanHata) ?: CuzdanHata("$adi ağına ulaşılamadı.")
    }

    override suspend fun bakiye(adres: String): BigInteger = dene { api ->
        val o = JSONObject(Ag.getir("$api/address/$adres"))
        fun t(k: String) = o.getJSONObject(k).let { it.getLong("funded_txo_sum") - it.getLong("spent_txo_sum") }
        BigInteger.valueOf(t("chain_stats") + t("mempool_stats"))
    }

    override suspend fun utxolar(adres: String): List<Bitcoin.Utxo> = dene { api ->
        val a = JSONArray(Ag.getir("$api/address/$adres/utxo"))
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            Bitcoin.Utxo(it.getString("txid"), it.getInt("vout"), it.getLong("value"), it.optJSONObject("status")?.optBoolean("confirmed", true) ?: true)
        }
    }

    override suspend fun ucretler(): UtxoKaynak.Ucretler = try {
        ucretCoz(Ag.getir(ucretApi))
    } catch (e: Exception) {
        val y = yedekUcret ?: throw e
        val o = JSONObject(Ag.getir(y))
        fun f(k: String) = o.optDouble(k, 2.0).coerceAtLeast(tabanOran)
        UtxoKaynak.Ucretler(tabanOran, f("6"), f("3"), f("1"))
    }

    /** mempool.space /fees/precise ya da /fees/recommended yanıtı. */
    fun ucretCoz(json: String): UtxoKaynak.Ucretler {
        val o = JSONObject(json)
        fun f(k: String, v: Double) = (kotlin.math.round(o.optDouble(k, v) * 1000) / 1000).coerceAtLeast(tabanOran)
        val hizli = f("fastestFee", 3.0)
        val normal = f("halfHourFee", 2.0).coerceAtMost(hizli)
        val yavas = f("hourFee", 1.0).coerceAtMost(normal)
        val enDusuk = f("minimumFee", tabanOran).coerceAtMost(yavas)
        return UtxoKaynak.Ucretler(enDusuk, yavas, normal, hizli)
    }

    override suspend fun durum(txid: String): Boolean? = dene { api ->
        try { JSONObject(Ag.getir("$api/tx/$txid/status")).optBoolean("confirmed") }
        catch (e: CuzdanHata) { if (e.message.orEmpty().contains("(404)") || e.message.orEmpty().contains("(400)")) null else throw e }
    }

    override suspend fun islem(txid: String): Bitcoin.HamIslem = dene { api ->
        val t = JSONObject(Ag.getir("$api/tx/$txid"))
        val vin = t.getJSONArray("vin"); val vout = t.getJSONArray("vout")
        val girisler = (0 until vin.length()).map { vin.getJSONObject(it) }
        val p = girisler.map { it.optJSONObject("prevout") ?: throw CuzdanHata("İşlemin girişleri okunamadı.") }
        Bitcoin.HamIslem(
            t.getString("txid"),
            girisler.mapIndexed { i, g -> Bitcoin.Utxo(g.getString("txid"), g.getInt("vout"), p[i].getLong("value"), false) },
            p.map { it.optString("scriptpubkey_address") },
            (0 until vout.length()).map { vout.getJSONObject(it) }.map { Bitcoin.Cikis(hex(it.getString("scriptpubkey")), it.getLong("value")) },
            t.getLong("fee"), (t.getInt("weight") + 3) / 4,
            t.optJSONObject("status")?.optBoolean("confirmed") ?: false,
        )
    }

    override suspend fun yayinla(txHex: String): String = dene { api -> Ag.gonder("$api/tx", txHex, json = false).trim() }

    override suspend fun gecmis(adres: String): List<Islem> = dene { api ->
        val a = JSONArray(Ag.getir("$api/address/$adres/txs"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { t ->
            var gelen = 0L; var giden = 0L; var karsi = ""; var hepsiBizim = true
            val vin = t.getJSONArray("vin"); val vout = t.getJSONArray("vout")
            for (i in 0 until vin.length()) vin.getJSONObject(i).optJSONObject("prevout").let {
                if (it == null) { hepsiBizim = false; return@let }
                if (it.optString("scriptpubkey_address") == adres) giden += it.optLong("value")
                else { hepsiBizim = false; if (karsi.isEmpty()) karsi = it.optString("scriptpubkey_address") }
            }
            var disari = ""
            for (i in 0 until vout.length()) vout.getJSONObject(i).let {
                if (it.optString("scriptpubkey_address") == adres) gelen += it.optLong("value")
                else if (disari.isEmpty()) disari = it.optString("scriptpubkey_address")
            }
            val net = gelen - giden
            val st = t.getJSONObject("status")
            val onayli = st.optBoolean("confirmed")
            Islem(t.getString("txid"), BigInteger.valueOf(net), if (net < 0) disari else karsi,
                st.optLong("block_time", System.currentTimeMillis() / 1000), true, onayli,
                hizlandirilabilir = !onayli && net < 0 && hepsiBizim && vin.length() > 0)
        }
    }
}

object BtcAg : EsploraAg(listOf("https://mempool.space/api", "https://blockstream.info/api"), "Bitcoin",
    "https://mempool.space/api/v1/fees/precise", "https://blockstream.info/api/fee-estimates", Bitcoin.EN_DUSUK_ORAN)

object LtcAg : EsploraAg(listOf("https://litecoinspace.org/api"), "Litecoin",
    "https://litecoinspace.org/api/v1/fees/recommended", null)

/** Dogecoin: BlockCypher (anahtarsız; saatlik istek sınırı olduğu için bakiye kısa süre önbelleklenir). */
object DogeAg : UtxoKaynak {
    private const val API = "https://api.blockcypher.com/v1/doge/main"
    private var onbellek: Triple<String, Long, BigInteger>? = null

    override suspend fun bakiye(adres: String): BigInteger {
        onbellek?.let { (a, t, b) -> if (a == adres && System.currentTimeMillis() - t < 180_000) return b }
        val b = BigInteger.valueOf(JSONObject(Ag.getir("$API/addrs/$adres/balance")).getLong("final_balance"))
        onbellek = Triple(adres, System.currentTimeMillis(), b)
        return b
    }

    override suspend fun utxolar(adres: String): List<Bitcoin.Utxo> {
        val o = JSONObject(Ag.getir("$API/addrs/$adres?unspentOnly=true&includeScript=false&limit=2000"))
        val l = mutableListOf<Bitcoin.Utxo>()
        for (k in listOf("txrefs", "unconfirmed_txrefs")) o.optJSONArray(k)?.let { a ->
            for (i in 0 until a.length()) a.getJSONObject(i).let {
                if (it.optInt("tx_output_n", -1) >= 0 && !it.optBoolean("spent", false))
                    l += Bitcoin.Utxo(it.getString("tx_hash"), it.getInt("tx_output_n"), it.getLong("value"))
            }
        }
        return l.distinctBy { it.txid to it.vout }
    }

    /** BlockCypher tahminleri çok yüksek olabiliyor; 0,01–0,05 DOGE/kB aralığında tutulur. */
    override suspend fun ucretler(): UtxoKaynak.Ucretler {
        val kb = runCatching { JSONObject(Ag.getir(API)).getLong("low_fee_per_kb") }.getOrDefault(1_000_000L).coerceIn(1_000_000L, 5_000_000L)
        val b = ((kb + 999) / 1000).toDouble()
        return UtxoKaynak.Ucretler(b, b, b, b * 2)
    }

    override suspend fun yayinla(txHex: String): String {
        val o = JSONObject(Ag.gonder("$API/txs/push", JSONObject().put("tx", txHex).toString()))
        onbellek = null
        return o.optJSONObject("tx")?.optString("hash").orEmpty()
    }

    override suspend fun gecmis(adres: String): List<Islem> {
        val o = JSONObject(Ag.getir("$API/addrs/$adres?limit=50"))
        class T(var net: Long = 0, var zaman: Long = 0, var onayli: Boolean = false)
        val islemler = LinkedHashMap<String, T>()
        for (k in listOf("unconfirmed_txrefs", "txrefs")) o.optJSONArray(k)?.let { a ->
            for (i in 0 until a.length()) a.getJSONObject(i).let {
                val t = islemler.getOrPut(it.getString("tx_hash")) { T() }
                val v = it.getLong("value")
                if (it.optInt("tx_input_n", -1) >= 0) t.net -= v else t.net += v
                val z = it.optString("confirmed").ifBlank { it.optString("received") }
                t.zaman = runCatching { Instant.parse(z).epochSecond }.getOrDefault(System.currentTimeMillis() / 1000)
                t.onayli = it.optInt("confirmations", 0) > 0
            }
        }
        return islemler.map { (h, t) -> Islem(h, BigInteger.valueOf(t.net), "", t.zaman, true, t.onayli) }
    }
}

// ================================ Fiyatlar ================================ //
data class Fiyat(val usd: Double, val tl: Double, val degisim: Double?)

object Fiyatlar {
    val PLATFORM = mapOf(
        Zincir.ETH to "ethereum", Zincir.BSC to "binance-smart-chain", Zincir.POLYGON to "polygon-pos",
        Zincir.BASE to "base", Zincir.ARBITRUM to "arbitrum-one", Zincir.OPTIMISM to "optimistic-ethereum",
        Zincir.AVAX to "avalanche", Zincir.SOL to "solana",
    )

    private fun fiyat(o: JSONObject) = Fiyat(o.optDouble("usd", 0.0), o.optDouble("try", 0.0),
        o.optDouble("usd_24h_change").takeIf { !it.isNaN() })

    /** CoinGecko'da kayıtlıysa tokenin resmi logosu. */
    suspend fun tokenLogosu(z: Zincir, sozlesme: String): String? = runCatching {
        if (z == Zincir.SOL) return Jupiter.bilgi(listOf(sozlesme))[sozlesme]?.logo
        val p = PLATFORM[z] ?: return null
        JSONObject(Ag.getir("https://api.coingecko.com/api/v3/coins/$p/contract/${sozlesme.lowercase()}"))
            .getJSONObject("image").getString("large").substringBefore('?')
            .replace("coin-images.coingecko.com", "assets.coingecko.com")
    }.getOrNull()

    @Volatile private var sonKur: Double? = null

    /** Varlık kimliği → fiyat. */
    suspend fun getir(varliklar: List<Varlik>): Map<String, Fiyat> {
        val sonuc = HashMap<String, Fiyat>()
        val idler = varliklar.mapNotNull { it.cgId }.distinct()
        if (idler.isNotEmpty()) {
            runCatching {
                val o = JSONObject(Ag.getir("https://api.coingecko.com/api/v3/simple/price?ids=${idler.joinToString(",")}&vs_currencies=usd,try&include_24hr_change=true"))
                for (v in varliklar) v.cgId?.let { id -> o.optJSONObject(id)?.let { sonuc[v.id] = fiyat(it) } }
            }.onFailure { if (varliklar.none { it.zincir == Zincir.SOL }) throw it }
        }
        // Solana tokenleri (meme coinler dahil): Jupiter fiyatı; TL için USD/TRY oranı.
        // CoinGecko yanıt vermezse SOL ve Solana stabilleri de Jupiter'den gelir.
        val solTokenler = varliklar.filter { it.zincir == Zincir.SOL && it.id !in sonuc && (it.sozlesme != null || it.yerel) }
        if (solTokenler.isNotEmpty()) runCatching {
            val usdTry = sonuc.values.firstOrNull { it.usd > 0 && it.tl > 0 }?.let { it.tl / it.usd }
                ?: runCatching { JSONObject(Ag.getir("https://api.coingecko.com/api/v3/simple/price?ids=tether&vs_currencies=usd,try")).getJSONObject("tether").let { it.getDouble("try") / it.getDouble("usd") } }.getOrNull()
                ?: runCatching { JSONObject(Ag.getir("https://open.er-api.com/v6/latest/USD")).getJSONObject("rates").getDouble("TRY") }.getOrNull()
                ?: sonKur ?: error("kur yok")
            sonKur = usdTry
            val mint = { v: Varlik -> v.sozlesme ?: Jupiter.SOL_MINT }
            val f = Jupiter.fiyatlar(solTokenler.map(mint))
            for (v in solTokenler) f[mint(v)]?.let { (usd, d) -> sonuc[v.id] = Fiyat(usd, usd * usdTry, d) }
        }
        // Kullanıcının eklediği tokenler: sözleşme adresinden fiyat
        for ((z, liste) in varliklar.filter { it.cgId == null && it.sozlesme != null && it.zincir != Zincir.SOL }.groupBy { it.zincir }) {
            val p = PLATFORM[z] ?: continue
            runCatching {
                val o = JSONObject(Ag.getir("https://api.coingecko.com/api/v3/simple/token_price/$p?contract_addresses=${liste.joinToString(",") { it.sozlesme!!.lowercase() }}&vs_currencies=usd,try&include_24hr_change=true"))
                for (v in liste) o.optJSONObject(v.sozlesme!!.lowercase())?.let { sonuc[v.id] = fiyat(it) }
            }
        }
        return sonuc
    }
}

// ============================ Jupiter (Solana tokenleri) ============================ //
object Jupiter {
    private const val API = "https://lite-api.jup.ag"
    const val SOL_MINT = "So11111111111111111111111111111111111111112"
    data class Token(val mint: String, val ad: String, val sembol: String, val ondalik: Int, val logo: String, val dogrulanmis: Boolean, val usd: Double?, val piyasa: Double?)

    private fun token(o: JSONObject) = Token(
        o.getString("id"), o.optString("name"), o.optString("symbol"), o.optInt("decimals"), o.optString("icon"),
        o.optBoolean("isVerified"), o.optDouble("usdPrice").takeIf { !it.isNaN() }, o.optDouble("mcap").takeIf { !it.isNaN() },
    )

    /** Ad, sembol ya da mint adresiyle arama (yeni çıkan meme coinler dahil). */
    suspend fun ara(q: String): List<Token> {
        val a = JSONArray(Ag.getir("$API/tokens/v2/search?query=${java.net.URLEncoder.encode(q.trim(), "UTF-8")}"))
        return (0 until a.length()).map { token(a.getJSONObject(it)) }
    }

    /** Mint adreslerinden token bilgisi (en fazla 100'er). */
    suspend fun bilgi(mintler: List<String>): Map<String, Token> =
        mintler.distinct().chunked(100).flatMap { p -> runCatching { ara(p.joinToString(",")) }.getOrDefault(emptyList()) }.associateBy { it.mint }

    /** mint → (USD fiyatı, 24s değişim %). */
    suspend fun fiyatlar(mintler: List<String>): Map<String, Pair<Double, Double?>> {
        val s = HashMap<String, Pair<Double, Double?>>()
        for (p in mintler.distinct().chunked(50)) {
            val o = JSONObject(Ag.getir("$API/price/v3?ids=${p.joinToString(",")}"))
            for (k in o.keys()) o.optJSONObject(k)?.let { s[k] = it.optDouble("usdPrice", 0.0) to it.optDouble("priceChange24h").takeIf { d -> !d.isNaN() } }
        }
        return s
    }
}

// ================================ birimler ================================ //
fun BigInteger.birim(ondalik: Int): BigDecimal = BigDecimal(this).movePointLeft(ondalik)
fun BigDecimal.taban(ondalik: Int): BigInteger = movePointRight(ondalik).setScale(0, java.math.RoundingMode.DOWN).toBigIntegerExact()
