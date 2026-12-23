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
    fun `ampla ouve outros aparelhos - o radio esta bom, nao troca`() = assertEquals(emptyList(), rodar(600, chega = { true }, tem = { false }))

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
        val r = RodizioBusca()
        var achou = false
        var ampla = 0
        // A ampla só começa a ouvir na segunda vez.
        assertEquals(listOf(20, 320), rodar(600, r, chega = { if (it == Modo.AMPLA) ampla++; it == Modo.DIRIGIDA || ampla > 30 }, tem = { if (it == Modo.DIRIGIDA) achou = true; achou }))
    }

    @Test
    fun `sinal fraco - avisa so se durar, e nao pisca quando a pulseira some`() {
        val f = SinalFraco()
        assertEquals(listOf(false, false, true), listOf(0L, 7_000L, 8_000L).map { f.passo(it, -90) })
        assertEquals(true, f.passo(40_000, null))
        assertEquals(false, f.passo(70_000, null))
        f.passo(80_000, -90); f.passo(90_000, -90)
        assertEquals(false, f.passo(91_000, -60), "aproximou: some na hora")
    }

    @Test
    fun `pedido aberto so para pulseira com numero, sem conexao e com lugar livre`() {
        val prio = { e: String -> when (e) { "A", "B" -> ConexoesBle.CADASTRADO; "C" -> ConexoesBle.NA_AULA; else -> ConexoesBle.DESCONHECIDO } }
        assertEquals(setOf("B", "C"), ConexoesBle.aguardar(listOf("A", "B", "C", "X"), listOf("A"), 9, prio))
        assertEquals(setOf("C"), ConexoesBle.aguardar(listOf("A", "B", "C"), listOf("Y"), 2, prio))
        assertEquals(emptySet(), ConexoesBle.aguardar(listOf("A", "C"), listOf("Y", "Z"), 2, prio))
    }

    @Test
    fun `texto do diagnostico`() {
        assertEquals("Ouvindo 14 aparelhos Bluetooth · busca 1 · Chromecast", DiagnosticoBle(14, Modo.AMPLA, false).texto("Chromecast"))
        assertEquals("Nenhum Bluetooth por perto · busca 2 · falhas ao conectar: 3 (código 133) · TV", DiagnosticoBle(0, Modo.DIRIGIDA, true, 3, 133).texto("TV"))
    }
}
