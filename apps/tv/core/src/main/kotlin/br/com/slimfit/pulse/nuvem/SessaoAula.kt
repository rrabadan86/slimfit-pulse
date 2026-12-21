package br.com.slimfit.pulse.nuvem

import br.com.slimfit.pulse.aula.AulaAoVivo
import br.com.slimfit.pulse.aula.ControladorAula
import br.com.slimfit.pulse.aula.EstadoAula
import br.com.slimfit.pulse.aula.FaseAula
import br.com.slimfit.pulse.aula.Participante
import br.com.slimfit.pulse.dominio.Fisiologia
import br.com.slimfit.pulse.dominio.PerfilFisiologico
import br.com.slimfit.pulse.dominio.Sexo
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.receiver.LeituraPulseira
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId

/** Sem cadastro completo, a TV usa estes valores (o card funciona; calorias ficam aproximadas). */
object PadroesPerfil {
    const val IDADE = 35
    const val PESO_KG = 65.0
    val SEXO = Sexo.F
}

/** Aluna do banco → participante do motor da aula. Pulseira sem ID Bluetooth nunca recebe sinal. */
fun ParticipanteNuvem.paraParticipante(hoje: LocalDate, fotoUrl: String? = null): Participante {
    val idade = nascimento?.let { Period.between(it, hoje).years }?.takeIf { it in 5..110 } ?: PadroesPerfil.IDADE
    return Participante(
        numeroPulseira = pulseiraNumero,
        sensor = bleId?.let { IdSensor.Ble(it) } ?: IdSensor.Simulado(-pulseiraNumero),
        nome = nome,
        perfil = PerfilFisiologico(
            idade = idade,
            pesoKg = pesoKg ?: PadroesPerfil.PESO_KG,
            sexo = sexo ?: PadroesPerfil.SEXO,
            fcMax = fcMax ?: Fisiologia.fcMaxTanaka(idade),
        ),
        fotoUrl = fotoUrl,
    )
}

/** Resultado de cada card no fim da aula, para gravar no banco. */
fun EstadoAula.resultados(participacaoPorNumero: Map<Int, String>): List<ResultadoAluna> = cards.mapNotNull { c ->
    val id = participacaoPorNumero[c.numeroPulseira] ?: return@mapNotNull null
    ResultadoAluna(
        participacaoId = id,
        pontos = c.pontos,
        calorias = c.calorias,
        minPorZona = Zona.entries.associateWith { (c.segundosPorZona[it] ?: 0) / 60.0 },
        minAlvo = c.segundosAlvo / 60.0,
        minAtivos = c.segundosAtivos / 60.0,
    )
}

/**
 * Uma aula real na TV: monta o motor com as alunas do banco, manda uma leitura a cada
 * 5 s por aluna com sinal, e registra início e fim na [fila] (que envia quando houver
 * internet). Se a aula já estava em andamento quando a TV ligou, retoma o cronômetro.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessaoAula(
    private val escopo: CoroutineScope,
    dados: DadosAula,
    leituras: () -> Flow<LeituraPulseira>,
    numeroPorSensor: Map<IdSensor, Int>,
    private val fila: FilaOffline,
    private val receptorId: String?,
    fotos: Map<String, String> = emptyMap(),
    private val relogio: () -> Long = System::currentTimeMillis,
    hoje: LocalDate = LocalDate.now(ZoneId.of("America/Sao_Paulo")),
    private val intervaloLeituraMs: Long = 5_000,
    private val intervaloEnvioMs: Long = 15_000,
    /** Trilho do motor (nos testes, o dispatcher de teste). */
    trilho: CoroutineDispatcher? = null,
) {
    val aulaId: String = dados.id
    private val participacaoPorNumero = dados.participantes.associate { it.pulseiraNumero to it.participacaoId }.toMutableMap()
    private val hoje = hoje

    val controlador = ControladorAula(
        escopo,
        leituras = leituras,
        novaAula = {
            AulaAoVivo(
                tipo = dados.tipo,
                participantes = dados.participantes.map { it.paraParticipante(hoje, it.fotoCaminho?.let(fotos::get)) },
                numeroPorSensor = numeroPorSensor,
                duracaoPrevistaMin = dados.duracaoMin,
            )
        },
        relogio = relogio,
        trilho = trilho ?: Dispatchers.Default.limitedParallelism(1),
    )
    val estado: StateFlow<EstadoAula> get() = controlador.estado

    private val buffer = mutableListOf<LeituraNuvem>()

    init {
        if (dados.status == StatusAula.EM_ANDAMENTO) controlador.iniciar(dados.iniciadaEmMs ?: relogio())
        escopo.launch {
            var ultimoEnvio = relogio()
            while (isActive) {
                delay(intervaloLeituraMs)
                coletar()
                if (relogio() - ultimoEnvio >= intervaloEnvioMs) {
                    descarregar()
                    ultimoEnvio = relogio()
                }
            }
        }
    }

    fun iniciar() {
        val agora = relogio()
        controlador.iniciar(agora)
        fila.adicionar(Operacao.Iniciar(aulaId, agora))
    }

    /** Finaliza: guarda as últimas leituras e o resultado de cada aluna. */
    fun finalizar() {
        val agora = relogio()
        controlador.finalizar()
        escopo.launch {
            // Espera o motor fechar a aula para ler os totais finais.
            var e = controlador.estado.value
            var tentativas = 0
            while (e.fase != FaseAula.FINALIZADA && tentativas++ < 40) {
                delay(50)
                e = controlador.estado.value
            }
            descarregar()
            fila.adicionar(Operacao.Finalizar(aulaId, agora, e.resultados(synchronized(participacaoPorNumero) { participacaoPorNumero.toMap() })))
        }
    }

    /** Aluna que entrou com a aula aberta (a professora adicionou pela TV). */
    fun adicionar(p: ParticipanteNuvem, fotoUrl: String? = null) {
        synchronized(participacaoPorNumero) {
            participacaoPorNumero.entries.removeAll { it.value == p.participacaoId }
            participacaoPorNumero[p.pulseiraNumero] = p.participacaoId
        }
        controlador.adicionar(p.paraParticipante(hoje, fotoUrl))
    }

    fun remover(numeroPulseira: Int) {
        synchronized(participacaoPorNumero) { participacaoPorNumero.remove(numeroPulseira) }
        controlador.remover(numeroPulseira)
    }

    private fun coletar() {
        val e = controlador.estado.value
        if (e.fase != FaseAula.AO_VIVO) return
        val ts = relogio() / 1000 * 1000
        val mapa = synchronized(participacaoPorNumero) { participacaoPorNumero.toMap() }
        val novas = e.cards.mapNotNull { c ->
            val bpm = c.bpm?.takeIf { it in 20..250 } ?: return@mapNotNull null
            mapa[c.numeroPulseira]?.let { LeituraNuvem(it, ts, bpm) }
        }
        synchronized(buffer) { buffer.addAll(novas) }
    }

    private fun descarregar() {
        val lote = synchronized(buffer) { buffer.toList().also { buffer.clear() } }
        lote.chunked(500).forEach { fila.adicionar(Operacao.Leituras(it, receptorId)) }
    }
}
