package br.com.slimfit.pulse.aula

/**
 * A hora do aparelho, menos durante a aula: aí ela anda pelo [firme] (tempo desde que o aparelho ligou), a partir do
 * instante em que a aula abriu. Sem isso, a TV acertar o relógio no meio da aula congela os cards ou cria um buraco (D75).
 * Se a hora do aparelho está errada, vale a do servidor, contada também pelo [firme] (D82).
 */
class RelogioAula(private val parede: () -> Long, private val firme: () -> Long) {
    @Volatile private var presa: Long? = null
    @Volatile private var doServidor: Long? = null

    fun prender() { if (presa == null) presa = agora() - firme() }
    fun soltar() { presa = null }

    /** Hora que veio na resposta do servidor. Diferença pequena é normal: fica a do aparelho. */
    fun acertar(servidorMs: Long) {
        doServidor = if (kotlin.math.abs(servidorMs - parede()) > TOLERANCIA_MS) servidorMs - firme() else null
    }

    fun agora(): Long = (presa ?: doServidor)?.let { firme() + it } ?: parede()

    private companion object { const val TOLERANCIA_MS = 2 * 60_000L }
}
