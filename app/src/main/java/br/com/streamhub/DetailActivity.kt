package br.com.streamhub

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import coil.load

class DetailActivity : Activity() {

    private var item: Item? = null
    private var playBtn: TextView? = null
    private var favBtn: TextView? = null
    private var plotTv: TextView? = null
    private var extraTv: TextView? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val info = Session.info
        val x = Session.catalog?.byKey?.get(intent.getStringExtra("key") ?: "")
        if (x == null || info == null) { finish(); return }
        item = x

        val sc = ScrollView(this)
        sc.setBackgroundColor(Ui.BG)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val pad = Ui.dp(this, 48f)
        col.setPadding(pad, Ui.dp(this, 32f), pad, pad)
        sc.addView(col)

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        val wide = x.kind == K_LIVE
        val poster = ImageView(this)
        poster.scaleType = if (wide) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
        poster.background = Ui.rect(this, Ui.CARD, 8f)
        if (x.poster.isNotEmpty()) poster.load(x.poster)
        head.addView(poster, LinearLayout.LayoutParams(Ui.dp(this, if (wide) 190f else 130f), Ui.dp(this, if (wide) 107f else 195f)))

        val tcol = LinearLayout(this)
        tcol.orientation = LinearLayout.VERTICAL
        tcol.setPadding(Ui.dp(this, 16f), 0, 0, 0)
        tcol.addView(Ui.text(this, x.title, 26f, true, Color.WHITE))
        val kindName = when (x.kind) { K_LIVE -> "Canal ao vivo"; K_MOVIE -> "Filme"; else -> "Série" }
        val meta = listOf(kindName, x.group, x.rating).filter { it.isNotEmpty() && it != "0" }.joinToString("  ·  ")
        val metaTv = Ui.text(this, meta, 14f, false, Ui.DIM)
        metaTv.setPadding(0, Ui.dp(this, 4f), 0, Ui.dp(this, 8f))
        tcol.addView(metaTv)
        val plot = Ui.text(this, x.plot, 15f, false, 0xFFDDDDE6.toInt())
        plotTv = plot
        tcol.addView(plot)
        val extra = Ui.text(this, "", 15f, false, Color.WHITE)
        extra.setPadding(0, Ui.dp(this, 8f), 0, 0)
        extraTv = extra
        tcol.addView(extra)
        head.addView(tcol, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        col.addView(head)

        val btns = LinearLayout(this)
        btns.orientation = LinearLayout.HORIZONTAL
        btns.setPadding(0, Ui.dp(this, 16f), 0, Ui.dp(this, 8f))
        val pb = Ui.btn(this, "Assistir") {
            PlayerActivity.start(this, x.key, x.title, x.poster, x.url, x.kind)
        }
        playBtn = pb
        if (x.direct) btns.addView(pb)
        val fb = Ui.btn(this, "Favorito") {
            Store.toggleFav(this, x.key)
            refreshButtons()
        }
        favBtn = fb
        btns.addView(fb, LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP).apply { if (x.direct) leftMargin = Ui.dp(this@DetailActivity, 10f) })
        btns.addView(Ui.btn(this, "Voltar") { finish() },
            LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP).apply { leftMargin = Ui.dp(this@DetailActivity, 10f) })
        col.addView(btns)
        setContentView(sc)
        refreshButtons()

        if (info.type == "xtream") {
            Net.bg.execute {
                try {
                    when {
                        x.kind == K_MOVIE -> {
                            val t = Loader.vodInfo(info, x)
                            Net.ui.post { if (t.isNotEmpty()) plotTv?.text = t }
                        }
                        x.kind == K_LIVE -> {
                            val e = Loader.epg(info, x)
                            Net.ui.post {
                                if (e.isNotEmpty()) {
                                    extraTv?.text = "Agora:  " + e[0] + (if (e.size > 1) "\n\nDepois:  " + e.drop(1).joinToString("\n") else "")
                                }
                            }
                        }
                        !x.direct -> {
                            val sd = Loader.seriesInfo(info, x)
                            Net.ui.post { showSeries(sd, col, x) }
                        }
                    }
                } catch (e: Exception) {
                    if (!x.direct) Net.ui.post { col.addView(Ui.text(this, "Não consegui carregar os episódios.", 15f, false, Ui.DIM)) }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshButtons()
    }

    private fun refreshButtons() {
        val x = item ?: return
        val pos = Store.getPos(this, x.key)
        playBtn?.text = if (x.kind != K_LIVE && pos > 10_000) "Continuar (" + Ui.fmtTime(pos) + ")" else "Assistir"
        favBtn?.text = if (Store.isFav(this, x.key)) "Remover dos favoritos" else "Favorito"
    }

    private fun showSeries(sd: SeriesData, col: LinearLayout, x: Item) {
        if (sd.plot.isNotEmpty()) plotTv?.text = sd.plot
        if (sd.seasons.isEmpty()) {
            col.addView(Ui.text(this, "Nenhum episódio encontrado.", 15f, false, Ui.DIM))
            return
        }
        val srow = LinearLayout(this)
        srow.orientation = LinearLayout.HORIZONTAL
        val hs = HorizontalScrollView(this)
        hs.addView(srow)
        val eps = LinearLayout(this)
        eps.orientation = LinearLayout.VERTICAL

        fun fill(s: Int) {
            eps.removeAllViews()
            for (e in sd.seasons[s] ?: emptyList()) {
                val pos = Store.getPos(this, e.key)
                val label = "E" + e.num + "  ·  " + e.title + (if (pos > 10_000) "   (parou em " + Ui.fmtTime(pos) + ")" else "")
                val bt = Ui.btn(this, label) {
                    PlayerActivity.start(this, e.key, x.title + " – T" + s + " E" + e.num,
                        e.poster.ifEmpty { x.poster }, e.url, K_SERIES)
                }
                bt.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                eps.addView(bt, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP).apply { topMargin = Ui.dp(this@DetailActivity, 6f) })
            }
        }

        for (s in sd.seasons.keys) {
            srow.addView(Ui.btn(this, "Temporada $s") { fill(s) },
                LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP).apply { rightMargin = Ui.dp(this@DetailActivity, 8f) })
        }
        col.addView(hs)
        col.addView(eps)
        fill(sd.seasons.keys.first())
    }
}
