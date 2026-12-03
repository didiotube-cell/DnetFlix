package br.com.streamhub

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class MainActivity : Activity() {

    private lateinit var root: FrameLayout
    private var content: FrameLayout? = null
    private var side: Sidebar? = null
    private var heroRun: Runnable? = null
    private var rowsAdapter: RowsAdapter? = null
    private var listLabel: TextView? = null
    private val tabs = listOf("Início", "Canais", "Filmes", "Séries", "Minha lista", "Buscar")
    private var tabRun: Runnable? = null
    private var tab = 0
    private var homeShown = false
    private var pendingName = ""
    private var searchRun: Runnable? = null
    private val REQ_FILE = 77

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        root = FrameLayout(this)
        root.setBackgroundColor(Ui.BG)
        setContentView(root)
        start()
    }

    override fun onResume() {
        super.onResume()
        if (homeShown && Session.pendingTab >= 0) {
            tab = Session.pendingTab
            Session.pendingTab = -1
            render(true)
        } else if (Session.pendingTab == -2) {
            Session.pendingTab = -1
            showSettings()
        } else if (Session.dirty) {
            // ao voltar do player, atualiza "Continuar assistindo"
            Session.dirty = false
            if (homeShown && tab == 0) render()
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun setScreen(v: View) {
        root.removeAllViews()
        root.addView(v, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))
    }

    private fun dlg() = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)

    // ---------- início ----------
    private fun start() {
        val lists = Store.lists(this)
        if (lists.isEmpty()) { showWelcome(); return }
        val act = lists.firstOrNull { it.id == Store.active(this) } ?: lists[0]
        openList(act)
    }

    private fun showMsg(s: String) {
        homeShown = false
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        col.addView(ProgressBar(this))
        val t = Ui.text(this, s, 16f, false, Ui.DIM)
        t.gravity = Gravity.CENTER
        t.setPadding(0, Ui.dp(this, 14f), 0, 0)
        col.addView(t)
        setScreen(col)
    }

    private fun showError(info: ListInfo, msg: String) {
        homeShown = false
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        col.setPadding(Ui.dp(this, 32f), 0, Ui.dp(this, 32f), 0)
        val t = Ui.text(this, "Não foi possível carregar a lista \"${info.name}\".\n\n$msg", 16f, false, Color.WHITE)
        t.gravity = Gravity.CENTER
        col.addView(t)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        row.setPadding(0, Ui.dp(this, 18f), 0, 0)
        row.addView(Ui.btn(this, "Tentar de novo") { openList(info, true) })
        row.addView(Ui.btn(this, "Configurações") { showSettings() },
            LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP).apply { leftMargin = Ui.dp(this@MainActivity, 10f) })
        col.addView(row)
        setScreen(col)
    }

    private fun showWelcome() {
        homeShown = false
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        col.addView(Ui.text(this, "StreamHub", 40f, true, Ui.ACC))
        val sub = Ui.text(this, "Seu player de listas IPTV. Sem cadastro e sem pagamento.", 16f, false, Ui.DIM)
        sub.setPadding(0, Ui.dp(this, 6f), 0, Ui.dp(this, 22f))
        col.addView(sub)
        col.addView(Ui.btn(this, "Adicionar lista") { showAddList(false) })
        setScreen(col)
    }

    // ---------- adicionar lista ----------
    private fun showAddList(canCancel: Boolean) {
        homeShown = false
        val sc = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val pad = Ui.dp(this, 28f)
        col.setPadding(pad, pad, pad, pad)
        sc.addView(col)
        col.addView(Ui.text(this, "Adicionar lista", 26f, true, Color.WHITE))

        var type = "xtream"
        val types = listOf("xtream", "m3u", "file")
        val typeRow = LinearLayout(this)
        typeRow.orientation = LinearLayout.HORIZONTAL
        typeRow.setPadding(0, Ui.dp(this, 14f), 0, Ui.dp(this, 10f))
        val fName = Ui.edit(this, "Nome da lista (opcional)")
        val fServer = Ui.edit(this, "Servidor (ex.: http://servidor.com:8080)")
        val fUser = Ui.edit(this, "Usuário")
        val fPass = Ui.edit(this, "Senha")
        val fUrl = Ui.edit(this, "Link da lista M3U (http://...)")
        val note = Ui.text(this, "", 14f, false, Ui.DIM)
        val tbs = ArrayList<TextView>()

        fun refresh() {
            val x = type == "xtream"
            val m = type == "m3u"
            fServer.visibility = if (x) View.VISIBLE else View.GONE
            fUser.visibility = if (x) View.VISIBLE else View.GONE
            fPass.visibility = if (x) View.VISIBLE else View.GONE
            fUrl.visibility = if (m) View.VISIBLE else View.GONE
            note.text = if (type == "file") "Toque em Conectar para escolher o arquivo .m3u do aparelho." else ""
            for ((i, t) in tbs.withIndex()) t.alpha = if (types[i] == type) 1f else 0.5f
        }

        val labels = listOf("Xtream Codes", "Lista M3U (link)", "Arquivo M3U")
        for ((i, l) in labels.withIndex()) {
            val tb = Ui.btn(this, l) { type = types[i]; refresh() }
            tbs.add(tb)
            typeRow.addView(tb, LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP).apply { rightMargin = Ui.dp(this@MainActivity, 8f) })
        }
        col.addView(typeRow)
        fun lp() = LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP).apply { bottomMargin = Ui.dp(this@MainActivity, 10f) }
        col.addView(fName, lp())
        col.addView(fServer, lp())
        col.addView(fUser, lp())
        col.addView(fPass, lp())
        col.addView(fUrl, lp())
        col.addView(note)

        val buttons = LinearLayout(this)
        buttons.orientation = LinearLayout.HORIZONTAL
        buttons.setPadding(0, Ui.dp(this, 14f), 0, 0)
        buttons.addView(Ui.btn(this, "Conectar") {
            val name = fName.text.toString().trim()
            when (type) {
                "xtream" -> {
                    val s = fServer.text.toString().trim()
                    val u = fUser.text.toString().trim()
                    val p = fPass.text.toString().trim()
                    if (s.isEmpty() || u.isEmpty() || p.isEmpty()) {
                        toast("Preencha servidor, usuário e senha")
                    } else {
                        val host = s.removePrefix("http://").removePrefix("https://").substringBefore("/")
                        saveAndOpen(ListInfo(newId(), name.ifEmpty { host }, "xtream", s, u, p, ""))
                    }
                }
                "m3u" -> {
                    val u = fUrl.text.toString().trim()
                    if (!u.startsWith("http", true)) toast("Cole o link completo da lista (http://...)")
                    else saveAndOpen(ListInfo(newId(), name.ifEmpty { "Minha lista" }, "m3u", "", "", "", u))
                }
                else -> {
                    pendingName = name
                    try {
                        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            this.type = "*/*"
                        }, REQ_FILE)
                    } catch (e: ActivityNotFoundException) {
                        toast("Este aparelho não tem seletor de arquivos. Use o link da lista.")
                    }
                }
            }
        })
        if (canCancel) {
            buttons.addView(Ui.btn(this, "Cancelar") { if (Session.catalog != null) showHome() else start() },
                LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP).apply { leftMargin = Ui.dp(this@MainActivity, 10f) })
        }
        col.addView(buttons)
        refresh()
        setScreen(sc)
    }

    private fun newId() = UUID.randomUUID().toString().substring(0, 8)

    private fun saveAndOpen(info: ListInfo) {
        val l = Store.lists(this)
        l.add(info)
        Store.saveLists(this, l)
        Store.setActive(this, info.id)
        openList(info, true)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req != REQ_FILE || res != RESULT_OK) return
        val uri = data?.data ?: return
        showMsg("Importando arquivo…")
        Net.bg.execute {
            try {
                val id = newId()
                val f = File(filesDir, "m3u_$id.m3u")
                contentResolver.openInputStream(uri)!!.use { i -> FileOutputStream(f).use { o -> i.copyTo(o) } }
                val nm = pendingName.ifEmpty { "Minha lista" }
                Net.ui.post { saveAndOpen(ListInfo(id, nm, "m3u", "", "", "", "file:" + f.absolutePath)) }
            } catch (e: Exception) {
                Net.ui.post { toast("Não consegui ler o arquivo."); showAddList(Store.lists(this).isNotEmpty()) }
            }
        }
    }

    // ---------- carregar lista ----------
    private fun openList(info: ListInfo, fresh: Boolean = false) {
        Session.info = info
        Store.setActive(this, info.id)
        showMsg("Carregando lista…")
        Net.bg.execute {
            var cached: Catalog? = null
            try { if (!fresh) cached = Loader.build(this, info, true) } catch (e: Exception) { }
            val first = cached
            if (first != null) Net.ui.post { Session.catalog = first; showHome() }
            try {
                val net = Loader.build(this, info, false)
                Net.ui.post {
                    if (net != null && Session.info === info) {
                        val old = Session.catalog
                        Session.catalog = net
                        if (first == null) showHome()
                        else if (old != null && (old.live.size != net.live.size || old.movies.size != net.movies.size ||
                                old.series.size != net.series.size) && homeShown) render()
                    }
                }
            } catch (e: Exception) {
                if (first == null) Net.ui.post { showError(info, e.message ?: "Erro desconhecido") }
            }
        }
    }

    // ---------- tela principal (estilo TV) ----------
    private fun showHome() {
        val frame = FrameLayout(this)
        frame.setBackgroundColor(Ui.BG)
        val ct = FrameLayout(this)
        content = ct
        frame.addView(ct, FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH))

        val sb = Sidebar(this, tab, { i -> tab = i; render(true) }, { i ->
            tabRun?.let { Net.ui.removeCallbacks(it) }
            val r = Runnable { if (tab != i) { tab = i; render(false) } }
            tabRun = r
            Net.ui.postDelayed(r, 350)
        }, { showSettings() })
        side = sb
        sb.view.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xCC000000.toInt(), 0x00000000))
        frame.addView(sb.view, FrameLayout.LayoutParams(Ui.dp(this, Ui.LEFT), Ui.MATCH, Gravity.START))

        val brand = Ui.text(this, "STREAMHUB", 20f, true, Ui.ACC)
        frame.addView(brand, FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.TOP or Gravity.END).apply {
            setMargins(0, Ui.dp(this@MainActivity, 14f), Ui.dp(this@MainActivity, 28f), 0)
        })
        setScreen(frame)
        homeShown = true
        render(true)
    }

    private fun render(grab: Boolean = false) {
        val ct = content ?: return
        side?.select(tab)
        ct.removeAllViews()
        ct.setPadding(0, if (tab >= 4) Ui.dp(this, 24f) else 0, 0, 0)
        val cat = Session.catalog ?: return
        when (tab) {
            4 -> renderFavs(cat, ct)
            5 -> renderSearch(cat, ct)
            else -> {
                val rv = rowsView(buildRows(cat), cat)
                ct.addView(rv)
                if (grab && rv is RecyclerView) focusFirstCard(rv, 300)
            }
        }
    }

    private fun focusFirstCard(rv: RecyclerView, delay: Long) {
        rv.postDelayed({
            val pos = if (rowsAdapter?.hasHero == true) 1 else 0
            val vh = rv.findViewHolderForAdapterPosition(pos)
            if (vh is RowsAdapter.RowVH) {
                val first = vh.list.getChildAt(0)
                if (first != null) first.requestFocus()
                else if (delay < 1000) focusFirstCard(rv, delay + 400)
            }
        }, delay)
    }

    private fun heroFocus(c: Card) {
        heroRun?.let { Net.ui.removeCallbacks(it) }
        val r = Runnable { rowsAdapter?.setHero(c) }
        heroRun = r
        Net.ui.postDelayed(r, 250)
    }

    private fun card(x: Item) = Card(x.title, x.poster, x.kind, x)

    private fun buildRows(cat: Catalog): Pair<Card?, List<Row>> {
        val rows = ArrayList<Row>()
        var hero: Card? = null
        if (tab == 0) {
            val info = Session.info
            val h = Store.history(this).filter { info != null && it.key.startsWith(info.id + "|") }
            val recent = (cat.movies + cat.series).sortedByDescending { it.added }.take(40)
            if (h.isNotEmpty()) rows.add(Row("Continuar assistindo", h.take(30).map { Card(it.title, it.poster, it.kind, it) }, false))
            if (recent.isNotEmpty()) {
                rows.add(Row("Novidades no StreamHub", recent.map { card(it) }, false))
                hero = card(recent[0])
            }
            if (cat.live.isNotEmpty()) rows.add(Row("Canais ao vivo", cat.live.take(50).map { card(it) }, true))
            if (cat.movies.isNotEmpty()) rows.add(Row("Filmes", cat.movies.take(50).map { card(it) }, false))
            if (cat.series.isNotEmpty()) rows.add(Row("Séries", cat.series.take(50).map { card(it) }, false))
            if (hero == null && cat.live.isNotEmpty()) hero = card(cat.live[0])
        } else {
            val kind = tab - 1
            val list = cat.all(kind)
            val groups = LinkedHashMap<String, ArrayList<Item>>()
            for (x in list) groups.getOrPut(x.group) { ArrayList() }.add(x)
            var n = 0
            for ((g, l) in groups) {
                if (n++ >= 60) break
                rows.add(Row(g, l.take(60).map { card(it) }, kind == K_LIVE))
            }
            if (list.isNotEmpty() && kind != K_LIVE) hero = card(list[0])
        }
        return Pair(hero, rows)
    }

    private fun rowsView(p: Pair<Card?, List<Row>>, cat: Catalog): View {
        if (p.second.isEmpty() && p.first == null) return msg("Nada por aqui. Confira se a lista tem esse tipo de conteúdo.")
        val rv = RecyclerView(this)
        rv.layoutManager = LinearLayoutManager(this)
        rv.clipChildren = false
        rv.clipToPadding = false
        rv.setPadding(0, if (p.first != null) 0 else Ui.dp(this, 20f), 0, Ui.dp(this, 24f))
        (rv.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        val ad = RowsAdapter(p.first, p.second, { onCard(it) }, { heroFocus(it) })
        rowsAdapter = ad
        rv.adapter = ad
        return rv
    }

    private fun msg(s: String): View {
        val t = Ui.text(this, s, 16f, false, Ui.DIM)
        t.gravity = Gravity.CENTER
        t.setPadding(Ui.dp(this, Ui.LEFT + 24f), Ui.dp(this, 24f), Ui.dp(this, 24f), Ui.dp(this, 24f))
        return t
    }

    private fun renderFavs(cat: Catalog, ct: FrameLayout) {
        val f = Store.favs(this)
        val rows = ArrayList<Row>()
        val names = listOf("Canais favoritos", "Filmes favoritos", "Séries favoritas")
        for (k in 0..2) {
            val l = cat.all(k).filter { it.key in f }
            if (l.isNotEmpty()) rows.add(Row(names[k], l.map { card(it) }, k == K_LIVE))
        }
        if (rows.isEmpty()) ct.addView(msg("Nenhum favorito ainda. Abra um item e escolha Favorito."))
        else ct.addView(rowsView(Pair(null, rows), cat))
    }

    private fun renderSearch(cat: Catalog, ct: FrameLayout) {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(Ui.dp(this, Ui.LEFT + 16f), Ui.dp(this, 6f), Ui.dp(this, 48f), 0)
        val ed = Ui.edit(this, "Buscar canal, filme, série ou categoria")
        col.addView(ed, LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP))
        val cols = ((resources.displayMetrics.widthPixels - Ui.dp(this, Ui.LEFT + 60f)) / Ui.dp(this, 130f)).coerceAtLeast(2)
        val res = RecyclerView(this)
        res.layoutManager = GridLayoutManager(this, cols)
        col.addView(res, LinearLayout.LayoutParams(Ui.MATCH, 0, 1f).apply { topMargin = Ui.dp(this@MainActivity, 8f) })
        ed.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchRun?.let { Net.ui.removeCallbacks(it) }
                val q = s.toString().trim().lowercase()
                val r = Runnable {
                    if (q.length < 2) { res.adapter = null; return@Runnable }
                    Net.bg.execute {
                        val out = ArrayList<Card>()
                        loop@ for (k in 0..2) for (x in cat.all(k)) {
                            if (x.title.lowercase().contains(q) || x.group.lowercase().contains(q)) {
                                out.add(card(x))
                                if (out.size >= 150) break@loop
                            }
                        }
                        Net.ui.post { res.adapter = CardAdapter(out, false, { onCard(it) }) }
                    }
                }
                searchRun = r
                Net.ui.postDelayed(r, 400)
            }
        })
        ct.addView(col)
    }

    private fun onCard(c: Card) {
        val d = c.data
        if (d is Item) startActivity(Intent(this, DetailActivity::class.java).putExtra("key", d.key))
        else if (d is Hist) PlayerActivity.start(this, d.key, d.title, d.poster, d.url, d.kind)
    }

    // ---------- configurações ----------
    private fun showSettings() {
        val trailer = Store.trailerMode(this)
        val items = arrayOf("Trocar de lista", "Adicionar lista", "Atualizar lista agora", "Renomear lista atual",
            "Remover lista atual",
            "Fundo da tela do filme: " + (if (trailer) "TRAILER (toque para usar Banner)" else "BANNER (toque para usar Trailer)"),
            "Controle dos pais", "Limpar histórico", "Sobre")
        dlg().setTitle("Configurações").setItems(items) { _, w ->
            when (w) {
                0 -> pickList()
                1 -> showAddList(true)
                2 -> Session.info?.let { openList(it, true) }
                3 -> renameList()
                4 -> removeList()
                5 -> {
                    Store.setTrailerMode(this, !trailer)
                    toast(if (!trailer) "Trailer ligado: toca sem som no fundo quando o título tiver trailer (listas Xtream)."
                    else "Banner ligado: a tela do filme mostra só a imagem.")
                }
                6 -> parentalMenu()
                7 -> { Store.clearHist(this); if (homeShown) render(); toast("Histórico limpo") }
                else -> dlg().setTitle("StreamHub 1.1")
                    .setMessage("Player de listas IPTV. O app não traz canais nem conteúdo: você adiciona a sua própria lista.")
                    .setPositiveButton("OK", null).show()
            }
        }.show()
    }

    private fun pickList() {
        val l = Store.lists(this)
        if (l.isEmpty()) { toast("Nenhuma lista salva"); return }
        dlg().setTitle("Escolha a lista").setItems(l.map { it.name }.toTypedArray()) { _, i -> openList(l[i]) }.show()
    }

    private fun renameList() {
        val info = Session.info ?: return
        val e = EditText(this)
        e.setText(info.name)
        e.setTextColor(Color.WHITE)
        dlg().setTitle("Renomear lista").setView(e).setPositiveButton("Salvar") { _, _ ->
            val nm = e.text.toString().trim()
            if (nm.isNotEmpty()) {
                val l = Store.lists(this)
                l.firstOrNull { it.id == info.id }?.name = nm
                Store.saveLists(this, l)
                info.name = nm
                listLabel?.text = nm
            }
        }.setNegativeButton("Cancelar", null).show()
    }

    private fun removeList() {
        val info = Session.info ?: return
        dlg().setTitle("Remover lista").setMessage("Remover \"${info.name}\" do app?")
            .setPositiveButton("Remover") { _, _ ->
                val l = Store.lists(this)
                l.removeAll { it.id == info.id }
                Store.saveLists(this, l)
                Session.catalog = null
                Session.info = null
                if (l.isEmpty()) showWelcome() else openList(l[0])
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun askPin(title: String, ok: (String) -> Unit) {
        val e = EditText(this)
        e.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        e.hint = "PIN de 4 dígitos"
        e.setTextColor(Color.WHITE)
        dlg().setTitle(title).setView(e).setPositiveButton("OK") { _, _ -> ok(e.text.toString()) }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun parentalMenu() {
        if (!Store.parentalOn(this)) {
            askPin("Crie um PIN (4 dígitos) para ligar") { pin ->
                if (pin.length == 4) {
                    Store.setPin(this, pin)
                    Store.setParental(this, true)
                    toast("Controle dos pais ligado: categorias adultas ficam escondidas")
                    Session.info?.let { openList(it) }
                } else toast("Use exatamente 4 dígitos")
            }
        } else {
            askPin("Digite o PIN para desligar") { pin ->
                if (pin == Store.pin(this)) {
                    Store.setParental(this, false)
                    toast("Controle dos pais desligado")
                    Session.info?.let { openList(it) }
                } else toast("PIN incorreto")
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (homeShown && tab != 0) { tab = 0; render(true) }
        else if (!homeShown && Session.catalog != null) showHome()
        else super.onBackPressed()
    }
}
