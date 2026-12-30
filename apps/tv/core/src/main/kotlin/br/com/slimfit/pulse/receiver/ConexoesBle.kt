package br.com.slimfit.pulse.receiver

/**
 * Quem fica com as conexões Bluetooth, que são poucas (D66): primeiro quem está na aula, depois os
 * sensores cadastrados, por último os desconhecidos (o relógio de alguém que passa na porta).
 */
object ConexoesBle {
    const val DESCONHECIDO = 0
    const val CADASTRADO = 1
    const val NA_AULA = 2

    sealed interface Decisao {
        data object Conectar : Decisao
        /** Fecha [sai] para dar lugar. */
        data class Trocar(val sai: String) : Decisao
        data object Esperar : Decisao
    }

    /** Só tira quem tem prioridade menor: entre iguais fica quem já está, para não ficar trocando. */
    fun decidir(conectados: Collection<String>, novo: String, max: Int, prioridade: (String) -> Int): Decisao {
        if (conectados.size < max) return Decisao.Conectar
        val sai = conectados.minByOrNull(prioridade) ?: return Decisao.Esperar
        return if (prioridade(sai) < prioridade(novo)) Decisao.Trocar(sai) else Decisao.Esperar
    }

    /**
     * O aparelho pode aguentar menos que [max], e ele não avisa: as conexões a mais só falham. Se quem está na aula falhou
     * [FALHAS_CHEIO] vezes, sai uma pulseira que ninguém está usando (D92).
     */
    fun decidirComFalhas(conectados: Collection<String>, novo: String, max: Int, falhas: Int, prioridade: (String) -> Int): Decisao {
        if (falhas >= FALHAS_CHEIO && prioridade(novo) == NA_AULA && conectados.size >= MINIMO_CHEIO) {
            val d = decidir(conectados, novo, conectados.size, prioridade)
            if (d is Decisao.Trocar) return d
        }
        return decidir(conectados, novo, max, prioridade)
    }

    private const val FALHAS_CHEIO = 2
    private const val MINIMO_CHEIO = 4

    /**
     * Pulseiras com número que já foram ouvidas e estão sem conexão: ficam com um pedido aberto no Android, que conecta
     * assim que elas voltarem a ser ouvidas (D71). Só cabem nos lugares livres, primeiro quem está na aula.
     */
    fun aguardar(ouvidas: Collection<String>, conectados: Collection<String>, max: Int, prioridade: (String) -> Int): Set<String> =
        ouvidas.filter { it !in conectados && prioridade(it) > DESCONHECIDO }.sorted().sortedByDescending(prioridade)
            .take((max - conectados.size).coerceAtLeast(0)).toSet()
}
