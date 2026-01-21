package com.example.mindgallery.ui.albums

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.mindgallery.R
import com.example.mindgallery.data.favorites.FavoritesRepository
import com.example.mindgallery.data.media.MediaStoreDataSource
import com.example.mindgallery.domain.model.MediaItem
import com.example.mindgallery.ui.photos.MediaAdapter
import com.example.mindgallery.viewer.ViewerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AlbumDetailActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_BUCKET_ID = "bucketId"
        private const val EXTRA_NAME = "name"

        fun intent(context: Context, bucketId: Long, name: String): Intent {
            return Intent(context, AlbumDetailActivity::class.java).apply {
                putExtra(EXTRA_BUCKET_ID, bucketId)
                putExtra(EXTRA_NAME, name)
            }
        }
    }

    private lateinit var ds: MediaStoreDataSource
    private lateinit var favRepo: FavoritesRepository
    private lateinit var adapter: MediaAdapter

    // giữ list hiện tại để merge trạng thái ♥ khi flow thay đổi
    private var currentItems: List<MediaItem> = emptyList()
    private var currentFavs: Set<String> = emptySet()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.fragment_photos)
        title = intent.getStringExtra(EXTRA_NAME) ?: getString(R.string.app_name)

        val rv = findViewById<RecyclerView>(R.id.rvPhotos)
        val progress = findViewById<ProgressBar>(R.id.progress)

        ds = MediaStoreDataSource(this)
        favRepo = FavoritesRepository(applicationContext)

        // Spacing grid 3dp
        val spacing = (resources.displayMetrics.density * 3).toInt()
        rv.addItemDecoration(object : RecyclerView.ItemDecoration() {
            override fun getItemOffsets(
                outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State
            ) {
                val position = parent.getChildAdapterPosition(view)
                val column = position % 3 // 3 cột
                outRect.left = spacing - column * spacing / 3
                outRect.right = (column + 1) * spacing / 3
                if (position >= 3) outRect.top = spacing
            }
        })

        rv.layoutManager = GridLayoutManager(this, 3)

        // MediaAdapter: bật ♥, KHÔNG dùng multi-select ở màn này
        adapter = MediaAdapter(
            onClick = { item ->
                startActivity(
                    Intent(this, ViewerActivity::class.java)
                        .putExtra("uri", item.uri.toString())
                        .putExtra("type", item.type.name.lowercase())
                )
            },
            onToggleFav = { item ->
                lifecycleScope.launch { favRepo.toggle(item.uri.toString()) }
            },
            onLongClick = { /* no-op: không vào selection mode trong album detail */ },
            toggleSelect = { /* no-op */ }
        )
        rv.adapter = adapter
        rv.setHasFixedSize(true)
        rv.itemAnimator = null

        val bucketId = intent.getLongExtra(EXTRA_BUCKET_ID, -1L)
        if (bucketId == -1L) {
            finish(); return
        }

        // Load ảnh của bucket
        progress.visibility = View.VISIBLE
        lifecycleScope.launch(Dispatchers.IO) {
            val list = ds.queryByBucket(bucketId)
            withContext(Dispatchers.Main) {
                progress.visibility = View.GONE
                currentItems = list
                adapter.submitList(applyFavorites(list, currentFavs))
            }
        }

        // Lắng nghe thay đổi favorites để cập nhật icon ♥ theo thời gian thực
        lifecycleScope.launch {
            favRepo.favoritesFlow.collectLatest { favSet ->
                currentFavs = favSet
                adapter.submitList(applyFavorites(currentItems, favSet))
            }
        }
    }

    private fun applyFavorites(items: List<MediaItem>, favs: Set<String>): List<MediaItem> {
        if (items.isEmpty()) return items
        if (favs.isEmpty()) return items.map { it.copy(isFavorite = false) }
        return items.map { it.copy(isFavorite = favs.contains(it.uri.toString())) }
    }
}
