package br.com.slimfit.pulse.aula

import br.com.slimfit.pulse.dominio.Zona
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Aulas anteriores da aluna, para a meta da turma e as conquistas (D84, D85). Só entra aula em que ela teve batimentos. */
data class HistoricoAluna(
    val aulas: Int,
    /** Média de pontos das últimas aulas do mesmo tipo; null = nunca fez este tipo. */
    val mediaPontos: Double? = null,
    /** Mais pontos numa aula deste mês, antes de hoje. */
    val melhorDoMes: Double? = null,
    /** Semanas seguidas com aula, até a semana passada. */
    val semanasSeguidas: Int = 0,
)

/** Regras do desafio, da meta e das frases dos cards (D83 a D85). */
object Desafio {
    /** Tempo acima do limite até o aviso, e de volta até ele sumir. */
    const val SEG_ACIMA = 5
    const val SEG_DE_VOLTA = 10
    /** Faltando isso para o limite, o contorno amarelo avisa (D90). Some um pouco mais abaixo, para não piscar. */
    const val BPM_PERTO = 5
    const val BPM_LONGE = 8
    const val PERTO_DO_LIMITE = "Perto do limite"
    const val BAIXANDO = "Isso, continue"
    const val SEG_TODAS = 10
    const val ENTRE_TODAS_MS = 10 * 60_000L
    const val MOSTRA_TODAS_MS = 4_000L
    const val RETA_FINAL_MS = 5 * 60_000L
    /** Quem não apareceu até aqui faltou: sai da conta da meta. */
    const val PRAZO_CHEGAR_MS = 10 * 60_000L
    private const val RECORDE_PERTO = 9
    const val NO_SEU_RITMO = "No seu ritmo"

    /** Desafio do dia: 40% da aula na zona-alvo. */
    fun minutosNoAlvo(duracaoMin: Int): Int = (duracaoMin * 0.4).roundToInt()

    /** Soma da média de cada uma, mais 5%. Quem não tem média conta com a das colegas; sem média nenhuma, não há meta. */
    fun metaDaTurma(medias: List<Double?>): Int? {
        val conhecidas = medias.filterNotNull().filter { it > 0 }
        if (conhecidas.isEmpty()) return null
        return ceil(conhecidas.average() * medias.size * 1.05 - 1e-6).toInt()
    }

    /** O que o card diz. Para quem tem limite, a TV nunca pede para subir nem fala em recorde. */
    fun frase(
        pct: Double, zona: Zona?, alvo: Zona, segundosSeguidos: Int, limite: Int?, acimaDoLimite: Boolean, pertoDoLimite: Boolean, bpm: Int,
        muitoAlto: Boolean, retaFinal: Boolean, pontos: Double, recorde: Double?,
    ): String {
        if (limite != null) return when {
            acimaDoLimite -> if (bpm > limite) "Baixe para $limite" else BAIXANDO
            pertoDoLimite -> PERTO_DO_LIMITE
            else -> NO_SEU_RITMO
        }
        if (muitoAlto) return "Acima de 95%, alivie"
        if (retaFinal && recorde != null && recorde > 0) {
            val falta = recorde.roundToInt() - pontos.roundToInt()
            if (falta < 0) return "Novo recorde!"
            if (falta <= RECORDE_PERTO) return if (falta == 0) "Igualou o recorde" else "Recorde em $falta ${if (falta == 1) "pt" else "pts"}"
        }
        return when {
            zona == null -> "Aquecendo"
            zona == alvo -> "No alvo ${segundosSeguidos / 60}:${"%02d".format(segundosSeguidos % 60)}"
            zona < alvo -> "Suba ${ceil(alvo.minPct - pct).toInt().coerceAtLeast(1)}%"
            else -> "Alivie um pouco"
        }
    }

    /** Uma conquista por aluna, só com o que aconteceu de verdade. null = ela não treinou. */
    fun conquista(pontos: Double, segundosAlvo: Int, segundosAtivos: Int, recorde: Double?, h: HistoricoAluna?, temLimite: Boolean): String? {
        val pts = pontos.roundToInt()
        return when {
            pontos <= 0.0 && segundosAtivos < 60 -> null
            recorde != null && recorde > 0 && pontos > recorde -> "Novo recorde: $pts pts"
            h != null && h.aulas == 0 -> "Primeira aula"
            h?.melhorDoMes != null && h.melhorDoMes > 0 && pontos > h.melhorDoMes -> "Melhor aula do mês"
            h != null && h.semanasSeguidas >= 2 -> "${h.semanasSeguidas + 1} semanas seguidas"
            segundosAlvo >= 60 && !temLimite -> "${segundosAlvo / 60} min no alvo"
            segundosAtivos >= 60 -> "${segundosAtivos / 60} min de treino"
            else -> "$pts pts"
        }
    }

    /** "Hoje é a sua 9ª aula no mês", ao entrar na turma. */
    fun boasVindas(aulasNoMes: Int?, h: HistoricoAluna?): String = when {
        h?.aulas == 0 -> "Boa primeira aula!"
        aulasNoMes == null -> "Boa aula!"
        else -> "Hoje é a sua ${aulasNoMes + 1}ª aula no mês"
    }
}
