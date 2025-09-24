package com.dom.mocklocation

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class LocationTestActivity : AppCompatActivity(), LocationListener {
    
    private lateinit var locationManager: LocationManager
    private lateinit var locationText: TextView
    private lateinit var refreshButton: Button
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_location_test)
        
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        locationText = findViewById(R.id.locationText)
        refreshButton = findViewById(R.id.refreshButton)
        
        refreshButton.setOnClickListener {
            checkCurrentLocation()
        }
        
        checkPermissions()
    }
    
    private fun checkPermissions() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) 
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, 
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 200)
        } else {
            checkCurrentLocation()
        }
    }
    
    private fun checkCurrentLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) 
            == PackageManager.PERMISSION_GRANTED) {
            
            try {
                // GPS Provider에서 위치 가져오기
                val gpsLocation = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                val networkLocation = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                
                var locationInfo = "현재 위치 정보:\n\n"
                
                if (gpsLocation != null) {
                    locationInfo += "GPS 위치:\n"
                    locationInfo += "위도: ${gpsLocation.latitude}\n"
                    locationInfo += "경도: ${gpsLocation.longitude}\n"
                    locationInfo += "정확도: ${gpsLocation.accuracy}m\n"
                    locationInfo += "시간: ${gpsLocation.time}\n\n"
                } else {
                    locationInfo += "GPS 위치: 없음\n\n"
                }
                
                if (networkLocation != null) {
                    locationInfo += "네트워크 위치:\n"
                    locationInfo += "위도: ${networkLocation.latitude}\n"
                    locationInfo += "경도: ${networkLocation.longitude}\n"
                    locationInfo += "정확도: ${networkLocation.accuracy}m\n"
                    locationInfo += "시간: ${networkLocation.time}\n\n"
                } else {
                    locationInfo += "네트워크 위치: 없음\n\n"
                }
                
                // Provider 상태 확인
                locationInfo += "Provider 상태:\n"
                locationInfo += "GPS 활성화: ${locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)}\n"
                locationInfo += "네트워크 활성화: ${locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)}\n"
                
                locationText.text = locationInfo
                
                // 실시간 위치 업데이트 시작
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000, // 1초마다
                    0f,   // 0미터마다
                    this
                )
                
            } catch (e: SecurityException) {
                locationText.text = "권한 오류: ${e.message}"
            }
        }
    }
    
    override fun onLocationChanged(location: Location) {
        val locationInfo = "실시간 위치 업데이트:\n" +
                "위도: ${location.latitude}\n" +
                "경도: ${location.longitude}\n" +
                "정확도: ${location.accuracy}m\n" +
                "시간: ${location.time}"
        
        locationText.text = locationInfo
    }
    
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        
        if (requestCode == 200 && grantResults.isNotEmpty() && 
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            checkCurrentLocation()
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        locationManager.removeUpdates(this)
    }
}
