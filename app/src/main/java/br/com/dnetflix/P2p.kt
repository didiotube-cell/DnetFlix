package br.com.dnetflix

import java.net.URLEncoder

/**
 * Ponto de encaixe do P2P (Binstream/TVBus e similares).
 * Links tvbus://, p2p:// e binstream:// passam por aqui antes de tocar.
 *
 * Hoje o app fala com o motor P2P por um "gateway" HTTP local (configurado em Ajustes).
 * Para usar o SDK nativo da Binstream, troque o corpo de [resolve] pela chamada do SDK
 * (ele devolve um endereço http://127.0.0.1:porta/... que o player já sabe tocar).
 */
object P2p {
    fun isP2p(url: String): Boolean =
        url.startsWith("tvbus://") || url.startsWith("p2p://") || url.startsWith("binstream://")

    /** Endereço para tocar, ou null se for P2P e ainda não houver motor/gateway configurado. */
    fun resolve(url: String): String? {
        if (!isP2p(url)) return url
        val g = Store.gateway.trim()
        if (g.isEmpty()) return null
        return g.replace("{link}", URLEncoder.encode(url, "UTF-8")).replace("{raw}", url)
    }
}
