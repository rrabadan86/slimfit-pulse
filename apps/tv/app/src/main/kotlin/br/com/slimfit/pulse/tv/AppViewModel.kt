package br.com.slimfit.pulse.tv

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.slimfit.pulse.aula.AulaAoVivo
import br.com.slimfit.pulse.aula.ControladorAula
import br.com.slimfit.pulse.aula.Desafio
import br.com.slimfit.pulse.aula.FaseAula
import br.com.slimfit.pulse.aula.Participante
import br.com.slimfit.pulse.aula.RelogioAula
import br.com.slimfit.pulse.dominio.PerfilFisiologico
import br.com.slimfit.pulse.nuvem.AcompanhaEspelho
import br.com.slimfit.pulse.nuvem.AulaDaVez
import br.com.slimfit.pulse.nuvem.esquecida
import br.com.slimfit.pulse.nuvem.semServidor
import br.com.slimfit.pulse.nuvem.ClienteSupabase
import br.com.slimfit.pulse.nuvem.Copia
import br.com.slimfit.pulse.nuvem.CopiaTv
import br.com.slimfit.pulse.nuvem.DadosAula
import br.com.slimfit.pulse.nuvem.Operacao
import br.com.slimfit.pulse.nuvem.RecusaLocal
import br.com.slimfit.pulse.nuvem.aula
import br.com.slimfit.pulse.nuvem.relogioErrado
import br.com.slimfit.pulse.nuvem.resumos
import br.com.slimfit.pulse.nuvem.vez
import br.com.slimfit.pulse.nuvem.ErroSupabase
import br.com.slimfit.pulse.nuvem.EspelhoJson
import br.com.slimfit.pulse.nuvem.EstadoVez
import br.com.slimfit.pulse.nuvem.FilaOffline
import br.com.slimfit.pulse.nuvem.NaoConectada
import br.com.slimfit.pulse.nuvem.ParticipanteNuvem
import br.com.slimfit.pulse.nuvem.PulseiraNuvem
import br.com.slimfit.pulse.nuvem.Receptor
import br.com.slimfit.pulse.nuvem.RepositorioTv
import br.com.slimfit.pulse.nuvem.SemConexao
import br.com.slimfit.pulse.nuvem.SessaoAula
import br.com.slimfit.pulse.nuvem.SinalPulseira
import br.com.slimfit.pulse.nuvem.StatusAula
import br.com.slimfit.pulse.nuvem.TipoAulaNuvem
import br.com.slimfit.pulse.receiver.DispositivoDetectado
import br.com.slimfit.pulse.receiver.EstadoReceptor
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.receiver.LeituraPulseira
import br.com.slimfit.pulse.simulacao.DemoSimulacao
import br.com.slimfit.pulse.simulacao.SimulatedReceiver
import br.com.slimfit.pulse.tv.nuvem.CarregadorFotos
import br.com.slimfit.pulse.tv.nuvem.ConfigTv
import br.com.slimfit.pulse.tv.nuvem.FilaEmArquivo
import br.com.slimfit.pulse.tv.nuvem.SessaoAndroid
import br.com.slimfit.pulse.tv.receiver.android.AndroidBleHeartRateReceiver
import br.com.slimfit.pulse.tv.ui.ItemMenu
import br.com.slimfit.pulse.tela.CartaoPulseira
import br.com.slimfit.pulse.tela.ChamadaAula
import br.com.slimfit.pulse.tela.LayoutTv
import br.com.slimfit.pulse.tela.PainelPulseiras
import br.com.slimfit.pulse.tela.QuemCostumaVir
import br.com.slimfit.pulse.tela.UsoPulseira
import br.com.slimfit.pulse.tv.ui.AlunaPreAula
import br.com.slimfit.pulse.tv.ui.AulaDoDia
import br.com.slimfit.pulse.nuvem.AlunaNuvem
import br.com.slimfit.pulse.receiver.ConexoesBle
import br.com.slimfit.pulse.nuvem.AulaResumo
import br.com.slimfit.pulse.nuvem.Atualizador
import br.com.slimfit.pulse.nuvem.EstadoAtualizacao
import br.com.slimfit.pulse.tv.ui.ConfiguracaoUi
import br.com.slimfit.pulse.tv.ui.OpcaoAluna
import br.com.slimfit.pulse.tv.ui.SEGUNDOS_VERSO
import br.com.slimfit.pulse.tv.ui.OpcaoPulseira
import br.com.slimfit.pulse.tv.ui.OpcaoReceptor
import br.com.slimfit.pulse.tv.ui.PerfilTeste
import br.com.slimfit.pulse.tv.ui.PreAulaUi
import br.com.slimfit.pulse.tv.ui.PulseiraLigada
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.Locale
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Tela {
    /** Tela normal da TV: a aula da vez da sala (SPEC → TV da sala → antes da aula). */
    data object PreAula : Tela
    data object Configuracao : Tela
    data object TesteSinal : Tela
    /** Todos os números, com batimento, sinal, bateria e quem usa, e as pulseiras novas (D63). */
    data object Pulseiras : Tela
    /** "Vincular à pulseira nº…": grava o ID Bluetooth de [sensor] numa pulseira (D26). */
    data class VincularBle(val sensor: IdSensor.Ble) : Tela
    /** "É de uma aluna": escolher a dona de [sensor] (D66). */
    data class DonaDoSensor(val sensor: IdSensor.Ble) : Tela
    /** Uma pulseira ligou e está sem ninguém: "De quem é?" (D88). */
    data class DeQuem(val numero: Int) : Tela
    data object EscolherAluna : Tela
    data class EscolherPulseira(val aluna: OpcaoAluna) : Tela
    /** Acabou de entrar na turma: "Oi, Fulana!" por uns segundos. */
    data class Pronta(val aluna: OpcaoAluna, val numero: Int, val frase: String) : Tela
    /** Aluna já vinculada: trocar a pulseira ou tirar da aula. */
    data class OpcoesAluna(val aluna: AlunaPreAula) : Tela
    /** Criar aula avulsa agora, fora da grade (D39). */
    data object AulaAvulsa : Tela
    /** Resultado de uma aula já feita hoje: quem fez e os números, por posição (D41). */
    data class ResultadoAula(val aula: AulaDoDia) : Tela
    /** Aula finalizada ainda no horário: retomar ou recomeçar (D30). */
    data class ReabrirAula(val aulaId: String, val titulo: String) : Tela
    /** Aula real, com as alunas do banco. */
    data class AulaReal(val sessao: SessaoAula, val titulo: String) : Tela
    /** TV espelho (D64): a aula da TV principal, só para ver. */
    data object Espelho : Tela
    /** Aula de teste (simulador ou só pulseiras reais, sem banco). */
    data class Aula(val comPulseira: Boolean, val controlador: ControladorAula) : Tela
}

/**
 * Liga o Bluetooth, o banco (login exclusivo da TV, D11/D27), a fila offline e as telas.
 * Laços de sincronia: aula da vez a cada 20 s, fila a cada 10 s, sinal de vida e
 * bateria a cada 30 s, cadastro das pulseiras a cada 2 min.
 */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    /** Preso enquanto há aula aberta: vale para a aula, as leituras e a tela. */
    private val relogio = RelogioAula(System::currentTimeMillis, SystemClock::elapsedRealtime)
    val ble = AndroidBleHeartRateReceiver(app, relogio = relogio::agora)

    /** Uma única busca Bluetooth, sempre ligada: a TV precisa ver as pulseiras antes da aula. */
    private val leiturasBle: Flow<LeituraPulseira> =
        ble.leituras().shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000))

    val estadoBle: StateFlow<EstadoReceptor> = ble.estado
    val dispositivos: StateFlow<List<DispositivoDetectado>> = ble.dispositivos
    val diagnosticoBle = ble.diagnostico
    val aparelho = "${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}"

    // ------------------------------------------------------------------ nuvem
    val servidorConfigurado = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_CHAVE.isNotBlank()
    private val cliente: ClienteSupabase? =
        if (servidorConfigurado) ClienteSupabase(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_CHAVE, SessaoAndroid(app), aoSaberHora = relogio::acertar) else null
    private val repo: RepositorioTv? = cliente?.let(::RepositorioTv)
    private val fila = FilaOffline(FilaEmArquivo(app))
    /** Totais das alunas da aula ao vivo, gravados a cada 10 s (D27). */
    private val totais = FilaEmArquivo(app, "totais_aula.json")
    /** Aulas, alunas e pulseiras guardadas na TV, para trabalhar sem internet (D72). */
    private val copia = CopiaTv(FilaEmArquivo(app, "copia.json"))
    private val config = ConfigTv(app)
    private val _espelho = MutableStateFlow(config.espelho)
    /** Esta TV só mostra a aula da principal da sala (D64): sem Bluetooth e sem gravar nada. */
    val espelho: StateFlow<Boolean> = _espelho.asStateFlow()
    private val acompanha = AcompanhaEspelho()
    private val _aulaEspelhada = MutableStateFlow<AcompanhaEspelho.Exibicao?>(null)
    val aulaEspelhada: StateFlow<AcompanhaEspelho.Exibicao?> = _aulaEspelhada.asStateFlow()
    private var buscaBle: Job? = null
    val fotos: CarregadorFotos? = cliente?.let { CarregadorFotos(it, viewModelScope) }
    val versao = "SlimFit Pulse ${BuildConfig.VERSION_NAME}"

    /** Atualização do app (D29): confere ao ligar e a cada hora, nunca com aula aberta. */
    private val atualizador = repo?.let { Atualizador(it, java.io.File(app.cacheDir, "atualizacao"), BuildConfig.VERSION_CODE) }
    private val _atualizacao = MutableStateFlow<EstadoAtualizacao>(EstadoAtualizacao.Nenhuma)
    val atualizacao: StateFlow<EstadoAtualizacao> = _atualizacao.asStateFlow()

    private val _tela = MutableStateFlow<Tela>(Tela.PreAula)
    val tela: StateFlow<Tela> = _tela.asStateFlow()

    private val _config = MutableStateFlow(ConfiguracaoUi(servidorConfigurado = servidorConfigurado, versao = versao))
    val configuracao: StateFlow<ConfiguracaoUi> = _config.asStateFlow()

    private val _preAula = MutableStateFlow(PreAulaUi(carregando = true))
    val preAula: StateFlow<PreAulaUi> = _preAula.asStateFlow()

    private val _alunas = MutableStateFlow<List<OpcaoAluna>>(emptyList())
    val alunas: StateFlow<List<OpcaoAluna>> = _alunas.asStateFlow()
    private val _carregandoAlunas = MutableStateFlow(false)
    val carregandoAlunas: StateFlow<Boolean> = _carregandoAlunas.asStateFlow()

    /** Antes da aula: true = quem está na TV pediu o dia, false = pediu a chegada, null = a TV decide pela hora (D88). */
    private val _verDia = MutableStateFlow<Boolean?>(null)
    val verDia: StateFlow<Boolean?> = _verDia.asStateFlow()
    fun mostrarDia(sim: Boolean) { _verDia.value = sim }
    /** A escolha acima vale até a aula da vez mudar ou abrir. */
    private var momentoDaVez: Pair<String?, Boolean>? = null

    /** Número já escolhido (pulseira que ligou ou lugar livre) enquanto se busca a aluna. */
    private var numeroEscolhido: Int? = null

    /** Erro ou aviso das telas de escolha e de Pulseiras. */
    private val _mensagem = MutableStateFlow<String?>(null)
    val mensagem: StateFlow<String?> = _mensagem.asStateFlow()

    private val _avisoAula = MutableStateFlow<String?>(null)
    val avisoAula: StateFlow<String?> = _avisoAula.asStateFlow()

    private val _pulseiras = MutableStateFlow<List<PulseiraNuvem>>(emptyList())
    private val _vez = MutableStateFlow<AulaDaVez?>(null)
    private val _dados = MutableStateFlow<DadosAula?>(null)
    private val _dia = MutableStateFlow<List<AulaResumo>>(emptyList())
    @Volatile private var online = true
    @Volatile private var jaSincronizou = false

    /** caminho da foto → URL temporária. */
    private val urls = HashMap<String, String>()
    private var urlsAssinadasEm = 0L

    /** Aulas finalizadas nesta TV cujo fim ainda pode estar na fila (não reabrir sozinha). */
    private val encerradas = HashSet<String>()

    /** Aula real aberta; continua viva enquanto a professora adiciona aluna. */
    private var sessao: SessaoAula? = null
    /** Dados da aula aberta em [sessao] (horário previsto, para oferecer retomar). */
    private var aulaAberta: DadosAula? = null
    private var escopoAula: CoroutineScope? = null
    /** O que o motor da aula sabe de cada aluna (pela usuária: ao sair e entrar pelo celular, a participação é outra). */
    private data class NoMotor(val participacaoId: String, val numero: Int, val bleId: String?)
    private val noMotor = HashMap<String, NoMotor>()
    private fun ParticipanteNuvem.noMotor() = NoMotor(participacaoId, pulseiraNumero, bleId)

    private var sincronia: Job? = null

    // ------------------------------------------------------------------ teste
    private val _selecionado = MutableStateFlow<IdSensor?>(null)
    val selecionado: StateFlow<IdSensor?> = _selecionado.asStateFlow()
    private val _perfil = MutableStateFlow(PerfilTeste())
    val perfil: StateFlow<PerfilTeste> = _perfil.asStateFlow()
    private var escopoTela: CoroutineScope? = null

    fun pronta() = cliente?.conectada == true && config.salaId != null && config.receptorId != null

    private fun inicio(): Tela = if (pronta()) Tela.PreAula else Tela.Configuracao

    private fun filho(): CoroutineScope =
        CoroutineScope(viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext.job))

    private fun novoEscopoTela(): CoroutineScope {
        escopoTela?.cancel()
        return filho().also { escopoTela = it }
    }

    private fun fecharEscopoTela() {
        escopoTela?.cancel()
        escopoTela = null
    }

    // ======================================================== configuração

    fun abrirConfiguracao() {
        fecharEscopoTela()
        _config.value = _config.value.copy(erro = null)
        _tela.value = Tela.Configuracao
        if (cliente?.conectada == true) carregarConfiguracao()
    }

    fun abrirItem(item: ItemMenu) {
        when (item) {
            ItemMenu.INICIO -> { fecharEscopoTela(); _mensagem.value = null; _tela.value = inicio() }
            ItemMenu.PULSEIRAS -> abrirPulseiras()
            ItemMenu.CONFIGURACOES -> abrirConfiguracao()
        }
    }

    // ============================================================ aula avulsa (D39)

    private val _tiposAvulsa = MutableStateFlow<List<TipoAulaNuvem>?>(null)
    /** Tipos de aula para a avulsa; null enquanto carrega. */
    val tiposAvulsa: StateFlow<List<TipoAulaNuvem>?> = _tiposAvulsa.asStateFlow()

    fun abrirAulaAvulsa() {
        _mensagem.value = null
        _tiposAvulsa.value = null
        _tela.value = Tela.AulaAvulsa
        viewModelScope.launch {
            val daTv = local()?.tipos?.map { TipoAulaNuvem(it.id, it.tipo.nome, it.tipo.zonaAlvo) }
            val lista = daTv.takeIf { valeACopia() } ?: naNuvem { it.tiposAula() } ?: daTv
            if (lista == null) {
                _tiposAvulsa.value = emptyList()
                _mensagem.value = if (!online) "Sem internet: a aula avulsa precisa de conexão para ser criada." else "Não foi possível carregar os tipos de aula."
            } else {
                _tiposAvulsa.value = lista
                if (lista.isEmpty()) _mensagem.value = "Nenhum tipo de aula cadastrado. Cadastre na gestão (Tipos de aula)."
            }
        }
    }

    /** Cria a aula começando agora e volta para a pré-aula com ela como aula da vez. */
    fun criarAulaAvulsa(tipoId: String, duracaoMin: Int) {
        val r = repo ?: return
        val sala = config.salaId ?: return
        if (_ocupado.value) return
        _ocupado.value = true
        _mensagem.value = null
        viewModelScope.launch {
            try {
                val id = UUID.randomUUID().toString()
                noBancoOuNaTv(r, { it.criarAulaAvulsa(sala, tipoId, duracaoMin, id) }) {
                    val d = copia.criarAvulsa(id, tipoId, duracaoMin, agora())
                    fila.adicionar(Operacao.CriarAvulsa(id, sala, tipoId, duracaoMin, d.inicioPrevistoMs))
                }
                atualizarDia()
                atualizarAula()
                _tela.value = Tela.PreAula
            } catch (e: Exception) {
                if (e.semServidor) online = false
                _mensagem.value = mensagemDe(e)
            } finally {
                _ocupado.value = false
            }
        }
    }

    private fun carregarConfiguracao() {
        val r = repo ?: return
        viewModelScope.launch {
            _config.value = _config.value.copy(carregando = true)
            try {
                val p = r.meuPerfil()
                val lista = r.receptores()
                _config.value = _config.value.copy(
                    conectadaComo = cliente?.sessao?.email + (p?.let { " · ${it.nome}" } ?: ""),
                    receptores = lista.map { OpcaoReceptor(it.id, it.nome, it.salaNome, it.espelho) },
                    receptorAtual = config.receptorId,
                    carregando = false, erro = null,
                )
                guardarReceptores(lista)
            } catch (e: Exception) {
                _config.value = _config.value.copy(
                    conectadaComo = cliente?.sessao?.email ?: _config.value.conectadaComo,
                    carregando = false, erro = mensagemDe(e),
                )
            }
        }
    }

    private var receptoresConhecidos: List<Receptor> = emptyList()
    private fun guardarReceptores(l: List<Receptor>) { receptoresConhecidos = l }

    fun entrar(email: String, senha: String) {
        val c = cliente ?: return
        val r = repo ?: return
        if (email.isBlank() || senha.isBlank()) {
            _config.value = _config.value.copy(erro = "Preencha o e-mail e a senha.")
            return
        }
        viewModelScope.launch {
            _config.value = _config.value.copy(carregando = true, erro = null)
            try {
                c.entrar(email, senha)
                val p = r.meuPerfil()
                if (p == null || p.perfil !in setOf("coach", "admin")) {
                    c.sair()
                    _config.value = _config.value.copy(
                        carregando = false,
                        erro = "Este login não é da equipe. Use o login da TV (perfil professora).",
                    )
                    return@launch
                }
                val lista = r.receptores()
                guardarReceptores(lista)
                _config.value = _config.value.copy(
                    conectadaComo = "${c.sessao?.email} · ${p.nome}",
                    receptores = lista.map { OpcaoReceptor(it.id, it.nome, it.salaNome, it.espelho) },
                    receptorAtual = config.receptorId?.takeIf { id -> lista.any { it.id == id } },
                    carregando = false,
                )
                // Só uma TV cadastrada: escolhe sozinha.
                val atual = config.receptorId?.takeIf { id -> lista.any { it.id == id } }
                when {
                    atual != null -> escolherReceptor(atual) // login refeito: volta para a aula da vez
                    lista.size == 1 -> escolherReceptor(lista[0].id)
                }
            } catch (e: Exception) {
                _config.value = _config.value.copy(carregando = false, erro = mensagemDe(e))
            }
        }
    }

    fun escolherReceptor(id: String) {
        val rec = receptoresConhecidos.firstOrNull { it.id == id } ?: return
        // Dois aparelhos como a mesma TV principal disputariam as pulseiras: avisa antes; tocar de novo confirma.
        val ligadaEmOutro = !rec.espelho && rec.id != config.receptorId && rec.ultimaSyncMs?.let { agora() - it < 90_000 } == true
        if (ligadaEmOutro && confirmarReceptor != id) {
            confirmarReceptor = id
            _config.value = _config.value.copy(
                erro = "A ${rec.nome} parece estar ligada em outro aparelho. Para uma segunda TV, cadastre uma espelho na gestão (App da TV). Se for trocar o aparelho, toque de novo.",
            )
            return
        }
        confirmarReceptor = null
        _config.value = _config.value.copy(receptorAtual = rec.id, erro = null)
        usarReceptor(rec)
        _tela.value = Tela.PreAula
    }

    private var confirmarReceptor: String? = null

    private fun usarReceptor(rec: Receptor) {
        config.receptorId = rec.id
        config.salaId = rec.salaId
        config.receptorNome = rec.nome
        config.espelho = rec.espelho
        _espelho.value = rec.espelho
        _dados.value = null
        _vez.value = null
        acompanha.recebeu(null, relogioMs())
        _aulaEspelhada.value = null
        ligarBuscaBle()
        iniciarSincronia()
    }

    /** A espelho não ouve as pulseiras: quem fala com elas é a principal. */
    private fun ligarBuscaBle() {
        if (_espelho.value) { buscaBle?.cancel(); buscaBle = null }
        else if (buscaBle == null) buscaBle = viewModelScope.launch { leiturasBle.collect { } }
    }

    /** A gestão mudou o nome, a sala ou o modo desta TV, ou a excluiu: acompanha fora da aula. */
    private suspend fun conferirReceptor() {
        val lista = naNuvem { it.receptores() }?.takeIf { it.isNotEmpty() } ?: return
        guardarReceptores(lista)
        if (sessao != null || _tela.value != Tela.PreAula) return
        val rec = lista.firstOrNull { it.id == config.receptorId }
        if (rec == null) {
            sincronia?.cancel()
            config.limpar()
            copia.limpar()
            _espelho.value = false
            ligarBuscaBle()
            abrirConfiguracao()
        } else if (rec.salaId != config.salaId || rec.espelho != config.espelho) {
            usarReceptor(rec)
        } else {
            config.receptorNome = rec.nome
        }
    }

    fun sair() {
        sincronia?.cancel()
        cliente?.sair()
        config.limpar()
        copia.limpar()
        _espelho.value = false
        _aulaEspelhada.value = null
        ligarBuscaBle()
        _dados.value = null
        _vez.value = null
        _pulseiras.value = emptyList()
        jaSincronizou = false
        _config.value = ConfiguracaoUi(servidorConfigurado = servidorConfigurado, versao = versao)
    }

    // ============================================================ sincronia

    private fun iniciarSincronia() {
        sincronia?.cancel()
        if (repo == null || !pronta()) return
        fecharEsquecida()
        mostrarCopia(abrir = false) // já mostra o que tem, enquanto busca
        sincronia = viewModelScope.launch {
            launch { while (isActive) { atualizarCopia(); delay(if (local() == null) 20_000 else 5 * 60_000L) } }
            launch { while (isActive) { atualizarPulseiras(); delay(120_000) } }
            launch { while (isActive) { atualizarAula(); delay(20_000) } }
            launch { while (isActive) { atualizarDia(); delay(60_000) } }
            launch { while (isActive) { enviarFila(); delay(10_000) } }
            launch { delay(5_000); while (isActive) { enviarSinal(); esperarSensorNovo(30_000) } }
            launch { delay(30_000); while (isActive) { verificarAtualizacao(); delay(60 * 60_000L) } }
            if (_espelho.value) {
                launch { while (isActive) { lerEspelho(); delay(if (_aulaEspelhada.value != null) 2_000 else 5_000) } }
                launch { while (isActive) { mostrarEspelho(); delay(500) } }
            } else {
                launch { publicarParaEspelhos() }
            }
            // Por último: se o cadastro mudou, ele reinicia esta sincronia.
            launch { while (isActive) { delay(120_000); conferirReceptor() } }
        }
    }

    // =========================================================== TV espelho (D64)

    /** Principal: com uma aula real na tela e uma espelho ligada na sala, publica a aula a cada 2 s. Sem espelho, só pergunta. */
    private suspend fun publicarParaEspelhos() {
        val receptor = config.receptorId ?: return
        var haEspelho = false
        // Pode ter sobrado um retrato de quando a TV desligou no meio da aula.
        var limpar = true
        while (true) {
            val s = sessao
            val e = s?.estado?.value?.takeIf { it.fase != FaseAula.AGUARDANDO }
            if (e == null) {
                haEspelho = false
                if (limpar) limpar = naNuvem { it.publicarEspelho(receptor, null) } == null
                delay(if (limpar) 5_000 else 1_000)
            } else if (!haEspelho) {
                haEspelho = naNuvem { it.publicarEspelho(receptor, null) } == true
                if (!haEspelho) esperarOuTrocar(s, 15_000)
            } else {
                val virado = cardVirado
                val retrato = EspelhoJson.escrever(aulaAberta?.let(::tituloDe) ?: "", e, virado)
                limpar = true
                // null = falhou (sem internet): continua tentando.
                if (naNuvem { it.publicarEspelho(receptor, retrato) } == false) haEspelho = false
                // Virou um card: manda logo, ele só fica virado 15 s.
                val fim = relogioMs() + 2_000
                while (relogioMs() < fim && cardVirado == virado) delay(100)
            }
        }
    }

    /** Card virado na aula aberta (nº da pulseira, lado), para as espelhos (D69). */
    private var cardVirado: Pair<Int, Int>? = null

    private var desvirar: Job? = null

    fun virouCard(v: Pair<Int, Int>?) {
        cardVirado = v
        desvirar?.cancel()
        // Com o app fora da tela, a tela não desvira o card sozinha: sem isto a espelho ficaria com ele virado.
        if (v != null) desvirar = viewModelScope.launch { delay((SEGUNDOS_VERSO + 1) * 1000L); cardVirado = null }
    }

    /** Espera [ms], ou menos se a aula aberta mudar. */
    private suspend fun esperarOuTrocar(s: SessaoAula, ms: Long) {
        val fim = relogioMs() + ms
        while (relogioMs() < fim && sessao === s) delay(500)
    }

    private suspend fun lerEspelho() {
        val r = repo ?: return
        val receptor = config.receptorId ?: return
        try {
            val retrato = r.lerEspelho(receptor)
            online = true
            // Antes de mostrar: o pódio usa as fotos do momento em que abre.
            retrato?.let { assinarFotos(it.quadro.estado.cards.mapNotNull { c -> c.fotoUrl }) }
            acompanha.recebeu(retrato, relogioMs())
        } catch (e: SemConexao) {
            online = false
            acompanha.falhou()
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Recusa do servidor ou resposta estranha: o retrato envelhece e a tela avisa sozinha.
        }
    }

    private fun mostrarEspelho() {
        val x = acompanha.exibir(relogioMs())?.let { x ->
            val e = x.quadro.estado
            x.copy(quadro = x.quadro.copy(estado = e.copy(cards = e.cards.map { it.copy(fotoUrl = urlDe(it.fotoUrl)) })))
        }
        val tinha = _aulaEspelhada.value != null
        when {
            x != null -> {
                _aulaEspelhada.value = x
                if (_tela.value == Tela.PreAula || _tela.value is Tela.ResultadoAula) _tela.value = Tela.Espelho
            }
            tinha -> {
                if (_tela.value == Tela.Espelho) _tela.value = Tela.PreAula
                _aulaEspelhada.value = null
                viewModelScope.launch { atualizarAula(); atualizarDia() }
            }
        }
    }

    /** Não muda quando o relógio da TV é acertado. */
    private fun relogioMs() = System.nanoTime() / 1_000_000

    fun agora() = relogio.agora()

    private suspend fun <T> naNuvem(bloco: suspend (RepositorioTv) -> T): T? {
        val r = repo ?: return null
        return try {
            bloco(r).also { online = true }
        } catch (e: SemConexao) {
            online = false
            null
        } catch (e: NaoConectada) {
            null
        } catch (e: ErroSupabase) {
            online = !e.semServidor // servidor fora: vale a cópia
            null
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            null // resposta inesperada: tenta de novo no próximo ciclo
        } finally {
            // Login revogado (senha trocada, usuário removido): volta para Configurações.
            if (cliente?.conectada == false && _tela.value == Tela.PreAula) {
                sincronia?.cancel()
                _config.value = ConfiguracaoUi(servidorConfigurado = servidorConfigurado, versao = versao, erro = "O login da TV expirou. Entre de novo.")
                _tela.value = Tela.Configuracao
            }
        }
    }

    // ======================================================= sem internet (D72)

    /** A cópia guardada desta sala; a espelho não trabalha sozinha. */
    private fun local(): Copia? = copia.atual?.takeIf { !_espelho.value && it.salaId == config.salaId }

    /** Sem internet, ou com mudanças da TV por enviar, vale a cópia; o banco ainda não sabe delas. */
    private fun valeACopia() = local() != null && (!online || fila.temMudancas)

    /** Sem internet para acertar a hora; ou a aula da vez começou "no futuro". */
    private fun relogioErrado() = !online && local()?.relogioErrado(agora()) == true || _dados.value?.let(::comecouNoFuturo) == true

    private fun comecouNoFuturo(d: DadosAula) = sessao == null && d.status == StatusAula.EM_ANDAMENTO && (d.iniciadaEmMs ?: 0) - 5 * 60_000L > agora()

    /** Aula ao vivo nesta TV: ela é a da vez, mesmo que a gestão a tenha encerrado ou que passe do horário. */
    private fun aoVivo() = sessao?.takeIf { it.estado.value.fase != FaseAula.FINALIZADA }

    /** Faltou luz no meio da aula e ninguém voltou a ela: manda o que esta TV tinha contado, antes que a cópia nova a esqueça. */
    private fun fecharEsquecida() {
        if (_espelho.value || sessao != null) return
        val c = local()?.takeIf { !it.relogioErrado(agora()) } ?: return
        val d = c.aulas.firstOrNull { it.esquecida(agora()) && it.id !in encerradas && !fila.temFinalizar(it.id) } ?: return
        fila.adicionar(SessaoAula.fimGuardado(totais, d) ?: return)
        copia.finalizar(d.id)
        totais.gravar("")
    }

    private suspend fun atualizarCopia() {
        val sala = config.salaId ?: return
        if (_espelho.value || fila.temMudancas) return
        val antes = copia.mudancas
        val o = naNuvem { it.copia(sala) } ?: return
        fecharEsquecida()
        if (copia.mudancas == antes && !fila.temMudancas) runCatching { copia.substituir(sala, o, agora(), encerradas.toSet(), aoVivo()?.aulaId) }
    }

    /** Põe na tela a aula da vez da cópia. [abrir]: retoma a aula que estava em andamento quando a TV desligou. */
    private fun mostrarCopia(abrir: Boolean) {
        val c = local() ?: return
        if (_pulseiras.value.isEmpty()) _pulseiras.value = c.pulseiras
        if (c.relogioErrado(agora())) return
        val viva = aoVivo()
        val vez = if (viva != null) AulaDaVez(viva.aulaId, EstadoVez.EM_ANDAMENTO, null) else c.vez(agora())
        val d = vez?.let { c.aula(it.aulaId) }
        if (viva != null && d == null) return
        _vez.value = vez
        _dados.value = d
        _dia.value = c.resumos(LocalDate.now(fuso), fuso, _dia.value)
        jaSincronizou = true
        if (d != null) acompanharAula(d, abrir)
    }

    /** Faz no banco; sem internet (ou com a fila cheia de mudanças), faz na TV e manda depois. */
    private suspend fun noBancoOuNaTv(r: RepositorioTv, noBanco: suspend (RepositorioTv) -> Unit, naTv: () -> Unit) {
        if (!valeACopia()) {
            try {
                noBanco(r)
                online = true
                return
            } catch (e: Exception) {
                if (!e.semServidor) throw e
                online = false
                if (local() == null) throw e
            }
        }
        if (relogioErrado()) throw RecusaLocal(RELOGIO_ERRADO)
        naTv()
        mostrarCopia(abrir = false)
        runCatching { montarPreAula() }
    }

    private suspend fun atualizarPulseiras() {
        val lista = naNuvem { it.pulseiras() }
        if (lista != null) _pulseiras.value = lista
        else if (_pulseiras.value.isEmpty()) local()?.let { _pulseiras.value = it.pulseiras }
    }

    private suspend fun atualizarAula() {
        val sala = config.salaId ?: return
        fecharEsquecida()
        if (fila.temMudancas && local() != null) { mostrarCopia(abrir = true); return }
        val antes = copia.mudancas
        val r = naNuvem { Result.success(it.aulaDaVez(sala)) }
        if (r == null) {
            if (!online) mostrarCopia(abrir = true)
            return // resposta estranha: fica o que está na tela
        }
        val vez = r.getOrNull()
        // A gestão pode ter encerrado a aula desta TV: "+ Aluna" cairia na seguinte.
        val viva = aoVivo()
        if (viva != null && vez?.aulaId != viva.aulaId) return
        if (vez == null) {
            if (copia.mudancas == antes) { _vez.value = null; _dados.value = null; jaSincronizou = true }
            return
        }
        val d = naNuvem { it.aula(vez.aulaId) } ?: run { if (!online) mostrarCopia(abrir = true); return }
        if (copia.mudancas != antes) return // mudou na TV enquanto buscava: esta resposta já é velha
        if (_vez.value?.aulaId != vez.aulaId) atualizarDia()
        _vez.value = vez
        _dados.value = d
        jaSincronizou = true
        if (d.status == StatusAula.FINALIZADA) encerradas.remove(d.id)
        if (!_espelho.value && d.id !in encerradas) copia.guardarAula(d)
        assinarFotos(d.participantes.mapNotNull { it.fotoCaminho })
        acompanharAula(d, abrir = true)
    }

    private fun acompanharAula(d: DadosAula, abrir: Boolean) {
        val s = sessao
        if (s != null && s.aulaId == d.id && s.estado.value.fase != FaseAula.FINALIZADA) {
            sincronizarMotor(s, d)
        } else if (abrir && !_espelho.value && d.status == StatusAula.EM_ANDAMENTO && d.id !in encerradas && !fila.temFinalizar(d.id) && _tela.value == Tela.PreAula && s == null && !comecouNoFuturo(d)) {
            abrirAulaReal(d) // a TV ligou no meio da aula: retoma
        }
    }

    private suspend fun verificarAtualizacao() {
        val a = atualizador ?: return
        if (sessao != null || _aulaEspelhada.value != null) return // nunca durante a aula
        naNuvem { a.verificar { _atualizacao.value = it } }
    }

    fun verificarAtualizacaoAgora() {
        viewModelScope.launch { verificarAtualizacao() }
    }

    private val fuso = ZoneId.of("America/Sao_Paulo")

    private suspend fun atualizarDia() {
        val sala = config.salaId ?: return
        val lista = if (valeACopia()) null else naNuvem { it.aulasDoDia(sala, LocalDate.now(fuso).toString()) }
        if (lista != null) _dia.value = lista
        else if (valeACopia() && !relogioErrado()) local()?.let { _dia.value = it.resumos(LocalDate.now(fuso), fuso, _dia.value) }
    }

    /** Aulas de hoje na sala, em ordem de horário, com a da vez marcada. */
    private fun montarDia(vez: AulaDaVez?): List<AulaDoDia> {
        val agora = agora()
        return _dia.value.map { a ->
            val daVez = a.id == vez?.aulaId
            // A cópia do dia é de até 1 min atrás; o que acabou de terminar nesta TV já conta como feito.
            val feita = a.status == StatusAula.FINALIZADA || a.id in encerradas
            val passada = feita || !daVez && a.status == StatusAula.AGENDADA && a.inicioPrevistoMs + a.duracaoMin * 60_000L <= agora
            AulaDoDia(
                hora = hhmm(a.inicioPrevistoMs), tipo = nomeNaFaixa(a), id = a.id, zona = a.zonaAlvo,
                alunas = if (daVez) _dados.value?.participantes?.size ?: a.alunas else a.alunas,
                vagas = vagasDe(a.avulsa, a.vagas),
                detalhe = when {
                    feita && a.iniciadaEmMs != null && a.finalizadaEmMs != null -> "${(a.finalizadaEmMs!! - a.iniciadaEmMs!!) / 60_000} min"
                    passada -> ""
                    else -> "abre às ${LayoutTv.horaFalada(hhmm(a.inicioPrevistoMs - 15 * 60_000L))}"
                },
                passada = passada, feita = feita,
                reabrivel = a.status == StatusAula.FINALIZADA && podeReabrir(a.id, a.inicioPrevistoMs, a.duracaoMin),
                daVez = daVez,
                agora = !feita && (a.status == StatusAula.EM_ANDAMENTO || daVez && vez?.estado != EstadoVez.FECHADA),
            )
        }
    }

    private fun nomeNaFaixa(a: AulaResumo) = if (a.avulsa) "${a.tipoNome} avulsa" else a.tipoNome

    /** Avulsa não tem vagas da grade: o limite são as pulseiras ativas. */
    private fun vagasDe(avulsa: Boolean, vagas: Int) = if (avulsa) _pulseiras.value.count { it.ativa && it.donaId == null }.coerceAtLeast(1) else vagas

    // ============================================== retomar / recomeçar (D30)

    /** No horário previsto, com internet e sem outra aula em andamento na sala. */
    private fun podeReabrir(aulaId: String, inicioMs: Long, duracaoMin: Int): Boolean =
        repo != null && !_espelho.value && online && agora() <= inicioMs + duracaoMin * 60_000L &&
            _dia.value.none { it.status == StatusAula.EM_ANDAMENTO && it.id != aulaId } &&
            _vez.value?.let { it.estado == EstadoVez.EM_ANDAMENTO && it.aulaId != aulaId } != true

    /** Botão no fim da aula ao vivo. */
    fun podeReabrirAulaAberta(): Boolean {
        val d = aulaAberta ?: return false
        return podeReabrir(d.id, d.inicioPrevistoMs, d.duracaoMin)
    }

    fun abrirReabrirAulaAberta() {
        val d = aulaAberta ?: return
        _mensagem.value = null
        _tela.value = Tela.ReabrirAula(d.id, tituloDe(d))
    }

    private val _resultado = MutableStateFlow<DadosAula?>(null)
    /** Aula aberta na tela de resultado; null enquanto carrega. */
    val resultado: StateFlow<DadosAula?> = _resultado.asStateFlow()

    fun abrirResultado(a: AulaDoDia) {
        if (!a.passada || a.id.isEmpty()) return
        _mensagem.value = null
        _resultado.value = null
        _tela.value = Tela.ResultadoAula(a)
        viewModelScope.launch {
            val d = naNuvem { it.aula(a.id) }
            if (d == null) {
                _mensagem.value = if (!online) "Sem internet: não dá para ver o resultado agora." else "Não foi possível carregar o resultado."
                return@launch
            }
            assinarFotos(d.participantes.mapNotNull { it.fotoCaminho })
            _resultado.value = d
        }
    }

    /** Os números desta aula ainda estão na fila da TV (sem internet ou acabou de finalizar). */
    fun resultadoPendente(aulaId: String): Boolean = fila.temFinalizar(aulaId)

    fun fotoDe(caminho: String?): String? = urlDe(caminho)

    fun abrirReabrir(a: AulaDoDia) {
        if (!a.reabrivel) return
        _mensagem.value = null
        _tela.value = Tela.ReabrirAula(a.id, "${a.tipo} · ${a.hora}")
    }

    /** zerar = false: retomar com os totais; true: recomeçar do zero. */
    fun reabrir(zerar: Boolean) {
        val t = _tela.value as? Tela.ReabrirAula ?: return
        val r = repo ?: return
        _ocupado.value = true
        _mensagem.value = null
        viewModelScope.launch {
            try {
                // O fim desta aula precisa ter chegado ao banco antes; senão a fila a fecharia de novo.
                if (fila.temFinalizar(t.aulaId)) enviarFila()
                if (fila.temFinalizar(t.aulaId)) {
                    _mensagem.value = "Os resultados desta aula ainda estão sendo enviados. Confira a internet e tente de novo."
                    return@launch
                }
                r.reabrir(t.aulaId, zerar)
                online = true
                encerradas.remove(t.aulaId)
                fecharAulaAberta(imediato = true)
                val d = r.aula(t.aulaId)
                // Se o banco recusou o fim, só esta TV tem os totais.
                if (zerar || d.participantes.any { (it.totais?.pontos ?: 0.0) > 0 || (it.totais?.calorias ?: 0.0) > 0 }) totais.gravar("")
                _dados.value = d
                assinarFotos(d.participantes.mapNotNull { it.fotoCaminho })
                abrirAulaReal(d)
                atualizarDia()
                atualizarAula()
            } catch (e: Exception) {
                if (e.semServidor) online = false
                _mensagem.value = mensagemDe(e)
            } finally {
                _ocupado.value = false
            }
        }
    }

    private val formatoData = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", Locale.forLanguageTag("pt-BR")).withZone(ZoneId.of("America/Sao_Paulo"))
    private fun hojeTexto() = formatoData.format(Instant.ofEpochMilli(agora())).replaceFirstChar { it.uppercase() }

    private suspend fun enviarFila() {
        val r = repo ?: return
        if (fila.pendentes == 0) return
        val tinhaMudancas = fila.temMudancas
        try {
            val tudo = withContext(Dispatchers.IO) { fila.enviar(r, ::recriarAula) }
            online = tudo || online
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Exception) { }
        fila.tirarFimRecusado()?.let(encerradas::remove)
        // O banco já sabe de tudo: volta a valer o que ele diz.
        if (tinhaMudancas && !fila.temMudancas) { atualizarAula(); atualizarDia(); atualizarCopia() }
    }

    /** A gestão tirou da grade a aula que esta TV deu sem internet: vira avulsa, com o mesmo id, para os resultados terem onde entrar. */
    private fun recriarAula(id: String): Operacao.CriarAvulsa? {
        val c = local() ?: return null
        val d = c.aula(id) ?: return null
        val tipo = c.tipos.firstOrNull { it.tipo.nome == d.tipo.nome } ?: return null
        return Operacao.CriarAvulsa(d.id, d.salaId, tipo.id, d.duracaoMin, minOf(d.inicioPrevistoMs, agora()))
    }

    private suspend fun enviarSinal() {
        val receptor = config.receptorId ?: return
        val lista = ble.dispositivos.value
            .filter { it.sensor is IdSensor.Ble && agora() - it.ultimoSinalMs < 60_000 }
            .map { d ->
                val nova = numeroDe(d.sensor) == null
                SinalPulseira((d.sensor as IdSensor.Ble).endereco, d.bateriaPct, if (nova) d.nome ?: "Sensor sem nome" else null, if (nova) d.rssiDbm else null)
            }
        naNuvem { it.sinal(receptor, versao, lista) } ?: return
        val novos = lista.filter { it.nome != null }.map { it.bleId }.toSet()
        sensoresAvisados = novos
        // A aluna pode ter acabado de cadastrar um deles pelo celular.
        if (novos.isNotEmpty()) atualizarPulseiras()
    }

    /** Sensores sem número já mandados no último sinal. */
    private var sensoresAvisados = emptySet<String>()

    /** Espera [ms], ou menos se aparecer um sensor sem número: a aluna está olhando a lista no celular (D66). */
    private suspend fun esperarSensorNovo(ms: Long) {
        val fim = relogioMs() + ms
        delay(5_000)
        while (relogioMs() < fim) {
            val t = agora()
            val apareceu = ble.dispositivos.value.any { d ->
                val id = (d.sensor as? IdSensor.Ble)?.endereco
                id != null && t - d.ultimoSinalMs < 10_000 && id !in sensoresAvisados && numeroDe(d.sensor) == null
            }
            if (apareceu) return
            delay(1_000)
        }
    }

    /** As conexões Bluetooth são poucas: quem está na aula passa na frente (D66). */
    private fun prioridadeBle(endereco: String): Int {
        val id = endereco.uppercase()
        val aula = _dados.value?.takeIf { it.status != StatusAula.FINALIZADA && it.id !in encerradas }
        return when {
            aula?.participantes?.any { it.bleId?.uppercase() == id } == true -> ConexoesBle.NA_AULA
            _pulseiras.value.any { it.bleId?.uppercase() == id } -> ConexoesBle.CADASTRADO
            else -> ConexoesBle.DESCONHECIDO
        }
    }

    private suspend fun assinarFotos(caminhos: List<String>) {
        if (agora() - urlsAssinadasEm > 50 * 60_000L) { urls.clear(); urlsAssinadasEm = agora() }
        val faltam = caminhos.filter { it !in urls }.distinct()
        if (faltam.isEmpty()) return
        naNuvem { it.urlsDasFotos(faltam) }?.let { urls.putAll(it) }
    }

    private fun urlDe(caminho: String?): String? = caminho?.let { urls[it] }

    fun atualizarAgora() {
        viewModelScope.launch { atualizarAula() }
    }

    // ============================================================ pré-aula

    private val hora = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("America/Sao_Paulo"))
    private fun hhmm(ms: Long) = hora.format(Instant.ofEpochMilli(ms))

    private fun chaveBle(id: String) = "ble:${id.uppercase()}"

    /** Pulseiras mandando sinal agora, pela chave do sensor. */
    private fun ligadasAgora(): Map<String, DispositivoDetectado> {
        val t = agora()
        return ble.dispositivos.value.filter { it.conectado && t - it.ultimoSinalMs < 10_000 }.associateBy { it.sensor.chave }
    }

    /** Botão "Aula avulsa": TV configurada e nenhuma aula aberta ou em andamento na sala. */
    private fun podeCriarAvulsa(salaLivre: Boolean) = salaLivre && !_espelho.value && (online || local() != null) && !relogioErrado() && repo != null && config.salaId != null && sessao == null

    private fun bpmDe(d: DispositivoDetectado): Int? = d.bpm?.takeIf { it > 0 && !d.semContato }

    private fun ultimoSinal(bleId: String): Long? = listOfNotNull(
        ble.dispositivos.value.firstOrNull { it.sensor.chave == chaveBle(bleId) }?.ultimoSinalMs,
        _pulseiras.value.firstOrNull { it.bleId.equals(bleId, ignoreCase = true) }?.ultimoSinalMs,
    ).maxOrNull()

    private fun donaDe(id: String, p: PulseiraNuvem): OpcaoAluna {
        val a = local()?.alunas?.firstOrNull { it.id == id }
        return OpcaoAluna(id, a?.nome ?: p.donaNome ?: "Aluna", urlDe(a?.fotoCaminho))
    }

    private fun montarPreAula() {
        val d = _dados.value
        val vez = _vez.value
        val aberta = d != null && vez != null && vez.estado != EstadoVez.FECHADA && d.id !in encerradas && !fila.temFinalizar(d.id)
        (d?.id to aberta).let { if (it != momentoDaVez) { momentoDaVez = it; _verDia.value = null } }
        val ligadas = ligadasAgora()
        val pulseiras = _pulseiras.value
        val naAula = d?.participantes?.map { it.pulseiraNumero }?.toSet() ?: emptySet()
        if (d == null || vez == null) {
            _preAula.value = PreAulaUi(
                data = hojeTexto(), hora = hhmm(agora()), online = online, aEnviar = fila.leiturasPendentes, dia = montarDia(vez),
                chamada = if (!jaSincronizou) "Buscando a aula da vez…" else "Nenhuma aula agendada para esta sala agora",
                alerta = when {
                    relogioErrado() -> RELOGIO_ERRADO
                    online -> null
                    local() != null -> "Sem internet: dá para criar uma aula avulsa. Tudo é enviado quando a conexão voltar."
                    else -> "Sem internet: a TV mostra a aula assim que a conexão voltar."
                },
                espelho = _espelho.value,
                carregando = !jaSincronizou,
                podeAvulsa = podeCriarAvulsa(jaSincronizou),
            )
            return
        }
        val encerrada = d.id in encerradas || fila.temFinalizar(d.id)
        val nome = nomeDaAula(d)
        val t = agora()
        val (linha, grande) = ChamadaAula.naChegada(nome, vez.estado, d.inicioPrevistoMs, d.iniciadaEmMs, t, fuso)
        val livresLigadas = pulseiras.filter { p -> p.ativa && p.bleId != null && p.numero !in naAula && d.participantes.none { it.usuarioId == p.donaId } }
            // Guardada e ligada não é aluna chegando: só chama quando está no braço.
            .mapNotNull { p -> ligadas[chaveBle(p.bleId!!)]?.takeIf { !it.semContato }?.let { PulseiraLigada(p.numero, bpmDe(it), p.donaId?.let { id -> donaDe(id, p) }) } }
        _preAula.value = PreAulaUi(
            data = hojeTexto(), hora = hhmm(t), online = online, aEnviar = fila.leiturasPendentes, dia = montarDia(vez),
            nome = nome, horaDaAula = LayoutTv.horaFalada(hhmm(d.inicioPrevistoMs)),
            chamada = if (encerrada) "Aula finalizada, enviando os resultados" else ChamadaAula.noDia(nome, vez.estado, d.inicioPrevistoMs, vez.abreEmMs, t, fuso),
            linha = linha, grande = grande,
            desafioMin = Desafio.minutosNoAlvo(d.duracaoMin),
            aberta = aberta,
            rotuloIniciar = if (vez.estado == EstadoVez.EM_ANDAMENTO) "Voltar à aula" else "Iniciar aula",
            zonaAlvo = d.tipo.zonaAlvo,
            alunas = d.participantes.sortedBy { it.pulseiraNumero }.map { p ->
                val sinal = p.bleId?.let { ligadas[chaveBle(it)] }
                AlunaPreAula(
                    numero = p.pulseiraNumero,
                    nome = p.nome,
                    fotoUrl = urlDe(p.fotoCaminho),
                    comSinal = if (_espelho.value) null else sinal != null,
                    semId = p.bleId == null,
                    usuarioId = p.usuarioId,
                    bpm = sinal?.let(::bpmDe),
                    semSinalHaMin = if (sinal != null) null else p.bleId?.let(::ultimoSinal)?.let { ((t - it) / 60_000).toInt() }?.takeIf { it in 0..60 },
                )
            },
            vagas = vagasDe(d.avulsa, d.vagas),
            pulseirasLivres = pulseiras.filter { it.ativa && it.donaId == null && it.numero !in naAula }.map { it.numero },
            livresSemId = pulseiras.filter { it.bleId == null }.mapTo(mutableSetOf()) { it.numero },
            ligadas = if (_espelho.value) emptyList() else livresLigadas,
            podeAvulsa = podeCriarAvulsa(encerrada || vez.estado == EstadoVez.FECHADA),
            podeIniciar = !_espelho.value && !encerrada && !relogioErrado() && (vez.estado == EstadoVez.ABERTA || vez.estado == EstadoVez.EM_ANDAMENTO),
            espelho = _espelho.value,
            podeAdicionar = !_espelho.value && !encerrada && d.status != StatusAula.FINALIZADA && (online || local() != null) && !relogioErrado(),
            alerta = when {
                _espelho.value && !online -> "Esta TV está sem internet: a aula aparece quando a conexão voltar."
                _espelho.value && vez.estado == EstadoVez.EM_ANDAMENTO -> "Aula em andamento, mas sem contato com a TV principal. Ela aparece aqui sozinha."
                relogioErrado() -> RELOGIO_ERRADO
                !online && local() != null -> "Sem internet: pode adicionar alunas e dar a aula normalmente. Tudo é enviado quando a conexão voltar."
                !online -> "Sem internet: a aula funciona normalmente e os dados são enviados depois."
                fila.vinculoRecusado != null -> fila.vinculoRecusado
                fila.ultimoErro != null -> "Um envio foi recusado pelo servidor: ${fila.ultimoErro}"
                else -> null
            },
        )
    }

    private fun montarAviso() {
        val pend = fila.leiturasPendentes
        _avisoAula.value = when {
            !online && pend > 0 -> "Sem internet: $pend batimentos guardados na TV, com envio automático"
            !online -> "Sem internet: a aula continua e os dados ficam guardados na TV"
            else -> fila.vinculoRecusado
        }
    }

    // ============================================================ aula real

    fun iniciarAula() {
        val d = _dados.value ?: return
        val s = sessao
        if (s != null && s.aulaId == d.id) { _tela.value = Tela.AulaReal(s, tituloDe(d)); return }
        val nova = abrirAulaReal(d)
        if (d.status != StatusAula.EM_ANDAMENTO) {
            fila.esquecerRecusa()
            nova.iniciar() // a fila antes da cópia: se faltar luz entre as duas, o início não se perde
            copia.iniciar(d.id, agora())
            viewModelScope.launch { enviarFila() }
        }
    }

    private fun nomeDaAula(d: DadosAula) = d.tipo.nome + if (d.avulsa) " avulsa" else ""
    private fun tituloDe(d: DadosAula) = "${nomeDaAula(d)} · ${hhmm(d.inicioPrevistoMs)}"

    private fun abrirAulaReal(d: DadosAula): SessaoAula {
        fecharEscopoTela()
        relogio.prender()
        escopoAula?.cancel()
        val escopo = filho().also { escopoAula = it }
        val numeroPorSensor: Map<IdSensor, Int> = _pulseiras.value.mapNotNull { p -> p.bleId?.let { IdSensor.Ble(it.uppercase()) as IdSensor to p.numero } }.toMap() +
            d.participantes.mapNotNull { p -> p.bleId?.let { IdSensor.Ble(it) as IdSensor to p.pulseiraNumero } }
        val s = SessaoAula(
            escopo = escopo,
            dados = d,
            leituras = { leiturasBle },
            numeroPorSensor = numeroPorSensor,
            fila = fila,
            receptorId = config.receptorId,
            fotos = urls.toMap(),
            totais = totais,
            relogio = relogio::agora,
        )
        noMotor.clear()
        d.participantes.forEach { noMotor[it.usuarioId] = it.noMotor() }
        sessao = s
        aulaAberta = d
        _tela.value = Tela.AulaReal(s, tituloDe(d))
        return s
    }

    /** Alunas adicionadas (ou removidas, ou que trocaram de pulseira) pela gestão durante a aula. */
    private fun sincronizarMotor(s: SessaoAula, d: DadosAula) {
        val atuais = d.participantes.associateBy { it.usuarioId }
        noMotor.keys.filter { it !in atuais }.forEach { id -> noMotor.remove(id)?.let { s.remover(it.numero) } }
        colocarNoMotor(s, atuais.values)
    }

    private fun colocarNoMotor(s: SessaoAula, participantes: Collection<ParticipanteNuvem>) {
        val (jaEstao, novas) = participantes.filter { noMotor[it.usuarioId] != it.noMotor() }.partition { it.usuarioId in noMotor }
        val (mesmaPulseira, trocaram) = jaEstao.partition { p -> noMotor.getValue(p.usuarioId).let { it.numero == p.pulseiraNumero && it.bleId == p.bleId } }
        mesmaPulseira.forEach(s::trocarParticipacao)
        // Primeiro quem trocou, tudo junto: a pulseira que uma larga pode ser a que outra pegou.
        if (trocaram.isNotEmpty()) s.trocarPulseiras(trocaram.map { noMotor.getValue(it.usuarioId).numero to it }) { urlDe(it.fotoCaminho) }
        novas.forEach { s.adicionar(it, urlDe(it.fotoCaminho)) }
        (jaEstao + novas).forEach { noMotor[it.usuarioId] = it.noMotor() }
        // A gestão pode pôr, mudar ou tirar o limite no meio da aula (D83).
        participantes.forEach { s.mudarLimite(it.pulseiraNumero, it.fcLimite) }
    }

    fun finalizarAula() {
        val s = sessao ?: return
        encerradas.add(s.aulaId)
        s.finalizar(aoGuardar = {
            copia.finalizar(s.aulaId)
            viewModelScope.launch { enviarFila() }
        })
    }

    /** "Próxima aula": fecha a aula finalizada e volta para a aula da vez. */
    fun proximaAula() {
        viewModelScope.launch { delay(6_000); atualizarDia() }
        fecharAulaAberta(imediato = false)
        _tela.value = Tela.PreAula
        atualizarAgora()
    }

    private fun fecharAulaAberta(imediato: Boolean) {
        val escopo = escopoAula
        sessao = null
        aulaAberta = null
        relogio.soltar()
        noMotor.clear()
        escopoAula = null
        // Dá tempo de o fim da aula entrar na fila antes de desligar o motor.
        if (imediato) escopo?.cancel() else viewModelScope.launch { delay(5_000); escopo?.cancel() }
    }

    // ===================================================== adicionar aluna

    fun abrirAdicionarAluna() = buscarAluna(null)

    /** Lugar livre na chegada: falta só dizer quem vai usar este número. */
    fun abrirLugarLivre(numero: Int) = buscarAluna(numero)

    fun buscarOutraAluna() { (_tela.value as? Tela.DeQuem)?.let { buscarAluna(it.numero) } }

    private fun buscarAluna(numero: Int?) {
        val d = _dados.value ?: return
        numeroEscolhido = numero
        _tela.value = Tela.EscolherAluna
        listarForaDaAula(d)
    }

    /** Pulseira que ligou (D88). O sensor próprio já tem dona: entra direto, sem perguntar. */
    fun abrirDeQuem(p: PulseiraLigada) {
        val d = _dados.value ?: return
        val dona = p.dona
        if (dona != null) {
            val pulseira = _pulseiras.value.firstOrNull { it.numero == p.numero } ?: return
            vincular(dona, pulseira.id, pulseira.numero)
            return
        }
        _tela.value = Tela.DeQuem(p.numero)
        listarForaDaAula(d, quemVemPrimeiro = true)
    }

    fun escolherDona(a: OpcaoAluna) {
        val numero = (_tela.value as? Tela.DeQuem)?.numero ?: return
        val p = _pulseiras.value.firstOrNull { it.numero == numero } ?: return
        vincular(a, p.id, p.numero)
    }

    /** Batimento da pulseira [numero] agora; null se ela parou de mandar. */
    fun bpmDaPulseira(numero: Int): Int? = _pulseiras.value.firstOrNull { it.numero == numero }?.bleId?.let { ligadasAgora()[chaveBle(it)] }?.let(::bpmDe)

    private fun listarForaDaAula(d: DadosAula, quemVemPrimeiro: Boolean = false) {
        _mensagem.value = null
        _alunas.value = emptyList()
        val ja = d.participantes.map { it.usuarioId }.toSet()
        carregarAlunas("Sem internet: não dá para adicionar aluna agora.", hhmm(d.inicioPrevistoMs).takeIf { quemVemPrimeiro }) { it.id !in ja }
    }

    /** [horaDaAula] "HH:mm": quem costuma vir neste horário vem na frente (D86). */
    private fun carregarAlunas(semInternet: String, horaDaAula: String? = null, filtro: (AlunaNuvem) -> Boolean) {
        val pedido = ++pedidoDeAlunas
        _carregandoAlunas.value = true
        viewModelScope.launch {
            try {
                val copia = local()?.alunas
                val daTv = copia?.map { AlunaNuvem(it.id, it.nome, it.fotoCaminho) }
                val lista = (daTv.takeIf { valeACopia() } ?: naNuvem { it.alunasAtivas() } ?: daTv)?.filter(filtro)
                if (pedido != pedidoDeAlunas) return@launch
                if (lista == null) {
                    _mensagem.value = if (!online) semInternet else "Não foi possível carregar as alunas."
                    return@launch
                }
                val sala = config.salaId
                val horarios = if (horaDaAula == null) emptyMap()
                    else copia?.associate { it.id to it.horarios } ?: sala?.let { naNuvem { r -> r.quemCostumaVir(it) } } ?: emptyMap()
                val ordenada = if (horaDaAula == null) lista else QuemCostumaVir.ordenar(lista, horaDaAula, { horarios[it.id].orEmpty() }) { it.nome }
                assinarFotos(lista.mapNotNull { it.fotoCaminho })
                if (pedido != pedidoDeAlunas) return@launch
                _alunas.value = ordenada.map { a -> OpcaoAluna(a.id, a.nome, urlDe(a.fotoCaminho), vezes = horaDaAula?.let { QuemCostumaVir.vezes(horarios[a.id].orEmpty(), it) } ?: 0) }
            } finally {
                if (pedido == pedidoDeAlunas) _carregandoAlunas.value = false
            }
        }
    }

    /** Só a última lista pedida vale: abrir outra tela enquanto a primeira carrega não mistura as duas. */
    private var pedidoDeAlunas = 0

    fun escolherAluna(a: OpcaoAluna) {
        _mensagem.value = null
        val escolhida = numeroEscolhido?.let { n -> _pulseiras.value.firstOrNull { it.numero == n } }
        // O sensor próprio dela está ligado: não há o que escolher.
        val dela = _pulseiras.value.firstOrNull { it.donaId == a.id && it.ativa && it.bleId != null && ligadasAgora().containsKey(chaveBle(it.bleId!!)) }
        val direta = escolhida ?: dela
        if (direta != null) { vincular(a, direta.id, direta.numero); return }
        abrirEscolhaDePulseira(a)
    }

    private fun abrirEscolhaDePulseira(a: OpcaoAluna) {
        _mensagem.value = null
        _tela.value = Tela.EscolherPulseira(a)
        viewModelScope.launch { atualizarPulseiras() }
    }

    /** O sensor próprio dela, se tiver, e as pulseiras livres do studio: as ligadas perto da TV primeiro (a de sinal mais forte no topo). */
    fun opcoesPulseira(alunaId: String): List<OpcaoPulseira> {
        val d = _dados.value
        val ocupadas = d?.participantes?.map { it.pulseiraId }?.toSet() ?: emptySet()
        val ligadas = ligadasAgora()
        return _pulseiras.value.filter { it.ativa && it.id !in ocupadas && (it.donaId == null || it.donaId == alunaId) }.map { p ->
            val disp = p.bleId?.let { ligadas[chaveBle(it)] }
            Triple(p, disp != null, disp?.rssiDbm ?: Int.MIN_VALUE)
        }.sortedWith(compareByDescending<Triple<PulseiraNuvem, Boolean, Int>> { it.first.donaId != null }.thenByDescending { it.second }.thenByDescending { it.third }.thenBy { it.first.numero })
            .map { (p, ligada, _) -> OpcaoPulseira(p.id, p.numero, ligada, semId = p.bleId == null, propria = p.donaId != null) }
    }

    fun escolherPulseira(aluna: OpcaoAluna, p: OpcaoPulseira) = vincular(aluna, p.id, p.numero)

    private var vinculando = false

    private fun vincular(aluna: OpcaoAluna, pulseiraId: String, numero: Int) {
        val d = _dados.value ?: return
        val r = repo ?: return
        if (vinculando) return
        vinculando = true
        val jaEstava = d.participantes.any { it.usuarioId == aluna.id }
        viewModelScope.launch {
            try {
                noBancoOuNaTv(r, { it.vincular(d.id, aluna.id, pulseiraId); mostrarDoBanco(it.aula(d.id)) }) {
                    val quem = copia.vincular(d.id, aluna.id, pulseiraId) { UUID.randomUUID().toString() }
                    fila.adicionar(Operacao.Vincular(quem.participacaoId, d.id, aluna.id, pulseiraId, aluna.nome))
                }
                val nova = _dados.value ?: return@launch
                numeroEscolhido = null
                _mensagem.value = null
                val s = sessao
                if (s != null && s.aulaId == nova.id) {
                    sincronizarMotor(s, nova) // a turma toda: a pulseira escolhida pode ter sido largada por outra há segundos
                    _tela.value = Tela.AulaReal(s, tituloDe(nova))
                } else if (jaEstava) {
                    _tela.value = Tela.PreAula
                } else {
                    val eu = nova.participantes.firstOrNull { it.usuarioId == aluna.id }
                    boasVindas(Tela.Pronta(aluna, numero, Desafio.boasVindas(eu?.aulasNoMes, eu?.historico)))
                }
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e.semServidor) online = false
                _mensagem.value = mensagemDe(e)
                // Direto da chegada não há onde ler o recado: a escolha da pulseira mostra e deixa tentar outra.
                if (_tela.value == Tela.PreAula) _tela.value = Tela.EscolherPulseira(aluna)
            } finally {
                vinculando = false
            }
        }
    }

    private fun boasVindas(t: Tela.Pronta) {
        _tela.value = t
        viewModelScope.launch {
            delay(3_500)
            if (_tela.value === t) voltarDaEscolha()
        }
    }

    private fun mostrarDoBanco(d: DadosAula) {
        _dados.value = d
        if (!_espelho.value) copia.guardarAula(d)
        // Na hora, sem esperar o próximo segundo: a chegada já abre com quem acabou de entrar no lugar dela.
        runCatching { montarPreAula() }
    }

    private val _ocupado = MutableStateFlow(false)
    val ocupado: StateFlow<Boolean> = _ocupado.asStateFlow()

    fun abrirOpcoesAluna(a: AlunaPreAula) {
        _mensagem.value = null
        _tela.value = Tela.OpcoesAluna(a)
    }

    fun trocarPulseira(a: AlunaPreAula) {
        abrirEscolhaDePulseira(OpcaoAluna(a.usuarioId, a.nome, a.fotoUrl))
    }

    /** Aluna da pulseira [numero] na aula aberta (verso do card, D38). */
    private fun alunaNaPulseira(numero: Int): AlunaPreAula? =
        _dados.value?.participantes?.firstOrNull { it.pulseiraNumero == numero }?.let {
            AlunaPreAula(it.pulseiraNumero, it.nome, urlDe(it.fotoCaminho), comSinal = false, semId = it.bleId == null, usuarioId = it.usuarioId)
        }

    /** "Trocar pulseira" no verso do card, com a aula em andamento: os totais continuam. */
    fun trocarPulseiraDoCard(numero: Int) {
        alunaNaPulseira(numero)?.let(::trocarPulseira)
    }

    /** "Tirar da aula" no verso do card; se ela já tem batimentos o banco recusa e o aviso some sozinho. */
    fun tirarDoCard(numero: Int) {
        val a = alunaNaPulseira(numero) ?: return
        tirarDaAula(a)
        viewModelScope.launch { delay(8_000); if (_tela.value is Tela.AulaReal) _mensagem.value = null }
    }

    /** Tira a aluna da aula (o banco recusa se ela já tiver batimentos gravados). */
    fun tirarDaAula(a: AlunaPreAula) {
        val d = _dados.value ?: return
        val r = repo ?: return
        _ocupado.value = true
        viewModelScope.launch {
            try {
                noBancoOuNaTv(r, { it.desvincular(d.id, a.usuarioId); mostrarDoBanco(it.aula(d.id)) }) {
                    // A mesma regra do banco: com batimentos, ela fica.
                    val treinou = sessao?.takeIf { it.aulaId == d.id }?.estado?.value?.cards
                        ?.any { it.numeroPulseira == a.numero && (it.qualidade.com > 0 || it.segundosAtivos > 0 || it.calorias > 0 || it.pontos > 0) } == true
                    if (treinou) throw RecusaLocal("A aluna já tem batimentos nesta aula; ela fica na aula.")
                    copia.desvincular(d.id, a.usuarioId)
                    fila.adicionar(Operacao.Desvincular(d.id, a.usuarioId))
                }
                val nova = _dados.value ?: return@launch
                val s = sessao
                if (s != null && s.aulaId == nova.id) sincronizarMotor(s, nova)
                voltarDaEscolha()
            } catch (e: Exception) {
                if (e.semServidor) online = false
                _mensagem.value = mensagemDe(e)
            } finally {
                _ocupado.value = false
            }
        }
    }

    fun voltarDaEscolha() {
        val s = sessao
        _tela.value = if (s != null) Tela.AulaReal(s, _dados.value?.let(::tituloDe) ?: "") else Tela.PreAula
    }

    // ===================================================== pulseiras

    /** Número da pulseira cadastrada com este sensor. */
    fun numeroDe(sensor: IdSensor): Int? =
        (sensor as? IdSensor.Ble)?.let { s -> _pulseiras.value.firstOrNull { it.bleId?.uppercase() == s.endereco.uppercase() }?.numero }

    val podeVincularBle: Boolean get() = cliente?.conectada == true

    /** Cartão marcado na tela Pulseiras; continua marcado ao voltar da escolha do número. */
    private val _cartaoPulseira = MutableStateFlow<String?>(null)
    val cartaoPulseira: StateFlow<String?> = _cartaoPulseira.asStateFlow()
    fun marcarPulseira(chave: String) { _cartaoPulseira.value = chave }

    private fun abrirPulseiras() {
        _mensagem.value = null
        _cartaoPulseira.value = null
        _tela.value = Tela.Pulseiras
        viewModelScope.launch { atualizarPulseiras() }
    }

    fun cartoesPulseiras(): List<CartaoPulseira> {
        // Aula já finalizada não segura mais as pulseiras.
        val aula = _dados.value?.takeIf { it.status != StatusAula.FINALIZADA && it.id !in encerradas }
        val participantes = aula?.participantes.orEmpty()
        val nomes = LayoutTv.nomesCurtos(participantes.map { it.nome })
        val usos = participantes.mapIndexed { i, p -> p.pulseiraNumero to UsoPulseira(nomes[i], p.fcMax) }.toMap()
        return PainelPulseiras.montar(_pulseiras.value, ble.dispositivos.value, usos, agora())
    }

    fun irParaTesteSinal() {
        val escopo = novoEscopoTela()
        _mensagem.value = null
        escopo.launch { atualizarPulseiras() }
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

    fun abrirVincularBle(sensor: IdSensor) {
        val b = sensor as? IdSensor.Ble ?: return
        _mensagem.value = null
        _tela.value = Tela.VincularBle(b)
        viewModelScope.launch { atualizarPulseiras() }
    }

    fun opcoesVincularBle(sensor: IdSensor.Ble): List<OpcaoPulseira> =
        _pulseiras.value.filter { it.donaId == null }.map { p ->
            OpcaoPulseira(p.id, p.numero, ligada = p.bleId?.uppercase() == sensor.endereco.uppercase(), semId = p.bleId == null, idAtual = p.bleId)
        }

    /** Grava o ID Bluetooth na pulseira escolhida; tira de outra que estivesse com ele. */
    fun vincularBle(sensor: IdSensor.Ble, p: OpcaoPulseira) {
        val r = repo ?: return
        val id = sensor.endereco.uppercase()
        viewModelScope.launch {
            try {
                _pulseiras.value.filter { it.bleId?.uppercase() == id && it.id != p.id }.forEach { r.gravarBleId(it.id, null) }
                r.gravarBleId(p.id, id)
                atualizarPulseiras()
                _cartaoPulseira.value = "n:${p.numero}"
                _tela.value = Tela.Pulseiras
                _mensagem.value = "Pronto: este sensor agora é a pulseira ${p.numero}."
            } catch (e: Exception) {
                _mensagem.value = mensagemDe(e)
            }
        }
    }

    fun abrirDonaDoSensor(sensor: IdSensor.Ble) {
        _mensagem.value = null
        _alunas.value = emptyList()
        _tela.value = Tela.DonaDoSensor(sensor)
        carregarAlunas("Sem internet: não dá para cadastrar o sensor agora.") { true }
    }

    /** O sensor passa a ser da aluna, com o número dela (D66). */
    fun darSensor(sensor: IdSensor.Ble, a: OpcaoAluna) {
        val r = repo ?: return
        if (_ocupado.value) return
        _ocupado.value = true
        val nome = ble.dispositivos.value.firstOrNull { it.sensor == sensor }?.nome
        viewModelScope.launch {
            try {
                val numero = r.darSensor(a.id, sensor.endereco, nome)
                online = true
                atualizarPulseiras()
                _cartaoPulseira.value = numero?.let { "n:$it" }
                _tela.value = Tela.Pulseiras
                _mensagem.value = "Pronto: este sensor é de ${a.nome.substringBefore(' ')}, número $numero."
            } catch (e: Exception) {
                if (e.semServidor) online = false
                _mensagem.value = mensagemDe(e)
            } finally {
                _ocupado.value = false
            }
        }
    }

    /** Tira o ID Bluetooth do número (D62): a pulseira volta a "sem ID" e o sensor pode ir para outro. */
    fun desvincularBle(sensor: IdSensor) {
        val r = repo ?: return
        val id = (sensor as? IdSensor.Ble)?.endereco?.uppercase() ?: return
        val p = _pulseiras.value.firstOrNull { it.bleId?.uppercase() == id } ?: return
        val aula = _dados.value
        if (aula?.status == StatusAula.EM_ANDAMENTO && aula.participantes.any { it.pulseiraId == p.id }) {
            _mensagem.value = "A pulseira ${p.numero} está na aula em andamento. Troque a pulseira da aluna ou finalize a aula antes."
            return
        }
        viewModelScope.launch {
            try {
                r.gravarBleId(p.id, null)
                atualizarPulseiras()
                _mensagem.value = if (p.donaId != null) "Pronto: o sensor ${p.numero} não é mais de ${p.donaNome?.substringBefore(' ')}. Ele aparece em Novas."
                    else "Pronto: a pulseira ${p.numero} está sem sensor. O sensor aparece em Novas."
            } catch (e: Exception) {
                _mensagem.value = mensagemDe(e)
            }
        }
    }

    fun selecionar(sensor: IdSensor) { _selecionado.value = sensor }
    fun mudarPerfil(p: PerfilTeste) { _perfil.value = p }

    fun abrirAulaSimulada() {
        val escopo = novoEscopoTela()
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

    /** Aula só com pulseiras reais, sem banco (teste). */
    fun abrirAulaComPulseira() {
        val escolhida = _selecionado.value ?: return
        val p = _perfil.value
        val perfil = PerfilFisiologico(p.idade, p.pesoKg, p.sexo, p.fcMax)
        val outras = ble.dispositivos.value.filter { it.conectado && it.sensor != escolhida }.map { it.sensor }
        val participantes = (listOf(escolhida) + outras).mapIndexed { i, sensor ->
            val numero = numeroDe(sensor) ?: (NUMERO_PULSEIRA_TESTE + i)
            Participante(
                numeroPulseira = numero,
                sensor = sensor,
                nome = if (i == 0) "Você" else "Pulseira $numero",
                perfil = perfil,
            )
        }.distinctBy { it.numeroPulseira }
        val numeroPorSensor = participantes.associate { it.sensor to it.numeroPulseira }
        val escopo = novoEscopoTela()
        val controlador = ControladorAula(
            escopo,
            leituras = { leiturasBle },
            novaAula = { AulaAoVivo(DemoSimulacao.tipoSlimFit, participantes, numeroPorSensor, duracaoPrevistaMin = 50) },
        )
        _tela.value = Tela.Aula(comPulseira = true, controlador = controlador)
    }

    /** Botão "voltar" do controle/celular. */
    fun voltar() {
        when (val t = _tela.value) {
            is Tela.Aula -> if (t.comPulseira) irParaTesteSinal() else { fecharEscopoTela(); _tela.value = Tela.Configuracao }
            Tela.TesteSinal -> { fecharEscopoTela(); _tela.value = Tela.Configuracao }
            Tela.Pulseiras -> { _mensagem.value = null; _tela.value = inicio() }
            Tela.Configuracao -> if (pronta()) _tela.value = Tela.PreAula
            is Tela.VincularBle -> { _mensagem.value = null; _tela.value = Tela.Pulseiras }
            is Tela.DonaDoSensor -> { _mensagem.value = null; _tela.value = Tela.VincularBle(t.sensor) }
            Tela.EscolherAluna -> {
                _mensagem.value = null
                val ligada = _preAula.value.ligadas.firstOrNull { it.numero == numeroEscolhido && it.dona == null }
                if (ligada != null && sessao == null) abrirDeQuem(ligada) else voltarDaEscolha()
            }
            is Tela.DeQuem -> { _mensagem.value = null; voltarDaEscolha() }
            is Tela.Pronta -> voltarDaEscolha()
            is Tela.EscolherPulseira -> {
                _mensagem.value = null
                val ja = _dados.value?.participantes?.any { it.usuarioId == t.aluna.id } == true
                if (ja) voltarDaEscolha() else _tela.value = Tela.EscolherAluna
            }
            is Tela.OpcoesAluna -> voltarDaEscolha()
            Tela.AulaAvulsa -> { _mensagem.value = null; _tela.value = Tela.PreAula }
            is Tela.ResultadoAula -> { _mensagem.value = null; _tela.value = Tela.PreAula }
            is Tela.ReabrirAula -> {
                _mensagem.value = null
                val s = sessao
                _tela.value = if (s != null && s.aulaId == t.aulaId) Tela.AulaReal(s, t.titulo) else Tela.PreAula
            }
            is Tela.AulaReal -> if (t.sessao.estado.value.fase == FaseAula.FINALIZADA) proximaAula()
            // Voltar durante a aula leva às Configurações; o Início devolve à aula.
            Tela.Espelho -> abrirConfiguracao()
            Tela.PreAula -> _verDia.value = null
        }
    }

    val podeVoltar: Boolean get() = when (val t = _tela.value) {
        Tela.PreAula -> _verDia.value != null
        Tela.Configuracao -> pronta()
        is Tela.AulaReal -> t.sessao.estado.value.fase == FaseAula.FINALIZADA
        else -> true
    }

    /** Com aula real em andamento, o app continua trabalhando fora da tela (D70). */
    private suspend fun cuidarDoSegundoPlano() {
        var ligado = false
        while (true) {
            val precisa = sessao?.estado?.value?.fase == FaseAula.AO_VIVO
            if (precisa && !ligado) {
                ligado = ServicoAula.ligar(getApplication())
                if (!ligado) delay(10_000)
            } else if (!precisa && ligado) {
                ServicoAula.desligar(getApplication())
                ligado = false
            }
            delay(1_000)
        }
    }

    override fun onCleared() {
        ServicoAula.desligar(getApplication())
        escopoTela?.cancel()
        escopoAula?.cancel()
    }

    // Fica no fim da classe de propósito: o laço da tela roda já na criação, e todas as
    // propriedades acima (formatos de hora e data, mapas) precisam estar prontas antes.
    init {
        ble.prioridade = ::prioridadeBle
        ble.cadastradas = { _pulseiras.value.filter { it.ativa }.mapNotNull { it.bleId } }
        ligarBuscaBle()
        viewModelScope.launch { cuidarDoSegundoPlano() }
        _tela.value = inicio()
        viewModelScope.launch {
            while (isActive) {
                // Um erro ao montar a tela não pode derrubar o app no meio da aula.
                runCatching { montarPreAula() }
                runCatching { montarAviso() }
                delay(1_000)
            }
        }
        if (pronta()) iniciarSincronia()
        if (cliente?.conectada == true) carregarConfiguracao()
    }

    companion object {
        const val NUMERO_PULSEIRA_TESTE = 50
        private const val RELOGIO_ERRADO = "O relógio desta TV está errado e, sem internet, ela não acerta sozinha. Acerte a data e a hora nas configurações do aparelho."

        fun mensagemDe(e: Throwable): String = when (e) {
            is SemConexao -> "Sem conexão com o servidor. Confira a internet da TV."
            is ErroSupabase -> if (e.semServidor) "O servidor não respondeu. Tente de novo em um minuto." else e.mensagem.replaceFirstChar { it.uppercase() }
            is NaoConectada -> "A TV não está conectada. Faça o login em Configurações."
            else -> e.message ?: "Erro inesperado"
        }
    }
}
