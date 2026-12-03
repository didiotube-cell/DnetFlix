package br.com.streamhub

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load

class Card(val title: String, val poster: String, val kind: Int, val data: Any)

class Row(val title: String, val cards: List<Card>, val wide: Boolean)

class CardAdapter(
    private val cards: List<Card>,
    private val wide: Boolean,
    private val click: (Card) -> Unit
) : RecyclerView.Adapter<CardAdapter.VH>() {

    class VH(val root: FrameLayout, val img: ImageView, val label: TextView) : RecyclerView.ViewHolder(root) {
        var noPoster = false
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val c = parent.context
        val w = Ui.dp(c, if (wide) 240f else 160f)
        val h = Ui.dp(c, if (wide) 135f else 240f)
        val m = Ui.dp(c, 6f)
        val root = FrameLayout(c)
        root.layoutParams = RecyclerView.LayoutParams(w, h).apply { setMargins(m, m, m, m) }
        root.isFocusable = true
        root.isClickable = true
        root.background = Ui.rect(c, Ui.CARD, 6f)
        root.foreground = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), Ui.rect(c, Color.TRANSPARENT, 6f, Color.WHITE))
            addState(intArrayOf(), Ui.rect(c, Color.TRANSPARENT, 6f))
        }
        val img = ImageView(c)
        img.scaleType = if (wide) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
        if (wide) img.setPadding(m * 2, m * 2, m * 2, m * 2)
        root.addView(img, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))
        val label = TextView(c)
        label.setTextColor(Color.WHITE)
        label.textSize = 13f
        label.maxLines = 2
        label.setBackgroundColor(0xCC000000.toInt())
        label.setPadding(m, m, m, m)
        root.addView(label, FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM))
        val vh = VH(root, img, label)
        root.setOnFocusChangeListener { v, f ->
            v.animate().scaleX(if (f) 1.12f else 1f).scaleY(if (f) 1.12f else 1f).setDuration(140).start()
            v.elevation = if (f) Ui.dp(c, 12f).toFloat() else 0f
            label.visibility = if (f || vh.noPoster) View.VISIBLE else View.GONE
        }
        return vh
    }

    override fun onBindViewHolder(h: VH, i: Int) {
        val cd = cards[i]
        h.label.text = cd.title
        h.noPoster = cd.poster.isEmpty()
        h.label.visibility = if (h.noPoster || h.root.isFocused) View.VISIBLE else View.GONE
        if (cd.poster.isNotEmpty()) h.img.load(cd.poster) { crossfade(true) } else h.img.setImageDrawable(null)
        h.root.setOnClickListener { click(cd) }
    }

    override fun getItemCount() = cards.size
}

class RowsAdapter(
    private val hero: Card?,
    private val rows: List<Row>,
    private val click: (Card) -> Unit,
    private val play: (Card) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    class RowVH(val root: LinearLayout, val title: TextView, val list: RecyclerView) : RecyclerView.ViewHolder(root)
    class HeroVH(
        val root: FrameLayout, val img: ImageView, val title: TextView, val meta: TextView,
        val plot: TextView, val play: TextView, val info: TextView
    ) : RecyclerView.ViewHolder(root)

    private val off: Int get() = if (hero != null) 1 else 0

    override fun getItemViewType(position: Int) = if (hero != null && position == 0) 0 else 1

    override fun getItemCount() = rows.size + off

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val c = parent.context
        val dm = c.resources.displayMetrics
        if (viewType == 0) {
            val hgt = (dm.heightPixels * 0.66f).toInt()
            val root = FrameLayout(c)
            root.layoutParams = RecyclerView.LayoutParams(Ui.MATCH, hgt)
            // imagem à direita, esmaecendo para a esquerda e para baixo
            val img = ImageView(c)
            img.scaleType = ImageView.ScaleType.CENTER_CROP
            root.addView(img, FrameLayout.LayoutParams((dm.widthPixels * 0.58f).toInt(), Ui.MATCH, Gravity.END))
            val left = View(c)
            left.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Ui.BG, 0xCC141414.toInt(), 0x00141414))
            root.addView(left, FrameLayout.LayoutParams((dm.widthPixels * 0.7f).toInt(), Ui.MATCH, Gravity.START))
            val bottom = View(c)
            bottom.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x00141414, Ui.BG))
            root.addView(bottom, FrameLayout.LayoutParams(Ui.MATCH, (hgt * 0.35f).toInt(), Gravity.BOTTOM))

            val col = LinearLayout(c)
            col.orientation = LinearLayout.VERTICAL
            col.setPadding(Ui.dp(c, 48f), 0, 0, Ui.dp(c, 22f))
            val title = Ui.text(c, "", 40f, true, Color.WHITE)
            title.maxLines = 2
            col.addView(title)
            val meta = Ui.text(c, "", 15f, true, 0xFFB3B3B3.toInt())
            meta.setPadding(0, Ui.dp(c, 6f), 0, Ui.dp(c, 6f))
            col.addView(meta)
            val plot = Ui.text(c, "", 16f, false, 0xFFE5E5E5.toInt())
            plot.maxLines = 3
            col.addView(plot)
            val btns = LinearLayout(c)
            btns.orientation = LinearLayout.HORIZONTAL
            btns.setPadding(0, Ui.dp(c, 16f), 0, 0)
            val pb = Ui.heroBtn(c, "▶  Assistir", true) { }
            val ib = Ui.heroBtn(c, "ⓘ  Mais informações", false) { }
            btns.addView(pb)
            btns.addView(ib, LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP).apply { leftMargin = Ui.dp(c, 12f) })
            col.addView(btns)
            root.addView(col, FrameLayout.LayoutParams((dm.widthPixels * 0.5f).toInt(), Ui.WRAP, Gravity.BOTTOM or Gravity.START))
            return HeroVH(root, img, title, meta, plot, pb, ib)
        }
        val root = LinearLayout(c)
        root.orientation = LinearLayout.VERTICAL
        root.layoutParams = RecyclerView.LayoutParams(Ui.MATCH, Ui.WRAP)
        root.clipChildren = false
        val title = Ui.text(c, "", 20f, true, 0xFFE5E5E5.toInt())
        title.setPadding(Ui.dp(c, 48f), Ui.dp(c, 12f), Ui.dp(c, 16f), Ui.dp(c, 2f))
        root.addView(title)
        val list = RecyclerView(c)
        list.layoutManager = LinearLayoutManager(c, LinearLayoutManager.HORIZONTAL, false)
        list.clipChildren = false
        list.clipToPadding = false
        list.setPadding(Ui.dp(c, 42f), Ui.dp(c, 10f), Ui.dp(c, 42f), Ui.dp(c, 14f))
        root.addView(list, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        return RowVH(root, title, list)
    }

    override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
        if (h is HeroVH && hero != null) {
            h.title.text = hero.title
            val itm = hero.data as? Item
            val kindName = when (hero.kind) { K_LIVE -> "Canal ao vivo"; K_MOVIE -> "Filme"; else -> "Série" }
            h.meta.text = listOf(kindName, itm?.group ?: "", itm?.rating ?: "")
                .filter { x -> x.isNotEmpty() && x != "0" }.joinToString("  ·  ")
            h.plot.text = itm?.plot ?: ""
            h.plot.visibility = if (h.plot.text.isEmpty()) View.GONE else View.VISIBLE
            if (hero.poster.isNotEmpty()) h.img.load(hero.poster) { crossfade(true) } else h.img.setImageDrawable(null)
            h.play.setOnClickListener { play(hero) }
            h.info.setOnClickListener { click(hero) }
        } else if (h is RowVH) {
            val r = rows[position - off]
            h.title.text = r.title
            h.list.adapter = CardAdapter(r.cards, r.wide, click)
        }
    }
}
