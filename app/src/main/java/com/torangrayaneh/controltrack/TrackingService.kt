package com.torangrayaneh.controltrack

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.location.Location
import android.os.Build
import android.os.IBinder
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

class TrackingService : Service() {
    private val client by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private var moving = false
    private var lastMovingAt = 0L
    private lateinit var callback: LocationCallback

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, notification("در انتظار تشخیص حرکت"))
        callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                evaluateMovement(location)
            }
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000L)
            .setMinUpdateDistanceMeters(5f)
            .build()
        try {
            client.requestLocationUpdates(request, callback, mainLooper)
        } catch (_: SecurityException) {
            stopSelf()
        }
    }

    private fun evaluateMovement(location: Location) {
        val now = System.currentTimeMillis()
        val speed = if (location.hasSpeed()) location.speed else 0f
        if (speed >= 1.5f) {
            moving = true
            lastMovingAt = now
            savePoint(location)
            updateNotification("حرکت شناسایی شد؛ نقاط مسیر ذخیره می‌شوند")
        } else if (moving && now - lastMovingAt > 180_000L) {
            moving = false
            updateNotification("توقف شناسایی شد؛ منتظر حرکت بعدی")
        }
    }

    private fun savePoint(location: Location) {
        val prefs = getSharedPreferences("track_points", MODE_PRIVATE)
        val old = prefs.getString("points", "") ?: ""
        val point = "${location.latitude},${location.longitude},${System.currentTimeMillis()}"
        prefs.edit().putString("points", if (old.isBlank()) point else "$old\n$point").apply()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "ردیابی مسیر", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(message: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setContentTitle("Control Track")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, notification(message))
    }

    override fun onDestroy() {
        if (::callback.isInitialized) client.removeLocationUpdates(callback)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "control_track_location"
        private const val NOTIFICATION_ID = 41
    }
}
