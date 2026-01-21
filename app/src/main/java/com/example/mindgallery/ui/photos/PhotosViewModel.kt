package com.example.mindgallery.ui.photos

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.mindgallery.SplashActivity
import com.example.mindgallery.data.media.MediaStoreDataSource
import com.example.mindgallery.domain.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PhotosViewModel(app: Application) : AndroidViewModel(app) {

    private val ds = MediaStoreDataSource(app)

    private val _items = MutableLiveData<List<MediaItem>>(emptyList())
    val items: LiveData<List<MediaItem>> = _items
    val loading = MutableLiveData(false)

    init {
        // Check xem có preloaded media từ SplashActivity không
        val preloaded = SplashActivity.getPreloadedMedia()
        if (preloaded != null && preloaded.isNotEmpty()) {
            // Sử dụng data đã preload ngay lập tức
            _items.postValue(preloaded)
            loading.postValue(false)
            // Clear cache sau khi sử dụng
            SplashActivity.clearPreloadedMedia()
            android.util.Log.d("PhotosViewModel", "Using preloaded ${preloaded.size} media items")
        }
    }

    /** Load toàn bộ media từ MediaStore */
    fun load() = viewModelScope.launch(Dispatchers.IO) {
        // Nếu đã có data từ preload, chỉ reload nếu cần
        val currentItems = _items.value
        if (currentItems != null && currentItems.isNotEmpty()) {
            // Đã có data, chỉ reload nếu thực sự cần
            loading.postValue(false)
            return@launch
        }
        
        loading.postValue(true)
        val data = ds.queryAll()
        _items.postValue(data)
        loading.postValue(false)
    }

    /** Merge trạng thái ♥ vào list hiện có (được gọi khi favoritesFlow thay đổi) */
    fun applyFavorites(favUris: Set<String>) {
        val cur = _items.value ?: return
        _items.postValue(
            cur.map { it.copy(isFavorite = favUris.contains(it.uri.toString())) }
        )
    }
}
