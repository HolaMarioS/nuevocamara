package com.mym.control

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

class LocalService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val updateTask = object : Runnable {
        override fun run() {
            try {
                val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFICATION_ID, buildNotification())
            } catch (_: Throwable) {
            }
            handler.postDelayed(this, 2000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        Engine.init(applicationContext)
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        handler.postDelayed(updateTask, 2000)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Engine.init(applicationContext)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(updateTask)
        Engine.shutdown()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(CHANNEL_ID, getString(R.string.channel_service), NotificationManager.IMPORTANCE_LOW)
                ch.description = "Mantiene la conexión local con la cámara y la API"
                ch.setShowBadge(false)
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(): Notification {
        val state = when (Engine.state) {
            ConnState.STREAMING -> "Vídeo en directo"
            ConnState.CONNECTED -> "Conectada"
            ConnState.PREPARING, ConnState.CONNECTING, ConnState.AUTHENTICATING -> "Conectando…"
            ConnState.ERROR -> "Error"
            ConnState.IDLE -> "Desconectada"
        }
        val api = if (Engine.apiPortActual > 0) " · API :${Engine.apiPortActual}" else ""
        val text = "$state$api · ${Engine.stateMessage}"
        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        var piFlags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= 23) piFlags = piFlags or PendingIntent.FLAG_IMMUTABLE
        val pi = PendingIntent.getActivity(this, 1, intent, piFlags)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        builder.setContentTitle("CamaraFull")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentIntent(pi)
            .setOngoing(true)
            .setShowWhen(false)
            .setColor(Color.parseColor("#0F8F83"))
        if (Build.VERSION.SDK_INT >= 21) {
            builder.setCategory(Notification.CATEGORY_SERVICE)
        }
        return builder.build()
    }

    companion object {
        const val CHANNEL_ID = "yilocal_service"
        const val NOTIFICATION_ID = 4201
    }
}
