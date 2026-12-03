package br.com.dnetflix

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object Net {
    const val UA = "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 Chrome/120 Safari/537.36"

    /** Abre um endereço seguindo redirecionamentos (inclusive http -> https). */
    fun open(first: String): InputStream {
        var url = first
        for (n in 0 until 6) {
            val con = URL(url).openConnection() as HttpURLConnection
            con.connectTimeout = 15000
            con.readTimeout = 40000
            con.instanceFollowRedirects = false
            con.setRequestProperty("User-Agent", UA)
            val rc = con.responseCode
            if (rc in 300..399) {
                val loc = con.getHeaderField("Location") ?: throw Exception("Redirecionamento inválido")
                url = URL(URL(url), loc).toString()
                con.disconnect()
                continue
            }
            if (rc >= 400) throw Exception("O servidor respondeu $rc")
            return con.inputStream
        }
        throw Exception("Redirecionamentos demais")
    }

    fun get(url: String): String = open(url).bufferedReader().use { it.readText() }

    private val attr = Regex("([\\w-]+)=\"([^\"]*)\"")
    private val epRe = Regex("[Ss]\\d{1,2}[\\s._-]*[Ee]\\d{1,3}")

    /** Lê uma lista M3U/M3U8 e separa em canais, filmes e episódios pelo endereço e pelo grupo. */
    fun parseM3u(br: BufferedReader): List<Item> {
        val out = ArrayList<Item>()
        var title = ""
        var logo = ""
        var group = ""
        var n = 0
        br.forEachLine { raw ->
            val line = raw.trim()
            if (line.startsWith("#EXTINF")) {
                val a = attr.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                logo = a["tvg-logo"] ?: ""
                group = a["group-title"] ?: ""
                title = line.substringAfterLast(",").trim()
                if (title.isEmpty()) title = a["tvg-name"] ?: ""
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                n++
                val low = line.lowercase()
                val g = group.lowercase()
                val kind = when {
                    low.contains("/series/") || g.contains("serie") || g.contains("série") || epRe.containsMatchIn(title) -> 3
                    low.contains("/movie/") || g.contains("filme") || g.contains("movie") || g.contains("vod") || g.contains("cine") -> 1
                    else -> 0
                }
                out.add(Item(kind, if (group.isEmpty()) "Sem categoria" else group, "m$n", if (title.isEmpty()) "Canal $n" else title, logo, line))
                title = ""
                logo = ""
                group = ""
            }
        }
        return out
    }

    /** Baixa e organiza a lista (Xtream ou M3U). */
    fun load(c: Context, l: Lst): List<Item> {
        val xt = Xt.of(l)
        if (xt != null) return xt.fetch()
        val br = if (l.a.startsWith("file:")) File(l.a.removePrefix("file:")).bufferedReader() else open(l.a).bufferedReader()
        val items = br.use { parseM3u(it) }
        if (items.isEmpty()) throw Exception("A lista está vazia ou não é uma lista M3U")
        return items
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

/** Cliente da API Xtream Codes (servidor, usuário e senha). */
class Xt(server: String, val user: String, val pass: String) {
    val base: String = server.trim().let { s ->
        var x = if (s.startsWith("http://") || s.startsWith("https://")) s else "http://$s"
        x = x.substringBefore("/player_api.php").substringBefore("/get.php").substringBefore("/c/")
        x.trimEnd('/')
    }

    private fun api(action: String, extra: String = ""): String =
        "$base/player_api.php?username=${Net.enc(user)}&password=${Net.enc(pass)}" + (if (action.isEmpty()) "" else "&action=$action") + extra

    private fun cats(action: String): Map<String, String> {
        val m = HashMap<String, String>()
        try {
            val a = JSONArray(Net.get(api(action)))
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                m[o.optString("category_id")] = o.optString("category_name")
            }
        } catch (e: Exception) { }
        return m
    }

    private fun section(kind: Int, catAction: String, listAction: String, out: ArrayList<Item>) {
        val cm = cats(catAction)
        val arr = try { JSONArray(Net.get(api(listAction))) } catch (e: Exception) { return }
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val cat = cm[o.optString("category_id")] ?: "Outros"
            when (kind) {
                0 -> {
                    val id = o.optString("stream_id")
                    val it = Item(0, cat, id, o.optString("name"), o.optString("stream_icon"), "$base/live/$user/$pass/$id.m3u8")
                    it.alt = "$base/live/$user/$pass/$id.ts"
                    out.add(it)
                }
                1 -> {
                    val id = o.optString("stream_id")
                    val ext = o.optString("container_extension").ifEmpty { "mp4" }
                    out.add(Item(1, cat, id, o.optString("name"), o.optString("stream_icon"), "$base/movie/$user/$pass/$id.$ext", o.optString("rating"), ext))
                }
                else -> {
                    val it = Item(2, cat, o.optString("series_id"), o.optString("name"), o.optString("cover"), "", o.optString("rating"))
                    it.plot = o.optString("plot")
                    out.add(it)
                }
            }
        }
    }

    fun fetch(): List<Item> {
        val info = JSONObject(Net.get(api(""))).optJSONObject("user_info") ?: throw Exception("Resposta inválida do servidor")
        if (info.optString("auth") != "1") throw Exception("Usuário ou senha inválidos")
        val out = ArrayList<Item>()
        section(0, "get_live_categories", "get_live_streams", out)
        section(1, "get_vod_categories", "get_vod_streams", out)
        section(2, "get_series_categories", "get_series", out)
        if (out.isEmpty()) throw Exception("Conectou, mas a lista veio vazia")
        return out
    }

    /** Temporadas e episódios de uma série. */
    fun seriesInfo(id: String): Pair<String, List<Ep>> {
        val o = JSONObject(Net.get(api("get_series_info", "&series_id=$id")))
        val plot = o.optJSONObject("info")?.optString("plot") ?: ""
        val eps = ArrayList<Ep>()
        val e = o.optJSONObject("episodes")
        if (e != null) {
            for (s in e.keys()) {
                val arr = e.optJSONArray(s) ?: continue
                for (i in 0 until arr.length()) {
                    val x = arr.optJSONObject(i) ?: continue
                    val epId = x.optString("id")
                    val ext = x.optString("container_extension").ifEmpty { "mp4" }
                    eps.add(Ep(epId, s.toIntOrNull() ?: 1, x.optInt("episode_num", i + 1), x.optString("title"), "$base/series/$user/$pass/$epId.$ext",
                        x.optJSONObject("info")?.optString("plot") ?: ""))
                }
            }
        }
        eps.sortWith(compareBy<Ep>({ it.season }, { it.num }))
        return Pair(plot, eps)
    }

    /** Sinopse, duração, ano etc. de um filme. */
    fun vodInfo(id: String): JSONObject? = try { JSONObject(Net.get(api("get_vod_info", "&vod_id=$id"))).optJSONObject("info") } catch (e: Exception) { null }

    /** Guia de programação curto: [título, início, fim] do que passa agora e do que vem a seguir. */
    fun epg(streamId: String): List<Triple<String, Long, Long>> {
        val out = ArrayList<Triple<String, Long, Long>>()
        try {
            val a = JSONObject(Net.get(api("get_short_epg", "&stream_id=$streamId&limit=3"))).optJSONArray("epg_listings") ?: return out
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val t = try { String(Base64.decode(o.optString("title"), Base64.DEFAULT), Charsets.UTF_8) } catch (e: Exception) { o.optString("title") }
                out.add(Triple(t, o.optLong("start_timestamp") * 1000, o.optLong("stop_timestamp") * 1000))
            }
        } catch (e: Exception) { }
        return out
    }

    companion object {
        fun of(l: Lst): Xt? = when {
            l.type == "xtream" -> Xt(l.a, l.b, l.c)
            l.type == "p2p" && l.b.isNotEmpty() -> Xt(l.a, l.b, l.c)
            else -> null
        }
    }
}

/** Guarda a lista já organizada no aparelho: abre rápido e funciona até sem internet. */
object Cache {
    fun file(c: Context, id: String) = File(c.filesDir, "cache_$id.tsv")

    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    fun save(c: Context, id: String, items: List<Item>) {
        file(c, id).bufferedWriter().use { w ->
            for (i in items) {
                w.write(listOf(i.kind.toString(), i.cat, i.id, i.title, i.logo, i.url, i.rating, i.ext, i.alt, i.plot).joinToString("\t") { clean(it) })
                w.write("\n")
            }
        }
    }

    fun load(c: Context, id: String): List<Item>? {
        val f = file(c, id)
        if (!f.exists()) return null
        val out = ArrayList<Item>()
        try {
            f.bufferedReader().forEachLine { line ->
                val p = line.split("\t")
                if (p.size >= 10) {
                    val it = Item(p[0].toIntOrNull() ?: 0, p[1], p[2], p[3], p[4], p[5], p[6], p[7])
                    it.alt = p[8]
                    it.plot = p[9]
                    out.add(it)
                }
            }
        } catch (e: Exception) { return null }
        return if (out.isEmpty()) null else out
    }
}
