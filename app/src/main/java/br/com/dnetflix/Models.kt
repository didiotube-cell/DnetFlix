package br.com.dnetflix

/** Uma lista salva no app (Xtream, M3U por link/arquivo ou P2P). */
class Lst(
    val id: String,
    var name: String,
    val type: String,          // "xtream" | "m3u" | "p2p"
    var a: String,             // servidor ou link ou "file:caminho"
    var b: String = "",        // usuário
    var c: String = "",        // senha
    var updated: Long = 0L
)

class Ep(val id: String, val season: Int, val num: Int, val title: String, val url: String, val plot: String = "")

/** kind: 0 = canal ao vivo, 1 = filme, 2 = série, 3 = episódio solto (só durante a leitura de M3U). */
class Item(
    val kind: Int,
    val cat: String,
    val id: String,
    var title: String,
    val logo: String,
    val url: String,
    val rating: String = "",
    val ext: String = ""
) {
    var alt = ""                       // plano B do endereço (ex.: .ts quando o .m3u8 falha)
    var plot = ""
    var eps: ArrayList<Ep>? = null
    val key: String get() = "$kind|$id"
}

object Adult {
    private val re = Regex("adult|xxx|\\+18|18\\+|porn|erotic|sexo|hentai", RegexOption.IGNORE_CASE)
    fun isAdult(i: Item) = re.containsMatchIn(i.cat) || re.containsMatchIn(i.title)
}

class Content(val all: List<Item>) {
    val live = all.filter { it.kind == 0 }
    val movies = all.filter { it.kind == 1 }
    val series = all.filter { it.kind == 2 }
    val index: Map<String, Item> = all.associateBy { it.key }

    fun cats(list: List<Item>): LinkedHashMap<String, ArrayList<Item>> {
        val m = LinkedHashMap<String, ArrayList<Item>>()
        for (i in list) m.getOrPut(i.cat) { ArrayList() }.add(i)
        return m
    }

    companion object {
        private val EP = Regex("[Ss](\\d{1,2})[\\s._-]*[Ee](\\d{1,3})")

        /** Junta episódios soltos de M3U (Nome S01E02) em séries. */
        fun build(raw: List<Item>): Content {
            val out = ArrayList<Item>()
            val groups = LinkedHashMap<String, Item>()
            for (i in raw) {
                if (i.kind != 3) { out.add(i); continue }
                val m = EP.find(i.title)
                if (m == null) {
                    val s = Item(2, i.cat, i.id, i.title, i.logo, "")
                    s.eps = arrayListOf(Ep(i.id, 1, 1, i.title, i.url))
                    out.add(s)
                    continue
                }
                var name = i.title.substring(0, m.range.first).trim(' ', '-', '.', '_')
                if (name.isEmpty()) name = i.title
                val gk = i.cat + "|" + name.lowercase()
                var s = groups[gk]
                if (s == null) {
                    s = Item(2, i.cat, "g" + groups.size, name, i.logo, "")
                    s.eps = ArrayList()
                    groups[gk] = s
                    out.add(s)
                }
                s.eps!!.add(Ep(i.id, m.groupValues[1].toInt(), m.groupValues[2].toInt(), i.title, i.url))
            }
            return Content(out)
        }
    }
}
