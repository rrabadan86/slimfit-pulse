package br.com.slimfit.pulse.nuvem

/** Posições de um resultado, com a mesma regra do banco ao finalizar: do maior [valor] para o menor; iguais dividem a posição e [desempate] decide só a ordem da lista. */
fun <T> posicionar(itens: List<T>, valor: (T) -> Double, desempate: (T) -> Double, nome: (T) -> String): List<Pair<Int, T>> {
    var posicao = 0
    var anterior: Double? = null
    return itens.sortedWith(compareByDescending(valor).thenByDescending(desempate).thenBy(nome)).mapIndexed { i, item ->
        val v = valor(item)
        if (v != anterior) { posicao = i + 1; anterior = v }
        posicao to item
    }
}
