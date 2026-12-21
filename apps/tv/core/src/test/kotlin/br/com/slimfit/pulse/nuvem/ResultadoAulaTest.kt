package br.com.slimfit.pulse.nuvem

import br.com.slimfit.pulse.aula.TotaisAluna
import br.com.slimfit.pulse.dominio.Zona
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class ResultadoAulaTest {
    private fun p(nome: String, pontos: Double, kcal: Double) = ParticipanteNuvem(
        "part-$nome", "u-$nome", nome, null, null, null, null, null, "pu", 40, null,
        totais = if (pontos == 0.0 && kcal == 0.0) null
        else TotaisAluna(kcal, pontos, 1200, 2400, Zona.entries.associateWith { 0 }),
    )

    @Test
    fun `ordena por pontos e empate divide a posicao, como o banco`() {
        val r = resultadoPorPosicao(listOf(p("Ana", 10.0, 200.0), p("Bia", 30.0, 300.0), p("Cris", 10.0, 250.0), p("Dani", 0.0, 0.0)))
        assertEquals(listOf("Bia", "Cris", "Ana", "Dani"), r.map { it.participante.nome })
        assertEquals(listOf(1, 2, 2, 4), r.map { it.posicao })
        assertEquals(20, r[0].minutosAlvo)
        assertEquals(40, r[0].minutosAtivos)
        assertEquals(0.0, r[3].pontos)
    }
}
