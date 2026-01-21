package com.example.mindgallery.ui.albums

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.mindgallery.data.media.MediaStoreDataSource
import com.example.mindgallery.domain.model.Album
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlbumsViewModel(app: Application) : AndroidViewModel(app) {

    private val _albums = MutableLiveData<List<Album>>()
    val albums: LiveData<List<Album>> = _albums

    private val ds = MediaStoreDataSource(app)

    fun load() {
        viewModelScope.launch(Dispatchers.IO) {
            val list = try {
                ds.queryAlbums()
            } catch (se: SecurityException) {
                emptyList()
            }
            _albums.postValue(list)
        }
    }
}
