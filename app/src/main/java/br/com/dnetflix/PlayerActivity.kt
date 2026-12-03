package br.com.dnetflix

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Player em tela cheia para a TV: legenda, áudio, qualidade, proporção, zapear canais e continuar de onde parou. */
class PlayerActivity : Activity() {
    private var player: ExoPlayer? = null
    private lateinit var pv: PlayerView
    private lateinit var top: LinearLayout
    private lateinit var bar: LinearLayout
    private lateinit var titleV: TextView
    private lateinit var viaV: TextView
    private lateinit var infoV: TextView
    private val ui = Handler(Looper.getMainLooper())
    private var item: Item? = null
    private var triedAlt = false
    private var progKey = ""
    private var live = false
    private var resizeIdx = 0

    private val saver = object : Runnable {
        override fun run() { save(); ui.postDelayed(this, 10000) }
    }

    private fun dp(v: Float) = Ui.dp(this, v)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        if (Play.queue.isEmpty()) { finish(); return }

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)

        pv = PlayerView(this)
        pv.useController = true
        pv.controllerShowTimeoutMs = 4000
        pv.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        root.addView(pv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // faixa de cima: título, origem (servidor ou P2P) e guia de programação
        top = LinearLayout(this)
        top.orientation = LinearLayout.VERTICAL
        top.setPadding(dp(30f), dp(18f), dp(30f), dp(40f))
        top.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xCC000000.toInt(), 0x00000000))
        titleV = Ui.text(this, "", 22f, Color.WHITE, true)
        viaV = Ui.text(this, "", 13f, Ui.GRAY)
        infoV = Ui.text(this, "", 14f, 0xFFE5E5E5.toInt())
        top.addView(titleV)
        top.addView(viaV)
        top.addView(infoV)
        root.addView(top, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))

        // botões: áudio, legendas, qualidade, proporção (e canal anterior/próximo nos canais ao vivo)
        bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setPadding(dp(30f), 0, dp(30f), dp(70f))
        addBtn("Áudio") { pick(C.TRACK_TYPE_AUDIO, "Áudio") }
        addBtn("Legendas") { pick(C.TRACK_TYPE_TEXT, "Legendas") }
        addBtn("Qualidade") { pick(C.TRACK_TYPE_VIDEO, "Qualidade") }
        addBtn("Proporção") { cycleResize() }
        if (Play.queue[Play.index.coerceIn(0, Play.queue.size - 1)].kind == 0 && Play.queue.size > 1) {
            addBtn("◀ Canal") { zap(-1) }
            addBtn("Canal ▶") { zap(1) }
        }
        root.addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        setContentView(root)

        pv.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { vis ->
            val v = if (vis == View.VISIBLE) View.VISIBLE else View.GONE
            top.visibility = v
            bar.visibility = v
        })

        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(Net.UA)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(30000)
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(http))
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { onFail() }
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) nextEpisode() }
        })
        pv.player = p
        player = p
        startCurrent()
    }

    private fun addBtn(label: String, click: () -> Unit) {
        val b = Ui.pill(this, label, false, click)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.rightMargin = dp(10f)
        bar.addView(b, lp)
    }

    // ---- começar a tocar ----
    private fun startCurrent() {
        val q = Play.queue
        val i = q[Play.index.coerceIn(0, q.size - 1)]
        item = i
        live = i.kind == 0
        val s = Play.series
        if (Play.eps.isNotEmpty() && s != null) {
            val ep = Play.eps[Play.epIndex.coerceIn(0, Play.eps.size - 1)]
            begin(ep.url, "${s.title}  ·  T${ep.season} E${ep.num}", s.key + "|" + ep.id)
        } else begin(i.url, i.title, i.key)
    }

    private fun begin(raw: String, title: String, key: String) {
        triedAlt = false
        progKey = key
        titleV.text = title
        viaV.text = if (P2p.isP2p(raw)) "Via: rede P2P" else "Via: servidor"
        infoV.text = ""
        val url = P2p.resolve(raw)
        if (url == null) {
            infoV.text = "Este canal usa P2P. Configure o motor P2P em Ajustes (gateway)."
            pv.showController()
            return
        }
        play(url)
        loadEpg()
    }

    private fun play(url: String) {
        val p = player ?: return
        p.setMediaItem(MediaItem.fromUri(url))
        val pr = if (!live) Store.progress(Play.listId, progKey) else null
        if (pr != null && pr[0] > 10000 && (pr[1] <= 0 || pr[0] < pr[1] * 0.95)) p.seekTo(pr[0])
        p.prepare()
        p.playWhenReady = true
    }

    /** Se o .m3u8 do canal falhar, tenta o .ts (plano B); senão, avisa. */
    private fun onFail() {
        val alt = item?.alt ?: ""
        if (live && !triedAlt && alt.isNotEmpty()) {
            triedAlt = true
            play(alt)
            return
        }
        infoV.text = "Não foi possível reproduzir. Aperte OK e tente de novo."
        pv.showController()
    }

    private fun loadEpg() {
        val i = item ?: return
        val xt = Play.xt ?: return
        if (!live) return
        val my = i.id
        Thread {
            val e = xt.epg(my)
            if (e.isNotEmpty()) runOnUiThread {
                if (item?.id != my || isDestroyed) return@runOnUiThread
                val f = SimpleDateFormat("HH:mm", Locale.getDefault())
                val now = e[0]
                var t = "Agora: ${now.first} (${f.format(Date(now.second))}–${f.format(Date(now.third))})"
                if (e.size > 1) t += "     A seguir: ${e[1].first}"
                infoV.text = t
            }
        }.start()
    }

    // ---- controles ----
    private fun pick(type: Int, title: String) {
        val p = player ?: return
        try {
            val b = TrackSelectionDialogBuilder(this, title, p, type)
            if (type == C.TRACK_TYPE_TEXT) b.setShowDisableOption(true)
            b.build().show()
        } catch (e: Exception) { }
    }

    private fun cycleResize() {
        val modes = intArrayOf(AspectRatioFrameLayout.RESIZE_MODE_FIT, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, AspectRatioFrameLayout.RESIZE_MODE_FILL)
        resizeIdx = (resizeIdx + 1) % modes.size
        pv.resizeMode = modes[resizeIdx]
        infoV.text = "Proporção: " + arrayOf("original", "ampliar (corta as bordas)", "esticar")[resizeIdx]
    }

    private fun zap(d: Int) {
        val n = Play.queue.size
        if (n < 2 || !live) return
        save()
        Play.index = (Play.index + d + n) % n
        startCurrent()
        pv.showController()
    }

    private fun nextEpisode() {
        if (Play.eps.isNotEmpty() && Play.epIndex + 1 < Play.eps.size) {
            save()
            Play.epIndex++
            startCurrent()
        }
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN) {
            when (e.keyCode) {
                KeyEvent.KEYCODE_CHANNEL_UP -> { zap(1); return true }
                KeyEvent.KEYCODE_CHANNEL_DOWN -> { zap(-1); return true }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN ->
                    if (live && !pv.isControllerFullyVisible) { zap(if (e.keyCode == KeyEvent.KEYCODE_DPAD_UP) -1 else 1); return true }
            }
        }
        return super.dispatchKeyEvent(e)
    }

    // ---- continuar de onde parou ----
    private fun save() {
        val p = player ?: return
        if (live || progKey.isEmpty()) return
        val dur = p.duration
        if (dur > 0 && p.currentPosition > 0) Store.saveProgress(Play.listId, progKey, p.currentPosition, dur)
    }

    override fun onStart() { super.onStart(); ui.postDelayed(saver, 10000) }

    override fun onStop() {
        super.onStop()
        ui.removeCallbacks(saver)
        save()
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
        player = null
    }
}
