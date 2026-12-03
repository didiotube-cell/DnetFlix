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
    private val click: (Card) -> Unit,
    private val onFocus: ((Card) -> Unit)? = null
) : RecyclerView.Adapter<CardAdapter.VH>() {

    class VH(val root: FrameLayout, val img: ImageView, val label: TextView) : RecyclerView.ViewHolder(root) {
        var noPoster = false
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val c = parent.context
        val w = Ui.dp(c, if (wide) 176f else 116f)
        val h = Ui.dp(c, if (wide) 99f else 174f)
        val m = Ui.dp(c, 5f)
        val root = FrameLayout(c)
        root.layoutParams = RecyclerView.LayoutParams(w, h).apply { setMargins(m, m, m, m) }
        root.isFocusable = true
        root.isClickable = true
        root.background = Ui.rect(c, Ui.CARD, 5f)
        root.foreground = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), Ui.rect(c, Color.TRANSPARENT, 5f, Color.WHITE))
            addState(intArrayOf(), Ui.rect(c, Color.TRANSPARENT, 5f))
        }
        val img = ImageView(c)
        img.scaleType = if (wide) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
        if (wide) img.setPadding(m * 2, m * 2, m * 2, m * 2)
        root.addView(img, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))
        val label = TextView(c)
        label.setTextColor(Color.WHITE)
        label.textSize = 11f
        label.maxLines = 2
        label.setBackgroundColor(0xCC000000.toInt())
        label.setPadding(m, m, m, m)
        root.addView(label, FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM))
        val vh = VH(root, img, label)
        root.setOnFocusChangeListener { v, f ->
            v.animate().scaleX(if (f) 1.1f else 1f).scaleY(if (f) 1.1f else 1f).setDuration(140).start()
            v.elevation = if (f) Ui.dp(c, 12f).toFloat() else 0f
            label.visibility = if (f || vh.noPoster) View.VISIBLE else View.GONE
            if (f) {
                val pos = vh.adapterPosition
                if (pos != RecyclerView.NO_POSITION) onFocus?.invoke(cards[pos])
            }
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
    private var hero: Card?,
    private val rows: List<Row>,
    private val click: (Card) -> Unit,
    private val onFocus: (Card) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    class RowVH(val root: LinearLayout, val title: TextView, val list: RecyclerView) : RecyclerView.ViewHolder(root)
    class HeroVH(
        val root: FrameLayout, val img: ImageView, val tag: TextView, val title: TextView,
        val meta: TextView, val plot: TextView
    ) : RecyclerView.ViewHolder(root)

    private var heroVH: HeroVH? = null
    val hasHero: Boolean get() = hero != null
    private val off: Int get() = if (hero != null) 1 else 0

    override fun getItemViewType(position: Int) = if (hero != null && position == 0) 0 else 1

    override fun getItemCount() = rows.size + off

    /** O destaque acompanha o cartão selecionado (como nas TVs de streaming). */
    fun setHero(c: Card) {
        if (hero == null) return
        hero = c
        heroVH?.let { bindHero(it, c) }
    }

    private fun bindHero(h: HeroVH, hr: Card) {
        val itm = hr.data as? Item
        h.tag.text = when (hr.kind) {
            K_LIVE -> "C A N A L   A O   V I V O"
            K_MOVIE -> "F I L M E"
            else -> "S É R I E"
        }
        h.title.text = hr.title
        h.meta.text = listOf(itm?.rating ?: "", itm?.group ?: "").filter { x -> x.isNotEmpty() && x != "0" }.joinToString("  ·  ")
        h.plot.text = itm?.plot ?: ""
        h.plot.visibility = if (h.plot.text.isEmpty()) View.GONE else View.VISIBLE
        val url = (itm?.backdrop ?: "").ifEmpty { hr.poster }
        if (url.isNotEmpty()) h.img.load(url) { crossfade(true) } else h.img.setImageDrawable(null)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val c = parent.context
        val dm = c.resources.displayMetrics
        if (viewType == 0) {
            val hgt = (dm.heightPixels * 0.54f).toInt()
            val root = FrameLayout(c)
            root.layoutParams = RecyclerView.LayoutParams(Ui.MATCH, hgt)
            val img = ImageView(c)
            img.scaleType = ImageView.ScaleType.CENTER_CROP
            root.addView(img, FrameLayout.LayoutParams((dm.widthPixels * 0.74f).toInt(), Ui.MATCH, Gravity.END))
            val left = View(c)
            left.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Ui.BG, 0xD9141414.toInt(), 0x00141414))
            root.addView(left, FrameLayout.LayoutParams((dm.widthPixels * 0.78f).toInt(), Ui.MATCH, Gravity.START))
            val bottom = View(c)
            bottom.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x00141414, Ui.BG))
            root.addView(bottom, FrameLayout.LayoutParams(Ui.MATCH, (hgt * 0.4f).toInt(), Gravity.BOTTOM))

            val col = LinearLayout(c)
            col.orientation = LinearLayout.VERTICAL
            col.setPadding(Ui.dp(c, Ui.LEFT + 16f), 0, 0, Ui.dp(c, 8f))
            val tag = Ui.text(c, "", 11f, true, 0xFFB3B3B3.toInt())
            col.addView(tag)
            val title = Ui.text(c, "", 34f, true, Color.WHITE)
            title.maxLines = 2
            title.setPadding(0, Ui.dp(c, 4f), 0, Ui.dp(c, 4f))
            col.addView(title)
            val meta = Ui.text(c, "", 14f, true, 0xFFB3B3B3.toInt())
            meta.setPadding(0, 0, 0, Ui.dp(c, 6f))
            col.addView(meta)
            val plot = Ui.text(c, "", 15f, false, 0xFFE5E5E5.toInt())
            plot.maxLines = 3
            col.addView(plot)
            root.addView(col, FrameLayout.LayoutParams((dm.widthPixels * 0.5f).toInt(), Ui.WRAP, Gravity.BOTTOM or Gravity.START))
            return HeroVH(root, img, tag, title, meta, plot)
        }
        val root = LinearLayout(c)
        root.orientation = LinearLayout.VERTICAL
        root.layoutParams = RecyclerView.LayoutParams(Ui.MATCH, Ui.WRAP)
        root.clipChildren = false
        val title = Ui.text(c, "", 18f, true, 0xFFE5E5E5.toInt())
        title.setPadding(Ui.dp(c, Ui.LEFT + 16f), Ui.dp(c, 8f), Ui.dp(c, 16f), Ui.dp(c, 0f))
        root.addView(title)
        val list = RecyclerView(c)
        list.layoutManager = LinearLayoutManager(c, LinearLayoutManager.HORIZONTAL, false)
        list.clipChildren = false
        list.clipToPadding = false
        list.setPadding(Ui.dp(c, Ui.LEFT + 11f), Ui.dp(c, 8f), Ui.dp(c, 40f), Ui.dp(c, 12f))
        root.addView(list, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        return RowVH(root, title, list)
    }

    override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
        val hr = hero
        if (h is HeroVH && hr != null) {
            heroVH = h
            bindHero(h, hr)
        } else if (h is RowVH) {
            val r = rows[position - off]
            h.title.text = r.title
            h.list.adapter = CardAdapter(r.cards, r.wide, click, onFocus)
        }
    }
}
