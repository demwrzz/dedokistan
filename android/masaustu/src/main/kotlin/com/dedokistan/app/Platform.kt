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
    /** Şu an ekranda açık olan kanal; pencere öndeyken onun bildirimi gösterilmez. */
    @Volatile var gorunenKanal = 0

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
    }

    fun cikisYapildi() {}

    fun bildirimGoster(baslik: String, metin: String) {
        tray?.sendNotification(Notification(baslik, metin, Notification.Type.None))
    }

}

/** Uygulama açıkken (pencere kapalı/arka planda olsa bile) sunucuları ve özel mesajları dinler, Windows bildirimi gösterir. */
object MasaustuBildirim {
    suspend fun dongu() {
        var bekleme = 5_000L
        while (true) {
            if (Api.token == null || !Api.depo.mantik("bildirim", true)) { kotlinx.coroutines.delay(5_000); continue }
            try {
                goster(BildirimAkisi.tur())
                bekleme = 5_000L
            } catch (e: ApiHata) {
                if (e.kod == 404) { eskiDongu(); return } // sunucu henüz güncellenmemiş
                if (e.kod == 401) BildirimAkisi.sifirla()
                kotlinx.coroutines.delay(bekleme); bekleme = (bekleme * 2).coerceAtMost(120_000L)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                kotlinx.coroutines.delay(bekleme); bekleme = (bekleme * 2).coerceAtMost(120_000L)
            }
        }
    }

    private fun goster(l: List<BildirimAkisi.Oge>) {
        val acikDm = (com.dedokistan.app.ui.Sosyal.yigin.lastOrNull() as? com.dedokistan.app.ui.Ust.Dm)?.ad
        l.filter { it.dm && !(Platform.pencereAktif && acikDm == it.yazar) }.groupBy { it.yazar }.forEach { (ad, x) ->
            Platform.bildirimGoster("✉️ $ad", if (x.size == 1) x[0].metin else "${x.size} yeni mesaj • ${x.last().metin}")
        }
        l.filter { !it.dm && !(Platform.pencereAktif && Platform.gorunenKanal == it.kanalId) }.groupBy { it.kanalId }.forEach { (_, x) ->
            val s = x.last()
            val baslik = "${if (x.any { it.bahsetme }) "🔔" else s.ikon} ${s.sunucu} · #${s.kanal}".trim()
            Platform.bildirimGoster(baslik, if (x.size == 1) "${s.yazar}: ${s.metin}" else "${x.size} yeni mesaj • ${s.yazar}: ${s.metin}")
        }
    }

    /** Eski sunucular için: yalnızca genel sohbet ve özel mesajlar. */
    private suspend fun eskiDongu() {
        var son = 0L
        var sonDm = 0L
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
                        if (yeni.isNotEmpty() && !Platform.pencereAktif) {
                            if (yeni.size == 1) Platform.bildirimGoster("💬 ${yeni[0].yazar}", yeni[0].metin)
                            else Platform.bildirimGoster("💬 DedokCord · #genel", "${yeni.size} yeni mesaj • son: ${yeni.last().yazar}: ${yeni.last().metin}")
                        }
                    }
                }
                val dm = Api.get("/api/dm-yeni?sonra=$sonDm", arkaPlan = true)
                if (sonDm > 0) dm.getJSONArray("mesajlar").harita(Mesaj::json)
                    .filter { com.dedokistan.app.ui.Sosyal.yigin.lastOrNull() != com.dedokistan.app.ui.Ust.Dm(it.yazar) || !Platform.pencereAktif }
                    .groupBy { it.yazar }.forEach { (ad, l) -> Platform.bildirimGoster("✉️ $ad", l.last().metin) }
                sonDm = dm.optLong("son").coerceAtLeast(1L)
                bekleme = 5_000L
            } catch (e: ApiHata) {
                if (e.kod == 401) { son = 0L; sonDm = 0L }
                kotlinx.coroutines.delay(bekleme); bekleme = (bekleme * 2).coerceAtMost(120_000L)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                kotlinx.coroutines.delay(bekleme); bekleme = (bekleme * 2).coerceAtMost(120_000L)
            }
        }
    }
}
