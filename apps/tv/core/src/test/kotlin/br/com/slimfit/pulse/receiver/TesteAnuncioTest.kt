package br.com.slimfit.pulse.receiver

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TesteAnuncioTest {
    private fun anuncio(vararg dados: Int) = byteArrayOf(2, 1, 6, 5, 9) + "HW80".toByteArray() + byteArrayOf((dados.size + 1).toByte(), -1) +
        dados.map { it.toByte() }.toByteArray() + ByteArray(20)

    @Test
    fun `le os campos e para no preenchimento`() {
        assertEquals(listOf(1, 9, 255), TesteAnuncio.campos(anuncio(72, 19, 200)).map { it.first })
        assertEquals(emptyList(), TesteAnuncio.campos(byteArrayOf(9, 1, 2)).map { it.first }, "campo maior que o anúncio")
        assertEquals(emptyList(), TesteAnuncio.campos(ByteArray(0)).map { it.first })
    }

    @Test
    fun `acha a posicao que acompanha o batimento`() {
        val t = TesteAnuncio("AA", 0, ultimoBpm = 80)
        (80..140 step 5).forEach { bpm -> t.receber(anuncio(72, 19, 85, bpm - 1), bpmDeOutra = bpm) }
        val r = t.resultado()
        assertEquals(listOf("campo FF, posição 4"), r.palpites, "o 85 parado não acompanha")
        assertEquals("FF: 72 19 85 [139]", r.linhas.last())
        assertEquals("09: HW80", r.linhas[1])
        assertEquals(140, r.referencia)
        assertEquals(13, r.anuncios)
    }

    @Test
    fun `sem batimento no anuncio ou sem comparacao nao ha palpite`() {
        val t = TesteAnuncio("AA", 0, ultimoBpm = 90)
        repeat(20) { t.receber(anuncio(1, 2, 3), null) }
        assertTrue(t.resultado().palpites.isEmpty())
        val s = TesteAnuncio("AA", 0, ultimoBpm = null)
        repeat(20) { s.receber(anuncio(90), null) }
        assertTrue(s.resultado().palpites.isEmpty())
        assertEquals("FF: 90", s.resultado().linhas.last())
    }

    @Test
    fun `dois anuncios alternados com o mesmo campo ficam separados`() {
        val t = TesteAnuncio("AA", 0, ultimoBpm = 90)
        repeat(6) { t.receber(anuncio(7, 91), null); t.receber(anuncio(1, 2, 3), null) }
        assertEquals(1, t.resultado().palpites.size)
        assertEquals(4, t.resultado().linhas.size)
    }
}
