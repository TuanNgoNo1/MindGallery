package com.example.mindgallery.ui.favorites

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.mindgallery.R
import com.example.mindgallery.data.favorites.FavoritesRepository
import com.example.mindgallery.data.media.MediaStoreDataSource
import com.example.mindgallery.ui.photos.MediaAdapter
import com.example.mindgallery.ui.photos.SpacingDecoration
import com.example.mindgallery.viewer.ViewerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FavoritesFragment : Fragment(R.layout.fragment_favorites) {

    private lateinit var adapter: MediaAdapter
    private lateinit var mediaSource: MediaStoreDataSource
    private lateinit var favRepo: FavoritesRepository

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        mediaSource = MediaStoreDataSource(requireContext())
        favRepo = FavoritesRepository(requireContext().applicationContext)

        val rv = view.findViewById<RecyclerView>(R.id.rvFavorites)

        // Grid 3 cột (5 khi xoay ngang), spacing giống Photos
        val span = spanForCurrentConfig()
        rv.layoutManager = GridLayoutManager(requireContext(), span).apply {
            isItemPrefetchEnabled = true
            initialPrefetchItemCount = span * 3
        }
        if (rv.itemDecorationCount == 0) rv.addItemDecoration(SpacingDecoration(space = dp(2)))
        rv.setHasFixedSize(true)
        rv.itemAnimator = null

        adapter = MediaAdapter(
            onClick = { item ->
                startActivity(
                    Intent(requireContext(), ViewerActivity::class.java)
                        .putExtra("uri", item.uri.toString())
                        .putExtra("type", item.type.name.lowercase())
                )
            },
            onToggleFav = { item ->
                viewLifecycleOwner.lifecycleScope.launch {
                    favRepo.toggle(item.uri.toString())
                }
            },
            onLongClick = { /* no-op: không dùng chọn nhiều ở Favorites */ },
            toggleSelect = { /* no-op */ }
        )
        rv.adapter = adapter

        // Quan sát favorites và render danh sách (lifecycle-aware)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                favRepo.favoritesFlow.collectLatest { set ->
                    renderFavorites(set)
                }
            }
        }
    }

    private suspend fun renderFavorites(set: Set<String>) {
        val uris = set.map { Uri.parse(it) }.toSet()
        val list = withContext(Dispatchers.IO) {
            mediaSource.queryByUris(uris).map { it.copy(isFavorite = true) }
        }
        adapter.submitList(list)
    }

    private fun spanForCurrentConfig(): Int {
        val isLandscape = resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE
        return if (isLandscape) 5 else 3
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
