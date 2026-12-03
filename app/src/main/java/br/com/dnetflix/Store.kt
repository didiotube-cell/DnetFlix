package br.com.dnetflix

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Tudo que fica salvo no aparelho: listas, perfis, favoritos, histórico e ajustes. Sem conta online. */
object Store {
    lateinit var app: Context
    private fun sp() = app.getSharedPreferences("dnetflix", Context.MODE_PRIVATE)

    // ---- listas ----
    fun lists(): ArrayList<Lst> {
        val out = ArrayList<Lst>()
        try {
            val a = JSONArray(sp().getString("lists", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(Lst(o.getString("id"), o.getString("name"), o.getString("type"), o.optString("a"), o.optString("b"), o.optString("c"), o.optLong("u")))
            }
        } catch (e: Exception) { }
        return out
    }

    fun saveLists(l: List<Lst>) {
        val a = JSONArray()
        for (x in l) a.put(JSONObject().put("id", x.id).put("name", x.name).put("type", x.type).put("a", x.a).put("b", x.b).put("c", x.c).put("u", x.updated))
        sp().edit().putString("lists", a.toString()).apply()
    }

    fun updateList(l: Lst) {
        val all = lists()
        val i = all.indexOfFirst { it.id == l.id }
        if (i >= 0) all[i] = l else all.add(l)
        saveLists(all)
    }

    fun removeList(id: String) {
        saveLists(lists().filter { it.id != id })
        try { Cache.file(app, id).delete() } catch (e: Exception) { }
    }

    var current: String
        get() = sp().getString("cur", "") ?: ""
        set(v) { sp().edit().putString("cur", v).apply() }

    // ---- perfis (locais, sem conta) ----
    fun profiles(): ArrayList<String> {
        val out = ArrayList<String>()
        try {
            val a = JSONArray(sp().getString("profiles", "[]"))
            for (i in 0 until a.length()) out.add(a.getString(i))
        } catch (e: Exception) { }
        if (out.isEmpty()) out.add("Perfil 1")
        return out
    }

    fun addProfile(name: String) {
        val p = profiles()
        p.add(name)
        sp().edit().putString("profiles", JSONArray(p).toString()).apply()
    }

    var profile: Int
        get() = sp().getInt("prof", 0).coerceIn(0, profiles().size - 1)
        set(v) { sp().edit().putInt("prof", v).apply() }

    private fun k(kind: String, listId: String) = "${kind}_p${profile}_$listId"

    // ---- favoritos ----
    fun favs(listId: String): HashSet<String> = HashSet(sp().getStringSet(k("fav", listId), emptySet()) ?: emptySet())

    fun toggleFav(listId: String, key: String): Boolean {
        val s = favs(listId)
        val on = if (s.contains(key)) { s.remove(key); false } else { s.add(key); true }
        sp().edit().putStringSet(k("fav", listId), s).apply()
        return on
    }

    // ---- histórico: continuar de onde parou ----
    private fun hist(listId: String): JSONObject = try { JSONObject(sp().getString(k("hist", listId), "{}")) } catch (e: Exception) { JSONObject() }

    fun saveProgress(listId: String, key: String, pos: Long, dur: Long) {
        val h = hist(listId)
        h.put(key, "$pos,$dur,${System.currentTimeMillis()}")
        if (h.length() > 120) {          // mantém só os 100 mais recentes
            val ks = h.keys().asSequence().toList().sortedBy { h.optString(it).split(",").getOrNull(2)?.toLongOrNull() ?: 0L }
            for (x in ks.take(h.length() - 100)) h.remove(x)
        }
        sp().edit().putString(k("hist", listId), h.toString()).apply()
    }

    /** [posição, duração, quando] ou null */
    fun progress(listId: String, key: String): LongArray? {
        val p = hist(listId).optString(key, "").split(",")
        if (p.size < 3) return null
        return longArrayOf(p[0].toLongOrNull() ?: 0L, p[1].toLongOrNull() ?: 0L, p[2].toLongOrNull() ?: 0L)
    }

    /** chaves de itens (filme/série) assistidos e não terminados, mais recentes primeiro */
    fun recent(listId: String): List<String> {
        val h = hist(listId)
        val rows = ArrayList<Pair<String, Long>>()
        for (key in h.keys()) {
            val p = h.optString(key).split(",")
            if (p.size < 3) continue
            val pos = p[0].toLongOrNull() ?: 0L
            val dur = p[1].toLongOrNull() ?: 0L
            if (pos > 5000 && (dur <= 0 || pos < dur * 0.95)) rows.add(Pair(key.split("|").take(2).joinToString("|"), p[2].toLongOrNull() ?: 0L))
        }
        return rows.sortedByDescending { it.second }.map { it.first }.distinct()
    }

    // ---- ajustes ----
    var pin: String
        get() = sp().getString("pin", "") ?: ""
        set(v) { sp().edit().putString("pin", v).apply() }

    var parental: Boolean
        get() = sp().getBoolean("parental", false)
        set(v) { sp().edit().putBoolean("parental", v).apply() }

    /** Endereço do "gateway" do motor P2P. Ex.: http://127.0.0.1:8902/play?link={link} */
    var gateway: String
        get() = sp().getString("gateway", "") ?: ""
        set(v) { sp().edit().putString("gateway", v).apply() }
}
