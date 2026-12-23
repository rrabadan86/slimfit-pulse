package br.com.slimfit.pulse.tela

import kotlin.math.abs

/** "De quem é a pulseira?" (D86): primeiro quem mais fez aula neste horário nas últimas 4 semanas; depois, ordem alfabética. */
object QuemCostumaVir {
    private const val PERTO_MIN = 30

    private fun minutos(hora: String): Int? = hora.split(':').let { p -> p.getOrNull(0)?.toIntOrNull()?.let { h -> h * 60 + (p.getOrNull(1)?.toIntOrNull() ?: 0) } }

    /** [hora] "HH:mm" da aula. Vale até meia hora de diferença: a avulsa começa fora da grade. */
    fun vezes(horarios: Map<String, Int>, hora: String): Int {
        val aula = minutos(hora) ?: return 0
        return horarios.entries.sumOf { (h, n) -> if (minutos(h)?.let { abs(it - aula) <= PERTO_MIN } == true) n else 0 }
    }

    fun <T> ordenar(lista: List<T>, hora: String, horarios: (T) -> Map<String, Int>, nome: (T) -> String): List<T> =
        lista.sortedWith(compareByDescending<T> { vezes(horarios(it), hora) }.thenBy(BuscaNome.ordem()) { nome(it) })
}
