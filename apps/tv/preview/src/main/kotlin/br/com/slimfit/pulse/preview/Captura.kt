package br.com.slimfit.pulse.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import br.com.slimfit.pulse.aula.AulaAoVivo
import br.com.slimfit.pulse.aula.EstadoAula
import br.com.slimfit.pulse.simulacao.DemoSimulacao
import br.com.slimfit.pulse.simulacao.SimuladorBatimentos
import br.com.slimfit.pulse.receiver.DispositivoDetectado
import br.com.slimfit.pulse.receiver.EstadoReceptor
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.tv.ui.PerfilTeste
import br.com.slimfit.pulse.tv.ui.TelaAulaAoVivo
import br.com.slimfit.pulse.tv.ui.TelaInicio
import br.com.slimfit.pulse.tv.ui.TelaTesteSinal
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/**
 * Gera PNGs da tela sem abrir janela, avançando o simulador em tempo acelerado.
 * Uso: ./gradlew :preview:capturar  →  PNGs em preview/build/capturas
 */
fun main(args: Array<String>) {
    val pasta = File(args.firstOrNull() ?: "capturas").apply { mkdirs() }

    fun rodar(segundos: Int, iniciar: Boolean, participantes: Int = 9): EstadoAula {
        val aula = AulaAoVivo(DemoSimulacao.tipoSlimFit, DemoSimulacao.participantes.take(participantes), DemoSimulacao.numeroPorSensor)
        val sim = SimuladorBatimentos(DemoSimulacao.pulseiras, semente = 42, inicioMs = 0)
        if (iniciar) aula.iniciar(0)
        for (t in 1..segundos) sim.passo(1000, t * 1000L).forEach(aula::registrar)
        return aula.estado(segundos * 1000L)
    }

    fun salvarTela(nome: String, largura: Int = 1280, altura: Int = 720, densidade: Float = 1f, quadroMs: Long = 0, tela: @Composable () -> Unit) {
        val cena = ImageComposeScene(largura, altura, Density(densidade)) { tela() }
        cena.render(0)
        val imagem = cena.render(quadroMs * 1_000_000)
        File(pasta, "$nome.png").writeBytes(imagem.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        cena.close()
        println("salvo ${File(pasta, "$nome.png")}")
    }

    fun salvar(nome: String, estado: EstadoAula, largura: Int = 1280, altura: Int = 720, densidade: Float = 1f, quadroMs: Long = 0) =
        salvarTela(nome, largura, altura, densidade, quadroMs) { TelaAulaAoVivo(estado, "SlimFit · 09:30", {}, {}, {}) }

    salvar("01-antes-de-iniciar", rodar(40, iniciar = false))
    salvar("02-ao-vivo-9-alunas", rodar(8 * 60 + 14, iniciar = true))
    salvar("03-ao-vivo-quadro-pisca", rodar(8 * 60 + 14, iniciar = true), quadroMs = 800)
    salvar("04-ao-vivo-1080p", rodar(19 * 60, iniciar = true), 1920, 1080, 1.5f)
    salvar("05-ao-vivo-4-alunas", rodar(6 * 60, iniciar = true, participantes = 4))
    salvar("05b-ao-vivo-1-aluna", rodar(6 * 60, iniciar = true, participantes = 1))

    // Telas do teste com pulseira Bluetooth (dados fictícios).
    salvarTela("06-inicio") { TelaInicio({}, {}, "versão de testes 0.2.0") }
    val agora = 100_000L
    val pulseiras = listOf(
        DispositivoDetectado(IdSensor.Ble("C4:8A:1F:00:00:01"), "COOSPO HW9 000001", -58, 132, 80, conectado = true, ultimoSinalMs = agora),
        DispositivoDetectado(IdSensor.Ble("C4:8A:1F:00:00:02"), "HW9 000002", -84, null, null, conectado = false, ultimoSinalMs = agora),
    )
    salvarTela("07-teste-sinal") {
        TelaTesteSinal(EstadoReceptor.Ativo(1), pulseiras, pulseiras[0].sensor, PerfilTeste(), {}, {}, {}, {}, {}, agora)
    }
    salvarTela("08-teste-sinal-sem-permissao", 2400, 1080, 2.5f) {
        TelaTesteSinal(
            EstadoReceptor.Indisponivel("Falta a permissão de Bluetooth (Dispositivos próximos)."),
            emptyList(), null, PerfilTeste(), {}, {}, {}, {}, {}, agora,
        )
    }
}
