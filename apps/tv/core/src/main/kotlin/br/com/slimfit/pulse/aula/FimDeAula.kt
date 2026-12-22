package br.com.slimfit.pulse.aula

import kotlin.math.roundToInt

/** Passos da apresentação de fim de aula (SPEC → TV → 3, mockup TV-Podio). */
sealed interface PassoFim {
    /** "Aula finalizada!" com os totais da turma. */
    data object Totais : PassoFim
    /** "E o pódio de hoje é…" */
    data object Suspense : PassoFim
    /** Revelação em tela cheia; [lugar] 1, 2 ou 3. */
    data class Revelar(val lugar: Int) : PassoFim
    /** Pódio final, com os botões da professora. */
    data object Final : PassoFim
    /** Um card por aluna, com os minutos em cada zona (D63); fica na tela. */
    data object Cards : PassoFim
}

data class ResumoFim(
    val caloriasTurma: Int,
    /** Média de minutos na zona-alvo entre as alunas que mandaram batimento. */
    val mediaAlvoMin: Int,
    val duracaoMin: Int,
    /** Até 3 alunas, do 1º ao 3º lugar. */
    val podio: List<EstadoCard>,
) {
    /** Totais → suspense → 3º, 2º, 1º → pódio → cards; sem ninguém com batimento, vai direto ao final. */
    val roteiro: List<PassoFim> = buildList {
        add(PassoFim.Totais)
        if (podio.isNotEmpty()) {
            add(PassoFim.Suspense)
            for (lugar in podio.size downTo 1) add(PassoFim.Revelar(lugar))
        }
        add(PassoFim.Final)
        if (podio.isNotEmpty()) add(PassoFim.Cards)
    }

    companion object {
        /** Tempo de cada passo antes do final (o do mockup). */
        const val PASSO_MS = 3_200L
        /** O pódio fica mais tempo, para a foto, antes de dar lugar aos cards. */
        const val PODIO_MS = 12_000L
    }
}

/** Pódio por pontos (desempate por calorias); só entra quem mandou batimento. */
fun EstadoAula.resumoFim(): ResumoFim {
    val ativas = cards.filter { it.segundosAtivos > 0 || it.pontos > 0.0 }
    return ResumoFim(
        caloriasTurma = cards.sumOf { it.calorias }.roundToInt(),
        mediaAlvoMin = if (ativas.isEmpty()) 0 else (ativas.sumOf { it.segundosAlvo } / 60.0 / ativas.size).roundToInt(),
        duracaoMin = (decorridoMs / 60_000.0).roundToInt(),
        podio = ativas.sortedWith(compareByDescending<EstadoCard> { it.pontos }.thenByDescending { it.calorias }).take(3),
    )
}
