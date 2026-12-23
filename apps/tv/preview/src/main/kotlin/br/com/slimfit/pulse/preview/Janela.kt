package br.com.slimfit.pulse.preview

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import br.com.slimfit.pulse.aula.AulaAoVivo
import br.com.slimfit.pulse.aula.ControladorAula
import br.com.slimfit.pulse.simulacao.DemoSimulacao
import br.com.slimfit.pulse.simulacao.SimulatedReceiver
import br.com.slimfit.pulse.tv.ui.LocalFontes
import br.com.slimfit.pulse.tv.ui.TelaAulaAoVivo

/** Janela 1280×720 com a tela da TV ligada ao simulador. Use Tab/Enter como o D-pad. */
fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "SlimFit Pulse — TV (simulador)",
        state = rememberWindowState(size = DpSize(1280.dp, 760.dp)),
    ) {
        val escopo = rememberCoroutineScope()
        val controlador = remember {
            ControladorAula(escopo, SimulatedReceiver(), novaAula = {
                AulaAoVivo(DemoSimulacao.tipoSlimFit, DemoSimulacao.participantes, DemoSimulacao.numeroPorSensor)
            })
        }
        val estado by controlador.estado.collectAsState()
        CompositionLocalProvider(LocalFontes provides Archivo) { TelaAulaAoVivo(estado, "SlimFit · 09:30", { controlador.iniciar() }, controlador::finalizar, controlador::novaTurma) }
    }
}
