package br.com.slimfit.pulse.tela

import br.com.slimfit.pulse.nuvem.EstadoVez
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** O que a TV diz sobre a aula da vez, no dia e na chegada (D88). */
object ChamadaAula {
    private val DIA = DateTimeFormatter.ofPattern("EEEE, dd/MM", Locale.forLanguageTag("pt-BR"))
    private val HORA = DateTimeFormatter.ofPattern("HH:mm")

    private fun hora(ms: Long, fuso: ZoneId) = LayoutTv.horaFalada(HORA.format(Instant.ofEpochMilli(ms).atZone(fuso)))

    /** "SlimFit das 7h", "Funcional da 1h30". */
    fun daHora(nome: String, inicioMs: Long, fuso: ZoneId): String = hora(inicioMs, fuso).let { "$nome ${if (it.startsWith("1h")) "da" else "das"} $it" }

    /** "hoje", "amanhã" ou "quarta-feira, 23/12". */
    private fun dia(ms: Long, agoraMs: Long, fuso: ZoneId): String {
        val d = Instant.ofEpochMilli(ms).atZone(fuso).toLocalDate()
        val hoje = Instant.ofEpochMilli(agoraMs).atZone(fuso).toLocalDate()
        return when (d) { hoje -> "hoje"; hoje.plusDays(1) -> "amanhã"; else -> DIA.format(d) }
    }

    /** Linha e número grande da chegada: "SlimFit das 7h começa em" + "8:40". */
    fun naChegada(nome: String, estado: EstadoVez, inicioMs: Long, iniciadaEmMs: Long?, agoraMs: Long, fuso: ZoneId): Pair<String, String> = when (estado) {
        EstadoVez.EM_ANDAMENTO -> "${daHora(nome, inicioMs, fuso)} em andamento há" to "${((agoraMs - (iniciadaEmMs ?: inicioMs)) / 60_000).coerceAtLeast(0)} min"
        EstadoVez.ABERTA -> LayoutTv.contagem(inicioMs, agoraMs)?.let { "${daHora(nome, inicioMs, fuso)} começa em" to it } ?: (daHora(nome, inicioMs, fuso) to "É hora!")
        EstadoVez.FECHADA -> "$nome ${dia(inicioMs, agoraMs, fuso)} às" to hora(inicioMs, fuso)
    }

    /** Frase ao lado do relógio, na tela do dia. */
    fun noDia(nome: String, estado: EstadoVez, inicioMs: Long, abreEmMs: Long?, agoraMs: Long, fuso: ZoneId): String {
        fun min(ms: Long) = Math.floorDiv(ms - agoraMs + 59_999L, 60_000L)
        val aula = daHora(nome, inicioMs, fuso)
        return when (estado) {
            EstadoVez.EM_ANDAMENTO -> "$aula em andamento"
            EstadoVez.ABERTA -> if (min(inicioMs) > 0) "$aula começa em ${min(inicioMs)} min" else "$aula: é hora de começar"
            EstadoVez.FECHADA -> {
                val falta = abreEmMs?.let(::min)
                if (falta != null && falta in 1..60) "$aula abre em $falta min" else "A próxima é $nome ${dia(inicioMs, agoraMs, fuso)} às ${hora(inicioMs, fuso)}"
            }
        }
    }
}
