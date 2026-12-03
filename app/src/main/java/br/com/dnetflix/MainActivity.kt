package br.com.dnetflix

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.util.UUID

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val REQ_FILE = 11

class Row(val title: String, val items: List<Item>, val hero: Boolean = false)

/** Dados da reprodução atual (passados para o PlayerActivity). */
object Play {
    var queue: List<Item> = emptyList()
    var index = 0
    var listId = ""
    var xt: Xt? = null
    var eps: List<Ep> = emptyList()
    var epIndex = 0
    var series: Item? = null
}

class MainActivity : Activity() {
    private var tv = false
    private lateinit var body: FrameLayout
    private lateinit var tabBar: LinearLayout
    private lateinit var busyView: FrameLayout
    private lateinit var busyText: TextView
    private val tabViews = ArrayList<TextView>()
    private val stack = ArrayList<() -> View>()
    private val tabNames = arrayOf("Início", "Canais", "Filmes", "Séries", "Minha lista", "Buscar", "Listas", "Ajustes")
    private var tab = 0
    private var content: Content? = null
    private var lst: Lst? = null
    private var unlocked = false
    private val ui = Handler(Looper.getMainLooper())
    private var pickedFile = ""
    private var pickedLabel: TextView? = null

    private fun dp(v: Float) = Ui.dp(this, v)
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()

    // ================= estrutura da tela =================
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        tv = true
        val root = FrameLayout(this)
        root.setBackgroundColor(Ui.BG)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        body = FrameLayout(this)

        // cabeçalho no estilo Netflix: logo à esquerda, abas, perfil à direita
        tabBar = LinearLayout(this)
        tabBar.orientation = LinearLayout.HORIZONTAL
        tabBar.gravity = Gravity.CENTER_VERTICAL
        tabBar.setPadding(dp(30f), dp(12f), dp(30f), dp(4f))
        val logo = Ui.text(this, "DNETFLIX", 26f, Ui.RED, true)
        logo.typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        logo.letterSpacing = 0.03f
        logo.setPadding(0, 0, dp(26f), 0)
        tabBar.addView(logo)
        for (i in tabNames.indices) {
            val t = Ui.text(this, tabNames[i], 14f, Ui.GRAY, true)
            t.setPadding(dp(13f), dp(10f), dp(13f), dp(10f))
            t.isFocusable = true
            t.isClickable = true
            t.setOnClickListener { selectTab(i) }
            t.setOnFocusChangeListener { _, _ -> styleTabs() }
            tabViews.add(t)
            tabBar.addView(t)
        }
        tabBar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val av = Ui.text(this, Store.profiles()[Store.profile].take(1).uppercase(), 16f, Color.WHITE, true)
        av.gravity = Gravity.CENTER
        av.background = Ui.rect(this, 0xFF2D6AE0.toInt(), 6f)
        tabBar.addView(av, LinearLayout.LayoutParams(dp(34f), dp(34f)))
        col.addView(tabBar, LinearLayout.LayoutParams(MATCH, WRAP))
        col.addView(body, LinearLayout.LayoutParams(MATCH, 0, 1f))
        root.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))

        busyView = FrameLayout(this)
        busyView.setBackgroundColor(0xDD000000.toInt())
        busyView.visibility = View.GONE
        busyView.isClickable = true
        val bc = LinearLayout(this)
        bc.orientation = LinearLayout.VERTICAL
        bc.gravity = Gravity.CENTER
        bc.addView(ProgressBar(this))
        busyText = Ui.text(this, "", 15f)
        busyText.gravity = Gravity.CENTER
        busyText.setPadding(0, dp(14f), 0, 0)
        bc.addView(busyText)
        busyView.addView(bc, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
        root.addView(busyView, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)

        val ls = Store.lists()
        if (ls.isEmpty()) {
            tabBar.visibility = View.GONE
            stack.add { welcomeView() }
            show()
        } else {
            val l = ls.firstOrNull { it.id == Store.current } ?: ls[0]
            openList(l)
        }
    }

    private fun busy(msg: String?) {
        if (msg == null) busyView.visibility = View.GONE else { busyText.text = msg; busyView.visibility = View.VISIBLE }
    }

    private fun show() {
        body.removeAllViews()
        if (stack.isNotEmpty()) body.addView(stack[stack.size - 1](), FrameLayout.LayoutParams(MATCH, MATCH))
        styleTabs()
    }

    private fun push(b: () -> View) { stack.add(b); show() }

    private fun styleTabs() {
        for (i in tabViews.indices) {
            val t = tabViews[i]
            t.setTextColor(if (i == tab) Color.WHITE else Ui.GRAY)
            t.background = if (t.isFocused) Ui.rect(this, 0x33FFFFFF, 6f, Ui.RED, 2f)
            else if (i == tab) Ui.rect(this, 0x22FFFFFF, 6f) else null
        }
    }

    private fun selectTab(i: Int) {
        tab = i
        stack.clear()
        when {
            i >= 6 -> stack.add { if (i == 6) listsView() else settingsView() }
            content == null -> stack.add { messageView("Adicione uma lista para começar", "Abrir Listas") { selectTab(6) } }
            i == 0 -> stack.add { homeView() }
            i == 1 -> stack.add { sectionView(0) }
            i == 2 -> stack.add { sectionView(1) }
            i == 3 -> stack.add { sectionView(2) }
            i == 4 -> stack.add { favView() }
            else -> stack.add { searchView() }
        }
        show()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            busyView.visibility == View.VISIBLE -> {}
            stack.size > 1 -> { stack.removeAt(stack.size - 1); show() }
            tabBar.visibility == View.VISIBLE && tab != 0 && content != null -> selectTab(0)
            else -> finish()
        }
    }

    // ================= abrir lista =================
    private fun openList(l: Lst, force: Boolean = false) {
        lst = l
        Store.current = l.id
        tabBar.visibility = View.VISIBLE
        busy("Carregando ${l.name}…")
        Thread {
            var raw: List<Item>? = if (force) null else Cache.load(this, l.id)
            val cached = raw != null
            var err = ""
            if (raw == null) {
                try {
                    raw = Net.load(this, l)
                    Cache.save(this, l.id, raw)
                    l.updated = System.currentTimeMillis()
                    Store.updateList(l)
                } catch (e: Exception) { err = e.message ?: "erro desconhecido" }
            }
            val c = raw?.let { Content.build(it) }
            runOnUiThread {
                busy(null)
                if (isDestroyed) return@runOnUiThread
                if (c == null) {
                    toast("Não foi possível carregar a lista: $err")
                    content = null
                    selectTab(6)
                } else {
                    content = c
                    selectTab(0)
                    if (cached && System.currentTimeMillis() - l.updated > 6 * 3600 * 1000L) refreshInBackground(l)
                }
            }
        }.start()
    }

    /** Atualização automática: ao abrir, se a lista tem mais de 6 horas, baixa de novo sem atrapalhar. */
    private fun refreshInBackground(l: Lst) {
        Thread {
            try {
                val raw = Net.load(this, l)
                val old = content?.all?.size ?: 0
                Cache.save(this, l.id, raw)
                l.updated = System.currentTimeMillis()
                Store.updateList(l)
                val c = Content.build(raw)
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    content = c
                    val diff = c.all.size - old
                    toast(if (diff > 0) "Lista atualizada: $diff itens novos" else "Lista atualizada")
                    if (tab == 0 && stack.size == 1) selectTab(0)
                }
            } catch (e: Exception) { }
        }.start()
    }

    private fun vis(list: List<Item>): List<Item> = if (Store.parental && !unlocked) list.filter { !Adult.isAdult(it) } else list

    private fun xtOf() = lst?.let { Xt.of(it) }

    // ================= boas-vindas e mensagens =================
    private fun messageView(msg: String, action: String, go: () -> Unit): View {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.gravity = Gravity.CENTER
        val t = Ui.text(this, msg, 18f, Color.WHITE, true)
        t.gravity = Gravity.CENTER
        c.addView(t)
        val b = Ui.pill(this, action, true) { go() }
        val lp = LinearLayout.LayoutParams(WRAP, WRAP)
        lp.topMargin = dp(20f)
        c.addView(b, lp)
        b.post { b.requestFocus() }
        return c
    }

    private fun welcomeView(): View {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.gravity = Gravity.CENTER
        c.setPadding(dp(24f), dp(24f), dp(24f), dp(24f))
        val logo = Ui.text(this, "DNETFLIX", 46f, Ui.RED, true)
        logo.typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        logo.gravity = Gravity.CENTER
        c.addView(logo)
        val sub = Ui.text(this, "Sem cadastro, sem login e sem pagamento. Adicione sua lista e assista.", 16f, Ui.GRAY)
        sub.gravity = Gravity.CENTER
        sub.setPadding(0, dp(8f), 0, dp(28f))
        c.addView(sub)
        val b = Ui.pill(this, "Adicionar Lista", true) { push { addListView(null) } }
        c.addView(b, LinearLayout.LayoutParams(WRAP, WRAP))
        b.post { b.requestFocus() }
        return c
    }

    // ================= linhas estilo Netflix =================
    private fun rowsView(rows: List<Row>): View {
        val rv = RecyclerView(this)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = RowsAdapter(rows)
        rv.setItemViewCacheSize(6)
        rv.clipToPadding = false
        rv.setPadding(0, 0, 0, dp(24f))
        return rv
    }

    private fun heroItem(c: Content): Item? {
        val pool = vis(c.movies + c.series).filter { it.logo.startsWith("http") }
        return if (pool.isNotEmpty()) pool[(System.currentTimeMillis() / 3600000L % pool.size).toInt()] else vis(c.live).firstOrNull()
    }

    private fun homeView(): View {
        val c = content ?: return View(this)
        val l = lst
        val rows = ArrayList<Row>()
        heroItem(c)?.let { rows.add(Row("", listOf(it), true)) }
        if (l != null) {
            val h = Store.recent(l.id).mapNotNull { c.index[it] }
            if (vis(h).isNotEmpty()) rows.add(Row("Continuar assistindo", vis(h)))
        }
        if (c.live.isNotEmpty()) rows.add(Row("Canais ao vivo", vis(c.live).take(40)))
        if (c.movies.isNotEmpty()) rows.add(Row("Filmes", vis(c.movies).take(40)))
        if (c.series.isNotEmpty()) rows.add(Row("Séries", vis(c.series).take(40)))
        val recent = vis(c.movies + c.series)
        if (recent.isNotEmpty()) rows.add(Row("Em alta / Recentes", recent.takeLast(40).reversed()))
        for ((name, items) in c.cats(vis(c.movies)).entries.take(5)) rows.add(Row("Filmes · $name", items.take(40)))
        for ((name, items) in c.cats(vis(c.series)).entries.take(5)) rows.add(Row("Séries · $name", items.take(40)))
        if (rows.isEmpty()) return messageView("Nenhum conteúdo disponível", "Abrir Listas") { selectTab(6) }
        return rowsView(rows)
    }

    private fun sectionView(kind: Int): View {
        val c = content ?: return View(this)
        val all = vis(when (kind) { 0 -> c.live; 1 -> c.movies; else -> c.series })
        if (all.isEmpty()) return messageView("Nada por aqui nesta lista", "Abrir Listas") { selectTab(6) }
        val rows = ArrayList<Row>()
        for ((name, items) in c.cats(all)) rows.add(Row(name, items.take(80)))
        return rowsView(rows)
    }

    private fun favView(): View {
        val c = content ?: return View(this)
        val l = lst ?: return View(this)
        val favs = Store.favs(l.id).mapNotNull { c.index[it] }.let { vis(it) }
        if (favs.isEmpty()) return messageView("Você ainda não tem favoritos", "Ir para o Início") { selectTab(0) }
        val rows = ArrayList<Row>()
        val live = favs.filter { it.kind == 0 }
        val mov = favs.filter { it.kind == 1 }
        val ser = favs.filter { it.kind == 2 }
        if (live.isNotEmpty()) rows.add(Row("Canais", live))
        if (mov.isNotEmpty()) rows.add(Row("Filmes", mov))
        if (ser.isNotEmpty()) rows.add(Row("Séries", ser))
        return rowsView(rows)
    }

    private fun searchView(): View {
        val c = content ?: return View(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16f), dp(12f), dp(16f), 0)
        val et = EditText(this)
        et.hint = "Buscar canal, filme, série ou categoria"
        et.setHintTextColor(Ui.GRAY)
        et.setTextColor(Color.WHITE)
        et.setSingleLine()
        et.background = Ui.rect(this, Ui.CARD, 8f)
        et.setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
        col.addView(et, LinearLayout.LayoutParams(MATCH, WRAP))
        val grid = RecyclerView(this)
        val span = if (tv) 6 else 3
        grid.layoutManager = GridLayoutManager(this, span)
        grid.clipToPadding = false
        grid.setPadding(0, dp(12f), 0, dp(24f))
        col.addView(grid, LinearLayout.LayoutParams(MATCH, 0, 1f))
        val run = Runnable {
            val q = et.text.toString().trim().lowercase()
            if (q.length < 2) { grid.adapter = null; return@Runnable }
            val res = vis(c.all).filter { it.title.lowercase().contains(q) || it.cat.lowercase().contains(q) }.take(150)
            grid.adapter = CardsAdapter(res, true)
        }
        et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c2: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c2: Int) {}
            override fun afterTextChanged(s: Editable?) { ui.removeCallbacks(run); ui.postDelayed(run, 350) }
        })
        return col
    }

    // ---- adaptadores ----
    private inner class RowsAdapter(val rows: List<Row>) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemViewType(position: Int) = if (rows[position].hero) 0 else 1
        override fun getItemCount() = rows.size

        override fun onCreateViewHolder(parent: ViewGroup, type: Int): RecyclerView.ViewHolder {
            if (type == 0) {
                val f = FrameLayout(this@MainActivity)
                f.layoutParams = RecyclerView.LayoutParams(MATCH, dp(250f))
                return object : RecyclerView.ViewHolder(f) {}
            }
            val col = LinearLayout(this@MainActivity)
            col.orientation = LinearLayout.VERTICAL
            col.layoutParams = RecyclerView.LayoutParams(MATCH, WRAP)
            val title = Ui.text(this@MainActivity, "", 17f, Color.WHITE, true)
            title.setPadding(dp(16f), dp(16f), dp(16f), dp(6f))
            col.addView(title)
            val rv = RecyclerView(this@MainActivity)
            rv.layoutManager = LinearLayoutManager(this@MainActivity, LinearLayoutManager.HORIZONTAL, false)
            rv.clipToPadding = false
            rv.setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
            rv.isFocusable = false
            col.addView(rv, LinearLayout.LayoutParams(MATCH, WRAP))
            return object : RecyclerView.ViewHolder(col) {}
        }

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, p: Int) {
            val r = rows[p]
            if (r.hero) { bindHero(h.itemView as FrameLayout, r.items[0]); return }
            val col = h.itemView as LinearLayout
            (col.getChildAt(0) as TextView).text = r.title
            (col.getChildAt(1) as RecyclerView).adapter = CardsAdapter(r.items, false)
        }
    }

    private fun bindHero(f: FrameLayout, it: Item) {
        f.removeAllViews()
        val img = ImageView(this)
        img.scaleType = ImageView.ScaleType.CENTER_CROP
        f.addView(img, FrameLayout.LayoutParams(MATCH, MATCH))
        Img.load(it.logo, img, 800)
        val shade = View(this)
        shade.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFF0B0B0F.toInt(), 0xAA0B0B0F.toInt(), 0x110B0B0F))
        f.addView(shade, FrameLayout.LayoutParams(MATCH, MATCH))
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.gravity = Gravity.BOTTOM
        c.setPadding(dp(20f), dp(12f), dp(20f), dp(20f))
        val t = Ui.text(this, it.title, 34f, Color.WHITE, true)
        t.maxLines = 2
        c.addView(t, LinearLayout.LayoutParams(dp(430f), WRAP))
        val kind = when (it.kind) { 0 -> "Canal ao vivo"; 1 -> "Filme"; else -> "Série" }
        c.addView(Ui.text(this, kind + (if (it.rating.isNotEmpty() && it.rating != "0") "  ·  ★ ${it.rating}" else ""), 13f, Ui.GRAY))
        if (it.plot.isNotEmpty()) {
            val d = Ui.text(this, it.plot, 13f, 0xFFE5E5E5.toInt())
            d.maxLines = 3
            d.setPadding(0, dp(6f), 0, 0)
            c.addView(d, LinearLayout.LayoutParams(dp(430f), WRAP))
        }
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(0, dp(12f), 0, 0)
        row.addView(Ui.pill(this, "▶  Assistir", true) { if (it.kind == 0) playLive(it, listOf(it)) else push { detailsView(it, true) } })
        val more = Ui.pill(this, "Mais informações", false) { openItem(it, listOf(it)) }
        val lp = LinearLayout.LayoutParams(WRAP, WRAP)
        lp.leftMargin = dp(10f)
        row.addView(more, lp)
        c.addView(row)
        f.addView(c, FrameLayout.LayoutParams(MATCH, MATCH))
        row.post { row.getChildAt(0).requestFocus() }
    }

    private inner class CardVH(val root: FrameLayout) : RecyclerView.ViewHolder(root) {
        val img = root.getChildAt(0) as ImageView
        val label = root.getChildAt(1) as TextView
    }

    private inner class CardsAdapter(val items: List<Item>, val grid: Boolean) : RecyclerView.Adapter<CardVH>() {
        private val live = items.firstOrNull()?.kind == 0
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(parent: ViewGroup, type: Int): CardVH {
            val w = if (live) dp(150f) else dp(108f)
            val h = if (live) dp(88f) else dp(160f)
            val f = FrameLayout(this@MainActivity)
            val lp: ViewGroup.LayoutParams = if (grid) RecyclerView.LayoutParams(MATCH, h + dp(10f)) else RecyclerView.LayoutParams(w, h)
            if (!grid) (lp as RecyclerView.LayoutParams).setMargins(dp(5f), dp(3f), dp(5f), dp(3f))
            else (lp as RecyclerView.LayoutParams).setMargins(dp(4f), dp(4f), dp(4f), dp(4f))
            f.layoutParams = lp
            f.background = Ui.rect(this@MainActivity, Ui.CARD, 8f)
            f.isFocusable = true
            f.isClickable = true
            val img = ImageView(this@MainActivity)
            img.scaleType = if (live) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
            if (live) img.setPadding(dp(14f), dp(10f), dp(14f), dp(22f))
            f.addView(img, FrameLayout.LayoutParams(MATCH, MATCH))
            val label = Ui.text(this@MainActivity, "", 11f, Color.WHITE, true)
            label.maxLines = 2
            label.setPadding(dp(6f), dp(14f), dp(6f), dp(4f))
            label.background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xEE000000.toInt(), 0x00000000))
            f.addView(label, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
            f.setOnFocusChangeListener { v, focus ->
                val s = if (focus) 1.08f else 1f
                v.animate().scaleX(s).scaleY(s).setDuration(110).start()
                v.foreground = if (focus) Ui.rect(this@MainActivity, 0x00000000, 8f, Color.WHITE, 2.5f) else null
                if (focus) v.elevation = 12f else v.elevation = 0f
            }
            return CardVH(f)
        }

        override fun onBindViewHolder(h: CardVH, p: Int) {
            val x = items[p]
            Img.load(x.logo, h.img, if (live) 200 else 300)
            h.label.text = x.title
            h.root.setOnClickListener { openItem(x, items) }
        }
    }

    private fun openItem(i: Item, queue: List<Item>) {
        if (i.kind == 0) playLive(i, queue) else push { detailsView(i, false) }
    }

    private fun playLive(i: Item, queue: List<Item>) {
        val l = lst ?: return
        val q = queue.filter { it.kind == 0 }
        Play.queue = if (q.isEmpty()) listOf(i) else q
        Play.index = Play.queue.indexOf(i).coerceAtLeast(0)
        Play.listId = l.id
        Play.xt = xtOf()
        Play.eps = emptyList()
        Play.series = null
        startActivity(Intent(this, PlayerActivity::class.java))
    }

    // ================= detalhes =================
    private fun detailsView(i: Item, autoFocus: Boolean): View {
        val l = lst ?: return View(this)
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(18f), dp(16f), dp(18f), dp(30f))
        sv.addView(col)

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        val poster = ImageView(this)
        poster.scaleType = ImageView.ScaleType.CENTER_CROP
        poster.background = Ui.rect(this, Ui.CARD, 8f)
        Img.load(i.logo, poster, 400)
        top.addView(poster, LinearLayout.LayoutParams(dp(130f), dp(195f)))
        val info = LinearLayout(this)
        info.orientation = LinearLayout.VERTICAL
        info.setPadding(dp(16f), 0, 0, 0)
        info.addView(Ui.text(this, i.title, 24f, Color.WHITE, true))
        val meta = Ui.text(this, (if (i.kind == 1) "Filme" else "Série") + "  ·  " + i.cat + (if (i.rating.isNotEmpty() && i.rating != "0") "  ·  ★ ${i.rating}" else ""), 13f, Ui.GRAY)
        meta.setPadding(0, dp(4f), 0, dp(8f))
        info.addView(meta)
        val plot = Ui.text(this, i.plot.ifEmpty { "Sem sinopse disponível." }, 14f, 0xFFDDDDDD.toInt())
        info.addView(plot)
        top.addView(info, LinearLayout.LayoutParams(0, WRAP, 1f))
        col.addView(top)

        val btns = LinearLayout(this)
        btns.orientation = LinearLayout.HORIZONTAL
        btns.setPadding(0, dp(16f), 0, dp(8f))
        val prog = Store.progress(l.id, i.key)
        val resume = i.kind == 1 && prog != null && prog[0] > 10000
        val play = Ui.pill(this, if (resume) "▶  Continuar de ${fmt(prog!![0])}" else "▶  Assistir", true) { playMovie(i) }
        if (i.kind == 2) play.visibility = View.GONE
        btns.addView(play)
        val fav = Ui.pill(this, if (Store.favs(l.id).contains(i.key)) "★  Nos favoritos" else "☆  Favorito", false) {}
        fav.setOnClickListener {
            val on = Store.toggleFav(l.id, i.key)
            fav.text = if (on) "★  Nos favoritos" else "☆  Favorito"
        }
        val lp = LinearLayout.LayoutParams(WRAP, WRAP)
        lp.leftMargin = dp(10f)
        btns.addView(fav, lp)
        col.addView(btns)
        if (i.kind == 1 || autoFocus) play.post { play.requestFocus() } else fav.post { fav.requestFocus() }

        // detalhes extras (sinopse/duração) e episódios, buscados em segundo plano
        if (i.kind == 1) {
            val xt = xtOf()
            if (xt != null) Thread {
                val o = xt.vodInfo(i.id)
                if (o != null) runOnUiThread {
                    val p = o.optString("plot").ifEmpty { o.optString("description") }
                    if (p.isNotEmpty()) plot.text = p
                    val extra = listOf(o.optString("releasedate").take(4), o.optString("duration"), o.optString("genre")).filter { it.isNotEmpty() }
                    if (extra.isNotEmpty()) meta.text = meta.text.toString() + "  ·  " + extra.joinToString("  ·  ")
                }
            }.start()
        } else {
            val box = LinearLayout(this)
            box.orientation = LinearLayout.VERTICAL
            col.addView(box)
            val local = i.eps
            if (local != null) showEpisodes(box, i, local)
            else {
                val xt = xtOf()
                box.addView(Ui.text(this, "Carregando episódios…", 14f, Ui.GRAY))
                if (xt != null) Thread {
                    val r = try { xt.seriesInfo(i.id) } catch (e: Exception) { null }
                    runOnUiThread {
                        box.removeAllViews()
                        if (r == null || r.second.isEmpty()) box.addView(Ui.text(this, "Não foi possível carregar os episódios.", 14f, Ui.GRAY))
                        else {
                            if (r.first.isNotEmpty()) plot.text = r.first
                            showEpisodes(box, i, r.second)
                        }
                    }
                }.start()
            }
        }
        return sv
    }

    private fun showEpisodes(box: LinearLayout, s: Item, eps: List<Ep>) {
        val seasons = eps.map { it.season }.distinct().sorted()
        val bar = HorizontalScrollView(this)
        val srow = LinearLayout(this)
        srow.orientation = LinearLayout.HORIZONTAL
        bar.addView(srow)
        bar.setPadding(0, dp(10f), 0, dp(6f))
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        val l = lst ?: return
        fun fill(season: Int) {
            list.removeAllViews()
            val sel = eps.filter { it.season == season }
            for (e in sel) {
                val pr = Store.progress(l.id, s.key + "|" + e.id)
                val done = pr != null && pr[1] > 0 && pr[0] > pr[1] * 0.95
                val t = Ui.text(this, "E${e.num}  ·  ${e.title.ifEmpty { "Episódio ${e.num}" }}" + (if (done) "   ✓" else ""), 14f, Color.WHITE, false)
                t.setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
                t.isFocusable = true
                t.isClickable = true
                t.background = Ui.rect(this, Ui.CARD, 8f)
                t.setOnFocusChangeListener { v, f -> v.background = Ui.rect(this, Ui.CARD, 8f, if (f) Ui.RED else 0, 2.5f) }
                t.setOnClickListener { playEpisode(s, eps, eps.indexOf(e)) }
                val lp = LinearLayout.LayoutParams(MATCH, WRAP)
                lp.bottomMargin = dp(6f)
                list.addView(t, lp)
            }
        }
        for (n in seasons) {
            val b = Ui.pill(this, "Temporada $n", false) { fill(n) }
            val lp = LinearLayout.LayoutParams(WRAP, WRAP)
            lp.rightMargin = dp(8f)
            srow.addView(b, lp)
        }
        box.addView(bar)
        box.addView(list)
        if (seasons.isNotEmpty()) fill(seasons[0])
    }

    private fun playMovie(i: Item) {
        val l = lst ?: return
        Play.queue = listOf(i)
        Play.index = 0
        Play.listId = l.id
        Play.xt = xtOf()
        Play.eps = emptyList()
        Play.series = null
        startActivity(Intent(this, PlayerActivity::class.java))
    }

    private fun playEpisode(s: Item, eps: List<Ep>, idx: Int) {
        val l = lst ?: return
        Play.queue = listOf(s)
        Play.index = 0
        Play.listId = l.id
        Play.xt = xtOf()
        Play.eps = eps
        Play.epIndex = idx
        Play.series = s
        startActivity(Intent(this, PlayerActivity::class.java))
    }

    private fun fmt(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val x = s % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, x) else String.format("%d:%02d", m, x)
    }

    // ================= adicionar lista =================
    private fun field(hint: String, pass: Boolean = false, value: String = ""): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setHintTextColor(Ui.GRAY)
        e.setTextColor(Color.WHITE)
        e.setSingleLine()
        e.setText(value)
        e.background = Ui.rect(this, Ui.CARD, 8f)
        e.setPadding(dp(14f), dp(11f), dp(14f), dp(11f))
        if (pass) e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        else e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        return e
    }

    private fun addListView(edit: Lst?): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20f), dp(16f), dp(20f), dp(30f))
        sv.addView(col)
        col.addView(Ui.text(this, if (edit == null) "Adicionar lista" else "Editar lista", 24f, Color.WHITE, true))
        val types = arrayOf("xtream", "m3u", "file", "p2p")
        val names = arrayOf("Xtream Codes", "Lista M3U (link)", "Arquivo M3U", "P2P Binstream")
        var type = edit?.let { if (it.type == "m3u" && it.a.startsWith("file:")) "file" else it.type } ?: "xtream"
        val tbar = HorizontalScrollView(this)
        val trow = LinearLayout(this)
        trow.orientation = LinearLayout.HORIZONTAL
        tbar.addView(trow)
        tbar.setPadding(0, dp(12f), 0, dp(8f))
        col.addView(tbar)
        val form = LinearLayout(this)
        form.orientation = LinearLayout.VERTICAL
        col.addView(form)
        val status = Ui.text(this, "", 13f, Ui.GRAY)
        status.setPadding(0, dp(10f), 0, 0)
        col.addView(status)

        val name = field("Nome da lista (opcional)", false, edit?.name ?: "")
        val url = field("", false, edit?.a?.takeIf { !it.startsWith("file:") } ?: "")
        val user = field("Usuário", false, edit?.b ?: "")
        val pass = field("Senha", true, edit?.c ?: "")
        pickedFile = ""
        val pick = Ui.pill(this, "Escolher arquivo .m3u", false) {
            try {
                val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
                i.addCategory(Intent.CATEGORY_OPENABLE)
                i.type = "*/*"
                startActivityForResult(i, REQ_FILE)
            } catch (e: Exception) { toast("Esta TV não tem seletor de arquivos. Use o link da lista.") }
        }
        val picked = Ui.text(this, "Nenhum arquivo escolhido", 13f, Ui.GRAY)
        pickedLabel = picked

        fun layout() {
            form.removeAllViews()
            val lp = { val x = LinearLayout.LayoutParams(MATCH, WRAP); x.topMargin = dp(10f); x }
            form.addView(name, lp())
            when (type) {
                "xtream" -> { url.hint = "Servidor (ex.: http://servidor.com:8080)"; form.addView(url, lp()); form.addView(user, lp()); form.addView(pass, lp()) }
                "m3u" -> { url.hint = "Link da lista M3U / M3U8"; form.addView(url, lp()) }
                "file" -> { form.addView(pick, lp()); form.addView(picked, lp()) }
                else -> {
                    url.hint = "Servidor ou link da lista P2P"
                    form.addView(url, lp()); form.addView(user, lp()); form.addView(pass, lp())
                    form.addView(Ui.text(this, "Usuário e senha são opcionais. O motor P2P é configurado em Ajustes.", 12f, Ui.GRAY), lp())
                }
            }
            for (k in types.indices) (trow.getChildAt(k) as TextView).setTextColor(if (types[k] == type) Ui.RED else Color.WHITE)
        }
        for (k in types.indices) {
            val b = Ui.pill(this, names[k], false) { type = types[k]; layout() }
            val lp = LinearLayout.LayoutParams(WRAP, WRAP)
            lp.rightMargin = dp(8f)
            trow.addView(b, lp)
        }
        layout()

        val go = Ui.pill(this, if (edit == null) "Conectar" else "Salvar e conectar", true) {
            val nm = name.text.toString().trim()
            var a = url.text.toString().trim()
            var u = user.text.toString().trim()
            var p = pass.text.toString().trim()
            var t = type
            if (t == "file") {
                if (pickedFile.isEmpty() && !(edit != null && edit.a.startsWith("file:"))) { status.text = "Escolha um arquivo .m3u primeiro."; return@pill }
                a = if (pickedFile.isNotEmpty()) pickedFile else edit!!.a
                t = "m3u"
            } else if (a.isEmpty()) { status.text = "Preencha o endereço da lista."; return@pill }
            else {
                // detecção automática: link no formato get.php?username=...&password=... vira Xtream
                val m = Regex("^(.*?)/get\\.php\\?(.*)$").find(a)
                if (m != null && m.groupValues[2].contains("username=") && m.groupValues[2].contains("password=")) {
                    fun q(k: String) = Regex("[?&]?$k=([^&]*)").find(m.groupValues[2])?.groupValues?.get(1) ?: ""
                    u = Uri.decode(q("username")); p = Uri.decode(q("password")); a = m.groupValues[1]
                    if (t == "m3u") t = "xtream"
                }
                if (t == "xtream" && (u.isEmpty() || p.isEmpty())) { status.text = "Preencha usuário e senha."; return@pill }
            }
            val l = Lst(edit?.id ?: UUID.randomUUID().toString().take(8), if (nm.isEmpty()) hostName(a, t) else nm, t, a, u, p)
            Store.updateList(l)
            status.text = ""
            openList(l, true)
        }
        val lp = LinearLayout.LayoutParams(WRAP, WRAP)
        lp.topMargin = dp(18f)
        col.addView(go, lp)
        return sv
    }

    private fun hostName(a: String, t: String): String {
        if (a.startsWith("file:")) return File(a.removePrefix("file:")).name.removeSuffix(".m3u").ifEmpty { "Minha lista" }
        val h = try { Uri.parse(if (a.startsWith("http")) a else "http://$a").host ?: "" } catch (e: Exception) { "" }
        return (if (t == "xtream") "Xtream " else "Lista ") + h.ifEmpty { "nova" }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req != REQ_FILE || res != RESULT_OK) return
        val uri = data?.data ?: return
        busy("Copiando arquivo…")
        Thread {
            var path = ""
            try {
                val f = File(filesDir, "m3u_" + UUID.randomUUID().toString().take(8) + ".m3u")
                contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                path = "file:" + f.absolutePath
            } catch (e: Exception) { }
            runOnUiThread {
                busy(null)
                if (path.isEmpty()) toast("Não consegui ler o arquivo") else { pickedFile = path; pickedLabel?.text = "Arquivo pronto ✓" }
            }
        }.start()
    }

    // ================= minhas listas =================
    private fun listsView(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20f), dp(16f), dp(20f), dp(30f))
        sv.addView(col)
        col.addView(Ui.text(this, "Minhas listas", 24f, Color.WHITE, true))
        col.addView(Ui.text(this, "Toque numa lista para abrir, renomear, editar, atualizar ou remover.", 13f, Ui.GRAY))
        val all = Store.lists()
        for (l in all) {
            val ty = when { l.type == "xtream" -> "Xtream"; l.type == "p2p" -> "P2P"; l.a.startsWith("file:") -> "Arquivo M3U"; else -> "M3U" }
            val t = Ui.text(this, l.name + (if (l.id == Store.current) "   (em uso)" else "") + "\n" + ty, 15f, Color.WHITE, true)
            t.setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            t.isFocusable = true
            t.isClickable = true
            t.background = Ui.rect(this, Ui.CARD, 8f)
            t.setOnFocusChangeListener { v, f -> v.background = Ui.rect(this, Ui.CARD, 8f, if (f) Ui.RED else 0, 2.5f) }
            t.setOnClickListener { listMenu(l) }
            val lp = LinearLayout.LayoutParams(MATCH, WRAP)
            lp.topMargin = dp(10f)
            col.addView(t, lp)
        }
        val add = Ui.pill(this, "+  Adicionar lista", true) { push { addListView(null) } }
        val lp = LinearLayout.LayoutParams(WRAP, WRAP)
        lp.topMargin = dp(16f)
        col.addView(add, lp)
        return sv
    }

    private fun listMenu(l: Lst) {
        val opts = arrayOf("Abrir", "Renomear", "Editar", "Atualizar agora", "Remover")
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(l.name)
            .setItems(opts) { _, w ->
                when (w) {
                    0 -> openList(l)
                    1 -> ask("Renomear lista", l.name, false) { n -> if (n.isNotEmpty()) { l.name = n; Store.updateList(l); selectTab(6) } }
                    2 -> push { addListView(l) }
                    3 -> openList(l, true)
                    else -> AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle("Remover \"${l.name}\"?")
                        .setPositiveButton("Remover") { _, _ ->
                            Store.removeList(l.id)
                            if (Store.current == l.id) { content = null; lst = null; Store.current = "" }
                            val rest = Store.lists()
                            if (rest.isEmpty()) { tabBar.visibility = View.GONE; stack.clear(); stack.add { welcomeView() }; show() }
                            else selectTab(6)
                        }
                        .setNegativeButton("Cancelar", null).show()
                }
            }.show()
    }

    private fun ask(title: String, value: String, secret: Boolean, done: (String) -> Unit) {
        val e = EditText(this)
        e.setText(value)
        e.setSingleLine()
        if (secret) e.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title)
            .setView(e)
            .setPositiveButton("OK") { _, _ -> done(e.text.toString().trim()) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ================= ajustes =================
    private fun settingsView(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20f), dp(16f), dp(20f), dp(30f))
        sv.addView(col)
        col.addView(Ui.text(this, "Ajustes", 24f, Color.WHITE, true))

        fun item(title: String, value: String, click: () -> Unit) {
            val t = Ui.text(this, title + "\n" + value, 15f, Color.WHITE, true)
            t.setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            t.isFocusable = true
            t.isClickable = true
            t.background = Ui.rect(this, Ui.CARD, 8f)
            t.setOnFocusChangeListener { v, f -> v.background = Ui.rect(this, Ui.CARD, 8f, if (f) Ui.RED else 0, 2.5f) }
            t.setOnClickListener { click() }
            val lp = LinearLayout.LayoutParams(MATCH, WRAP)
            lp.topMargin = dp(10f)
            col.addView(t, lp)
        }

        val profs = Store.profiles()
        item("Perfil", profs[Store.profile] + "  (favoritos e histórico próprios)") {
            val opts = (profs + "+ Novo perfil").toTypedArray()
            AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Perfis neste aparelho")
                .setItems(opts) { _, w ->
                    if (w < profs.size) { Store.profile = w; selectTab(7) }
                    else ask("Nome do novo perfil", "", false) { n -> if (n.isNotEmpty()) { Store.addProfile(n); Store.profile = Store.profiles().size - 1; selectTab(7) } }
                }.show()
        }
        item("Controle dos pais", if (Store.parental) "Ligado: conteúdo adulto escondido" + (if (unlocked) " (liberado agora)" else "") else "Desligado") {
            if (!Store.parental) ask("Crie um PIN de 4 dígitos", "", true) { p -> if (p.length >= 4) { Store.pin = p; Store.parental = true; unlocked = false; selectTab(7) } else toast("Use pelo menos 4 números") }
            else ask("Digite o PIN", "", true) { p ->
                if (p == Store.pin) {
                    AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                        .setItems(arrayOf("Liberar conteúdo adulto agora", "Bloquear de novo", "Desligar controle dos pais")) { _, w ->
                            when (w) {
                                0 -> unlocked = true
                                1 -> unlocked = false
                                else -> { Store.parental = false; Store.pin = ""; unlocked = false }
                            }
                            selectTab(7)
                        }.show()
                } else toast("PIN incorreto")
            }
        }
        item("Motor P2P (Binstream)", if (Store.gateway.isEmpty()) "Não configurado. Toque para informar o gateway" else Store.gateway) {
            ask("Gateway P2P (use {link} onde vai o endereço)", Store.gateway, false) { g -> Store.gateway = g; selectTab(7) }
        }
        item("Atualização da lista", "Automática ao abrir o app, se passaram mais de 6 horas") {
            lst?.let { openList(it, true) }
        }
        item("Sobre", "DnetFlix 1.0 · para Android TV · sem conta e sem pagamento") {}
        return sv
    }
}
