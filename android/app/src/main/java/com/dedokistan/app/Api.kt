package com.dedokistan.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ApiHata(mesaj: String, val kod: Int = 0) : Exception(mesaj)

/** Dedokistan sunucusuyla konuşan küçük istemci. */
object Api {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private lateinit var prefs: android.content.SharedPreferences

    var sunucu: String = ""
        private set
    var token: String? = null
        private set

    fun baslat(ctx: Context) {
        prefs = ctx.getSharedPreferences("dedokistan", Context.MODE_PRIVATE)
        sunucu = prefs.getString("sunucu", null)?.takeIf { it.isNotBlank() } ?: BuildConfig.SUNUCU
        token = prefs.getString("token", null)
    }

    fun sunucuAyarla(adres: String) {
        var a = adres.trim().trimEnd('/')
        if (a.isNotEmpty() && !a.startsWith("http")) a = "https://$a"
        sunucu = a
        prefs.edit().putString("sunucu", a).apply()
    }

    fun tokenAyarla(t: String?) {
        token = t
        prefs.edit().putString("token", t).apply()
    }

    fun q(s: String): String = URLEncoder.encode(s, "UTF-8")

    suspend fun get(yol: String): JSONObject = istek("GET", yol, null)
    suspend fun post(yol: String, govde: JSONObject = JSONObject()): JSONObject = istek("POST", yol, govde)

    private suspend fun istek(yontem: String, yol: String, govde: JSONObject?): JSONObject =
        withContext(Dispatchers.IO) {
            if (sunucu.isBlank()) throw ApiHata("Sunucu adresi ayarlı değil.")
            val b = Request.Builder().url(sunucu + yol)
            token?.let { b.header("Authorization", "Bearer $it") }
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
) {
    companion object {
        fun json(o: JSONObject) = Kullanici(
            o.optInt("id"), o.str("ad"), o.str("avatar"), o.str("bio"),
            o.optLong("olusturma"), o.optLong("son_gorulme"), o.optBoolean("online"), o.optInt("mesaj_sayisi"),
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
