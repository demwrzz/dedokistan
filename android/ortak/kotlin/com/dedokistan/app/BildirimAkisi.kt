package com.dedokistan.app

import org.json.JSONObject

/**
 * Bildirim akışı (telefon ve PC ortak): sunucudaki /api/bildirimler'i 25 sn'lik uzun yoklamayla dinler.
 * Sunucu; kanal mesajlarını sunucu başına bildirim ayarına (tümü / yalnızca @bahsetme / hiçbiri) göre süzer,
 * "Rahatsız Etmeyin" durumundayken hiç mesaj döndürmez. Kaldığı yer kalıcı saklanır; ilk çalıştırmada
 * eski mesajlar için bildirim atılmaz.
 */
object BildirimAkisi {
    class Oge(
        val tur: String, val id: Long, val kanalId: Int, val kanal: String, val sunucuId: Int, val sunucu: String, val ikon: String,
        val yazar: String, val avatar: String, val metin: String, val zaman: Long, val bahsetme: Boolean,
    ) {
        val dm get() = tur == "dm"
    }

    private fun oge(o: JSONObject) = Oge(
        o.str("tur"), o.optLong("id"), o.optInt("kanal_id"), o.str("kanal"), o.optInt("sunucu_id"), o.str("sunucu"), o.str("ikon"),
        o.str("yazar"), o.str("avatar").ifBlank { "🙂" }, o.str("metin"), o.optLong("zaman"), o.optBoolean("bahsetme"),
    )

    private fun kaydet(r: JSONObject) {
        val d = Api.depo
        for (k in listOf("km", "gm", "dm")) {
            val v = r.optLong(k)
            if (v != d.sayi("bil_$k")) d.sayiKoy("bil_$k", v)
        }
    }

    /**
     * Bir tur. Başlangıç noktası yoksa yalnızca onu öğrenir (boş döner); varsa yeni mesaj gelene ya da 25 sn dolana kadar bekler.
     * Bir saatten eski mesajlar atlanır (telefon uzun süre kapalı kaldıysa eski mesajlar için bildirim yağmasın).
     * Sunucu eskiyse ApiHata(kod = 404) fırlatır.
     */
    suspend fun tur(): List<Oge> {
        val d = Api.depo
        if (!d.mantik("bil_hazir", false)) {
            kaydet(Api.get("/api/bildirimler", arkaPlan = true))
            d.mantikKoy("bil_hazir", true)
            return emptyList()
        }
        val r = Api.get("/api/bildirimler?km=${d.sayi("bil_km")}&gm=${d.sayi("bil_gm")}&dm=${d.sayi("bil_dm")}&bekle=25", arkaPlan = true)
        kaydet(r)
        if (r.optBoolean("rahatsiz")) return emptyList()
        val simdi = System.currentTimeMillis() / 1000
        return r.optJSONArray("mesajlar")?.harita(::oge).orEmpty().filter { simdi - it.zaman < 3600 }
    }

    /** Oturum değişince baştan başla. */
    fun sifirla() = Api.depo.mantikKoy("bil_hazir", false)
}
