package br.com.streamhub

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

class PlayerActivity : Activity() {

    companion object {
        fun start(c: Context, key: String, title: String, poster: String, url: String, kind: Int) {
            c.startActivity(Intent(c, PlayerActivity::class.java)
                .putExtra("key", key).putExtra("title", title).putExtra("poster", poster)
                .putExtra("url", url).putExtra("kind", kind))
        }
    }

    private var player: ExoPlayer? = null
    private lateinit var view: PlayerView
    private lateinit var err: TextView
    private lateinit var overlay: LinearLayout
    private var key = ""
    private var title = ""
    private var poster = ""
    private var url = ""
    private var kind = K_MOVIE
    private val cands = ArrayList<MediaItem>()
    private var idx = 0
    private var aspect = 0

    private val saver = object : Runnable {
        override fun run() {
            save()
            Net.ui.postDelayed(this, 5000)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        key = intent.getStringExtra("key") ?: ""
        title = intent.getStringExtra("title") ?: ""
        poster = intent.getStringExtra("poster") ?: ""
        url = intent.getStringExtra("url") ?: ""
        kind = intent.getIntExtra("kind", K_MOVIE)

        cands.add(MediaItem.fromUri(url))
        if (url.contains("/live/") && url.endsWith(".m3u8")) cands.add(MediaItem.fromUri(url.removeSuffix(".m3u8") + ".ts"))
        if (kind == K_LIVE) cands.add(MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8).build())

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        view = PlayerView(this)
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        view.controllerShowTimeoutMs = 4000
        view.isFocusable = true
        root.addView(view, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))

        overlay = LinearLayout(this)
        overlay.orientation = LinearLayout.HORIZONTAL
        overlay.gravity = Gravity.CENTER_VERTICAL
        overlay.setPadding(Ui.dp(this, 16f), Ui.dp(this, 10f), Ui.dp(this, 16f), Ui.dp(this, 10f))
        overlay.setBackgroundColor(0x66000000)
        val tt = Ui.text(this, title, 16f, true, Color.WHITE)
        tt.maxLines = 1
        overlay.addView(tt, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        val modes = intArrayOf(AspectRatioFrameLayout.RESIZE_MODE_FIT, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, AspectRatioFrameLayout.RESIZE_MODE_FILL)
        val names = listOf("Proporção: ajustar", "Proporção: zoom", "Proporção: esticar")
        val ab = Ui.btn(this, names[0]) { }
        ab.setOnClickListener {
            aspect = (aspect + 1) % 3
            view.resizeMode = modes[aspect]
            ab.text = names[aspect]
        }
        overlay.addView(ab)
        root.addView(overlay, FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.TOP))
        view.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
            overlay.visibility = if (v == View.VISIBLE) View.VISIBLE else View.GONE
        })

        err = Ui.text(this, "", 16f, false, Color.WHITE)
        err.gravity = Gravity.CENTER
        err.setBackgroundColor(0xAA000000.toInt())
        err.setPadding(Ui.dp(this, 20f), Ui.dp(this, 14f), Ui.dp(this, 20f), Ui.dp(this, 14f))
        err.visibility = View.GONE
        root.addView(err, FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.CENTER))
        setContentView(root)
        view.post { view.requestFocus() }
    }

    override fun onStart() {
        super.onStart()
        initPlayer()
    }

    override fun onStop() {
        super.onStop()
        save()
        release()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        }
    }

    private fun initPlayer() {
        if (player != null) return
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(UA)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(25000)
        val p = ExoPlayer.Builder(this).setMediaSourceFactory(DefaultMediaSourceFactory(http)).build()
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (idx + 1 < cands.size) {
                    idx++
                    startCand(p, C.TIME_UNSET)
                } else {
                    err.text = "Não foi possível reproduzir.\n" + (error.message ?: "")
                    err.visibility = View.VISIBLE
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) err.visibility = View.GONE
            }
        })
        view.player = p
        player = p
        idx = 0
        val pos = if (kind != K_LIVE) Store.getPos(this, key) else 0L
        startCand(p, if (pos > 10_000) pos else C.TIME_UNSET)
        Net.ui.postDelayed(saver, 5000)
    }

    private fun startCand(p: ExoPlayer, pos: Long) {
        p.setMediaItem(cands[idx], pos)
        p.prepare()
        p.playWhenReady = true
    }

    private fun save() {
        val p = player ?: return
        if (kind == K_LIVE) return
        val pos = p.currentPosition
        val dur = p.duration
        if (pos < 10_000) return
        if (dur > 0 && pos > dur * 0.95) Store.removeHist(this, key)
        else Store.putHist(this, Hist(key, title, poster, url, kind, pos, if (dur > 0) dur else 0L, System.currentTimeMillis()))
        Session.dirty = true
    }

    private fun release() {
        Net.ui.removeCallbacks(saver)
        view.player = null
        player?.release()
        player = null
    }
}
