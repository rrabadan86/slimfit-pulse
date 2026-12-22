package br.com.slimfit.pulse.nuvem

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class ResultadoAulaTest {
    private data class A(val nome: String, val pontos: Double, val kcal: Double)
    private val turma = listOf(A("Ana", 10.0, 200.0), A("Bia", 30.0, 300.0), A("Cris", 10.0, 450.0), A("Dani", 0.0, 0.0))

    @Test
    fun `ordena por pontos e empate divide a posicao, como o banco`() {
        val r = posicionar(turma, { it.pontos }, { it.kcal }, { it.nome })
        assertEquals(listOf(1 to "Bia", 2 to "Cris", 2 to "Ana", 4 to "Dani"), r.map { it.first to it.second.nome })
    }

    @Test
    fun `por calorias a ordem e outra`() {
        val r = posicionar(turma, { it.kcal }, { it.pontos }, { it.nome })
        assertEquals(listOf(1 to "Cris", 2 to "Bia", 3 to "Ana", 4 to "Dani"), r.map { it.first to it.second.nome })
    }
}
