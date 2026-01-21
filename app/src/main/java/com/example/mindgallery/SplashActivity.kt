package com.example.mindgallery

import android.Manifest
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.mindgallery.data.media.MediaStoreDataSource
import com.example.mindgallery.data.notes.AppDatabase
import com.example.mindgallery.domain.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SplashActivity : AppCompatActivity() {
    
    private lateinit var logo: ImageView
    private var isReady = false
    private var hasPermissions = false
    
    companion object {
        // Cache media data để PhotosFragment sử dụng ngay
        @Volatile
        private var preloadedMedia: List<MediaItem>? = null
        
        fun getPreloadedMedia(): List<MediaItem>? = preloadedMedia
        
        fun clearPreloadedMedia() {
            preloadedMedia = null
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        
        logo = findViewById(R.id.logo)
        
        // Load logo từ file PNG/JPG nếu có, nếu không thì dùng launcher icon
        try {
            val logoResId = resources.getIdentifier("logo_app", "drawable", packageName)
            if (logoResId != 0) {
                logo.setImageResource(logoResId)
            }
        } catch (e: Exception) {
            android.util.Log.d("SplashActivity", "Logo file not found, using launcher icon", e)
        }
        
        // Bắt đầu animation scale cho logo
        startLogoAnimation()
        
        // Request permissions và preload data
        requestPermissionsAndInitialize()
    }
    
    private fun requestPermissionsAndInitialize() {
        val perms = if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        
        // Kiểm tra permissions
        val hasAllPermissions = perms.all { 
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED 
        }
        
        if (hasAllPermissions) {
            hasPermissions = true
            initializeApp()
        } else {
            // Request permissions
            ActivityCompat.requestPermissions(this, perms, 100)
        }
    }
    
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100) {
            hasPermissions = grantResults.all { it == PackageManager.PERMISSION_GRANTED }
            if (hasPermissions) {
                initializeApp()
            } else {
                // Nếu không có permission, vẫn vào app (nhưng Library tab sẽ empty)
                navigateToMain()
            }
        }
    }
    
    private fun startLogoAnimation() {
        // Animation scale: to -> nhỏ -> to (lặp lại)
        val scaleX = ObjectAnimator.ofFloat(logo, View.SCALE_X, 1.0f, 1.15f, 1.0f)
        val scaleY = ObjectAnimator.ofFloat(logo, View.SCALE_Y, 1.0f, 1.15f, 1.0f)
        
        scaleX.duration = 1200
        scaleY.duration = 1200
        scaleX.interpolator = AccelerateDecelerateInterpolator()
        scaleY.interpolator = AccelerateDecelerateInterpolator()
        scaleX.repeatCount = ObjectAnimator.INFINITE
        scaleY.repeatCount = ObjectAnimator.INFINITE
        
        val animatorSet = AnimatorSet()
        animatorSet.playTogether(scaleX, scaleY)
        animatorSet.start()
    }
    
    private fun initializeApp() {
        lifecycleScope.launch {
            val startTime = System.currentTimeMillis()
            
            // Khởi tạo database và preload media data
            withContext(Dispatchers.IO) {
                try {
                    // Initialize database
                    AppDatabase.get(applicationContext)
                    
                    // Preload media data nếu có permissions
                    if (hasPermissions) {
                        try {
                            val dataSource = MediaStoreDataSource(applicationContext)
                            val media = dataSource.queryAll()
                            preloadedMedia = media
                            android.util.Log.d("SplashActivity", "Preloaded ${media.size} media items")
                        } catch (e: Exception) {
                            android.util.Log.e("SplashActivity", "Error preloading media", e)
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("SplashActivity", "Error initializing app", e)
                }
            }
            
            // Đợi tối thiểu 1.5 giây để animation hiển thị đẹp
            val elapsed = System.currentTimeMillis() - startTime
            val minDelay = 1500L
            if (elapsed < minDelay) {
                delay(minDelay - elapsed)
            }
            
            isReady = true
            navigateToMain()
        }
    }
    
    private fun navigateToMain() {
        if (isReady) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
    }
}

