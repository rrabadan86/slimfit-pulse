package br.com.slimfit.pulse.aula

import br.com.slimfit.pulse.simulacao.DemoSimulacao
import br.com.slimfit.pulse.simulacao.SimulatedReceiver
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ControladorAulaTest {
    @Test
    fun `liga simulador, inicia, conta e finaliza`() {
        val disp = StandardTestDispatcher()
        val escopo = TestScope(disp)
        val relogio = { disp.scheduler.currentTime }
        val receptor = SimulatedReceiver(relogio = relogio)
        val c = ControladorAula(
            escopo = escopo,
            leituras = receptor::leituras,
            novaAula = { AulaAoVivo(DemoSimulacao.tipoSlimFit, DemoSimulacao.participantes, DemoSimulacao.numeroPorSensor) },
            relogio = relogio,
            trilho = disp,
        )
        escopo.advanceTimeBy(5_000); escopo.runCurrent()
        assertEquals(FaseAula.AGUARDANDO, c.estado.value.fase)
        assertTrue(c.estado.value.cards.count { it.bpm != null } >= 7)

        c.iniciar()
        escopo.advanceTimeBy(120_000); escopo.runCurrent()
        val aoVivo = c.estado.value
        assertEquals(FaseAula.AO_VIVO, aoVivo.fase)
        assertTrue(aoVivo.decorridoMs in 119_000L..121_000L)
        assertTrue(aoVivo.cards.all { it.calorias > 0 })

        c.finalizar()
        escopo.runCurrent()
        assertEquals(FaseAula.FINALIZADA, c.estado.value.fase)
        c.novaTurma()
        escopo.runCurrent()
        assertEquals(FaseAula.AGUARDANDO, c.estado.value.fase)
        escopo.cancel()
    }
}
