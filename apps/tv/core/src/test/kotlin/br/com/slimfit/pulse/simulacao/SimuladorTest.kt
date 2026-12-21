package br.com.slimfit.pulse.simulacao

import br.com.slimfit.pulse.dominio.Fisiologia
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.receiver.IdSensor
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SimuladorTest {
    private val pulseiras = DemoSimulacao.pulseiras
    private val alunas = pulseiras.filter { it.sensor.id <= 48 }

    /** Simula 30 min a 1 Hz e devolve as leituras por pulseira. */
    private fun rodar(semente: Long = 42, artefatos: Boolean = true) =
        SimuladorBatimentos(pulseiras, semente, inicioMs = 0, artefatos = artefatos).let { sim ->
            (1..1800).flatMap { sim.passo(1000, it * 1000L) }.groupBy { it.sensor }
        }

    @Test
    fun `nove alunas mais a pulseira avulsa`() {
        assertEquals(9, alunas.size)
        assertEquals(9, DemoSimulacao.participantes.size)
    }

    @Test
    fun `batimentos realistas que sobem e descem`() {
        val porSensor = rodar(artefatos = false)
        for (p in alunas) {
            val bpms = porSensor.getValue(p.sensor).map { it.bpm }
            assertTrue(bpms.all { it in p.fcRepouso..(p.fcMax * 1.03).toInt() }, "faixa fisiológica ${p.sensor}")
            val saltos = bpms.zipWithNext { a, b -> kotlin.math.abs(b - a) }
            assertTrue(saltos.max() <= 6, "sem saltos bruscos sem artefato: ${saltos.max()}")
            // Sobe e desce várias vezes: conta mudanças de direção na média de 30 s.
            val medias = bpms.chunked(30).map { it.average() }
            val direcoes = medias.zipWithNext { a, b -> b > a }.zipWithNext { a, b -> a != b }.count { it }
            assertTrue(direcoes >= 4, "intervalos: $direcoes mudanças de direção em ${p.sensor}")
            val zonas = bpms.mapNotNull { Zona.porPercentual(Fisiologia.percentual(it, p.fcMax)) }.toSet()
            assertTrue(Zona.Z4 in zonas || Zona.Z5 in zonas, "chega a zona intensa: ${p.sensor} $zonas")
            assertTrue(Zona.Z2 in zonas || Zona.Z3 in zonas, "recupera: ${p.sensor} $zonas")
        }
    }

    @Test
    fun `determinístico pela semente`() {
        assertEquals(rodar(7).mapValues { e -> e.value.map { it.bpm } }, rodar(7).mapValues { e -> e.value.map { it.bpm } })
    }

    @Test
    fun `gera quedas de sinal e picos para exercitar o filtro`() {
        val porSensor = rodar()
        val totalAlunas = alunas.sumOf { porSensor.getValue(it.sensor).size }
        assertTrue(totalAlunas < 9 * 1800, "houve quedas de sinal")
        val saltos = alunas.flatMap { p -> porSensor.getValue(p.sensor).map { it.bpm }.zipWithNext { a, b -> b - a } }
        assertTrue(saltos.any { it > 40 }, "houve picos impossíveis")
    }

    @Test
    fun `pulseira avulsa so emite na janela configurada`() {
        val ts = rodar().getValue(IdSensor.Simulado(49)).map { it.timestampMs }
        assertTrue(ts.all { it in 20_000L..80_000L })
        assertTrue(ts.isNotEmpty())
    }

    @Test
    fun `SimulatedReceiver emite leituras`() = runTest {
        var agora = 0L
        val r = SimulatedReceiver(intervaloMs = 1000, relogio = { agora.also { agora += 100 } })
        val leituras = r.leituras().take(20).toList()
        assertEquals(20, leituras.size)
        assertTrue(leituras.all { it.bpm in 40..230 })
    }
}
