package br.com.slimfit.pulse.tv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.slimfit.pulse.aula.AulaAoVivo
import br.com.slimfit.pulse.aula.ControladorAula
import br.com.slimfit.pulse.aula.EstadoAula
import br.com.slimfit.pulse.receiver.HeartRateReceiver
import br.com.slimfit.pulse.simulacao.DemoSimulacao
import br.com.slimfit.pulse.simulacao.SimulatedReceiver
import kotlinx.coroutines.flow.StateFlow

/**
 * Liga o receptor escolhido à tela. Nesta versão o receptor é sempre o simulador e a
 * turma é a de demonstração; a escolha do receptor (Configurações) e a turma vinda do
 * Supabase entram na fase 3.
 */
class AulaViewModel(
    receptor: HeartRateReceiver = SimulatedReceiver(),
) : ViewModel() {
    private val controlador = ControladorAula(viewModelScope, receptor, novaAula = {
        AulaAoVivo(
            tipo = DemoSimulacao.tipoSlimFit,
            participantes = DemoSimulacao.participantes,
            numeroPorSensor = DemoSimulacao.numeroPorSensor,
            duracaoPrevistaMin = 50,
        )
    })

    val estado: StateFlow<EstadoAula> = controlador.estado

    fun iniciar() = controlador.iniciar()
    fun finalizar() = controlador.finalizar()
    fun novaTurma() = controlador.novaTurma()
}
