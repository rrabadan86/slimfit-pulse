package br.com.slimfit.pulse.receiver

/** Batimento e bateria lidos do anúncio, sem conexão. [bpm] null: ligada, mas ainda sem medir. */
data class MedidaAnuncio(val bpm: Int?, val bateriaPct: Int)

/**
 * A Coospo HW807 transmite o batimento no próprio anúncio Bluetooth (D94): campo do fabricante com 6 bytes, `0 0 18 0 bateria bpm`.
 * Assim a TV lê todas ao mesmo tempo, sem gastar conexão. O formato não é público: foi medido na sala, e qualquer coisa diferente
 * dele volta para o caminho normal, com conexão.
 */
object AnuncioBatimento {
    private const val FABRICANTE = 0xFF
    private val INICIO = byteArrayOf(0, 0, 18, 0)

    fun ler(nome: String?, anuncio: ByteArray?): MedidaAnuncio? {
        if (anuncio == null || nome?.trim()?.uppercase()?.startsWith("COOSPO") != true) return null
        val d = TesteAnuncio.campos(anuncio).firstOrNull { it.first == FABRICANTE && it.second.size == 6 }?.second ?: return null
        if (!d.copyOfRange(0, 4).contentEquals(INICIO)) return null
        val bateria = d[4].toInt() and 0xFF
        val bpm = d[5].toInt() and 0xFF
        if (bateria > 100 || bpm in 1..29 || bpm > 240) return null
        return MedidaAnuncio(bpm.takeIf { it > 0 }, bateria)
    }
}
