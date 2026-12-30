package br.com.slimfit.pulse.receiver

/** Batimento e bateria lidos do anúncio, sem conexão. [bpm] null: ligada, mas ainda sem medir. */
data class MedidaAnuncio(val bpm: Int?, val bateriaPct: Int)

/**
 * A Coospo HW807 transmite o batimento no próprio anúncio Bluetooth (D94): campo do fabricante com 6 bytes, `0 0 x x bateria bpm`.
 * O `x x` muda de pulseira para pulseira (0, 18 e 58 na sala) e não importa.
 * Assim a TV lê todas ao mesmo tempo, sem gastar conexão. O formato não é público: foi medido na sala, e qualquer coisa diferente
 * dele volta para o caminho normal, com conexão.
 */
object AnuncioBatimento {
    private const val FABRICANTE = 0xFF
    private const val TAMANHO = 6
    private val BPM = 30..240

    fun ler(nome: String?, anuncio: ByteArray?): MedidaAnuncio? {
        if (anuncio == null || nome?.uppercase()?.contains("HW807") != true) return null
        val d = TesteAnuncio.campos(anuncio).firstOrNull { it.first == FABRICANTE && it.second.size == TAMANHO }?.second ?: return null
        if (d[0] != 0.toByte() || d[1] != 0.toByte()) return null
        val bateria = d[4].toInt() and 0xFF
        val bpm = d[5].toInt() and 0xFF
        if (bateria > 100) return null
        // Zero ou um valor impossível é pulseira fora do braço: continua lida por aqui, sem gastar conexão.
        return MedidaAnuncio(bpm.takeIf { it in BPM }, bateria)
    }
}
