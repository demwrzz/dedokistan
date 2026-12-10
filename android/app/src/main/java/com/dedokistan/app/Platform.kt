package com.dedokistan.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dedokistan.app.ui.*
import java.io.File

/** Android'e özel parçalar. Masaüstü sürümünde aynı adlı fonksiyonların PC karşılıkları var. */
@SuppressLint("StaticFieldLeak")
object Platform {
    const val SURUM_ADI = BuildConfig.VERSION_NAME
    const val SURUM_KODU = BuildConfig.VERSION_CODE
    const val INDIRME_ANAHTARI = "apk"

    /** Uygulamanın yazı tipi (Geist). */
    val yaziTipi = androidx.compose.ui.text.font.FontFamily(
        androidx.compose.ui.text.font.Font(R.font.geist_regular, FontWeight.Normal),
        androidx.compose.ui.text.font.Font(R.font.geist_medium, FontWeight.Medium),
        androidx.compose.ui.text.font.Font(R.font.geist_semibold, FontWeight.SemiBold),
        androidx.compose.ui.text.font.Font(R.font.geist_bold, FontWeight.Bold),
        androidx.compose.ui.text.font.Font(R.font.geist_black, FontWeight.Black),
    )
    lateinit var ctx: Context
        private set

    fun baslat(c: Context) {
        if (::ctx.isInitialized && Api.hazirMi) return
        ctx = c.applicationContext
        val p = ctx.getSharedPreferences("dedokistan", Context.MODE_PRIVATE)
        Api.baslat(object : Depo {
            override fun yazi(k: String) = p.getString(k, null)
            override fun yaziKoy(k: String, v: String?) = p.edit().putString(k, v).apply()
            override fun mantik(k: String, v: Boolean) = p.getBoolean(k, v)
            override fun mantikKoy(k: String, v: Boolean) = p.edit().putBoolean(k, v).apply()
            override fun sayi(k: String) = p.getLong(k, 0L)
            override fun sayiKoy(k: String, v: Long) = p.edit().putLong(k, v).apply()
        }, BuildConfig.SUNUCU)
    }

    fun cikisYapildi() = Bildirim.durdur(ctx)

    // ------------------------------ kurulum ------------------------------ //
    fun kurulumIzniVar(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    fun izinAyarlariniAc() {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun kur(apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.dosyalar", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    // ---- Kukla konuşması (Türkçe sesli okuma)
    private var tts: android.speech.tts.TextToSpeech? = null
    private var ttsHazir = false
    private var bekleyen: Pair<String, Boolean>? = null

    private fun soyle(metin: String, kadin: Boolean) {
        val t = tts ?: return
        t.setPitch(if (kadin) 1.5f else .75f)
        t.setSpeechRate(1.1f)
        t.speak(metin, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "kukla")
    }

    fun konus(metin: String, kadin: Boolean) {
        if (!::ctx.isInitialized) return
        runCatching {
            if (tts == null) {
                bekleyen = metin to kadin
                tts = android.speech.tts.TextToSpeech(ctx) { durum ->
                    if (durum == android.speech.tts.TextToSpeech.SUCCESS) {
                        ttsHazir = true
                        runCatching { tts?.language = java.util.Locale("tr", "TR") }
                        bekleyen?.let { (m, k) -> soyle(m, k) }
                    }
                    bekleyen = null
                }
            } else if (ttsHazir) soyle(metin, kadin) else bekleyen = metin to kadin
        }
    }

    fun sustur() { runCatching { tts?.stop() } }
}
