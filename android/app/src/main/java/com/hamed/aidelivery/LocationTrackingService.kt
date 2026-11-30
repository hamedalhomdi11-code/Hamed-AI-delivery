package com.hamed.aidelivery

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class LocationTrackingService : Service() {
    companion object {
        const val ACTION_LOCATION = "com.hamed.aidelivery.LOCATION_UPDATE"
        private const val CHANNEL_ID = "hamed_driver_tracking"
        private const val NOTIFICATION_ID = 731
    }

    private var locationManager: LocationManager? = null
    private var listener: LocationListener? = null
    private val gpsFilter = GpsMotionFilter()
    private var sensorManager:SensorManager?=null
    private var rotationSensor:Sensor?=null
    private val rotationListener=object:SensorEventListener {
        private val rotationMatrix=FloatArray(9)
        private val orientation=FloatArray(3)
        override fun onSensorChanged(event:SensorEvent) {
            if(event.sensor.type!=Sensor.TYPE_ROTATION_VECTOR) return
            SensorManager.getRotationMatrixFromVector(rotationMatrix,event.values)
            SensorManager.getOrientation(rotationMatrix,orientation)
            val azimuth=((Math.toDegrees(orientation[0].toDouble()).toFloat()%360f)+360f)%360f
            gpsFilter.setCompassHeading(azimuth,System.currentTimeMillis())
        }
        override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int) {}
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        sensorManager=getSystemService(Context.SENSOR_SERVICE) as SensorManager
        rotationSensor=sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        rotationSensor?.let { sensorManager?.registerListener(rotationListener,it,SensorManager.SENSOR_DELAY_GAME) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        beginLocationUpdates()
        return START_STICKY
    }

    private fun startAsForeground() {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Hamed AI Delivery")
            .setContentText("تتبع موقع المندوب يعمل")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        getSharedPreferences("driver_core_location", Context.MODE_PRIVATE)
            .edit().putBoolean("tracking_active", true).apply()
    }

    @Suppress("MissingPermission")
    private fun beginLocationUpdates() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) { stopSelf(); return }
        val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val provider = when {
            fine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
        }
        if (provider == null) { stopSelf(); return }
        val callback = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val filtered = gpsFilter.update(location.latitude,location.longitude,if(location.hasAccuracy()) location.accuracy else 50f,location.time,if(location.hasBearing()) location.bearing else null,if(location.hasSpeed()) location.speed else null) ?: return
                val prefs = getSharedPreferences("driver_core_location", Context.MODE_PRIVATE)
                prefs.edit()
                    .putString("lat", filtered.latitude.toString())
                    .putString("lon", filtered.longitude.toString())
                    .putFloat("accuracy", filtered.accuracy)
                    .putFloat("speed", filtered.speed)
                    .putLong("time", filtered.timeMillis)
                    .putFloat("bearing", filtered.bearing)
                    .putBoolean("has_bearing", true)
                    .putBoolean("tracking_active", true)
                    .apply()
                sendBroadcast(Intent(ACTION_LOCATION).setPackage(packageName)
                    .putExtra("lat", filtered.latitude)
                    .putExtra("lon", filtered.longitude)
                    .putExtra("accuracy", filtered.accuracy)
                    .putExtra("speed", filtered.speed)
                    .putExtra("time", filtered.timeMillis)
                    .putExtra("bearing", filtered.bearing)
                    .putExtra("speed", filtered.speed)
                    .putExtra("has_bearing", true))
            }
            override fun onProviderDisabled(provider: String) {}
            override fun onProviderEnabled(provider: String) {}
            @Deprecated("Deprecated in Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
        }
        try {
            manager.requestLocationUpdates(provider, 700L, 0.5f, callback, Looper.getMainLooper())
            locationManager = manager
            listener = callback
            manager.getLastKnownLocation(provider)?.let { callback.onLocationChanged(it) }
        } catch (_: SecurityException) {
            stopSelf()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "تتبع المندوب", NotificationManager.IMPORTANCE_LOW)
            channel.description = "إشعار دائم عند تشغيل تتبع الموقع"
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        if (locationManager != null && listener != null) locationManager?.removeUpdates(listener!!)
        sensorManager?.unregisterListener(rotationListener)
        getSharedPreferences("driver_core_location", Context.MODE_PRIVATE)
            .edit().putBoolean("tracking_active", false).apply()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
