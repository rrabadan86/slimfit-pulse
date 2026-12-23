package br.com.slimfit.pulse.aula

import br.com.slimfit.pulse.dominio.TipoAula
import br.com.slimfit.pulse.dominio.Zona
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class FimDeAulaTest {
    private val tipo = TipoAula("SlimFit", Zona.Z4, Zona.entries.associateWith { 1.0 })

    private fun card(n: Int, nome: String, pts: Double, cal: Double, alvoSeg: Int, ativosSeg: Int) = EstadoCard(
        numeroPulseira = n, nome = nome, fotoUrl = null, bpm = null, pctFcMax = null, zona = null, naZonaAlvo = false,
        tendencia = Tendencia.entries.first(), calorias = cal, pontos = pts, segundosAlvo = alvoSeg, segundosAtivos = ativosSeg,
        segundosPorZona = emptyMap(), historicoPct = emptyList(), bateriaPct = null, sinal = 0, alerta = false,
    )

    private fun estado(vararg c: EstadoCard) = EstadoAula(FaseAula.FINALIZADA, tipo, 52 * 60_000L + 20_000, c.toList(), emptyList(), false)

    @Test fun `podio por pontos com desempate por calorias e sem quem nao mandou batimento`() {
        val r = estado(
            card(41, "Ana Paula", 40.0, 500.0, 20 * 60, 50 * 60),
            card(42, "Bia", 55.0, 400.0, 30 * 60, 50 * 60),
            card(43, "Carla", 40.0, 520.0, 10 * 60, 50 * 60),
            card(44, "Dani", 12.0, 100.0, 0, 20 * 60),
            card(45, "Eva sem pulseira", 0.0, 0.0, 0, 0),
        ).resumoFim()
        assertEquals(listOf("Bia", "Carla", "Ana Paula"), r.podio.map { it.nome })
        assertEquals(1520, r.caloriasTurma)
        assertEquals(15, r.mediaAlvoMin) // (20 + 30 + 10 + 0) / 4 ativas
        assertEquals(52, r.duracaoMin)
        assertEquals(60, r.minutosAlvoTurma)
        assertEquals(147, r.pontosTurma)
        assertEquals(false, r.bateuMeta)
        assertEquals(
            listOf(PassoFim.Totais, PassoFim.Suspense, PassoFim.Revelar(3), PassoFim.Revelar(2), PassoFim.Revelar(1), PassoFim.Final, PassoFim.Cards),
            r.roteiro,
        )
    }

    @Test fun `conquistas de quem ficou fora do podio e meta batida`() {
        val quatro = (1..5).map { card(40 + it, "Aluna $it", 60.0 - it * 10, 90.0, 60, 600).copy(conquista = "$it min no alvo".takeIf { _ -> it != 5 }) }
        val r = estado(*quatro.toTypedArray()).copy(metaTurma = 150).resumoFim()
        assertEquals(listOf("Aluna 4"), r.conquistas.map { it.nome })
        assertEquals(true, r.bateuMeta)
    }

    @Test fun `com duas alunas revela 2o e 1o, sem ninguem vai direto ao final`() {
        val duas = estado(card(41, "Ana", 10.0, 90.0, 60, 600), card(42, "Bia", 20.0, 80.0, 60, 600)).resumoFim()
        assertEquals(listOf(PassoFim.Totais, PassoFim.Suspense, PassoFim.Revelar(2), PassoFim.Revelar(1), PassoFim.Final, PassoFim.Cards), duas.roteiro)
        val nenhuma = estado(card(41, "Ana", 0.0, 0.0, 0, 0)).resumoFim()
        assertEquals(listOf(PassoFim.Totais, PassoFim.Final), nenhuma.roteiro)
        assertEquals(0, nenhuma.mediaAlvoMin)
    }
}
