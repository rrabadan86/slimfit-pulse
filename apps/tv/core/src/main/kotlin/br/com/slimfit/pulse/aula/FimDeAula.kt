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
    val minutosAlvoTurma: Int = 0,
    val pontosTurma: Int = 0,
    val metaTurma: Int? = null,
    /** Quem ficou fora do pódio, com o que cada uma conseguiu hoje (D85). */
    val conquistas: List<EstadoCard> = emptyList(),
) {
    val bateuMeta: Boolean get() = metaTurma != null && pontosTurma >= metaTurma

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
        /** Quanto cada passo fica na tela. O pódio fica mais tempo, para a foto e a lista de conquistas. */
        fun duracaoMs(p: PassoFim): Long = when (p) {
            PassoFim.Totais -> 7_000
            PassoFim.Suspense -> 4_000
            is PassoFim.Revelar -> if (p.lugar == 1) 6_000 else 4_500
            PassoFim.Final -> 25_000
            PassoFim.Cards -> 0
        }
    }
}

/** Pódio por pontos (desempate por calorias); só entra quem mandou batimento. */
fun EstadoAula.resumoFim(): ResumoFim {
    val ativas = cards.filter { it.segundosAtivos > 0 || it.pontos > 0.0 }
    val ordem = ativas.sortedWith(compareByDescending<EstadoCard> { it.pontos }.thenByDescending { it.calorias })
    return ResumoFim(
        caloriasTurma = cards.sumOf { it.calorias }.roundToInt(),
        mediaAlvoMin = if (ativas.isEmpty()) 0 else (ativas.sumOf { it.segundosAlvo } / 60.0 / ativas.size).roundToInt(),
        duracaoMin = (decorridoMs / 60_000.0).roundToInt(),
        podio = ordem.take(3),
        minutosAlvoTurma = cards.sumOf { it.segundosAlvo } / 60,
        pontosTurma = pontosTurma,
        metaTurma = metaTurma,
        conquistas = ordem.drop(3).filter { it.conquista != null },
    )
}
