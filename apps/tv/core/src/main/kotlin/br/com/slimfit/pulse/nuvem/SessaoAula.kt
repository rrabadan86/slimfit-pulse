package br.com.slimfit.pulse.nuvem

import br.com.slimfit.pulse.aula.AulaAoVivo
import br.com.slimfit.pulse.aula.ControladorAula
import br.com.slimfit.pulse.aula.EstadoAula
import br.com.slimfit.pulse.aula.FaseAula
import br.com.slimfit.pulse.aula.FichaAluna
import br.com.slimfit.pulse.aula.Participante
import br.com.slimfit.pulse.aula.QualidadeSinal
import br.com.slimfit.pulse.aula.TotaisAluna
import br.com.slimfit.pulse.aula.totais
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
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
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
    val idadeReal = nascimento?.let { Period.between(it, hoje).years }?.takeIf { it in 5..110 }
    val idade = idadeReal ?: PadroesPerfil.IDADE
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
        ficha = FichaAluna(idade = idadeReal, modeloPulseira = modeloPulseira, aulasNoMes = aulasNoMes, recordePontos = recordePontos, limiteBpm = fcLimite, historico = historico),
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
        sinal = c.qualidade,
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
    /** Onde guardar os totais das alunas, para retomar se a TV reiniciar no meio da aula. */
    private val totais: ArmazenamentoFila? = null,
    private val intervaloTotaisMs: Long = 10_000,
) {
    val aulaId: String = dados.id
    private val participacaoPorNumero = dados.participantes.associate { it.pulseiraNumero to it.participacaoId }.toMutableMap()
    private val usuarios = dados.participantes.associate { it.participacaoId to it.usuarioId }.toMutableMap()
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
        if (dados.status == StatusAula.EM_ANDAMENTO) {
            controlador.iniciar(dados.iniciadaEmMs ?: relogio())
            retomarTotais(dados)
        }
        escopo.launch {
            var ultimoEnvio = relogio()
            var ultimosTotais = relogio()
            while (isActive) {
                delay(intervaloLeituraMs)
                coletar()
                if (relogio() - ultimoEnvio >= intervaloEnvioMs) {
                    descarregar()
                    ultimoEnvio = relogio()
                }
                if (relogio() - ultimosTotais >= intervaloTotaisMs && estado.value.fase == FaseAula.AO_VIVO) {
                    guardarTotais()
                    ultimosTotais = relogio()
                }
            }
        }
    }

    fun iniciar() {
        val agora = relogio()
        controlador.iniciar(agora)
        fila.adicionar(Operacao.Iniciar(aulaId, agora))
    }

    /**
     * Finaliza: guarda as últimas leituras e o resultado de cada aluna. [aoGuardar] roda quando o fim já está na fila.
     * Os totais continuam no aparelho (D75): se o banco recusar o fim, a aula volta com eles.
     */
    fun finalizar(aoGuardar: () -> Unit = {}) {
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
            guardarTotais(e)
            val (mapa, quem) = synchronized(participacaoPorNumero) { participacaoPorNumero.toMap() to usuarios.toMap() }
            fila.adicionar(Operacao.Finalizar(aulaId, agora, e.resultados(mapa).map { it.copy(usuarioId = quem[it.participacaoId]) }))
            aoGuardar()
        }
    }

    /** Aluna que entrou com a aula aberta (a professora adicionou pela TV). */
    fun adicionar(p: ParticipanteNuvem, fotoUrl: String? = null) {
        synchronized(participacaoPorNumero) {
            usuarios[p.participacaoId] = p.usuarioId
            participacaoPorNumero.entries.removeAll { it.value == p.participacaoId }
            participacaoPorNumero[p.pulseiraNumero] = p.participacaoId
        }
        controlador.adicionar(p.paraParticipante(hoje, fotoUrl))
    }

    /** Mesma aluna, outra pulseira ou outro sensor no mesmo número: mantém os totais dela na tela. */
    fun trocarPulseiras(trocas: List<Pair<Int, ParticipanteNuvem>>, fotoUrl: (ParticipanteNuvem) -> String? = { null }) {
        synchronized(participacaoPorNumero) {
            val ids = trocas.map { it.second.participacaoId }.toSet()
            trocas.forEach { (antigo, _) -> participacaoPorNumero.remove(antigo) }
            participacaoPorNumero.entries.removeAll { it.value in ids }
            trocas.forEach { (_, p) -> participacaoPorNumero[p.pulseiraNumero] = p.participacaoId; usuarios[p.participacaoId] = p.usuarioId }
        }
        controlador.trocarPulseiras(trocas.map { (antigo, p) -> antigo to p.paraParticipante(hoje, fotoUrl(p)) })
    }

    /** Ela saiu e entrou de novo pelo celular, com a mesma pulseira: só o registro no banco é outro. */
    fun trocarParticipacao(p: ParticipanteNuvem) = synchronized(participacaoPorNumero) {
        participacaoPorNumero[p.pulseiraNumero] = p.participacaoId
        usuarios[p.participacaoId] = p.usuarioId
    }

    fun mudarLimite(numeroPulseira: Int, bpm: Int?) = controlador.mudarLimite(numeroPulseira, bpm)

    fun remover(numeroPulseira: Int) {
        synchronized(participacaoPorNumero) { participacaoPorNumero.remove(numeroPulseira) }
        controlador.remover(numeroPulseira)
    }

    /** Grava os totais de cada aluna (por participação) enquanto a aula está ao vivo. */
    private fun guardarTotais(e: EstadoAula = controlador.estado.value) {
        val arq = totais ?: return
        if (e.fase == FaseAula.AGUARDANDO) return
        val (mapa, quem) = synchronized(participacaoPorNumero) { participacaoPorNumero.toMap() to usuarios.toMap() }
        val json = buildJsonObject {
            put("aula", aulaId)
            put("ms", relogio())
            put("alunas", buildJsonObject {
                e.cards.forEach { c ->
                    val id = mapa[c.numeroPulseira] ?: return@forEach
                    val t = c.totais()
                    put(id, buildJsonObject {
                        put("usuario", quem[id]); put("cal", t.calorias); put("pts", t.pontos)
                        put("alvo", t.segundosAlvo); put("ativos", t.segundosAtivos)
                        put("zonas", buildJsonObject { t.segundosPorZona.forEach { (z, seg) -> put(z.name, seg) } })
                        put("sinal", RepositorioTv.sinalJson(t.qualidade))
                        put("hist", buildJsonArray { t.historicoPct.forEach { add(it?.let(::JsonPrimitive) ?: JsonNull) } })
                    })
                }
            })
        }
        arq.gravar(json.toString())
    }

    /**
     * TV religou no meio da aula: soma o que já tinha contado antes de desligar. Sem nada
     * guardado nesta TV para esta aula, usa os totais do banco (aula retomada depois de
     * finalizada, D30; numa aula comum eles ainda são zero).
     */
    private fun retomarTotais(dados: DadosAula) {
        if (retomarTotaisLocais(dados.iniciadaEmMs)) return
        val doBanco = dados.participantes.mapNotNull { p -> p.totais?.let { p.pulseiraNumero to it } }.toMap()
        if (doBanco.isNotEmpty()) controlador.restaurar(doBanco)
    }

    private fun retomarTotaisLocais(iniciadaEmMs: Long?): Boolean {
        val (_, alunas) = lerTotais(totais, aulaId, iniciadaEmMs) ?: return false
        val numeroPorParticipacao = synchronized(participacaoPorNumero) { participacaoPorNumero.entries.associate { it.value to it.key } }
        val numeroPorUsuario = synchronized(participacaoPorNumero) { participacaoPorNumero.entries.associate { usuarios[it.value] to it.key } }
        val restaurar = alunas.mapNotNull { (id, v) ->
            val o = v as? JsonObject ?: return@mapNotNull null
            // Outro id: ela saiu e entrou pelo celular com a TV desligada.
            val numero = numeroPorParticipacao[id] ?: o.texto("usuario")?.let(numeroPorUsuario::get) ?: return@mapNotNull null
            numero to TotaisAluna(
                calorias = o.numero("cal") ?: 0.0,
                pontos = o.numero("pts") ?: 0.0,
                segundosAlvo = o.inteiro("alvo") ?: 0,
                segundosAtivos = o.inteiro("ativos") ?: 0,
                segundosPorZona = Zona.entries.associateWith { z -> o.objeto("zonas")?.inteiro(z.name) ?: 0 },
                historicoPct = o.lista("hist").map { (it as? JsonPrimitive)?.doubleOrNull },
                // O que faltava de sinal quando a TV desligou não é buraco do fim.
                qualidade = (RepositorioTv.lerSinal(o.objeto("sinal")) ?: QualidadeSinal()).copy(semNoFim = 0),
            )
        }.toMap()
        if (restaurar.isNotEmpty()) controlador.restaurar(restaurar)
        return true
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

    companion object {
        /** (último instante, alunas) dos totais guardados desta aula; null se são de outra, ou de antes de ela recomeçar do zero (D30). */
        private fun lerTotais(arq: ArmazenamentoFila?, aulaId: String, iniciadaEmMs: Long?): Pair<Long, JsonObject>? {
            val texto = arq?.ler()?.takeIf { it.isNotBlank() } ?: return null
            val raiz = runCatching { ClienteSupabase.JSON_LEITOR.parseToJsonElement(texto).obj }.getOrNull() ?: return null
            val ms = (raiz.numero("ms") ?: 0.0).toLong()
            if (raiz.texto("aula") != aulaId || ms < (iniciadaEmMs ?: 0)) return null
            return ms to (raiz.objeto("alunas") ?: return null)
        }

        /** Faltou luz no meio da aula e a TV só voltou muito depois: o fim dela, com o que esta TV tinha contado (D82). */
        fun fimGuardado(arq: ArmazenamentoFila, d: DadosAula): Operacao.Finalizar? {
            val (ms, alunas) = lerTotais(arq, d.id, d.iniciadaEmMs) ?: return null
            val quem = d.participantes.associate { it.participacaoId to it.usuarioId }
            return Operacao.Finalizar(d.id, ms, alunas.mapNotNull { (id, v) ->
                val o = v as? JsonObject ?: return@mapNotNull null
                ResultadoAluna(
                    participacaoId = id,
                    pontos = o.numero("pts") ?: 0.0,
                    calorias = o.numero("cal") ?: 0.0,
                    minPorZona = Zona.entries.associateWith { z -> (o.objeto("zonas")?.inteiro(z.name) ?: 0) / 60.0 },
                    minAlvo = (o.inteiro("alvo") ?: 0) / 60.0,
                    minAtivos = (o.inteiro("ativos") ?: 0) / 60.0,
                    sinal = RepositorioTv.lerSinal(o.objeto("sinal")),
                    usuarioId = o.texto("usuario") ?: quem[id],
                )
            })
        }
    }
}
