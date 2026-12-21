package br.com.slimfit.pulse.simulacao

import br.com.slimfit.pulse.receiver.EstadoReceptor
import br.com.slimfit.pulse.receiver.HeartRateReceiver
import br.com.slimfit.pulse.receiver.LeituraPulseira
import br.com.slimfit.pulse.receiver.TipoReceptor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion

/**
 * Receptor simulado: emite uma leitura por pulseira a cada [intervaloMs], a partir
 * do [SimuladorBatimentos]. Usado no desenvolvimento e na demonstração da TV.
 */
class SimulatedReceiver(
    private val pulseiras: List<PulseiraSimulada> = DemoSimulacao.pulseiras,
    private val semente: Long = 42,
    private val intervaloMs: Long = 1_000,
    private val relogio: () -> Long = System::currentTimeMillis,
) : HeartRateReceiver {
    private val _estado = MutableStateFlow<EstadoReceptor>(EstadoReceptor.Parado)
    override val tipo = TipoReceptor.SIMULADO
    override val nome = "Simulador"
    override val estado: StateFlow<EstadoReceptor> = _estado.asStateFlow()

    override fun leituras(): Flow<LeituraPulseira> = flow {
        val sim = SimuladorBatimentos(pulseiras, semente, relogio())
        _estado.value = EstadoReceptor.Ativo(pulseiras.size)
        while (true) {
            delay(intervaloMs)
            for (l in sim.passo(intervaloMs, relogio())) emit(l)
        }
    }.onCompletion { _estado.value = EstadoReceptor.Parado }
}
