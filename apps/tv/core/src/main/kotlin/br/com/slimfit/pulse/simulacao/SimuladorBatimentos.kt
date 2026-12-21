package br.com.slimfit.pulse.simulacao

import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.receiver.LeituraPulseira
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/** Uma pulseira simulada e o "corpo" de quem a usa. */
data class PulseiraSimulada(
    val sensor: IdSensor.Simulado,
    val fcRepouso: Int,
    val fcMax: Int,
    /** 0 = sedentária, 1 = muito condicionada: muda a intensidade média e a recuperação. */
    val condicionamento: Double,
    val bateriaInicial: Int = 90,
    /** RSSI médio; abaixo de −85 dBm o sinal aparece fraco. */
    val rssiMedio: Int = -62,
    /** Janela (ms desde o início) em que a pulseira fica ligada; null = sempre. */
    val ligadaEntre: LongRange? = null,
)

/**
 * Modelo determinístico (dada a semente) de batimentos de uma aula de HIIT:
 * aquecimento, blocos fortes alternados com recuperação e alguns tiros em Z5.
 * A FC segue a intensidade-alvo com atraso fisiológico (subida mais rápida que a
 * descida) e ruído. Também gera, com baixa probabilidade, artefatos reais de
 * pulseira: quedas de sinal (algumas > 10 s) e picos impossíveis — para exercitar
 * o filtro e a tela.
 */
class SimuladorBatimentos(
    private val pulseiras: List<PulseiraSimulada>,
    semente: Long = 42,
    private val inicioMs: Long = 0,
    private val artefatos: Boolean = true,
) {
    private val rnd = Random(semente)

    private class Estado(
        var bpm: Double,
        var alvoPct: Double,
        var proximaTrocaMs: Long,
        var forte: Boolean,
        var bateria: Double,
        var semSinalAteMs: Long = 0,
    )

    private val estados = pulseiras.map { p ->
        Estado(
            bpm = p.fcRepouso + rnd.nextDouble(25.0, 55.0),
            alvoPct = rnd.nextDouble(58.0, 66.0),
            proximaTrocaMs = inicioMs + AQUECIMENTO_MS + rnd.nextLong(0, 20_000),
            forte = false,
            bateria = p.bateriaInicial.toDouble(),
        )
    }

    /** FC simulada atual (sem artefatos), para testes. */
    fun bpmAtual(indice: Int): Double = estados[indice].bpm

    /** Avança `dtMs` e devolve as leituras emitidas no instante `agoraMs`. */
    fun passo(dtMs: Long, agoraMs: Long): List<LeituraPulseira> {
        val dtSeg = dtMs / 1000.0
        val saida = ArrayList<LeituraPulseira>(pulseiras.size)
        pulseiras.forEachIndexed { i, p ->
            val e = estados[i]
            avancarFase(p, e, agoraMs)
            val alvoBpm = p.fcRepouso + (p.fcMax - p.fcRepouso) * fracaoReserva(e.alvoPct, p)
            val tau = if (alvoBpm > e.bpm) 18.0 - 6 * p.condicionamento else 30.0 - 10 * p.condicionamento
            e.bpm += (alvoBpm - e.bpm) * (1 - exp(-dtSeg / tau)) + rnd.nextDouble(-1.2, 1.2) * dtSeg
            e.bpm = e.bpm.coerceIn(p.fcRepouso.toDouble(), p.fcMax * 1.02)
            e.bateria = max(0.0, e.bateria - dtSeg * 0.0008)

            val ligada = p.ligadaEntre?.contains(agoraMs - inicioMs) ?: true
            if (!ligada) return@forEachIndexed
            if (artefatos && agoraMs >= e.semSinalAteMs && rnd.nextDouble() < PROB_QUEDA_POR_SEG * dtSeg) {
                e.semSinalAteMs = agoraMs + rnd.nextLong(3_000, 16_000)
            }
            if (agoraMs < e.semSinalAteMs) return@forEachIndexed

            var bpm = e.bpm.roundToInt()
            if (artefatos && rnd.nextDouble() < PROB_PICO_POR_SEG * dtSeg) bpm = min(225, bpm + rnd.nextInt(60, 90))
            saida += LeituraPulseira(
                sensor = p.sensor,
                bpm = bpm,
                timestampMs = agoraMs,
                bateriaPct = e.bateria.roundToInt(),
                rssiDbm = p.rssiMedio + rnd.nextInt(-4, 5),
                receptor = "simulador",
            )
        }
        return saida
    }

    private fun avancarFase(p: PulseiraSimulada, e: Estado, agoraMs: Long) {
        if (agoraMs < e.proximaTrocaMs) return
        e.forte = !e.forte
        val base = p.condicionamento * 4
        e.alvoPct = if (e.forte) {
            if (rnd.nextDouble() < 0.22) rnd.nextDouble(91.0, 97.0) else rnd.nextDouble(79.0, 89.0) + base
        } else {
            rnd.nextDouble(64.0, 76.0) + base
        }
        e.proximaTrocaMs = agoraMs + if (e.forte) rnd.nextLong(40_000, 90_000) else rnd.nextLong(25_000, 55_000)
    }

    /** Converte % da FC máx em fração da reserva (Karvonen), para o alvo respeitar a FC de repouso. */
    private fun fracaoReserva(pctFcMax: Double, p: PulseiraSimulada): Double =
        ((pctFcMax / 100 * p.fcMax - p.fcRepouso) / (p.fcMax - p.fcRepouso)).coerceIn(0.0, 1.02)

    companion object {
        const val AQUECIMENTO_MS = 60_000L
        const val PROB_QUEDA_POR_SEG = 0.004
        const val PROB_PICO_POR_SEG = 0.004
    }
}
