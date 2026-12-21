package br.com.slimfit.pulse.tv

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.slimfit.pulse.tv.receiver.android.AndroidBleHeartRateReceiver
import br.com.slimfit.pulse.tv.receiver.android.AndroidBleHeartRateReceiver.Impedimento
import br.com.slimfit.pulse.tv.ui.TelaAulaAoVivo
import br.com.slimfit.pulse.tv.ui.TelaInicio
import br.com.slimfit.pulse.tv.ui.TelaTesteSinal
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    /** Depois de uma recusa, o próximo "Resolver" abre as configurações do app. */
    private var permissaoJaRecusada = false

    private val pedirPermissoes = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { resultado ->
        if (resultado.values.all { it }) pedirParaLigarBluetooth() else permissaoJaRecusada = true
    }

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
            BackHandler(enabled = tela != Tela.Inicio) { vm.voltar() }
            when (val t = tela) {
                Tela.Inicio -> TelaInicio(
                    aoSimulador = vm::abrirAulaSimulada,
                    aoTesteSinal = { resolverBluetooth(); vm.irParaTesteSinal() },
                    versao = "versão de testes ${BuildConfig.VERSION_NAME}",
                )
                Tela.TesteSinal -> {
                    val estado by vm.estadoBle.collectAsStateWithLifecycle()
                    val dispositivos by vm.dispositivos.collectAsStateWithLifecycle()
                    val selecionado by vm.selecionado.collectAsStateWithLifecycle()
                    val perfil by vm.perfil.collectAsStateWithLifecycle()
                    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
                    LaunchedEffect(Unit) { while (true) { agora = System.currentTimeMillis(); delay(1_000) } }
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
                    )
                }
                is Tela.Aula -> {
                    val estado by t.controlador.estado.collectAsStateWithLifecycle()
                    TelaAulaAoVivo(
                        estado = estado,
                        titulo = if (t.comPulseira) "${estado.tipo.nome} · você + simulador" else "${estado.tipo.nome} · simulador",
                        aoIniciar = t.controlador::iniciar,
                        aoFinalizar = t.controlador::finalizar,
                        aoNovaTurma = t.controlador::novaTurma,
                    )
                }
            }
        }
    }

    /** Pede o que falta para o Bluetooth funcionar: permissão, depois ligar o rádio. */
    private fun resolverBluetooth() {
        if (!vm.ble.temPermissoes()) {
            if (permissaoJaRecusada) {
                abrirConfiguracoesDoApp()
            } else {
                pedirPermissoes.launch(AndroidBleHeartRateReceiver.permissoesNecessarias())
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
