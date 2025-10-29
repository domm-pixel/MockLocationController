package com.dom.mocklocation

import android.Manifest
import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.util.Rational
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.*

class MainActivity : AppCompatActivity() {
    
    private lateinit var joystickContainer: FrameLayout
    private lateinit var joystickHandle: View
    private lateinit var pipJoystickContainer: FrameLayout
    private lateinit var pipJoystickHandle: View
    private lateinit var statusText: TextView
    private lateinit var locationText: TextView
    private lateinit var startButton: Button
    private lateinit var pipButton: Button
    private lateinit var testButton: Button
    private lateinit var speedLabel: TextView
    private lateinit var speedSeekBar: android.widget.SeekBar
    
    private var locationService: LocationService? = null
    private var isServiceBound = false
    private var isLocationServiceRunning = false
    
    private var centerX = 0f
    private var centerY = 0f
    private var maxDistance = 0f
    private var currentLatitude = 37.54661509051924
    private var currentLongitude = 126.94977959149995
    private var speedMultiplier = 1.0f // 속도 배율 (1.0 = 시속 60km/h)
    
    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as LocationService.LocationBinder
            locationService = binder.getService()
            isServiceBound = true
        }
        
        override fun onServiceDisconnected(name: ComponentName?) {
            locationService = null
            isServiceBound = false
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        
        initializeViews()
        setupJoystick()
        checkPermissions()
    }
    
    private fun initializeViews() {
        joystickContainer = findViewById(R.id.joystickContainer)
        joystickHandle = findViewById(R.id.joystickHandle)
        statusText = findViewById(R.id.statusText)
        locationText = findViewById(R.id.locationText)
        startButton = findViewById(R.id.startButton)
        pipButton = findViewById(R.id.pipButton)
        testButton = findViewById(R.id.testButton)
        speedLabel = findViewById(R.id.speedLabel)
        speedSeekBar = findViewById(R.id.speedSeekBar)
        
        startButton.setOnClickListener {
            if (isLocationServiceRunning) {
                stopLocationService()
            } else {
                startLocationService()
            }
        }
        
        pipButton.setOnClickListener {
            enterPipMode()
        }
        
        testButton.setOnClickListener {
            val intent = Intent(this, LocationTestActivity::class.java)
            startActivity(intent)
        }
        
        // 속도 조절 SeekBar 설정
        speedSeekBar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                speedMultiplier = progress / 100f
                val speedKmh = (6 * speedMultiplier).toInt()
                speedLabel.text = "속도: 시속 ${speedKmh}km/h"
            }
            
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })
    }
    
    private fun setupJoystick() {
        joystickContainer.post {
            centerX = joystickContainer.width / 2f
            centerY = joystickContainer.height / 2f
            maxDistance = min(centerX, centerY) - 30f // 핸들 반지름 고려
        }
        
        // 컨테이너에서 터치 이벤트 처리
        joystickContainer.setOnTouchListener { view, event ->
            val containerX = event.x
            val containerY = event.y
            
            when (event.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    // 중앙에서의 거리 계산
                    val deltaX = containerX - centerX
                    val deltaY = containerY - centerY
                    val distance = sqrt(deltaX.pow(2) + deltaY.pow(2))
                    
                    // 최대 거리 제한
                    val clampedDistance = min(distance, maxDistance)
                    
                    // 각도 계산
                    val angle = if (distance > 0) atan2(deltaY, deltaX) else 0f
                    
                    // 핸들 위치 계산
                    val newX = centerX + clampedDistance * cos(angle) - joystickHandle.width / 2f
                    val newY = centerY + clampedDistance * sin(angle) - joystickHandle.height / 2f
                    
                    joystickHandle.x = newX
                    joystickHandle.y = newY
                    
                    // 위치 업데이트 (조이스틱 방향에 따라) - 시속 60km/h 정도로 조정
                    val moveDistance = clampedDistance / maxDistance
                    // 위도 1도 ≈ 111km, 경도 1도 ≈ 88km (한반도 기준)
                    // 시속 6km/h = 분당 0.1km = 초당 약 0.0017km (1/10로 감소)
                    // 위도: 0.0017km / 111km ≈ 0.000015도
                    // 경도: 0.0017km / 88km ≈ 0.000019도
                    val latDelta = moveDistance * cos(angle) * 0.000015 * speedMultiplier // 위도 변화량 (1/10로 감소)
                    val lngDelta = moveDistance * sin(angle) * 0.000019 * speedMultiplier // 경도 변화량 (1/10로 감소)
                    
                    currentLatitude += latDelta
                    currentLongitude += lngDelta
                    
                    updateLocationText()
                    updateLocationInService()
                    
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    // 조이스틱을 중앙으로 되돌리기
                    joystickHandle.animate()
                        .x(centerX - joystickHandle.width / 2f)
                        .y(centerY - joystickHandle.height / 2f)
                        .setDuration(200)
                        .start()
                    true
                }
                else -> false
            }
        }
        
        // 핸들도 터치 가능하도록 설정
        joystickHandle.setOnTouchListener { view, event ->
            // 컨테이너의 터치 이벤트로 전달
            joystickContainer.onTouchEvent(event)
        }
    }
    
    private fun updateLocationText() {
        locationText.text = "위치: %.4f, %.4f".format(currentLatitude, currentLongitude)
    }
    
    private fun updateLocationInService() {
        if (isServiceBound && isLocationServiceRunning) {
            locationService?.updateLocation(currentLatitude, currentLongitude)
            
            // 디버깅용: 현재 설정된 위치 확인
            val currentLocation = locationService?.getCurrentLocation()
            if (currentLocation != null) {
                statusText.text = "상태: 위치 변경 중 (${String.format("%.4f", currentLocation.latitude)}, ${String.format("%.4f", currentLocation.longitude)})"
            } else {
                statusText.text = "상태: 위치 변경 중 (Mock Location 미설정)"
            }
        }
    }
    
    private fun checkPermissions() {
        val permissions = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        
        val permissionsToRequest = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }.toTypedArray()
        
        if (permissionsToRequest.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, permissionsToRequest, PERMISSION_REQUEST_CODE)
        }
    }
    
    private fun startLocationService() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) 
            != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "위치 권한이 필요합니다", Toast.LENGTH_SHORT).show()
            return
        }
        
        val intent = Intent(this, LocationService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        isLocationServiceRunning = true
        startButton.text = "위치 변경 중지"
        statusText.text = "상태: 위치 변경 중"
    }
    
    private fun stopLocationService() {
        if (isServiceBound) {
            unbindService(serviceConnection)
            isServiceBound = false
        }
        
        val intent = Intent(this, LocationService::class.java)
        stopService(intent)
        isLocationServiceRunning = false
        startButton.text = "위치 변경 시작"
        statusText.text = "상태: 준비됨"
    }
    
    private fun enterPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val sourceRectHint = Rect()
            joystickContainer.getGlobalVisibleRect(sourceRectHint)
            
            val params = PictureInPictureParams.Builder()
                .setSourceRectHint(sourceRectHint)
                .setAspectRatio(Rational(1, 1))
                .build()
            
            enterPictureInPictureMode(params)
        }
    }
    
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode)
        
        if (isInPictureInPictureMode) {
            // PIP 모드 레이아웃으로 변경
            setContentView(R.layout.activity_main_pip)
            setupPipJoystick()
        } else {
            // 일반 모드 레이아웃으로 복원
            setContentView(R.layout.activity_main)
            initializeViews()
            setupJoystick()
        }
    }
    
    private fun setupPipJoystick() {
        pipJoystickContainer = findViewById(R.id.pipJoystickContainer)
        pipJoystickHandle = findViewById(R.id.pipJoystickHandle)
        
        pipJoystickContainer.post {
            centerX = pipJoystickContainer.width / 2f
            centerY = pipJoystickContainer.height / 2f
            maxDistance = min(centerX, centerY) - 20f
        }
        
        // 컨테이너에서 터치 이벤트 처리 (PIP 모드에서 더 잘 작동)
        pipJoystickContainer.setOnTouchListener { view, event ->
            val containerX = event.x
            val containerY = event.y
            
            when (event.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    // 중앙에서의 거리 계산
                    val deltaX = containerX - centerX
                    val deltaY = containerY - centerY
                    val distance = sqrt(deltaX.pow(2) + deltaY.pow(2))
                    
                    // 최대 거리 제한
                    val clampedDistance = min(distance, maxDistance)
                    
                    // 각도 계산
                    val angle = if (distance > 0) atan2(deltaY, deltaX) else 0f
                    
                    // 핸들 위치 계산
                    val newX = centerX + clampedDistance * cos(angle) - pipJoystickHandle.width / 2f
                    val newY = centerY + clampedDistance * sin(angle) - pipJoystickHandle.height / 2f
                    
                    pipJoystickHandle.x = newX
                    pipJoystickHandle.y = newY
                    
                    val moveDistance = clampedDistance / maxDistance
                    // PIP 모드에서도 같은 비율로 조정
                    val latDelta = moveDistance * cos(angle) * 0.000015 * speedMultiplier // 위도 변화량 (1/10로 감소)
                    val lngDelta = moveDistance * sin(angle) * 0.000019 * speedMultiplier // 경도 변화량 (1/10로 감소)
                    
                    currentLatitude += latDelta
                    currentLongitude += lngDelta
                    
                    updateLocationInService()
                    
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pipJoystickHandle.animate()
                        .x(centerX - pipJoystickHandle.width / 2f)
                        .y(centerY - pipJoystickHandle.height / 2f)
                        .setDuration(200)
                        .start()
                    true
                }
                else -> false
            }
        }
        
        // 핸들도 터치 가능하도록 설정
        pipJoystickHandle.setOnTouchListener { view, event ->
            // 컨테이너의 터치 이벤트로 전달
            pipJoystickContainer.onTouchEvent(event)
        }
    }
    
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                Toast.makeText(this, "권한이 승인되었습니다", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "위치 권한이 필요합니다", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        if (isServiceBound) {
            unbindService(serviceConnection)
        }
    }
    
    companion object {
        private const val PERMISSION_REQUEST_CODE = 100
    }
}