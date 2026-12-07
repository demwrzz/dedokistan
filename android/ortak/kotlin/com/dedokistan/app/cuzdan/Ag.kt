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
    private suspend fun toplu(z: Zincir, cagrilar: List<Pair<String, JSONArray>>): List<Any?> {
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
        if (z == Zincir.BASE) {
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
data class Islem(val hash: String, val miktar: BigInteger, val karsi: String, val zaman: Long, val basarili: Boolean, val onayli: Boolean)

// ================================ Bitcoin ağı ================================ //
object BtcAg {
    private val API = listOf("https://mempool.space/api", "https://blockstream.info/api")

    private suspend fun <T> dene(f: suspend (String) -> T): T {
        var son: Exception? = null
        for (a in API) try { return f(a) } catch (e: Exception) { son = e }
        throw (son as? CuzdanHata) ?: CuzdanHata("Bitcoin ağına ulaşılamadı.")
    }

    suspend fun bakiye(adres: String): BigInteger = dene { api ->
        val o = JSONObject(Ag.getir("$api/address/$adres"))
        fun t(k: String) = o.getJSONObject(k).let { it.getLong("funded_txo_sum") - it.getLong("spent_txo_sum") }
        BigInteger.valueOf(t("chain_stats") + t("mempool_stats"))
    }

    suspend fun utxolar(adres: String): List<Bitcoin.Utxo> = dene { api ->
        val a = JSONArray(Ag.getir("$api/address/$adres/utxo"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { Bitcoin.Utxo(it.getString("txid"), it.getInt("vout"), it.getLong("value")) }
    }

    data class Ucretler(val yavas: Long, val normal: Long, val hizli: Long)

    suspend fun ucretler(): Ucretler = try {
        val o = JSONObject(Ag.getir("https://mempool.space/api/v1/fees/recommended"))
        Ucretler(o.optLong("hourFee", 1).coerceAtLeast(1), o.optLong("halfHourFee", 2).coerceAtLeast(1), o.optLong("fastestFee", 3).coerceAtLeast(1))
    } catch (e: Exception) {
        val o = JSONObject(Ag.getir("https://blockstream.info/api/fee-estimates"))
        fun f(k: String) = kotlin.math.ceil(o.optDouble(k, 2.0)).toLong().coerceAtLeast(1)
        Ucretler(f("6"), f("3"), f("1"))
    }

    suspend fun yayinla(txHex: String): String = dene { api -> Ag.gonder("$api/tx", txHex, json = false).trim() }

    suspend fun gecmis(adres: String): List<Islem> = dene { api ->
        val a = JSONArray(Ag.getir("$api/address/$adres/txs"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { t ->
            var gelen = 0L; var giden = 0L; var karsi = ""
            val vin = t.getJSONArray("vin"); val vout = t.getJSONArray("vout")
            for (i in 0 until vin.length()) vin.getJSONObject(i).optJSONObject("prevout")?.let {
                if (it.optString("scriptpubkey_address") == adres) giden += it.optLong("value")
                else if (karsi.isEmpty()) karsi = it.optString("scriptpubkey_address")
            }
            var disari = ""
            for (i in 0 until vout.length()) vout.getJSONObject(i).let {
                if (it.optString("scriptpubkey_address") == adres) gelen += it.optLong("value")
                else if (disari.isEmpty()) disari = it.optString("scriptpubkey_address")
            }
            val net = gelen - giden
            val st = t.getJSONObject("status")
            Islem(t.getString("txid"), BigInteger.valueOf(net), if (net < 0) disari else karsi,
                st.optLong("block_time", System.currentTimeMillis() / 1000), true, st.optBoolean("confirmed"))
        }
    }
}

// ================================ Fiyatlar ================================ //
data class Fiyat(val usd: Double, val tl: Double, val degisim: Double?)

object Fiyatlar {
    private val PLATFORM = mapOf(
        Zincir.ETH to "ethereum", Zincir.BSC to "binance-smart-chain", Zincir.POLYGON to "polygon-pos",
        Zincir.BASE to "base", Zincir.ARBITRUM to "arbitrum-one",
    )

    private fun fiyat(o: JSONObject) = Fiyat(o.optDouble("usd", 0.0), o.optDouble("try", 0.0),
        o.optDouble("usd_24h_change").takeIf { !it.isNaN() })

    /** CoinGecko'da kayıtlıysa tokenin resmi logosu. */
    suspend fun tokenLogosu(z: Zincir, sozlesme: String): String? = runCatching {
        val p = PLATFORM[z] ?: return null
        JSONObject(Ag.getir("https://api.coingecko.com/api/v3/coins/$p/contract/${sozlesme.lowercase()}"))
            .getJSONObject("image").getString("large").substringBefore('?')
            .replace("coin-images.coingecko.com", "assets.coingecko.com")
    }.getOrNull()

    /** Varlık kimliği → fiyat. */
    suspend fun getir(varliklar: List<Varlik>): Map<String, Fiyat> {
        val sonuc = HashMap<String, Fiyat>()
        val idler = varliklar.mapNotNull { it.cgId }.distinct()
        if (idler.isNotEmpty()) {
            val o = JSONObject(Ag.getir("https://api.coingecko.com/api/v3/simple/price?ids=${idler.joinToString(",")}&vs_currencies=usd,try&include_24hr_change=true"))
            for (v in varliklar) v.cgId?.let { id -> o.optJSONObject(id)?.let { sonuc[v.id] = fiyat(it) } }
        }
        // Kullanıcının eklediği tokenler: sözleşme adresinden fiyat
        for ((z, liste) in varliklar.filter { it.cgId == null && it.sozlesme != null }.groupBy { it.zincir }) {
            val p = PLATFORM[z] ?: continue
            runCatching {
                val o = JSONObject(Ag.getir("https://api.coingecko.com/api/v3/simple/token_price/$p?contract_addresses=${liste.joinToString(",") { it.sozlesme!!.lowercase() }}&vs_currencies=usd,try&include_24hr_change=true"))
                for (v in liste) o.optJSONObject(v.sozlesme!!.lowercase())?.let { sonuc[v.id] = fiyat(it) }
            }
        }
        return sonuc
    }
}

// ================================ birimler ================================ //
fun BigInteger.birim(ondalik: Int): BigDecimal = BigDecimal(this).movePointLeft(ondalik)
fun BigDecimal.taban(ondalik: Int): BigInteger = movePointRight(ondalik).setScale(0, java.math.RoundingMode.DOWN).toBigIntegerExact()
