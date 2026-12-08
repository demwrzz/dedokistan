package com.dedokistan.app

import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.TrayState
import java.util.prefs.Preferences

/** PC'ye özel parçalar. Android sürümünde aynı adlı fonksiyonların telefon karşılıkları var. */
object Platform {
    const val SURUM_ADI = YapiBilgisi.SURUM_ADI
    const val SURUM_KODU = YapiBilgisi.SURUM_KODU
    const val INDIRME_ANAHTARI = "exe"

    /** Uygulamanın yazı tipi (Geist). */
    val yaziTipi = androidx.compose.ui.text.font.FontFamily(
        listOf("regular" to 400, "medium" to 500, "semibold" to 600, "bold" to 700, "black" to 900).map { (ad, k) ->
            androidx.compose.ui.text.platform.Font("font/geist_$ad.ttf", androidx.compose.ui.text.font.FontWeight(k))
        }
    )

    var tray: TrayState? = null
    @Volatile var pencereAktif = true
    @Volatile var sohbetGorunuyor = false

    fun baslat() {
        val p = Preferences.userRoot().node("dedokistan")
        Api.baslat(object : Depo {
            override fun yazi(k: String): String? = p.get(k, null)
            override fun yaziKoy(k: String, v: String?) { if (v == null) p.remove(k) else p.put(k, v); p.flush() }
            override fun mantik(k: String, v: Boolean) = p.getBoolean(k, v)
            override fun mantikKoy(k: String, v: Boolean) { p.putBoolean(k, v); p.flush() }
            override fun sayi(k: String) = p.getLong(k, 0L)
            override fun sayiKoy(k: String, v: Long) { p.putLong(k, v); p.flush() }
        }, YapiBilgisi.SUNUCU)
        val c = Preferences.userRoot().node("dedokistan/cuzdan")
        com.dedokistan.app.cuzdan.Cuzdan.baslat(object : Depo {
            override fun yazi(k: String): String? = c.get(k, null)
            override fun yaziKoy(k: String, v: String?) { if (v == null) c.remove(k) else c.put(k, v); c.flush() }
            override fun mantik(k: String, v: Boolean) = c.getBoolean(k, v)
            override fun mantikKoy(k: String, v: Boolean) { c.putBoolean(k, v); c.flush() }
            override fun sayi(k: String) = c.getLong(k, 0L)
            override fun sayiKoy(k: String, v: Long) { c.putLong(k, v); c.flush() }
        }, null)
    }

    fun cikisYapildi() {}

    fun bildirimGoster(baslik: String, metin: String) {
        tray?.sendNotification(Notification(baslik, metin, Notification.Type.None))
    }
}

/** Uygulama açıkken (pencere kapalı/arka planda olsa bile) sohbeti dinler, Windows bildirimi gösterir. */
object MasaustuBildirim {
    suspend fun dongu() {
        var son = 0L
        var bekleme = 5_000L
        while (true) {
            if (Api.token == null || !Api.depo.mantik("bildirim", true)) { son = 0L; kotlinx.coroutines.delay(5_000); continue }
            try {
                if (son == 0L) {
                    son = Api.get("/api/sohbet", arkaPlan = true).getJSONArray("mesajlar").harita(Mesaj::json).maxOfOrNull { it.id } ?: 1L
                } else {
                    val r = Api.get("/api/sohbet?sonra=$son&bekle=25", arkaPlan = true).getJSONArray("mesajlar").harita(Mesaj::json)
                    if (r.isNotEmpty()) {
                        son = r.maxOf { it.id }
                        val yeni = r.filter { !it.ben }
                        if (yeni.isNotEmpty() && !(Platform.pencereAktif && Platform.sohbetGorunuyor)) {
                            if (yeni.size == 1) Platform.bildirimGoster("💬 ${yeni[0].yazar}", yeni[0].metin)
                            else Platform.bildirimGoster("💬 Dedokistan Sohbet", "${yeni.size} yeni mesaj • son: ${yeni.last().yazar}: ${yeni.last().metin}")
                        }
                    }
                }
                bekleme = 5_000L
            } catch (e: ApiHata) {
                if (e.kod == 401) son = 0L
                kotlinx.coroutines.delay(bekleme); bekleme = (bekleme * 2).coerceAtMost(120_000L)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                kotlinx.coroutines.delay(bekleme); bekleme = (bekleme * 2).coerceAtMost(120_000L)
            }
        }
    }
}
