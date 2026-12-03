package com.dedokistan.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** [indir]: bu platformun dosyasının adresi (Android: APK, PC: kurulum .exe) */
data class YeniSurum(val kod: Int, val ad: String, val notlar: String, val indir: String)

/** GitHub'daki "latest" sürümüne bakar; dosyayı indirir. Kurulum platforma özel (Platform.kt). */
object Guncelleme {
    const val DEPO = "https://github.com/demwrzz/dedokistan/releases/download/latest"
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** Herhangi bir JSON dosyasını indirir (örn. degisiklikler.json). */
    suspend fun json(url: String): JSONObject = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url("$url?t=${System.currentTimeMillis()}").build()).execute().use { r ->
            if (!r.isSuccessful) throw com.dedokistan.app.ApiHata("Liste alınamadı (${r.code})")
            JSONObject(r.body!!.string())
        }
    }

    /** Yeni sürüm varsa döndürür, yoksa null. */
    suspend fun kontrol(): YeniSurum? = withContext(Dispatchers.IO) {
        val istek = Request.Builder().url("$DEPO/surum.json?t=${System.currentTimeMillis()}").build()
        http.newCall(istek).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Sürüm bilgisi alınamadı (${r.code})")
            val j = JSONObject(r.body!!.string())
            val adres = j.optString(Platform.INDIRME_ANAHTARI).takeIf { it.isNotBlank() } ?: return@use null
            val s = YeniSurum(j.getInt("kod"), j.optString("ad"), j.optString("notlar"), adres)
            if (s.kod > Platform.SURUM_KODU) s else null
        }
    }

    /** Dosyayı [klasor] içine indirir; ilerleme 0..1 arası bildirilir. */
    suspend fun indir(klasor: File, dosyaAdi: String, s: YeniSurum, ilerleme: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        klasor.mkdirs(); klasor.listFiles()?.forEach { it.delete() }
        val dosya = File(klasor, dosyaAdi)
        http.newCall(Request.Builder().url(s.indir).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("İndirme başarısız (${r.code})")
            val govde = r.body!!
            val toplam = govde.contentLength().takeIf { it > 0 } ?: -1L
            govde.byteStream().use { giris ->
                dosya.outputStream().use { cikis ->
                    val tampon = ByteArray(64 * 1024)
                    var inen = 0L
                    while (true) {
                        val n = giris.read(tampon)
                        if (n < 0) break
                        cikis.write(tampon, 0, n)
                        inen += n
                        if (toplam > 0) ilerleme(inen.toFloat() / toplam)
                    }
                }
            }
        }
        dosya
    }
}
