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
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.tv.ui.AlunaPreAula
import br.com.slimfit.pulse.tv.ui.ConfiguracaoUi
import br.com.slimfit.pulse.tv.ui.OpcaoAluna
import br.com.slimfit.pulse.tv.ui.OpcaoPulseira
import br.com.slimfit.pulse.tv.ui.OpcaoReceptor
import br.com.slimfit.pulse.tv.ui.PerfilTeste
import br.com.slimfit.pulse.tv.ui.PreAulaUi
import br.com.slimfit.pulse.tv.ui.TelaConfiguracao
import br.com.slimfit.pulse.tv.ui.TelaEscolherAluna
import br.com.slimfit.pulse.tv.ui.TelaEscolherPulseira
import br.com.slimfit.pulse.tv.ui.TelaPreAula
import br.com.slimfit.pulse.tv.ui.TelaOpcoesAluna
import br.com.slimfit.pulse.tv.ui.TelaReabrirAula
import br.com.slimfit.pulse.tv.ui.AulaDoDia
import androidx.compose.foundation.layout.fillMaxSize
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
        // Alguns quadros antes: textos que se ajustam à largura só desenham depois de medir.
        for (i in 0L..4L) cena.render(i)
        val imagem = cena.render(quadroMs * 1_000_000 + 5)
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
    // Turma cheia de aula avulsa: 12 cards, nomes repetidos, alerta e avisos.
    rodar(8 * 60 + 14, iniciar = true).let { e ->
        val nomes = listOf("Ana P.", "Maximiliana", "Ana C.", "Fernanda")
        val c12 = (e.cards + e.cards.take(3)).mapIndexed { i, c -> c.copy(numeroPulseira = 40 + i, primeiroNome = nomes[i % 4], alerta = i % 5 == 2) }
        val repouso = c12[11].copy(bpm = 82, pctFcMax = 44.0, zona = null, naZonaAlvo = false)
        val semSinal = c12[10].copy(bpm = null, pctFcMax = null, zona = null, naZonaAlvo = false, sinal = 0)
        salvarTela("05d-ao-vivo-12-alunas") {
            TelaAulaAoVivo(
                e.copy(cards = c12.take(10) + semSinal + repouso, pulseirasSemAluna = listOf(52)), "Circuito avulsa · 09:30", {}, {}, {},
                aoAdicionar = {}, aviso = "Sem internet · 864 batimentos guardados na TV",
            )
        }
    }
    // Pulseira com sinal, mas aluna parada (abaixo de 50% da FC máx).
    rodar(6 * 60, iniciar = true, participantes = 4).let { e ->
        salvar("05c-ao-vivo-repouso", e.copy(cards = e.cards.mapIndexed { i, c -> if (i == 0) c.copy(bpm = 82, pctFcMax = 44.0, zona = null, naZonaAlvo = false) else c }))
    }

    // Fim da aula: um quadro de cada passo do mockup TV-Podio.
    val fim = rodar(50 * 60, iniciar = true).copy(fase = br.com.slimfit.pulse.aula.FaseAula.FINALIZADA)
    listOf("21-fim-totais", "22-fim-suspense", "23-fim-3o-lugar", "24-fim-2o-lugar", "25-fim-1o-lugar", "26-fim-podio").forEachIndexed { i, nome ->
        salvarTela(nome) { br.com.slimfit.pulse.tv.ui.ApresentacaoFimAula(fim, "SlimFit · 09:30", "Próxima aula", {}, {}, passoFixo = i) }
    }

    // Telas do teste com pulseira Bluetooth (dados fictícios).
    run {
        val c = rodar(8 * 60 + 14, iniciar = true).cards.first()
        val card = c.copy(
            nome = "Juliana Prado",
            ficha = c.ficha.copy(
                idade = 34, modelo = "Polar Verity Sense", endereco = "A0:9E:1A:4B:22:7C", serie = "C8D20047",
                firmware = "2.1.9", rssiDbm = -62, segundosSemLeitura = 1, quedas = 2,
            ),
        )
        for (lado in 0..2) {
            salvarTela("21-card-lado-$lado", 808, 374, 2f) {
                br.com.slimfit.pulse.tv.ui.CardAluna(
                    card, br.com.slimfit.pulse.dominio.Zona.Z4, androidx.compose.ui.Modifier.fillMaxSize(),
                    lado = lado, aoTocar = {}, aoTrocarPulseira = {}, aoTirarDaAula = {},
                )
            }
        }
    }
    salvarTela("06-inicio") { TelaInicio({}, {}, "SlimFit Pulse 0.8.0") }
    val agora = 100_000L
    val pulseiras = listOf(
        DispositivoDetectado(IdSensor.Ble("C4:8A:1F:00:00:01"), "COOSPO HW9 000001", -58, 132, 80, conectado = true, ultimoSinalMs = agora),
        DispositivoDetectado(IdSensor.Ble("C4:8A:1F:00:00:02"), "HW9 000002", -84, null, null, conectado = false, ultimoSinalMs = agora),
    )
    salvarTela("07-teste-sinal") {
        TelaTesteSinal(
            EstadoReceptor.Ativo(1), pulseiras, pulseiras[0].sensor, PerfilTeste(), {}, {}, {}, {}, {}, agora,
            numeroDe = { if (it == pulseiras[0].sensor) 47 else null }, aoVincular = {}, aoDesvincular = {},
        )
    }
    salvarTela("08-teste-sinal-sem-permissao", 2400, 1080, 2.5f) {
        TelaTesteSinal(
            EstadoReceptor.Indisponivel("Falta a permissão de Bluetooth (Dispositivos próximos)."),
            emptyList(), null, PerfilTeste(), {}, {}, {}, {}, {}, agora,
        )
    }

    salvarTela("15-aula-real-sem-internet") {
        TelaAulaAoVivo(
            rodar(12 * 60, iniciar = true, participantes = 6), "SlimFit · 07:00", {}, {}, {},
            aoAdicionar = {}, rotuloFim = "Próxima aula",
            aviso = "Sem internet · 864 batimentos guardados na TV (envio automático)", dicaSemAluna = "adicione a aluna",
        )
    }
    // Fase 3: telas com o banco (dados fictícios).
    salvarTela("09-configuracao-login") {
        TelaConfiguracao(ConfiguracaoUi(versao = "SlimFit Pulse 0.8.0"), { _, _ -> }, {}, {}, {}, {}, null)
    }
    salvarTela("10-configuracao-receptor") {
        TelaConfiguracao(
            ConfiguracaoUi(
                conectadaComo = "tv.sala@exemplo.com · TV da sala",
                receptores = listOf(OpcaoReceptor("r1", "TV box da sala", "Sala principal")),
                receptorAtual = "r1", versao = "SlimFit Pulse 0.8.0",
            ),
            { _, _ -> }, {}, {}, {}, {}, {},
        )
    }
    val nomes = listOf("Ana Paula", "Beatriz Lima", "Carla Souza", "Daniela Rocha", "Elaine Costa", "Fernanda Alves")
    val preAula = PreAulaUi(
        titulo = "SlimFit · 07:00",
        situacao = "Começa às 07:00 · 50 min · vinculação aberta",
        zonaAlvo = Zona.Z3,
        alunas = nomes.mapIndexed { i, n -> AlunaPreAula(40 + i, n, null, comSinal = i % 3 != 2, semId = i == 5) },
        vagas = 9,
        pulseirasLivres = listOf(46, 48, 49, 51, 52),
        semAluna = listOf(47),
        podeIniciar = true, podeAdicionar = true,
        rodape = "TV box da sala · online · SlimFit Pulse 0.8.0",
    )
    salvarTela("11-pre-aula") { TelaPreAula(preAula.copy(data = "Segunda, 21 de dezembro"), {}, {}, {}) }
    salvarTela("12-pre-aula-vazia") {
        TelaPreAula(PreAulaUi(situacao = "Nenhuma aula agendada para esta sala agora.", rodape = "TV box da sala · online", podeAvulsa = true), {}, {}, {})
    }
    salvarTela("22-aula-avulsa") {
        br.com.slimfit.pulse.tv.ui.TelaAulaAvulsa(
            listOf(
                br.com.slimfit.pulse.tv.ui.OpcaoTipoAula("1", "SlimFit", br.com.slimfit.pulse.dominio.Zona.Z4),
                br.com.slimfit.pulse.tv.ui.OpcaoTipoAula("2", "Funcional", br.com.slimfit.pulse.dominio.Zona.Z3),
                br.com.slimfit.pulse.tv.ui.OpcaoTipoAula("3", "Evento especial", br.com.slimfit.pulse.dominio.Zona.Z5),
            ),
            null, false, { _, _ -> }, {},
        )
    }
    salvarTela("23-resultado-aula") {
        val nomesR = listOf("Juliana Prado", "Beatriz Lima", "Carla Souza", "Daniela Rocha", "Elaine Costa")
        br.com.slimfit.pulse.tv.ui.TelaResultadoAula(
            "SlimFit · 16:15", "5 alunas · 52 min · zona-alvo Z4", br.com.slimfit.pulse.dominio.Zona.Z4,
            nomesR.mapIndexed { i, n ->
                br.com.slimfit.pulse.tv.ui.LinhaResultadoUi(if (i == 2) 2 else i + 1, n, null, 40 + i, 98 - i * 9 + if (i == 2) 9 else 0, 420 - i * 30, 22 - i * 2, 48 - i)
            },
            null, {}, {},
        )
    }
    val muitas = listOf("Ana", "Beatriz", "Bruna", "Camila", "Carla", "Daniela", "Elisa", "Fernanda", "Gabriela", "Helena", "Isabela", "Juliana", "Larissa", "Marina", "Natália", "Patrícia", "Renata", "Sofia", "Tatiana", "Vanessa")
        .flatMapIndexed { i, n -> listOf("Alves", "Corrêa", "Martins", "Souza").mapIndexed { k, s -> "$n ${if ((i + k) % 3 == 0) "Maria " else ""}$s" } }
        .map { OpcaoAluna(it, it, null) }
    salvarTela("13-escolher-aluna") { TelaEscolherAluna(muitas, null, {}, {}) }
    salvarTela("13b-escolher-aluna-busca") { TelaEscolherAluna(muitas, null, {}, {}, buscaInicial = "MAR") }
    salvarTela("13c-escolher-aluna-poucas") { TelaEscolherAluna(muitas.take(3), null, {}, {}) }
    salvarTela("14-escolher-pulseira") {
        TelaEscolherPulseira(
            "Pulseira para Gabriela",
            "A pulseira ligada mais perto da TV aparece primeiro. Coloque a pulseira na aluna e escolha o número.",
            listOf(
                OpcaoPulseira("47", 47, ligada = true, semId = false),
                OpcaoPulseira("49", 49, ligada = true, semId = false),
                OpcaoPulseira("46", 46, ligada = false, semId = false),
                OpcaoPulseira("48", 48, ligada = false, semId = true),
                OpcaoPulseira("51", 51, ligada = false, semId = false),
            ),
            null, {}, {},
        )
    }

    // Mockup: aula da vez no centro, aulas do dia nas laterais.
    val feitas = listOf(
        AulaDoDia("04:00", "SlimFit", 0, 9, "horário passou", passada = true, feita = false, id = "n"),
        AulaDoDia("05:00", "SlimFit", 5, 9, "52 min", passada = true, id = "f"),
        AulaDoDia("06:00", "Funcional", 7, 9, "48 min", passada = true),
    )
    val proximas = listOf(
        AulaDoDia("08:00", "SlimFit", 2, 9, "abre às 07:45", passada = false, zona = Zona.Z4),
        AulaDoDia("09:00", "Funcional", 0, 9, "abre às 08:45", passada = false, zona = Zona.Z3),
        AulaDoDia("18:00", "SlimFit", 0, 9, "abre às 17:45", passada = false, zona = Zona.Z4),
    )
    val nove = (nomes + listOf("Gabriela Dias", "Helena Martins", "Isabela Nunes"))
    salvarTela("16-mockup-dia-aberta") {
        TelaPreAula(
            preAula.copy(
                data = "Segunda, 21 de dezembro", anteriores = feitas, proximas = proximas,
                titulo = "SlimFit · 07:00", zonaAlvo = Zona.Z4,
                alunas = nove.take(7).mapIndexed { i, n -> AlunaPreAula(40 + i, n, null, comSinal = i != 3, semId = false) },
                pulseirasLivres = listOf(47, 48, 49, 51, 52), semAluna = listOf(50),
                situacao = "Começa às 07:00 · 50 min · vinculação aberta",
            ),
            {}, {}, {},
        )
    }
    salvarTela("17-mockup-dia-fechada") {
        TelaPreAula(
            preAula.copy(
                data = "Segunda, 21 de dezembro", anteriores = feitas.take(1), proximas = proximas,
                titulo = "SlimFit · 07:00", zonaAlvo = Zona.Z4, alunas = emptyList(),
                pulseirasLivres = (41..52).toList(), semAluna = emptyList(), podeIniciar = false,
                situacao = "Começa às 07:00 · vinculação abre às 06:45",
            ),
            {}, {}, {},
        )
    }
    salvarTela("18-aluna-trocar-ou-tirar") {
        TelaOpcoesAluna(AlunaPreAula(45, "Juliana Dias", null, comSinal = false, semId = true), null, false, {}, {}, {})
    }
    salvarTela("19-dia-com-aula-para-retomar") {
        TelaPreAula(
            preAula.copy(
                data = "Segunda, 21 de dezembro",
                anteriores = listOf(feitas[0], feitas[1].copy(hora = "06:30", detalhe = "41 min", reabrivel = true, id = "x")),
                proximas = proximas, titulo = "SlimFit · 07:30", zonaAlvo = Zona.Z4, alunas = emptyList(),
                pulseirasLivres = (41..52).toList(), semAluna = emptyList(), podeIniciar = false,
                situacao = "Começa às 07:30 · vinculação abre às 07:15",
            ),
            {}, {}, {}, aoTocarAulaDia = {},
        )
    }
    salvarTela("20-retomar-ou-recomecar") {
        TelaReabrirAula("Funcional · 06:30", null, false, {}, {}, {})
    }

    // D48: confirmação com o foco em Continuar e as grades que crescem com poucas opções.
    salvar("27-confirmar-finalizar", rodar(61 * 60, iniciar = true).copy(perguntarFinalizar = true))
    salvarTela("28-pre-aula-3-alunas") {
        TelaPreAula(preAula.copy(alunas = preAula.alunas.take(2) + preAula.alunas.last().copy(nome = "Maximiliana Prado"), semAluna = (46..52).toList()), {}, {}, {})
    }
    salvarTela("29-pre-aula-12-alunas") {
        TelaPreAula(preAula.copy(alunas = (nove + listOf("Maximiliana Prado", "Júlia Reis", "Karina Lopes")).mapIndexed { i, n -> AlunaPreAula(40 + i, n, null, i % 3 != 2, i == 5) }, vagas = 12), {}, {}, {})
    }
    salvarTela("30-escolher-pulseira-12") {
        TelaEscolherPulseira("Pulseira para Gabriela", "Coloque a pulseira na aluna e escolha o número.", (40..51).map { OpcaoPulseira("$it", it, ligada = it < 43, semId = it == 48) }, null, {}, {})
    }
}
