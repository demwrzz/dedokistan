package com.dedokistan.app

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dedokistan.app.ui.Ses

/** Sesli kanaldayken uygulama arka plana geçse de mikrofon ve ses sürsün diye ön plan servisi. */
class SesServisi : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Bildirim.kanallariKur(this)
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(ID, bildirim(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(ID, bildirim(this))
        } catch (e: Exception) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val ID = 7

        private fun bildirim(ctx: Context): Notification {
            val o = Ses.oturum
            return NotificationCompat.Builder(ctx, Bildirim.KANAL_SERVIS)
                .setSmallIcon(R.drawable.ic_bildirim)
                .setColor(0xFF3DD68C.toInt())
                .setContentTitle("🔊 Seste: ${o?.kanal.orEmpty()}")
                .setContentText("${o?.sunucu.orEmpty()} · ${Ses.kisi} kişi · DedokCord")
                .setOngoing(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setContentIntent(Bildirim.sohbetiAc(ctx))
                .build()
        }

        fun baslat(ctx: Context) {
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, SesServisi::class.java)) } catch (_: Exception) {}
        }

        fun guncelle(ctx: Context) {
            if (Ses.oturum == null) return
            try { NotificationManagerCompat.from(ctx).notify(ID, bildirim(ctx)) } catch (_: SecurityException) {}
        }

        fun durdur(ctx: Context) {
            ctx.stopService(Intent(ctx, SesServisi::class.java))
        }
    }
}
