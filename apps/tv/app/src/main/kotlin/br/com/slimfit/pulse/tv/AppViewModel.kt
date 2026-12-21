package br.com.slimfit.pulse.tv

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.slimfit.pulse.aula.AulaAoVivo
import br.com.slimfit.pulse.aula.ControladorAula
import br.com.slimfit.pulse.aula.EstadoAula
import br.com.slimfit.pulse.aula.Participante
import br.com.slimfit.pulse.dominio.PerfilFisiologico
import br.com.slimfit.pulse.receiver.DispositivoDetectado
import br.com.slimfit.pulse.receiver.EstadoReceptor
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.receiver.LeituraPulseira
import br.com.slimfit.pulse.simulacao.DemoSimulacao
import br.com.slimfit.pulse.simulacao.SimulatedReceiver
import br.com.slimfit.pulse.tv.receiver.android.AndroidBleHeartRateReceiver
import br.com.slimfit.pulse.tv.ui.PerfilTeste
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** Telas desta versão de testes. Configurações e login entram na fase 3. */
sealed interface Tela {
    data object Inicio : Tela
    data object TesteSinal : Tela
    data class Aula(val comPulseira: Boolean, val controlador: ControladorAula) : Tela
}

/**
 * Liga receptores, motor da aula e telas. A turma ainda é a de demonstração; a turma
 * do Supabase e a escolha do receptor em Configurações entram na fase 3.
 */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    val ble = AndroidBleHeartRateReceiver(app)

    /** Uma única busca Bluetooth, compartilhada entre o teste de sinal e a aula. */
    private val leiturasBle: Flow<LeituraPulseira> =
        ble.leituras().shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000))

    private val _tela = MutableStateFlow<Tela>(Tela.Inicio)
    val tela: StateFlow<Tela> = _tela.asStateFlow()

    private val _selecionado = MutableStateFlow<IdSensor?>(null)
    val selecionado: StateFlow<IdSensor?> = _selecionado.asStateFlow()

    private val _perfil = MutableStateFlow(PerfilTeste())
    val perfil: StateFlow<PerfilTeste> = _perfil.asStateFlow()

    val estadoBle: StateFlow<EstadoReceptor> = ble.estado
    val dispositivos: StateFlow<List<DispositivoDetectado>> = ble.dispositivos

    /** Escopo da tela atual; cancelado ao trocar de tela (desliga simulador e busca). */
    private var escopoTela: CoroutineScope? = null

    private fun novoEscopo(): CoroutineScope {
        escopoTela?.cancel()
        return CoroutineScope(viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext.job))
            .also { escopoTela = it }
    }

    fun irParaInicio() {
        escopoTela?.cancel()
        escopoTela = null
        _tela.value = Tela.Inicio
    }

    fun irParaTesteSinal() {
        val escopo = novoEscopo()
        escopo.launch { leiturasBle.collect { } } // mantém a busca ligada enquanto a tela está aberta
        // Escolhe sozinho a primeira pulseira que mandar batimento.
        escopo.launch {
            ble.dispositivos.collect { lista ->
                if (_selecionado.value == null || lista.none { it.sensor == _selecionado.value }) {
                    lista.firstOrNull { it.conectado && it.bpm != null }?.let { _selecionado.value = it.sensor }
                }
            }
        }
        _tela.value = Tela.TesteSinal
    }

    fun selecionar(sensor: IdSensor) { _selecionado.value = sensor }
    fun mudarPerfil(p: PerfilTeste) { _perfil.value = p }

    fun abrirAulaSimulada() {
        val escopo = novoEscopo()
        val sim = SimulatedReceiver()
        val controlador = ControladorAula(escopo, sim, novaAula = {
            AulaAoVivo(
                tipo = DemoSimulacao.tipoSlimFit,
                participantes = DemoSimulacao.participantes,
                numeroPorSensor = DemoSimulacao.numeroPorSensor,
                duracaoPrevistaMin = 50,
            )
        })
        _tela.value = Tela.Aula(comPulseira = false, controlador = controlador)
    }

    /**
     * Aula com a pulseira escolhida no card "Você" (pulseira 50) e 8 alunas simuladas
     * (40–47). A pulseira 49 simulada continua aparecendo como "ligada sem aluna".
     */
    fun abrirAulaComPulseira() {
        val sensor = _selecionado.value ?: return
        val p = _perfil.value
        val escopo = novoEscopo()
        val pulseira48 = IdSensor.Simulado(48)
        val sim = SimulatedReceiver(pulseiras = DemoSimulacao.pulseiras.filter { it.sensor != pulseira48 })
        val voce = Participante(
            numeroPulseira = NUMERO_PULSEIRA_TESTE,
            sensor = sensor,
            nome = "Você",
            perfil = PerfilFisiologico(p.idade, p.pesoKg, p.sexo, p.fcMax),
        )
        val participantes = DemoSimulacao.participantes.filter { it.sensor != pulseira48 } + voce
        val numeroPorSensor = DemoSimulacao.numeroPorSensor - pulseira48 + (sensor to NUMERO_PULSEIRA_TESTE)
        val controlador = ControladorAula(
            escopo,
            leituras = { merge(sim.leituras(), leiturasBle) },
            novaAula = {
                AulaAoVivo(DemoSimulacao.tipoSlimFit, participantes, numeroPorSensor, duracaoPrevistaMin = 50)
            },
        )
        _tela.value = Tela.Aula(comPulseira = true, controlador = controlador)
    }

    /** Botão "voltar" do controle/celular. */
    fun voltar() {
        when (_tela.value) {
            is Tela.Aula -> if ((_tela.value as Tela.Aula).comPulseira) irParaTesteSinal() else irParaInicio()
            Tela.TesteSinal -> irParaInicio()
            Tela.Inicio -> Unit
        }
    }

    override fun onCleared() {
        escopoTela?.cancel()
    }

    companion object {
        const val NUMERO_PULSEIRA_TESTE = 50
    }
}
