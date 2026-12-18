package com.dedokistan.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ApiHata(mesaj: String, val kod: Int = 0) : Exception(mesaj)

/** Platformdan bağımsız küçük ayar deposu (Android: SharedPreferences, PC: Java Preferences). */
interface Depo {
    fun yazi(k: String): String?
    fun yaziKoy(k: String, v: String?)
    fun mantik(k: String, v: Boolean): Boolean
    fun mantikKoy(k: String, v: Boolean)
    fun sayi(k: String): Long
    fun sayiKoy(k: String, v: Long)
}

/** Bildirime dokununca açılacak sekme. */
object Gezinti {
    var istenenSekme by androidx.compose.runtime.mutableStateOf<String?>(null)
}

/** Dedokistan sunucusuyla konuşan küçük istemci. */
object Api {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)  // sohbet uzun yoklaması 25 sn bekleyebilir
        .build()
    private val JSON = "application/json; charset=utf-8".toMediaType()
    lateinit var depo: Depo
        private set

    var sunucu: String = ""
        private set
    var token: String? = null
        private set

    /** Sunucu adresi uygulamaya gömülüyse giriş ekranı sunucu sormaz. */
    var sabitSunucu: Boolean = false
        private set

    fun baslat(d: Depo, varsayilanSunucu: String) {
        if (::depo.isInitialized) return
        depo = d
        sabitSunucu = varsayilanSunucu.isNotBlank()
        sunucu = if (sabitSunucu) adresDuzelt(varsayilanSunucu)
                 else d.yazi("sunucu")?.takeIf { it.isNotBlank() } ?: ""
        token = d.yazi("token")
    }

    val hazirMi: Boolean get() = ::depo.isInitialized

    private fun adresDuzelt(adres: String): String {
        var a = adres.trim().trimEnd('/')
        if (a.isNotEmpty() && !a.startsWith("http")) a = "https://$a"
        return a
    }

    fun sunucuAyarla(adres: String) {
        if (sabitSunucu) return
        val a = adresDuzelt(adres)
        sunucu = a
        depo.yaziKoy("sunucu", a)
    }

    fun tokenAyarla(t: String?) {
        token = t
        depo.yaziKoy("token", t)
        depo.sayiKoy("son_bildirim_id", 0L)
        depo.mantikKoy("bil_hazir", false)
    }

    fun q(s: String): String = URLEncoder.encode(s, "UTF-8")

    suspend fun get(yol: String, arkaPlan: Boolean = false): JSONObject = istek("GET", yol, null, arkaPlan)
    suspend fun post(yol: String, govde: JSONObject = JSONObject()): JSONObject = istek("POST", yol, govde)

    private suspend fun istek(yontem: String, yol: String, govde: JSONObject?, arkaPlan: Boolean = false): JSONObject =
        withContext(Dispatchers.IO) {
            if (sunucu.isBlank()) throw ApiHata("Sunucu adresi ayarlı değil.")
            val b = Request.Builder().url(sunucu + yol)
            token?.let { b.header("Authorization", "Bearer $it") }
            if (arkaPlan) b.header("X-Arka-Plan", "1")
            if (yontem == "POST") b.post((govde ?: JSONObject()).toString().toRequestBody(JSON)) else b.get()
            try {
                http.newCall(b.build()).execute().use { r ->
                    val metin = r.body?.string().orEmpty()
                    val js = try { JSONObject(metin) } catch (e: Exception) { null }
                    if (!r.isSuccessful) {
                        throw ApiHata(js?.optString("hata")?.takeIf { it.isNotBlank() } ?: "Sunucu hatası (${r.code})", r.code)
                    }
                    js ?: throw ApiHata("Sunucudan geçersiz yanıt geldi.")
                }
            } catch (e: IOException) {
                throw ApiHata("Sunucuya bağlanılamadı. İnternetini kontrol et. 🌐")
            }
        }
}

// --------------------------- küçük JSON yardımcıları --------------------------- //
inline fun <T> JSONArray.harita(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }
fun JSONObject.str(k: String): String = if (isNull(k)) "" else optString(k)
fun JSONObject.dbl(k: String): Double? = if (isNull(k) || !has(k)) null else optDouble(k).takeIf { !it.isNaN() }

data class Kullanici(
    val id: Int, val ad: String, val avatar: String, val bio: String,
    val olusturma: Long, val sonGorulme: Long, val online: Boolean, val mesajSayisi: Int,
    val kapak: String = "kar", val durum: String = "",
    /** Başkalarının gördüğü durum: cevrimici, bosta, rahatsiz ya da cevrimdisi. */
    val varlik: String = "",
    /** Yalnızca kendi hesabında: seçtiğin durum (görünmez dahil). */
    val varlikSecim: String = "",
) {
    /** Ekranda gösterilecek durum (kendin için seçtiğin, başkası için görünen). */
    val gorunenVarlik: String get() = varlikSecim.ifBlank { varlik.ifBlank { if (online) "cevrimici" else "cevrimdisi" } }

    companion object {
        fun json(o: JSONObject) = Kullanici(
            o.optInt("id"), o.str("ad"), o.str("avatar"), o.str("bio"),
            o.optLong("olusturma"), o.optLong("son_gorulme"), o.optBoolean("online"), o.optInt("mesaj_sayisi"),
            o.str("kapak").ifBlank { "kar" }, o.str("durum"), o.str("varlik"), o.str("varlik_secim"),
        )
    }
}

data class Mesaj(
    val id: Long, val yazar: String, val avatar: String, val metin: String,
    val zaman: Long, val kaynak: String, val ben: Boolean,
) {
    companion object {
        fun json(o: JSONObject) = Mesaj(
            o.optLong("id"), o.str("yazar"), o.str("avatar"), o.str("metin"),
            o.optLong("zaman"), o.str("kaynak"), o.optBoolean("ben"),
        )
    }
}
