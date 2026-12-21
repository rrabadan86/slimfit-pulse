package br.com.slimfit.pulse.nuvem

/** Uma aluna no resultado de uma aula já feita (D41). */
data class LinhaResultado(
    /** Mesma regra do banco ao finalizar: rank por pontos, empate divide a posição. */
    val posicao: Int,
    val participante: ParticipanteNuvem,
) {
    val pontos: Double get() = participante.totais?.pontos ?: 0.0
    val calorias: Double get() = participante.totais?.calorias ?: 0.0
    val minutosAlvo: Int get() = (participante.totais?.segundosAlvo ?: 0) / 60
    val minutosAtivos: Int get() = (participante.totais?.segundosAtivos ?: 0) / 60
}

/** Alunas por posição (pontos; no empate, calorias decide só a ordem da lista). */
fun resultadoPorPosicao(participantes: List<ParticipanteNuvem>): List<LinhaResultado> {
    val ordem = participantes.sortedWith(
        compareByDescending<ParticipanteNuvem> { it.totais?.pontos ?: 0.0 }
            .thenByDescending { it.totais?.calorias ?: 0.0 }
            .thenBy { it.nome },
    )
    var posicao = 0
    var anterior: Double? = null
    return ordem.mapIndexed { i, p ->
        val pts = p.totais?.pontos ?: 0.0
        if (pts != anterior) { posicao = i + 1; anterior = pts }
        LinhaResultado(posicao, p)
    }
}
