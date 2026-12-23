package br.com.slimfit.pulse.aula

import br.com.slimfit.pulse.receiver.HeartRateReceiver
import br.com.slimfit.pulse.receiver.LeituraPulseira
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineDispatcher

/**
 * Liga um receptor ao motor [AulaAoVivo] e publica o estado da tela a cada
 * [intervaloTelaMs]. Toda mutação do motor acontece num único "trilho"
 * (dispatcher com paralelismo 1), então o motor não precisa ser thread-safe.
 * Usado pelo ViewModel do app Android e pela pré-visualização desktop.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ControladorAula(
    private val escopo: CoroutineScope,
    private val leituras: () -> Flow<LeituraPulseira>,
    private val novaAula: () -> AulaAoVivo,
    private val relogio: () -> Long = System::currentTimeMillis,
    private val intervaloTelaMs: Long = 250,
    trilho: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1),
) {
    constructor(
        escopo: CoroutineScope,
        receptor: HeartRateReceiver,
        novaAula: () -> AulaAoVivo,
        relogio: () -> Long = System::currentTimeMillis,
    ) : this(escopo, receptor::leituras, novaAula, relogio)

    private val trilho = trilho
    private var aula = novaAula()
    private val _estado = MutableStateFlow(aula.estado(relogio()))
    val estado: StateFlow<EstadoAula> = _estado.asStateFlow()

    init {
        escopo.launch(trilho) { leituras().collect { aula.registrar(it) } }
        escopo.launch(trilho) {
            while (isActive) {
                _estado.value = aula.estado(relogio())
                delay(intervaloTelaMs)
            }
        }
    }

    fun iniciar() = iniciar(relogio())

    /** Inicia com um horário dado (aula que já estava em andamento quando a TV ligou). */
    fun iniciar(quandoMs: Long) = acao { if (it.estado(relogio()).fase == FaseAula.AGUARDANDO) it.iniciar(quandoMs) }
    fun finalizar() = acao { if (it.estado(relogio()).fase == FaseAula.AO_VIVO) it.finalizar(relogio()) }
    fun adicionar(p: Participante) = acao { it.adicionar(p) }
    fun remover(numeroPulseira: Int) = acao { it.remover(numeroPulseira) }
    fun mudarLimite(numeroPulseira: Int, bpm: Int?) = acao { it.mudarLimite(numeroPulseira, bpm) }
    fun trocarPulseiras(trocas: List<Pair<Int, Participante>>) = acao { it.trocarPulseiras(trocas) }
    fun restaurar(totais: Map<Int, TotaisAluna>) = acao { a -> totais.forEach { (n, t) -> a.restaurar(n, t) } }

    /** Descarta a aula atual e volta para "aguardando" (usado no simulador). */
    fun novaTurma() = acao { aula = novaAula() }

    private fun acao(bloco: (AulaAoVivo) -> Unit) {
        escopo.launch(trilho) {
            bloco(aula)
            _estado.value = aula.estado(relogio())
        }
    }
}
