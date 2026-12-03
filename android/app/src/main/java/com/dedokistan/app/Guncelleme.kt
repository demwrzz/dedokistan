package com.dedokistan.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class YeniSurum(val kod: Int, val ad: String, val notlar: String, val apk: String)

/** GitHub'daki "latest" sürümüne bakıp uygulamayı kendi içinden günceller. */
object Guncelleme {
    private const val DEPO = "https://github.com/demwrzz/dedokistan/releases/download/latest"
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** Yeni sürüm varsa döndürür, yoksa null. */
    suspend fun kontrol(): YeniSurum? = withContext(Dispatchers.IO) {
        val istek = Request.Builder().url("$DEPO/surum.json?t=${System.currentTimeMillis()}").build()
        http.newCall(istek).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Sürüm bilgisi alınamadı (${r.code})")
            val j = JSONObject(r.body!!.string())
            val s = YeniSurum(j.getInt("kod"), j.optString("ad"), j.optString("notlar"), j.optString("apk", "$DEPO/Dedokistan.apk"))
            if (s.kod > BuildConfig.VERSION_CODE) s else null
        }
    }

    /** APK'yı indirir; ilerleme 0..1 arası bildirilir. */
    suspend fun indir(ctx: Context, s: YeniSurum, ilerleme: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val klasor = File(ctx.cacheDir, "guncelleme").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val dosya = File(klasor, "Dedokistan-${s.kod}.apk")
        http.newCall(Request.Builder().url(s.apk).build()).execute().use { r ->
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

    /** "Bilinmeyen uygulamaları yükle" izni var mı? */
    fun kurulumIzniVar(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    fun izinAyarlariniAc(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Android'in kurulum ekranını açar. */
    fun kur(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.dosyalar", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
