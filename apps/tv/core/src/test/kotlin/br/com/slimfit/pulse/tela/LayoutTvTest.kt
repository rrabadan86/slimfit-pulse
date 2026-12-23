package br.com.slimfit.pulse.tela

import kotlin.test.Test
import kotlin.test.assertEquals

/** Regras de layout da tela da TV (código compartilhado com o app Android). */
class LayoutTest {
    @Test
    fun `grade se adapta de 1 a 9 alunas ou mais`() {
        assertEquals(listOf(1, 2, 3, 2, 3, 3, 3, 3, 3, 4, 4, 4), (1..12).map(LayoutTv::colunasDaGrade))
    }

    @Test
    fun `hora falada e contagem ate a aula`() {
        assertEquals(listOf("7h", "18h15", "0h"), listOf("07:00", "18:15", "00:00").map(LayoutTv::horaFalada))
        assertEquals("8:40", LayoutTv.contagem(520_000, 0))
        assertEquals("0:01", LayoutTv.contagem(520_000, 519_100))
        assertEquals(null, LayoutTv.contagem(520_000, 520_000))
        assertEquals(null, LayoutTv.contagem(3_700_000, 0))
    }

    @Test
    fun `chegada mostra a turma, quem ligou e completa com as livres`() {
        assertEquals(listOf(40, 41, 42, 43), LayoutTv.lugares(listOf(41, 40), emptyList(), listOf(44, 43, 42), 4))
        assertEquals(listOf(40, 41, 49), LayoutTv.lugares(listOf(41, 40), listOf(49), listOf(42, 49), 2), "quem está na turma ou ligou nunca some")
    }

    @Test
    fun `circulos cabem na area com qualquer quantidade`() {
        assertEquals(3 to 144f, LayoutTv.circulos(9, 600f, 648f, 52f, 8f, 144f, minColunas = 3))
        for (n in 1..20) {
            val (c, d) = LayoutTv.circulos(n, 600f, 648f, 52f, 8f, 144f, minColunas = 3)
            val linhas = (n + c - 1) / c
            assert(d > 40f && c * (d + 8f) <= 600.1f && linhas * (d + 60f) <= 648.1f) { "$n alunas: $c colunas de $d" }
        }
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

    @Test
    fun `aviso de pulseira sem aluna fica curto`() {
        assertEquals("Pulseira 47 ligada sem aluna", LayoutTv.semAluna(listOf(47)))
        assertEquals("Pulseiras 47 e 48 ligadas sem aluna", LayoutTv.semAluna(listOf(47, 48)))
        assertEquals("Pulseiras 41, 47 e 48 ligadas sem aluna", LayoutTv.semAluna(listOf(41, 47, 48)))
        assertEquals("4 pulseiras ligadas sem aluna", LayoutTv.semAluna(listOf(41, 42, 47, 48)))
    }

    @Test
    fun `linhas crescem ate o maximo e nunca ficam menores que o minimo`() {
        assertEquals(120f, LayoutTv.alturaLinha(330f, 1, 8f, 72f, 120f))
        assertEquals(105f, LayoutTv.alturaLinha(331f, 3, 8f, 72f, 120f), 0.1f)
        assertEquals(72f, LayoutTv.alturaLinha(200f, 4, 8f, 72f, 120f))
    }

    @Test
    fun `resultado enche a tela com qualquer numero de alunas`() {
        assertEquals(emptyList(), LayoutTv.filasResultado(0))
        assertEquals(listOf(2), LayoutTv.filasResultado(2))
        assertEquals(listOf(2, 2), LayoutTv.filasResultado(4))
        assertEquals(listOf(2, 3), LayoutTv.filasResultado(5))
        assertEquals(listOf(3, 3, 4), LayoutTv.filasResultado(10))
        for (n in 1..30) {
            val filas = LayoutTv.filasResultado(n)
            assertEquals(n, filas.sum(), "todas aparecem com $n")
            assertEquals(filas.sorted(), filas, "as filas de cima nunca têm mais que as de baixo ($n)")
        }
    }
}
