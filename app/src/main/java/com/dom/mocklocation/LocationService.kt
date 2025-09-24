package com.dom.mocklocation

import android.app.*
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat

class LocationService : Service() {
    
    private val binder = LocationBinder()
    private var locationManager: LocationManager? = null
    private var currentLatitude = 37.5665
    private var currentLongitude = 126.9780
    private var isTestProviderAdded = false
    
    inner class LocationBinder : Binder() {
        fun getService(): LocationService = this@LocationService
    }
    
    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        createNotificationChannel()
        setupMockLocationProvider()
    }
    
    override fun onBind(intent: Intent): IBinder {
        return binder
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, createNotification())
        return START_STICKY
    }
    
    private fun setupMockLocationProvider() {
        try {
            // 기존 Test Provider가 있는지 확인하고 제거
            try {
                // Test Provider가 이미 존재하는지 확인하기 위해 제거 시도
                locationManager?.removeTestProvider(LocationManager.GPS_PROVIDER)
            } catch (e: Exception) {
                // Test Provider가 없거나 제거할 수 없는 경우 무시
            }
            
            // 새로운 Test Provider 추가
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Android 12 이상에서는 ProviderProperties 사용
                val properties = ProviderProperties.Builder()
                    .setHasNetworkRequirement(false)
                    .setHasSatelliteRequirement(false)
                    .setHasCellRequirement(false)
                    .setHasMonetaryCost(false)
                    .setHasAltitudeSupport(false)
                    .setHasSpeedSupport(false)
                    .setHasBearingSupport(false)
                    .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                    .setAccuracy(ProviderProperties.ACCURACY_FINE)
                    .build()
                
                locationManager?.addTestProvider(LocationManager.GPS_PROVIDER, properties)
            } else {
                // Android 12 미만에서는 기존 방식 사용
                locationManager?.addTestProvider(
                    LocationManager.GPS_PROVIDER,
                    false, // requiresNetwork
                    false, // requiresSatellite
                    false, // requiresCell
                    false, // hasMonetaryCost
                    false, // supportsAltitude
                    false, // supportsSpeed
                    false, // supportsBearing
                    ProviderProperties.POWER_USAGE_LOW,     // powerRequirement
                    1      // accuracy
                )
            }
            
            // Test Provider 활성화
            locationManager?.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
            isTestProviderAdded = true
            
        } catch (e: SecurityException) {
            e.printStackTrace()
        } catch (e: IllegalArgumentException) {
            e.printStackTrace()
        }
    }
    
    fun updateLocation(latitude: Double, longitude: Double) {
        currentLatitude = latitude
        currentLongitude = longitude
        
        try {
            if (isTestProviderAdded && locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true) {
                val mockLocation = Location(LocationManager.GPS_PROVIDER)
                mockLocation.latitude = latitude
                mockLocation.longitude = longitude
                mockLocation.altitude = 0.0
                mockLocation.time = System.currentTimeMillis()
                mockLocation.accuracy = 1.0f
                mockLocation.elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                
                // 속도와 방향 정보 추가 (더 현실적인 위치 데이터)
                mockLocation.speed = 0.0f
                mockLocation.bearing = 0.0f
                
                // Mock location 설정
                locationManager?.setTestProviderLocation(LocationManager.GPS_PROVIDER, mockLocation)
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        } catch (e: IllegalArgumentException) {
            e.printStackTrace()
        }
    }
    
    // 현재 위치 가져오기 (다른 앱에서 확인용)
    fun getCurrentLocation(): Location? {
        return try {
            if (isTestProviderAdded) {
                locationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            } else {
                null
            }
        } catch (e: SecurityException) {
            null
        }
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Mock Location Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mock location service notification"
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun createNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE
        )
        
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Mock Location Service")
            .setContentText("위치: ${String.format("%.4f", currentLatitude)}, ${String.format("%.4f", currentLongitude)}")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(pendingIntent)
            .build()
    }
    
    override fun onDestroy() {
        super.onDestroy()
        try {
            // Test Provider 정리
            if (isTestProviderAdded) {
                try {
                    locationManager?.removeTestProvider(LocationManager.GPS_PROVIDER)
                } catch (e: Exception) {
                    // 이미 제거되었거나 제거할 수 없는 경우 무시
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }
    
    companion object {
        private const val CHANNEL_ID = "MockLocationChannel"
        private const val NOTIFICATION_ID = 1
    }
}
