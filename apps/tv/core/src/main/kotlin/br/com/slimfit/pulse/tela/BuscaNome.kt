package br.com.slimfit.pulse.tela

import java.text.Normalizer

/** Busca por nome (D59), com a mesma regra da gestão (`apps/web/src/lib/busca.ts`). */
object BuscaNome {
    private val ACENTOS = Regex("\\p{M}+")
    private val ESPACOS = Regex("\\s+")

    private fun simples(t: String) = Normalizer.normalize(t, Normalizer.Form.NFD).replace(ACENTOS, "").lowercase()
    /** Ordem alfabética sem olhar acento nem maiúscula. */
    fun ordem(): Comparator<String> = compareBy { simples(it) }

    private fun palavras(t: String) = simples(t).trim().split(ESPACOS).filter { it.isNotEmpty() }

    /** Cada pedaço digitado começa alguma palavra do nome; quem tem o primeiro nome assim vem antes. */
    fun <T> filtrar(lista: List<T>, texto: String, nome: (T) -> String): List<T> {
        val pedacos = palavras(texto)
        if (pedacos.isEmpty()) return lista
        val (naFrente, resto) = lista
            .filter { x -> palavras(nome(x)).let { ps -> pedacos.all { p -> ps.any { it.startsWith(p) } } } }
            .partition { simples(nome(it)).trim().startsWith(pedacos[0]) }
        return naFrente + resto
    }

    /** Letras que ainda levam a alguém, para apagar as outras no teclado da TV. */
    fun <T> proximasLetras(lista: List<T>, texto: String, nome: (T) -> String): Set<Char> {
        val restantes = filtrar(lista, texto, nome)
        return ('A'..'Z').filter { l -> filtrar(restantes, texto + l, nome).isNotEmpty() }.toSet()
    }
}
