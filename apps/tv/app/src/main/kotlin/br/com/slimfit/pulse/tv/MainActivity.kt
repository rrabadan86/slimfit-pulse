package br.com.slimfit.pulse.tv

import android.annotation.SuppressLint
import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.slimfit.pulse.aula.FaseAula
import br.com.slimfit.pulse.nuvem.EstadoAtualizacao
import br.com.slimfit.pulse.tv.receiver.android.AndroidBleHeartRateReceiver
import br.com.slimfit.pulse.tv.receiver.android.AndroidBleHeartRateReceiver.Impedimento
import br.com.slimfit.pulse.tv.ui.FontesTv
import br.com.slimfit.pulse.tv.ui.ItemMenu
import br.com.slimfit.pulse.tv.ui.LocalAnimar
import br.com.slimfit.pulse.tv.ui.LocalFontes
import br.com.slimfit.pulse.tv.ui.TelaDeQuem
import br.com.slimfit.pulse.tv.ui.TelaPronta
import br.com.slimfit.pulse.tv.ui.TelaPulseiras
import br.com.slimfit.pulse.tv.ui.contagemAlunas
import br.com.slimfit.pulse.tv.ui.TelaAulaAoVivo
import br.com.slimfit.pulse.tv.ui.LocalFotos
import br.com.slimfit.pulse.tv.ui.TelaConfiguracao
import br.com.slimfit.pulse.tv.ui.TelaEscolherAluna
import br.com.slimfit.pulse.tv.ui.TelaEscolherPulseira
import br.com.slimfit.pulse.tv.ui.TelaOpcoesAluna
import br.com.slimfit.pulse.tv.ui.TelaReabrirAula
import br.com.slimfit.pulse.tv.ui.TelaAulaAvulsa
import br.com.slimfit.pulse.tv.ui.TelaResultadoAula
import br.com.slimfit.pulse.tv.ui.LinhaResultadoUi
import br.com.slimfit.pulse.tv.ui.OpcaoTipoAula
import br.com.slimfit.pulse.tv.ui.TelaPreAula
import br.com.slimfit.pulse.tv.ui.TelaTesteSinal
import kotlinx.coroutines.delay
import java.io.File
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/** Archivo (licença OFL em assets/licencas), embutida no app: a TV mostra a mesma letra sem internet. */
private val Archivo = FontesTv(
    texto = FontFamily(Font(R.font.archivo_500, FontWeight(500)), Font(R.font.archivo_600, FontWeight(600)), Font(R.font.archivo_700, FontWeight(700)), Font(R.font.archivo_850, FontWeight(850))),
    larga = FontFamily(Font(R.font.archivo_larga)),
    numero = FontFamily(Font(R.font.archivo_numero)),
)

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    /** Depois de uma recusa, o próximo "Resolver" abre as configurações do app. */
    private var permissaoJaRecusada = false

    private val pedirPermissoes = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (vm.ble.temPermissoes()) pedirParaLigarBluetooth() else permissaoJaRecusada = true
    }

    /** Para o aviso "Aula em andamento" (D70); sem ela a aula continua do mesmo jeito, só não aparece o aviso. */
    private fun permissaoDeAviso(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A TV não pode apagar durante a aula.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            val tela by vm.tela.collectAsStateWithLifecycle()
            val fotos = vm.fotos
            // Quem desligou as animações do aparelho vê tudo parado (D87).
            val animar = remember { Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
            CompositionLocalProvider(LocalFotos provides { url -> fotos?.foto(url) }, LocalFontes provides Archivo, LocalAnimar provides animar) {
                Conteudo(tela)
            }
        }
        // A TV procura as pulseiras desde o começo: pede permissão e Bluetooth ligado.
        val aviso = permissaoDeAviso()
        if (!vm.espelho.value) {
            if (vm.ble.temPermissoes() && aviso.isNotEmpty() && savedInstanceState == null) pedirPermissoes.launch(aviso) else resolverBluetooth()
        }
    }

    @Composable
    private fun Conteudo(tela: Tela) {
        val verDia by vm.verDia.collectAsStateWithLifecycle()
        BackHandler(enabled = tela != Tela.PreAula || verDia != null) { vm.voltar() }
        val mensagem by vm.mensagem.collectAsStateWithLifecycle()
        when (tela) {
            Tela.PreAula -> {
                val ui by vm.preAula.collectAsStateWithLifecycle()
                val atualizacao by vm.atualizacao.collectAsStateWithLifecycle()
                val pronta = atualizacao as? EstadoAtualizacao.Pronta
                TelaPreAula(
                    ui, aoIniciar = vm::iniciarAula, aoAdicionar = vm::abrirAdicionarAluna, aoAbrirMenu = ::abrirMenu,
                    aoTocarAluna = if (ui.podeAdicionar) vm::abrirOpcoesAluna else null,
                    aoTocarLigada = vm::abrirDeQuem,
                    aoTocarLivre = vm::abrirLugarLivre,
                    verDia = verDia, aoVerDia = vm::mostrarDia,
                    atualizacao = pronta?.versao,
                    aoAtualizar = { pronta?.let { instalar(it.arquivo) } },
                    aoTocarAulaDia = vm::abrirResultado,
                    aoAulaAvulsa = vm::abrirAulaAvulsa,
                )
            }
            Tela.Configuracao -> {
                val espelho by vm.espelho.collectAsStateWithLifecycle()
                val ui by vm.configuracao.collectAsStateWithLifecycle()
                val atualizacao by vm.atualizacao.collectAsStateWithLifecycle()
                TelaConfiguracao(
                    ui = ui,
                    aoEntrar = vm::entrar,
                    aoEscolherReceptor = { vm.escolherReceptor(it); if (!vm.espelho.value) resolverBluetooth() },
                    aoSair = vm::sair,
                    aoTesteSinal = { resolverBluetooth(); vm.irParaTesteSinal() },
                    aoSimulador = vm::abrirAulaSimulada,
                    aoAbrirMenu = ::abrirMenu,
                    pronta = vm.podeVoltar,
                    espelho = espelho,
                    situacaoAtualizacao = when (val a = atualizacao) {
                        is EstadoAtualizacao.Pronta -> "Versão ${a.versao} pronta para instalar" + (a.notas?.let { ": $it" } ?: "")
                        is EstadoAtualizacao.Baixando -> "Baixando a versão ${a.versao}… ${a.pct}%"
                        is EstadoAtualizacao.Erro -> "Atualização ${a.versao}: ${a.mensagem}"
                        EstadoAtualizacao.Nenhuma -> ""
                    },
                    aoAtualizar = (atualizacao as? EstadoAtualizacao.Pronta)?.let { p -> { instalar(p.arquivo) } },
                    aoProcurarAtualizacao = if (vm.podeVincularBle) vm::verificarAtualizacaoAgora else null,
                )
            }
            Tela.TesteSinal -> {
                val estado by vm.estadoBle.collectAsStateWithLifecycle()
                val dispositivos by vm.dispositivos.collectAsStateWithLifecycle()
                val selecionado by vm.selecionado.collectAsStateWithLifecycle()
                val perfil by vm.perfil.collectAsStateWithLifecycle()
                var agora by remember { mutableLongStateOf(vm.agora()) }
                LaunchedEffect(Unit) { while (true) { agora = vm.agora(); delay(1_000) } }
                TelaTesteSinal(
                    estado = estado,
                    dispositivos = dispositivos,
                    selecionado = selecionado,
                    perfil = perfil,
                    aoSelecionar = vm::selecionar,
                    aoMudarPerfil = vm::mudarPerfil,
                    aoAbrirAula = vm::abrirAulaComPulseira,
                    aoResolver = ::resolverBluetooth,
                    aoVoltar = vm::voltar,
                    agoraMs = agora,
                    numeroDe = vm::numeroDe,
                )
            }
            Tela.Pulseiras -> {
                val estado by vm.estadoBle.collectAsStateWithLifecycle()
                val diagnostico by vm.diagnosticoBle.collectAsStateWithLifecycle()
                val escolhida by vm.cartaoPulseira.collectAsStateWithLifecycle()
                // Recalcula a cada segundo: batimento, sinal e quem está usando mudam.
                var agora by remember { mutableLongStateOf(vm.agora()) }
                LaunchedEffect(Unit) { while (true) { agora = vm.agora(); delay(1_000) } }
                val cartoes = remember(agora) { vm.cartoesPulseiras() }
                val teste by vm.ble.teste.collectAsStateWithLifecycle()
                DisposableEffect(Unit) { onDispose { vm.ble.testarSemConectar(null) } }
                TelaPulseiras(
                    estado = estado,
                    cartoes = cartoes,
                    agoraMs = agora,
                    mensagem = mensagem,
                    aoVoltar = vm::voltar,
                    aoResolver = ::resolverBluetooth,
                    aoDarNumero = if (vm.podeVincularBle) vm::abrirVincularBle else null,
                    aoDesvincular = if (vm.podeVincularBle) vm::desvincularBle else null,
                    escolhida = escolhida,
                    aoEscolher = vm::marcarPulseira,
                    ouvindo = diagnostico?.texto(vm.aparelho),
                    surdo = diagnostico?.surdo == true,
                    sinalFraco = diagnostico?.fraco == true,
                    teste = teste,
                    aoTestar = { vm.ble.testarSemConectar(it?.endereco) },
                )
            }
            is Tela.VincularBle -> {
                // Recalcula a cada segundo (cadastro e sinal mudam).
                var agora by remember { mutableLongStateOf(0L) }
                LaunchedEffect(Unit) { while (true) { agora = vm.agora(); delay(1_000) } }
                val opcoes = remember(agora) { vm.opcoesVincularBle(tela.sensor) }
                TelaEscolherPulseira(
                    titulo = "Qual é o número dela?",
                    dica = "Sensor ${tela.sensor.endereco}. Escolha o número da etiqueta. Se o sensor não é do studio, use “É de uma aluna”.",
                    opcoes = opcoes,
                    mensagem = mensagem,
                    aoEscolher = { vm.vincularBle(tela.sensor, it) },
                    aoVoltar = vm::voltar,
                    aoSerDeAluna = { vm.abrirDonaDoSensor(tela.sensor) },
                )
            }
            is Tela.DonaDoSensor -> {
                val alunas by vm.alunas.collectAsStateWithLifecycle()
                val carregando by vm.carregandoAlunas.collectAsStateWithLifecycle()
                TelaEscolherAluna(
                    alunas, mensagem, aoEscolher = { vm.darSensor(tela.sensor, it) }, aoVoltar = vm::voltar,
                    titulo = "De quem é este sensor?", vazio = if (carregando) "Carregando…" else if (mensagem != null) "" else "Nenhuma aluna ativa cadastrada.",
                )
            }
            is Tela.OpcoesAluna -> {
                val ocupado by vm.ocupado.collectAsStateWithLifecycle()
                // A mesma aluna, com o sinal de agora.
                val turma by vm.preAula.collectAsStateWithLifecycle()
                TelaOpcoesAluna(
                    turma.alunas.firstOrNull { it.usuarioId == tela.aluna.usuarioId } ?: tela.aluna, mensagem, ocupado,
                    aoTrocar = { vm.trocarPulseira(tela.aluna) },
                    aoRemover = { vm.tirarDaAula(tela.aluna) },
                    aoVoltar = vm::voltar,
                )
            }
            is Tela.ResultadoAula -> {
                val d by vm.resultado.collectAsStateWithLifecycle()
                val a = tela.aula
                TelaResultadoAula(
                    titulo = "${a.tipo} · ${a.hora}",
                    detalhe = listOfNotNull(
                        d?.let { contagemAlunas(it.participantes.size) },
                        a.detalhe.takeIf { it.endsWith("min") },
                        d?.tipo?.zonaAlvo?.let { "alvo na zona ${it.numero}" },
                    ).joinToString(", "),
                    linhas = d?.let { dados ->
                        dados.participantes.map { p ->
                            LinhaResultadoUi(
                                p.nome, vm.fotoDe(p.fotoCaminho), p.pulseiraNumero,
                                p.totais?.pontos ?: 0.0, p.totais?.calorias ?: 0.0, p.totais?.segundosPorZona ?: emptyMap(),
                            )
                        }
                    },
                    aviso = mensagem ?: if (vm.resultadoPendente(a.id)) "Os números desta aula ainda estão sendo enviados pela TV; podem aparecer zerados por alguns instantes." else null,
                    aoReabrir = if (a.reabrivel) ({ vm.abrirReabrir(a) }) else null,
                    aoVoltar = vm::voltar,
                )
            }
            Tela.AulaAvulsa -> {
                val ocupado by vm.ocupado.collectAsStateWithLifecycle()
                val tipos by vm.tiposAvulsa.collectAsStateWithLifecycle()
                TelaAulaAvulsa(
                    tipos?.map { OpcaoTipoAula(it.id, it.nome, it.zonaAlvo) }, mensagem, ocupado,
                    aoCriar = vm::criarAulaAvulsa,
                    aoVoltar = vm::voltar,
                )
            }
            is Tela.ReabrirAula -> {
                val ocupado by vm.ocupado.collectAsStateWithLifecycle()
                TelaReabrirAula(
                    tela.titulo, mensagem, ocupado,
                    aoRetomar = { vm.reabrir(zerar = false) },
                    aoRecomecar = { vm.reabrir(zerar = true) },
                    aoVoltar = vm::voltar,
                )
            }
            Tela.EscolherAluna -> {
                val alunas by vm.alunas.collectAsStateWithLifecycle()
                val carregando by vm.carregandoAlunas.collectAsStateWithLifecycle()
                TelaEscolherAluna(
                    alunas, mensagem, aoEscolher = vm::escolherAluna, aoVoltar = vm::voltar,
                    vazio = if (carregando) "Carregando…" else if (mensagem != null) "" else "Todas as alunas ativas já estão nesta aula.",
                )
            }
            is Tela.DeQuem -> {
                val alunas by vm.alunas.collectAsStateWithLifecycle()
                val carregando by vm.carregandoAlunas.collectAsStateWithLifecycle()
                val aula by vm.preAula.collectAsStateWithLifecycle()
                var bpm by remember { mutableStateOf(vm.bpmDaPulseira(tela.numero)) }
                LaunchedEffect(Unit) { while (true) { delay(1_000); bpm = vm.bpmDaPulseira(tela.numero) } }
                TelaDeQuem(
                    tela.numero, bpm, alunas.takeIf { !carregando }, aula.horaDaAula, mensagem,
                    aoEscolher = vm::escolherDona, aoBuscar = vm::buscarOutraAluna, aoVoltar = vm::voltar,
                )
            }
            is Tela.Pronta -> TelaPronta(tela.aluna.nome, tela.aluna.fotoUrl, tela.numero, tela.frase, aoFechar = vm::voltarDaEscolha)
            is Tela.EscolherPulseira -> {
                var agora by remember { mutableLongStateOf(0L) }
                LaunchedEffect(Unit) { while (true) { agora = vm.agora(); delay(1_000) } }
                val opcoes = remember(agora) { vm.opcoesPulseira(tela.aluna.id) }
                TelaEscolherPulseira(
                    titulo = "Pulseira para ${tela.aluna.nome.trim().substringBefore(' ')}",
                    dica = "Ligue a pulseira perto da TV. A mais próxima vem primeiro.",
                    opcoes = opcoes,
                    mensagem = mensagem,
                    aoEscolher = { vm.escolherPulseira(tela.aluna, it) },
                    aoVoltar = vm::voltar,
                )
            }
            is Tela.AulaReal -> {
                val estado by tela.sessao.estado.collectAsStateWithLifecycle()
                val aviso by vm.avisoAula.collectAsStateWithLifecycle()
                TelaAulaAoVivo(
                    estado = estado,
                    titulo = tela.titulo,
                    aoIniciar = vm::iniciarAula,
                    aoFinalizar = vm::finalizarAula,
                    aoNovaTurma = vm::proximaAula,
                    aoAdicionar = vm::abrirAdicionarAluna,
                    rotuloFim = "Próxima aula",
                    aviso = mensagem ?: aviso,
                    aoTrocarPulseira = vm::trocarPulseiraDoCard,
                    aoTirarDaAula = vm::tirarDoCard,
                    aoVirar = vm::virouCard,
                    dicaSemAluna = "adicione a aluna",
                    aoReabrir = if (estado.fase == FaseAula.FINALIZADA && vm.podeReabrirAulaAberta()) vm::abrirReabrirAulaAberta else null,
                )
            }
            Tela.Espelho -> {
                val aula by vm.aulaEspelhada.collectAsStateWithLifecycle()
                aula?.let {
                    TelaAulaAoVivo(it.quadro.estado, it.quadro.titulo, {}, {}, {}, aviso = it.aviso, somenteVer = true, viradoNaPrincipal = it.quadro.virado)
                }
            }
            is Tela.Aula -> {
                val estado by tela.controlador.estado.collectAsStateWithLifecycle()
                TelaAulaAoVivo(
                    estado = estado,
                    titulo = if (tela.comPulseira) "${estado.tipo.nome} · pulseiras reais" else "${estado.tipo.nome} · simulador",
                    aoIniciar = { tela.controlador.iniciar() },
                    aoFinalizar = tela.controlador::finalizar,
                    aoNovaTurma = tela.controlador::novaTurma,
                )
            }
        }
    }

    private fun abrirMenu(item: ItemMenu) {
        if (item == ItemMenu.PULSEIRAS) resolverBluetooth()
        vm.abrirItem(item)
    }

    /**
     * Abre o instalador do Android com o APK baixado (D29). Na primeira vez o Android pede
     * para permitir "instalar apps desconhecidos" para o SlimFit; depois é um toque em Instalar.
     */
    private fun instalar(arquivo: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) }
            return
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.arquivos", arquivo)
        val pedido = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(pedido) }
    }

    /** Pede o que falta para o Bluetooth funcionar: permissão, depois ligar o rádio. */
    private fun resolverBluetooth() {
        if (!vm.ble.temPermissoes()) {
            if (permissaoJaRecusada) {
                abrirConfiguracoesDoApp()
            } else {
                pedirPermissoes.launch(AndroidBleHeartRateReceiver.permissoesNecessarias() + permissaoDeAviso())
            }
            return
        }
        pedirParaLigarBluetooth()
    }

    @SuppressLint("MissingPermission") // só chega aqui com as permissões concedidas
    private fun pedirParaLigarBluetooth() {
        when (vm.ble.impedimento()) {
            Impedimento.DESLIGADO -> runCatching { startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
            Impedimento.LOCALIZACAO -> runCatching { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
            else -> Unit
        }
    }

    private fun abrirConfiguracoesDoApp() {
        runCatching {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }
}
