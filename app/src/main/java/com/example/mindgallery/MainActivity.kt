package com.example.mindgallery

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.mindgallery.databinding.ActivityMainBinding
import com.example.mindgallery.ui.albums.AlbumsFragment
import com.example.mindgallery.ui.photos.PhotosFragment
import com.example.mindgallery.ui.notes.NotesFragment
import com.example.mindgallery.ui.profile.ProfileFragment
import com.google.android.material.bottomnavigation.BottomNavigationView


class MainActivity : AppCompatActivity() {
    private lateinit var vb: ActivityMainBinding
    private var layoutListener: android.view.ViewTreeObserver.OnGlobalLayoutListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vb = ActivityMainBinding.inflate(layoutInflater)
        setContentView(vb.root)

        // Đảm bảo bottom navigation luôn hiển thị text cho cả selected và unselected
        vb.bottomNav.labelVisibilityMode = com.google.android.material.bottomnavigation.LabelVisibilityMode.LABEL_VISIBILITY_LABELED

        // Set màu active indicator thành beige sau khi view được layout
        // Cần delay một chút để Material3 tạo xong active indicator
        vb.bottomNav.postDelayed({
            updateActiveIndicatorColor()
        }, 100)
        
        // Listen để update màu khi view được layout lại (khi item được chọn)
        layoutListener = object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                // Delay nhỏ để đảm bảo active indicator đã được tạo
                vb.bottomNav.postDelayed({
                    updateActiveIndicatorColor()
                }, 50)
            }
        }
        layoutListener?.let {
            vb.bottomNav.viewTreeObserver.addOnGlobalLayoutListener(it)
        }
        
        // Setup bottom navigation (dạng ban đầu, không chip)
        setupBottomNavigation()

        // Mặc định mở Library khi vào app lần đầu
        if (savedInstanceState == null) {
            vb.bottomNav.selectedItemId = R.id.nav_library
            swap(PhotosFragment())
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        // Remove listener để tránh memory leak
        layoutListener?.let {
            vb.bottomNav.viewTreeObserver.removeOnGlobalLayoutListener(it)
        }
        layoutListener = null
    }
    
    private fun setupBottomNavigation() {
        vb.bottomNav.setOnItemSelectedListener { item ->
            // Update active indicator color sau khi item được chọn
            // Delay để Material3 animation hoàn thành
            vb.bottomNav.postDelayed({
                updateActiveIndicatorColor()
            }, 200)
            when (item.itemId) {
                R.id.nav_library -> {
                    swap(PhotosFragment())
                    true
                }
                R.id.nav_collections -> {
                    swap(AlbumsFragment())
                    true
                }
                R.id.nav_notes -> {
                    swap(NotesFragment())
                    true
                }
                R.id.nav_profile -> {
                    swap(ProfileFragment())
                    true
                }
                else -> false
            }
        }
    }

    private fun swap(f: Fragment) {
        supportFragmentManager
            .beginTransaction()
            .replace(R.id.host, f)
            .commit()
    }
    
    private fun updateActiveIndicatorColor() {
        try {
            // Material3 BottomNavigationView sử dụng NavigationBarMenuView
            // Thử các tên field khác nhau tùy theo version của Material Components
            var menuView: android.view.ViewGroup? = null
            
            // Thử field "menuView" trước (Material Components cũ)
            try {
                val menuViewField = BottomNavigationView::class.java.getDeclaredField("menuView")
                menuViewField.isAccessible = true
                menuView = menuViewField.get(vb.bottomNav) as? android.view.ViewGroup
            } catch (e: NoSuchFieldException) {
                // Thử field "navigationBarMenuView" (Material3)
                try {
                    val menuViewField = BottomNavigationView::class.java.getDeclaredField("navigationBarMenuView")
                    menuViewField.isAccessible = true
                    menuView = menuViewField.get(vb.bottomNav) as? android.view.ViewGroup
                } catch (e2: NoSuchFieldException) {
                    // Nếu không tìm thấy, bỏ qua (không critical)
                    android.util.Log.d("MainActivity", "Cannot find menuView field, skipping active indicator color update")
                    return
                }
            }
            
            menuView?.let { viewGroup ->
                for (i in 0 until viewGroup.childCount) {
                    val itemView = viewGroup.getChildAt(i)
                    // Tìm active indicator view trong item view
                    findAndUpdateActiveIndicator(itemView)
                }
            }
        } catch (e: Exception) {
            // Bỏ qua lỗi, không critical
            android.util.Log.d("MainActivity", "Error updating active indicator color (non-critical)", e)
        }
    }
    
    private fun findAndUpdateActiveIndicator(view: android.view.View) {
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i)
                // Active indicator thường là view có MaterialShapeDrawable làm background
                child.background?.let { background ->
                    if (background is com.google.android.material.shape.MaterialShapeDrawable) {
                        // Kiểm tra xem đây có phải active indicator không (thường có width/height cụ thể)
                        val drawable = background
                        // Set màu beige cho active indicator
                        drawable.setFillColor(android.content.res.ColorStateList.valueOf(
                            getColor(R.color.background_beige)
                        ))
                        drawable.invalidateSelf()
                        child.invalidate()
                    }
                }
                // Kiểm tra view có background drawable
                if (child.background != null) {
                    try {
                        val drawable = child.background
                        if (drawable is com.google.android.material.shape.MaterialShapeDrawable) {
                            drawable.setFillColor(android.content.res.ColorStateList.valueOf(
                                getColor(R.color.background_beige)
                            ))
                            drawable.invalidateSelf()
                            child.invalidate()
                        }
                    } catch (e: Exception) {
                        // Ignore
                    }
                }
                // Tiếp tục tìm trong child views
                if (child is android.view.ViewGroup) {
                    findAndUpdateActiveIndicator(child)
                }
            }
        }
    }
}
