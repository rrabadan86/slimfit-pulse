package br.com.slimfit.pulse.receiver

import kotlin.math.abs

/** O que a pulseira transmite sem conexão, para a tela Pulseiras (D93). */
data class ResultadoAnuncio(
    val endereco: String,
    /** Batimento de comparação: outra pulseira conectada agora ou, sem ela, o último desta antes de soltar. */
    val referencia: Int?,
    val anuncios: Int,
    /** Um campo por linha, em decimal: "FF: 72 19 [89] 0". Entre colchetes, o que está perto do batimento de comparação. */
    val linhas: List<String>,
    /** Onde o batimento pode estar, ex.: "campo FF, posição 3". */
    val palpites: List<String>,
)

/**
 * Procura o batimento no anúncio Bluetooth da pulseira. Se ele estiver lá, a TV lê todas ao mesmo tempo, sem o limite de conexões do
 * aparelho (6 na TV box). O formato não é público: a tela mostra os bytes, e o palpite é a posição que acompanha o batimento.
 */
class TesteAnuncio(val endereco: String, val inicioMs: Long, private val ultimoBpm: Int?) {
    private class Posicao(var vezes: Int = 0, var perto: Int = 0)

    private data class Campo(val tipo: Int, val tamanho: Int)

    private val campos = LinkedHashMap<Campo, ByteArray>()
    private val posicoes = HashMap<Pair<Campo, Int>, Posicao>()
    private var anuncios = 0
    private var referencia: Int? = ultimoBpm

    @Synchronized
    fun receber(bytes: ByteArray, bpmDeOutra: Int?) {
        anuncios++
        val ref = (bpmDeOutra ?: ultimoBpm).also { referencia = it }
        campos(bytes).forEach { (tipo, dados) ->
            // Dois anúncios que se alternam podem usar o mesmo campo com tamanhos diferentes.
            val chave = Campo(tipo, dados.size)
            campos[chave] = dados
            if (tipo !in FIXOS && ref != null) dados.forEachIndexed { i, b ->
                posicoes.getOrPut(chave to i) { Posicao() }.apply { vezes++; if (perto(b, ref)) perto++ }
            }
        }
    }

    @Synchronized
    fun resultado(): ResultadoAnuncio {
        val ref = referencia
        return ResultadoAnuncio(
            endereco, ref, anuncios,
            linhas = campos.entries.sortedWith(compareBy({ it.key.tipo }, { it.key.tamanho })).map { (c, dados) ->
                val texto = if (c.tipo in NOMES) String(dados, Charsets.UTF_8).filter { !it.isISOControl() }
                else dados.joinToString(" ") { b -> (b.toInt() and 0xFF).let { if (c.tipo !in FIXOS && ref != null && perto(b, ref)) "[$it]" else "$it" } }
                "${nome(c)}: $texto"
            },
            palpites = posicoes.filterValues { it.vezes >= MINIMO && it.perto >= it.vezes * 0.8 }.keys
                .sortedWith(compareBy({ it.first.tipo }, { it.first.tamanho }, { it.second })).map { (c, i) -> "campo ${nome(c)}, posição ${i + 1}" },
        )
    }

    private fun nome(c: Campo) = "%02X".format(c.tipo) + if (campos.keys.count { it.tipo == c.tipo } > 1) "/${c.tamanho}" else ""

    companion object {
        const val PRAZO_MS = 5 * 60_000L
        private const val MINIMO = 5
        /** Duas pulseiras no mesmo braço chegam a marcar 12 bpm de diferença. */
        private const val FOLGA = 12
        /** Marcadores, listas de serviços, nome e potência: não guardam medida. */
        private val FIXOS = setOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08, 0x09, 0x0A)
        private val NOMES = setOf(0x08, 0x09)

        private fun perto(b: Byte, ref: Int) = abs((b.toInt() and 0xFF) - ref) <= FOLGA

        /** Campos do anúncio: tamanho, tipo e dados, até o preenchimento com zeros. */
        fun campos(bytes: ByteArray): List<Pair<Int, ByteArray>> = buildList {
            var i = 0
            while (i < bytes.size) {
                val n = bytes[i].toInt() and 0xFF
                if (n == 0 || i + 1 + n > bytes.size) break
                add((bytes[i + 1].toInt() and 0xFF) to bytes.copyOfRange(i + 2, i + 1 + n))
                i += 1 + n
            }
        }
    }
}
