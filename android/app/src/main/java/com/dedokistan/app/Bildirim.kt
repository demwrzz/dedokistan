package com.dedokistan.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*

/**
 * Sohbet bildirimleri. Firebase gerektirmez: uygulama kapalıyken küçük bir arka plan servisi
 * sunucuya "yeni mesaj var mı" diye uzun yoklama yapar (bağlantı 25 sn açık kalır, mesaj gelince anında döner).
 */
object Bildirim {
    const val KANAL_MESAJ = "sohbet_mesajlari"
    const val KANAL_SERVIS = "arka_plan"
    private const val ID_SERVIS = 1
    private const val ID_MESAJ = 2

    /** Şu an sohbet ekranı ekranda mı? (O zaman bildirim gösterme.) */
    @Volatile var sohbetGorunuyor = false

    /** Şu an ekranda açık olan kanal; onun bildirimi gösterilmez. */
    @Volatile var gorunenKanal = 0

    private const val RENK = 0xFFFF6A3D.toInt()
    private const val ID_KANAL = 100_000

    fun acikMi(ctx: Context): Boolean {
        Platform.baslat(ctx)
        return Api.depo.mantik("bildirim", true)
    }

    fun ayarla(ctx: Context, acik: Boolean) {
        Platform.baslat(ctx)
        Api.depo.mantikKoy("bildirim", acik)
        if (acik) baslat(ctx) else durdur(ctx)
    }

    fun izinVar(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun kanallariKur(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(KANAL_MESAJ, "Sohbet mesajları", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Sunuculardaki kanallara ve özel mesajlarına yeni mesaj gelince"
        })
        nm.createNotificationChannel(NotificationChannel(KANAL_SERVIS, "Arka plan bağlantısı", NotificationManager.IMPORTANCE_MIN).apply {
            description = "Bildirimlerin gelmesi için gereken sessiz bildirim. Gizleyebilirsin."
            setShowBadge(false)
        })
    }

    fun baslat(ctx: Context) {
        if (!acikMi(ctx) || Api.token == null || !izinVar(ctx)) return
        try {
            ContextCompat.startForegroundService(ctx, Intent(ctx, BildirimServisi::class.java))
        } catch (e: Exception) {
            // Android bazı durumlarda arka plandan servis başlatmaya izin vermez; uygulama açılınca tekrar denenir
        }
    }

    fun durdur(ctx: Context) {
        ctx.stopService(Intent(ctx, BildirimServisi::class.java))
        NotificationManagerCompat.from(ctx).cancel(ID_MESAJ)
    }

    fun sohbetiAc(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0,
        Intent(ctx, MainActivity::class.java).putExtra("sekme", "sohbet").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Özel mesaj bildirimi: her kişi için ayrı; dokununca o sohbet açılır. */
    fun dmGoster(ctx: Context, yeni: List<Mesaj>) {
        if (yeni.isEmpty() || !izinVar(ctx)) return
        yeni.groupBy { it.yazar }.forEach { (ad, liste) ->
            if (com.dedokistan.app.ui.Sosyal.yigin.lastOrNull() == com.dedokistan.app.ui.Ust.Dm(ad)) return@forEach
            val ben = Person.Builder().setName("Sen").build()
            val stil = NotificationCompat.MessagingStyle(ben).setConversationTitle("✉️ $ad")
            val kim = Person.Builder().setName("${liste.last().avatar} $ad").build()
            liste.forEach { stil.addMessage(it.metin, it.zaman * 1000, kim) }
            val ac = PendingIntent.getActivity(
                ctx, ad.hashCode(),
                Intent(ctx, MainActivity::class.java).putExtra("sekme", "dm:$ad").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val n = NotificationCompat.Builder(ctx, KANAL_MESAJ)
                .setSmallIcon(R.drawable.ic_bildirim).setColor(RENK).setStyle(stil)
                .setContentTitle("✉️ $ad").setContentText(liste.last().metin)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE).setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true).setContentIntent(ac).build()
            try { NotificationManagerCompat.from(ctx).notify(1000 + (ad.hashCode() and 0xFFFF), n) } catch (_: SecurityException) {}
        }
    }

    fun servisBildirimi(ctx: Context): Notification =
        NotificationCompat.Builder(ctx, KANAL_SERVIS)
            .setSmallIcon(R.drawable.ic_bildirim)
            .setContentTitle("DedokCord")
            .setContentText("Sohbet bildirimleri açık 💬")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setContentIntent(sohbetiAc(ctx))
            .build()

    // Bildirimde gösterilen son mesajlar (birikerek)
    private val bekleyen = ArrayDeque<Mesaj>()

    fun temizle(ctx: Context) {
        synchronized(bekleyen) { bekleyen.clear() }
        NotificationManagerCompat.from(ctx).cancel(ID_MESAJ)
    }

    fun mesajGoster(ctx: Context, yeni: List<Mesaj>) {
        if (yeni.isEmpty() || sohbetGorunuyor || !izinVar(ctx)) return
        val liste = synchronized(bekleyen) {
            bekleyen.addAll(yeni)
            while (bekleyen.size > 8) bekleyen.removeFirst()
            bekleyen.toList()
        }
        val ben = Person.Builder().setName("Sen").build()
        val stil = NotificationCompat.MessagingStyle(ben).setConversationTitle("💬 Dedokistan · #genel").setGroupConversation(true)
        liste.forEach { m ->
            val kim = Person.Builder().setName((if (m.kaynak == "discord") "🎮 " else "${m.avatar} ") + m.yazar).build()
            stil.addMessage(m.metin, m.zaman * 1000, kim)
        }
        val son = liste.last()
        val n = NotificationCompat.Builder(ctx, KANAL_MESAJ)
            .setSmallIcon(R.drawable.ic_bildirim)
            .setColor(RENK)
            .setStyle(stil)
            .setContentTitle(son.yazar)
            .setContentText(son.metin)
            .setNumber(liste.size)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(sohbetiAc(ctx))
            .setOnlyAlertOnce(false)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(ID_MESAJ, n)
        } catch (_: SecurityException) {}
    }

    // Kanal başına bildirimde biriken son mesajlar
    private val kanalBekleyen = HashMap<Int, ArrayDeque<BildirimAkisi.Oge>>()

    fun kanalTemizle(ctx: Context, kid: Int) {
        synchronized(kanalBekleyen) { kanalBekleyen.remove(kid) }
        NotificationManagerCompat.from(ctx).cancel(ID_KANAL + kid)
    }

    /** /api/bildirimler'den gelenler: özel mesajlar kişi başına, kanal mesajları kanal başına tek bildirimde toplanır. */
    fun goster(ctx: Context, l: List<BildirimAkisi.Oge>) {
        if (l.isEmpty() || !izinVar(ctx)) return
        val dm = l.filter { it.dm }
        if (dm.isNotEmpty()) dmGoster(ctx, dm.map { Mesaj(it.id, it.yazar, it.avatar, it.metin, it.zaman, "app", false) })
        l.filter { !it.dm && it.kanalId != gorunenKanal }.groupBy { it.kanalId }.forEach { (kid, yeni) -> kanalGoster(ctx, kid, yeni) }
    }

    private fun kanalGoster(ctx: Context, kid: Int, yeni: List<BildirimAkisi.Oge>) {
        val liste = synchronized(kanalBekleyen) {
            val q = kanalBekleyen.getOrPut(kid) { ArrayDeque() }
            yeni.forEach { m -> if (q.none { it.id == m.id }) q.addLast(m) }
            while (q.size > 8) q.removeFirst()
            q.toList()
        }
        val son = liste.last()
        val baslik = "${son.ikon} ${son.sunucu} · #${son.kanal}".trim()
        val ben = Person.Builder().setName("Sen").build()
        val stil = NotificationCompat.MessagingStyle(ben).setConversationTitle(baslik).setGroupConversation(true)
        liste.forEach { m ->
            val kim = Person.Builder().setName("${m.avatar} ${m.yazar}").setKey(m.yazar).build()
            stil.addMessage((if (m.bahsetme) "🔔 " else "") + m.metin, m.zaman * 1000, kim)
        }
        val ac = PendingIntent.getActivity(
            ctx, 5000 + kid,
            Intent(ctx, MainActivity::class.java).putExtra("sekme", "kanal:${son.sunucuId}:$kid")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, KANAL_MESAJ)
            .setSmallIcon(R.drawable.ic_bildirim).setColor(RENK).setStyle(stil)
            .setContentTitle(baslik).setContentText("${son.yazar}: ${son.metin}")
            .setNumber(liste.size)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true).setContentIntent(ac)
            .build()
        try { NotificationManagerCompat.from(ctx).notify(ID_KANAL + kid, n) } catch (_: SecurityException) {}
    }

    /** Pil tasarrufu servisi öldürüyor mu? */
    fun pilKisitli(ctx: Context): Boolean =
        !ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    @android.annotation.SuppressLint("BatteryLife")
    fun pilKisitiniKaldir(ctx: Context) {
        try {
            ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    internal const val SERVIS_ID = ID_SERVIS
}

class BildirimServisi : Service() {
    private val kapsam = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var is_: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Platform.baslat(applicationContext)
        Bildirim.kanallariKur(this)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(Bildirim.SERVIS_ID, Bildirim.servisBildirimi(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING)
            } else if (Build.VERSION.SDK_INT >= 29) {
                startForeground(Bildirim.SERVIS_ID, Bildirim.servisBildirimi(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(Bildirim.SERVIS_ID, Bildirim.servisBildirimi(this))
            }
        } catch (e: Exception) {
            stopSelf(); return START_NOT_STICKY
        }
        if (Api.token == null || !Bildirim.acikMi(this)) { stopSelf(); return START_NOT_STICKY }
        if (is_?.isActive != true) is_ = kapsam.launch { dongu() }
        return START_STICKY
    }

    private suspend fun dongu() {
        var bekleme = 5_000L
        while (currentCoroutineContext().isActive) {
            try {
                Bildirim.goster(applicationContext, BildirimAkisi.tur())
                bekleme = 5_000L
            } catch (e: ApiHata) {
                if (e.kod == 401) { stopSelf(); return }
                if (e.kod == 404) { eskiDongu(); return } // sunucu henüz güncellenmemiş
                delay(bekleme); bekleme = (bekleme * 2).coerceAtMost(120_000L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                delay(bekleme); bekleme = (bekleme * 2).coerceAtMost(120_000L)
            }
        }
    }

    /** Eski sunucular için: yalnızca genel sohbet ve özel mesajlar. */
    private suspend fun eskiDongu() {
        var son = Api.depo.sayi("son_bildirim_id")
        var sonDm = 0L
        var bekleme = 5_000L
        while (currentCoroutineContext().isActive) {
            try {
                if (son == 0L) {
                    // İlk çalıştırma: eski mesajlar için bildirim atma, sadece kaldığımız yeri öğren
                    val r = Api.get("/api/sohbet", arkaPlan = true).getJSONArray("mesajlar").harita(Mesaj::json)
                    son = r.maxOfOrNull { it.id } ?: 1L
                } else {
                    val r = Api.get("/api/sohbet?sonra=$son&bekle=25", arkaPlan = true).getJSONArray("mesajlar").harita(Mesaj::json)
                    if (r.isNotEmpty()) {
                        son = r.maxOf { it.id }
                        Bildirim.mesajGoster(applicationContext, r.filter { !it.ben })
                    }
                }
                Api.depo.sayiKoy("son_bildirim_id", son)
                // Özel mesajlar: sohbet yoklaması DM gelince de uyanır
                val dm = Api.get("/api/dm-yeni?sonra=$sonDm", arkaPlan = true)
                if (sonDm > 0) Bildirim.dmGoster(applicationContext, dm.getJSONArray("mesajlar").harita(Mesaj::json))
                sonDm = dm.optLong("son").coerceAtLeast(1L)
                bekleme = 5_000L
            } catch (e: ApiHata) {
                if (e.kod == 401) { stopSelf(); return }
                delay(bekleme); bekleme = (bekleme * 2).coerceAtMost(120_000L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                delay(bekleme); bekleme = (bekleme * 2).coerceAtMost(120_000L)
            }
        }
    }

    override fun onDestroy() {
        kapsam.cancel()
        super.onDestroy()
    }
}

/** Telefon yeniden açılınca veya uygulama güncellenince bildirim servisini geri başlatır. */
class AcilisAlicisi : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            Bildirim.kanallariKur(ctx)
            Bildirim.baslat(ctx)
        }
    }
}
