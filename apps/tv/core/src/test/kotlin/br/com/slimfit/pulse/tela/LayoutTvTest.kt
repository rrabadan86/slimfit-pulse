package br.com.slimfit.pulse.tela

import kotlin.test.Test
import kotlin.test.assertEquals

/** Regras de layout da tela da TV (código compartilhado com o app Android). */
class LayoutTest {
    @Test
    fun `grade se adapta de 1 a 9 alunas ou mais`() {
        assertEquals(listOf(1, 2, 2, 2, 3, 3, 3, 3, 3, 4, 4, 4), (1..12).map(LayoutTv::colunasDaGrade))
    }

    @Test
    fun `cronometro crescente`() {
        assertEquals("00:00", LayoutTv.cronometro(0))
        assertEquals("07:05", LayoutTv.cronometro(425_999))
        assertEquals("1:02:09", LayoutTv.cronometro(3_729_000))
    }

    @Test
    fun `medidor de 50 a 100 por cento`() {
        assertEquals(0f, LayoutTv.fracaoMedidor(40.0))
        assertEquals(0.6f, LayoutTv.fracaoMedidor(80.0), 1e-6f)
        assertEquals(1f, LayoutTv.fracaoMedidor(112.0))
    }

    @Test
    fun `nomes curtos so ganham inicial quando repetem`() {
        assertEquals(
            listOf("Ana P.", "Bruna", "Ana C.", "Maria"),
            LayoutTv.nomesCurtos(listOf("Ana Paula Souza", "Bruna Lima", "ana de Castro".replaceFirstChar { it.uppercase() }, "Maria")),
        )
        assertEquals(listOf("Ana Souza", "Ana Reis"), LayoutTv.nomesCurtos(listOf("Ana Paula Souza", "Ana Priscila Reis")))
        assertEquals(listOf("Ana", "Ana"), LayoutTv.nomesCurtos(listOf("Ana", "Ana")))
    }

    @Test
    fun `pulseiras livres em faixas`() {
        assertEquals("41–43 · 47", LayoutTv.faixas(listOf(47, 42, 41, 43)))
        assertEquals("40 · 41 · 50", LayoutTv.faixas(listOf(40, 41, 50)))
        assertEquals("", LayoutTv.faixas(emptyList()))
    }
}
