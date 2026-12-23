package br.com.slimfit.pulse.receiver

import br.com.slimfit.pulse.receiver.RodizioBusca.Modo
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class RodizioBuscaTest {
    /** Anda de 1 em 1 s; [chega] diz se chegou anúncio, [tem] se há pulseira. Devolve os segundos em que o modo mudou. */
    private fun rodar(segundos: Int, r: RodizioBusca = RodizioBusca(), chega: (Modo) -> Boolean, tem: (Modo) -> Boolean): List<Int> =
        (0..segundos).filter { s -> if (chega(r.modo)) r.ouviu(); r.passo(s * 1000L, tem(r.modo)) }

    @Test
    fun `onde a ampla funciona, nunca troca`() = assertEquals(emptyList(), rodar(3600, chega = { true }, tem = { true }))

    @Test
    fun `sem nada por perto, reveza`() = assertEquals(listOf(20, 40, 60), rodar(70, chega = { false }, tem = { false }))

    @Test
    fun `ampla surda - fica na dirigida e confere a ampla a cada 5 min`() {
        // A pulseira conectada continua conectada quando a busca muda.
        val r = RodizioBusca()
        var achou = false
        val trocas = rodar(360, r, chega = { it == Modo.DIRIGIDA }, tem = { if (it == Modo.DIRIGIDA) achou = true; achou })
        assertEquals(listOf(20, 320, 340), trocas)
        assertEquals(Modo.DIRIGIDA, r.modo)
    }

    @Test
    fun `ampla ouve, mas a pulseira apareceu na dirigida - volta logo para a ampla`() {
        var achou = false
        assertEquals(listOf(20, 40), rodar(600, chega = { true }, tem = { if (it == Modo.DIRIGIDA) achou = true; achou }))
    }

    @Test
    fun `texto do diagnostico`() {
        assertEquals("Ouvindo 14 aparelhos Bluetooth · busca 1 · Chromecast", DiagnosticoBle(14, Modo.AMPLA, false).texto("Chromecast"))
        assertEquals("Nenhum Bluetooth por perto · busca 2 · falhas ao conectar: 3 (código 133) · TV", DiagnosticoBle(0, Modo.DIRIGIDA, true, 3, 133).texto("TV"))
    }
}
