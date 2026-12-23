package br.com.slimfit.pulse.aula

/**
 * A hora do aparelho, menos durante a aula: aí ela anda pelo [firme] (tempo desde que o aparelho ligou), a partir do
 * instante em que a aula abriu. Sem isso, a TV acertar o relógio no meio da aula congela os cards ou cria um buraco (D75).
 */
class RelogioAula(private val parede: () -> Long, private val firme: () -> Long) {
    @Volatile private var diferenca: Long? = null

    fun prender() { if (diferenca == null) diferenca = parede() - firme() }
    fun soltar() { diferenca = null }

    fun agora(): Long = diferenca?.let { firme() + it } ?: parede()
}
