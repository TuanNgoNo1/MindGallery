package com.example.mindgallery.viewer

import android.net.Uri
import android.os.Bundle
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.load
import com.example.mindgallery.R
import android.widget.TextView //overlay metadata

class ViewerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_viewer)

        val uriStr = intent.getStringExtra("uri") ?: return
        val type = intent.getStringExtra("type") ?: "image"
        val uri = Uri.parse(uriStr)

        val imageView = findViewById<ImageView>(R.id.fullImage)
        val playerView = findViewById<PlayerView>(R.id.playerView)

        if (type == "video") {
            imageView.visibility = ImageView.GONE
            playerView.visibility = PlayerView.VISIBLE

            player = ExoPlayer.Builder(this).build().also { p ->
                playerView.player = p
                p.setMediaItem(MediaItem.fromUri(uri))
                p.prepare()
                p.playWhenReady = true
            }
        } else {
            playerView.visibility = PlayerView.GONE
            imageView.visibility = ImageView.VISIBLE
            imageView.load(uri) { crossfade(true) }
        }

        // Sau khi xử lý ảnh hoặc video
        val overlay = findViewById<TextView>(R.id.metaOverlay)

        // Giả lập thông tin meta tạm thời (sẽ thay bằng metadata thực sau)
        overlay.text = "20 Oct 2025 · Hà Nội · 10:45 AM"
        overlay.alpha = 0.9f
    }

    override fun onPause() {
        super.onPause()
        player?.pause()
    }
    
    override fun onDestroy() {
        super.onDestroy()
        player?.release()
        player = null
    }
}
