package br.com.slimfit.pulse.preview

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import br.com.slimfit.pulse.aula.AulaAoVivo
import br.com.slimfit.pulse.aula.EstadoAula
import br.com.slimfit.pulse.aula.resumoFim
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.nuvem.AcompanhaEspelho
import br.com.slimfit.pulse.nuvem.EspelhoJson
import br.com.slimfit.pulse.nuvem.PulseiraNuvem
import br.com.slimfit.pulse.nuvem.QuadroEspelho
import br.com.slimfit.pulse.nuvem.RetratoEspelho
import br.com.slimfit.pulse.receiver.DispositivoDetectado
import br.com.slimfit.pulse.receiver.EstadoReceptor
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.receiver.ResultadoAnuncio
import br.com.slimfit.pulse.receiver.TesteAnuncio
import br.com.slimfit.pulse.simulacao.DemoSimulacao
import br.com.slimfit.pulse.simulacao.SimuladorBatimentos
import br.com.slimfit.pulse.tela.PainelPulseiras
import br.com.slimfit.pulse.tela.UsoPulseira
import br.com.slimfit.pulse.tv.ui.*
import java.io.File
import org.jetbrains.skia.EncodedImageFormat

/**
 * Gera PNGs da tela sem abrir janela, avançando o simulador em tempo acelerado.
 * Uso: ./gradlew :preview:capturar  →  PNGs em preview/build/capturas
 */
fun main(args: Array<String>) {
    val pasta = File(args.firstOrNull() ?: "capturas").apply { mkdirs() }
    val so = args.getOrNull(1).orEmpty().split(',').filter { it.isNotBlank() }
    val prontas = mutableMapOf<Pair<Int, Int>, AulaAoVivo>()

    fun rodar(segundos: Int, iniciar: Boolean = true, n: Int = 9): EstadoAula {
        val aula = prontas.getOrPut(segundos to n) {
            AulaAoVivo(DemoSimulacao.tipoSlimFit, DemoSimulacao.participantes.take(n), DemoSimulacao.numeroPorSensor).also { a ->
                val sim = SimuladorBatimentos(DemoSimulacao.pulseiras, semente = 42, inicioMs = 0)
                if (iniciar) a.iniciar(0)
                for (t in 1..segundos) sim.passo(1000, t * 1000L).forEach(a::registrar)
            }
        }
        return aula.estado(segundos * 1000L)
    }

    /** [quadroMs] null = tudo parado no estado final; senão, o quadro da animação naquele instante. */
    fun tela(nome: String, largura: Int = 1280, altura: Int = 720, densidade: Float = 1f, quadroMs: Long? = null, conteudo: @Composable () -> Unit) {
        if (so.isNotEmpty() && so.none { it in nome }) return
        val cena = ImageComposeScene(largura, altura, Density(densidade)) {
            CompositionLocalProvider(LocalFontes provides Archivo, LocalAnimar provides (quadroMs != null)) { conteudo() }
        }
        // Alguns quadros antes: textos que se ajustam à largura só desenham depois de medir.
        for (i in 0L..6L) cena.render(i * 1_000)
        var t = 0L
        while (t < (quadroMs ?: 0)) { cena.render(t * 1_000_000 + 10_000); t += 40 }
        val imagem = cena.render((quadroMs ?: 0) * 1_000_000 + 20_000)
        File(pasta, "$nome.png").writeBytes(imagem.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        cena.close()
    }

    fun aoVivo(nome: String, estado: EstadoAula, largura: Int = 1280, altura: Int = 720, densidade: Float = 1f, quadroMs: Long? = null, aviso: String? = null, titulo: String = "SlimFit · 07:00") =
        tela(nome, largura, altura, densidade, quadroMs) { TelaAulaAoVivo(estado, titulo, {}, {}, {}, aoAdicionar = {}, aviso = aviso) }

    // ---------------------------------------------------------------- o dia
    val nove = listOf("Ana Paula Reis", "Beatriz Lima", "Carla Souza", "Daniela Rocha", "Elaine Costa", "Fernanda Alves", "Gabriela Dias", "Helena Martins", "Isabela Nunes")
    fun aula(h: String, alunas: Int, quando: String, tipo: String = "SlimFit") = AulaDoDia(
        h, tipo, alunas, 9, if (quando == "feita") "52 min" else if (quando == "depois") "abre às 7h45" else if (quando == "vez") "abre às 6h45" else "", passada = quando == "feita" || quando == "nao", id = h,
        feita = quando == "feita", daVez = quando == "agora" || quando == "vez", agora = quando == "agora",
    )
    val dia = listOf(aula("05:00", 0, "nao"), aula("06:00", 5, "feita"), aula("07:00", 7, "vez"), aula("08:00", 9, "depois"), aula("09:00", 8, "depois"), aula("16:15", 2, "depois", "Funcional"), aula("17:15", 0, "depois"))
    val turma = nove.take(6).mapIndexed { i, n -> AlunaPreAula(listOf(41, 42, 43, 44, 45, 48)[i], n, null, comSinal = i != 1, semId = false, usuarioId = "$i", bpm = 80 + i * 4, semSinalHaMin = 2) }
    val fechada = PreAulaUi(
        nome = "SlimFit", horaDaAula = "7h", chamada = "SlimFit das 7h abre em 13 min", linha = "SlimFit hoje às", grande = "7h", zonaAlvo = Zona.Z4, desafioMin = 20,
        alunas = turma.take(3), pulseirasLivres = (46..52).toList(), podeAdicionar = true, podeAvulsa = true, data = "Segunda-feira, 21 de dezembro", hora = "6:32", dia = dia,
    )
    val aberta = fechada.copy(linha = "SlimFit das 7h começa em", grande = "8:40", alunas = turma, aberta = true, podeIniciar = true, podeAvulsa = false, pulseirasLivres = listOf(46, 47, 49, 50, 51, 52))
    fun pre(nome: String, ui: PreAulaUi, quadroMs: Long? = null, atualizacao: String? = null, verDia: Boolean? = null) = tela(nome, quadroMs = quadroMs) {
        TelaPreAula(ui, {}, {}, {}, {}, {}, {}, atualizacao, {}, {}, {}, verDia, {})
    }
    pre("01-dia", fechada)
    pre("01b-dia-atualizacao-sem-internet", fechada.copy(online = false, aEnviar = 864, alerta = "Sem internet: pode adicionar alunas e dar a aula normalmente. Tudo é enviado quando a conexão voltar.", dia = dia.map { if (it.feita && it.passada) it.copy(reabrivel = true) else it }), atualizacao = "0.15.0")
    pre("01c-dia-sem-aulas", PreAulaUi(chamada = "Nenhuma aula agendada para esta sala agora", podeAvulsa = true, hora = "21:07", data = "Domingo, 20 de dezembro"))
    pre("01d-dia-espelho", fechada.copy(espelho = true, podeAvulsa = false))
    pre("02-chegada", aberta)
    pre("02b-chegada-pulseira-ligou", aberta.copy(ligadas = listOf(PulseiraLigada(46, 76))), quadroMs = 1_500)
    pre("02c-chegada-sensor-dela", aberta.copy(alunas = turma.take(5), ligadas = listOf(PulseiraLigada(104, 88, OpcaoAluna("9", "Fernanda Alves", null)))))
    pre("02d-chegada-12", aberta.copy(vagas = 12, alunas = (nove + listOf("Maximiliana Prado", "Ana Clara Reis", "Karina Lopes")).mapIndexed { i, n -> AlunaPreAula(40 + i, n, null, i % 4 != 2, i == 5, "$i") }))
    pre("02h-chegada-13-pulseiras", aberta.copy(alunas = turma.drop(2).take(1).map { it.copy(numero = 43, comSinal = false, semId = true) }, pulseirasLivres = (40..52).toList() - 43, livresSemId = (40..49).toSet(), grande = "É hora!"))
    pre("02i-chegada-13-turma", aberta.copy(alunas = turma, pulseirasLivres = (40..52).toList() - turma.map { it.numero }.toSet(), livresSemId = setOf(46, 47)))
    pre("02e-chegada-fechada", fechada.copy(alerta = "Sem internet: a aula funciona normalmente e os dados são enviados depois.", online = false), verDia = false)
    pre("02f-chegada-espelho", aberta.copy(espelho = true, podeIniciar = false, podeAdicionar = false, alunas = turma.map { it.copy(comSinal = null) }, grande = "É hora!"))
    pre("02g-chegada-em-andamento", aberta.copy(linha = "SlimFit das 7h em andamento há", grande = "12 min", rotuloIniciar = "Voltar à aula"))

    // ----------------------------------------------------------- vinculação
    val costumam = nove.mapIndexed { i, n -> OpcaoAluna(n, n, null, vezes = 9 - i) }
    tela("03-de-quem-e") { TelaDeQuem(46, 76, costumam, "7h", null, {}, {}, {}) }
    tela("03b-de-quem-e-erro") { TelaDeQuem(46, null, costumam.take(4).map { it.copy(vezes = 0) }, "7h", "A pulseira 46 já está com outra aluna nesta aula.", {}, {}, {}) }
    val muitas = listOf("Ana", "Beatriz", "Bruna", "Camila", "Carla", "Daniela", "Elisa", "Fernanda", "Gabriela", "Helena", "Isabela", "Juliana", "Larissa", "Marina", "Natália", "Patrícia", "Renata", "Sofia", "Tatiana", "Vanessa")
        .flatMapIndexed { i, n -> listOf("Alves", "Corrêa", "Martins", "Souza").mapIndexed { k, s -> "$n ${if ((i + k) % 3 == 0) "Maria " else ""}$s" } }
        .map { OpcaoAluna(it, it, null) }
    tela("04-busca") { TelaEscolherAluna(muitas, null, {}, {}) }
    tela("04b-busca-mar") { TelaEscolherAluna(muitas, null, {}, {}, buscaInicial = "MAR") }
    tela("04c-busca-poucas") { TelaEscolherAluna(muitas.take(3), "Sem internet: não dá para cadastrar o sensor agora.", {}, {}) }
    tela("04d-busca-vazia") { TelaEscolherAluna(emptyList(), null, {}, {}) }
    tela("05-pronta") { TelaPronta("Gabriela Dias", null, 46, "Hoje é a sua 9ª aula no mês") {} }
    tela("05b-pronta-meio", quadroMs = 480) { TelaPronta("Maximiliana Prado", null, 104, "Boa primeira aula!") {} }
    tela("06-ficha") { TelaOpcoesAluna(turma[1], null, false, {}, {}, {}) }
    tela("06b-ficha-ligada") { TelaOpcoesAluna(turma[0], "A aluna já tem batimentos nesta aula; ela fica na aula.", false, {}, {}, {}) }
    tela("06c-ficha-sem-sensor") { TelaOpcoesAluna(turma[2].copy(semId = true, comSinal = false), null, false, {}, {}, {}) }
    tela("07-numero") {
        TelaEscolherPulseira(
            "Pulseira para Gabriela", "Ligue a pulseira perto da TV. A mais próxima vem primeiro.",
            listOf(47 to true, 49 to true, 46 to false, 48 to false, 50 to false, 51 to false, 52 to false).map { (n, l) -> OpcaoPulseira("$n", n, l, semId = n == 48) }, null, {}, {},
        )
    }
    tela("07b-numero-propria") {
        TelaEscolherPulseira("Pulseira para Fernanda", "Ligue a pulseira perto da TV. A mais próxima vem primeiro.", listOf(OpcaoPulseira("104", 104, true, false, propria = true)) + (45..52).map { OpcaoPulseira("$it", it, it < 47, it == 48) }, null, {}, {})
    }
    tela("07c-dar-numero") {
        TelaEscolherPulseira("Qual é o número dela?", "Sensor C4:8A:1F:00:00:5A. Escolha o número da etiqueta. Se o sensor não é do studio, use “É de uma aluna”.", (40..52).map { OpcaoPulseira("$it", it, false, it > 47, if (it > 47) null else "C4:8A:1F:00:00:$it") }, null, {}, {}, aoSerDeAluna = {})
    }

    // -------------------------------------------------------------- ao vivo
    listOf(300L, 1_300L, 2_300L, 3_400L).forEachIndexed { i, t -> aoVivo("10-largada-${i + 1}", rodar(1), quadroMs = t) }
    aoVivo("11-antes-de-iniciar", rodar(40, iniciar = false))
    val oito = rodar(8 * 60 + 14)
    aoVivo("12-ao-vivo-9", oito)
    aoVivo("12b-ao-vivo-9-animado", oito, quadroMs = 1_300)
    aoVivo("12c-ao-vivo-1080p", rodar(19 * 60), 1920, 1080, 1.5f)
    for (n in listOf(1, 2, 3, 4, 5, 6, 7)) aoVivo("13-ao-vivo-$n", rodar(6 * 60, n = n))
    // Limite passado e pulseira sem sinal, com os avisos da faixa.
    val dificil = oito.copy(cards = oito.cards.mapIndexed { i, c ->
        when (i) {
            6 -> c.copy(bpm = 141, pctFcMax = 78.0, zona = Zona.Z3, naZonaAlvo = false, acimaDoLimite = true, frase = "Baixe para 135")
            3 -> c.copy(bpm = null, pctFcMax = null, zona = null, naZonaAlvo = false, sinal = 0, frase = "")
            4 -> c.copy(primeiroNome = "Maximiliana", bpm = 82, pctFcMax = 44.0, zona = null, naZonaAlvo = false, bateriaPct = 12)
            else -> c
        }
    })
    aoVivo("14b-sem-sensor", oito.copy(cards = oito.cards.take(1).map { it.copy(bpm = null, pctFcMax = null, zona = null, naZonaAlvo = false, sinal = 0, frase = "", semSensor = true) }))
    aoVivo("14-limite-e-sem-sinal", dificil, aviso = "Sem internet: 864 batimentos guardados na TV, com envio automático")
    // Quem passa do limite cresce (D90): uma, duas e três ao mesmo tempo, em cada tamanho de turma.
    fun comLimite(e: EstadoAula, vararg quem: Int, perto: Int? = null) = e.copy(cards = e.cards.mapIndexed { i, c ->
        when (i) {
            in quem -> c.copy(bpm = 138 + i, pctFcMax = 79.0, zona = Zona.Z3, naZonaAlvo = false, acimaDoLimite = true, frase = "Baixe para 135")
            perto -> c.copy(bpm = 132, pctFcMax = 76.0, zona = Zona.Z3, naZonaAlvo = false, pertoDoLimite = true, frase = "Perto do limite")
            else -> c.copy(frase = if (c.frase.startsWith("No seu")) "Suba 4%" else c.frase)
        }
    })
    val dez = oito.copy(cards = oito.cards + oito.cards.first().copy(numeroPulseira = 49, primeiroNome = "Maximiliana"))
    for (n in 2..10) {
        val e = if (n == 10) dez else rodar(8 * 60 + 14, n = n)
        aoVivo("14c-limite-$n-uma", comLimite(e, n / 2, perto = 0.takeIf { n > 2 }))
        if (n > 2) aoVivo("14c-limite-$n-duas", comLimite(e, 0, n - 2))
        if (n > 5) aoVivo("14c-limite-$n-tres", comLimite(e, 1, 3, n - 1))
    }
    val doze = dificil.copy(cards = (dificil.cards + dificil.cards.take(3)).mapIndexed { i, c -> c.copy(numeroPulseira = 40 + i, primeiroNome = listOf("Ana P.", "Maximiliana", "Ana C.", "Fernanda")[i % 4]) }, pulseirasSemAluna = listOf(52))
    aoVivo("15-ao-vivo-12", doze, titulo = "Circuito avulsa · 07:00")
    aoVivo("15b-ao-vivo-10", doze.copy(cards = doze.cards.take(10), pulseirasSemAluna = emptyList()))
    aoVivo("16-reta-final", rodar(46 * 60 + 20))
    aoVivo("16b-reta-final-fim", rodar(49 * 60 + 40), quadroMs = 1_200)
    aoVivo("17-todas-no-alvo", oito.copy(todasEmMs = oito.decorridoMs, cards = oito.cards.map { it.copy(acimaDoLimite = false) }))
    aoVivo("18-confirmar-finalizar", rodar(61 * 60).copy(perguntarFinalizar = true))
    run {
        val c = oito.cards.first()
        val card = c.copy(
            nome = "Juliana Prado",
            ficha = c.ficha.copy(idade = 34, modelo = "Polar Verity Sense", endereco = "A0:9E:1A:4B:22:7C", serie = "C8D20047", firmware = "2.1.9", rssiDbm = -62, segundosSemLeitura = 1, quedas = 2),
        )
        for (lado in 0..2) tela("19-card-lado-$lado", 808, 374, 2f) { NaCor(Cores.Texto) { CardAluna(card, Zona.Z4, Modifier.fillMaxSize(), lado = lado, aoTocar = {}, aoTrocarPulseira = {}, aoTirarDaAula = {}) } }
    }

    // ------------------------------------------------------------------ fim
    fun terminar(n: Int): EstadoAula { rodar(50 * 60, n = n); return prontas.getValue(50 * 60 to n).run { finalizar(50 * 60_000L); estado(50 * 60_000L) } }
    val fim = terminar(9)
    fun passos(prefixo: String, e: EstadoAula) = e.resumoFim().roteiro.forEachIndexed { i, p ->
        tela("$prefixo-${i + 1}-${p.toString().substringBefore('(').lowercase()}") { PranchetaTv { ApresentacaoFimAula(e, "SlimFit · 07:00", "Próxima aula", {}, {}, passoFixo = i) } }
    }
    passos("20-fim", fim)
    passos("21-fim-1-aluna", terminar(1))
    passos("22-fim-2-alunas", terminar(2))
    passos("23-fim-12-alunas", fim.copy(cards = (fim.cards + fim.cards.take(3).map { it.copy(numeroPulseira = it.numeroPulseira + 20, pontos = it.pontos * 0.6) })))
    fun resultado(n: Int) = (0 until n).map { i ->
        LinhaResultadoUi(nove[i % 9], null, 40 + i, 98.0 - i * 6, 420.0 - (i * 7 % 5) * 30, Zona.entries.associateWith { z -> if (i == 6) 0 else listOf(5, 9, 14, 18, 4)[z.numero - 1] * 60 + (i * 97 * z.numero) % 300 })
    }
    for (n in listOf(1, 2, 4, 5, 7, 9, 12, 20)) tela("24-resultado-$n") { TelaResultadoAula("SlimFit · 16:15", "${contagemAlunas(n)}, 52 min, alvo na zona 4", resultado(n), null, {}, {}) }

    // -------------------------------------------------------------- espelho
    tela("30-espelho-ao-vivo") {
        val q = EspelhoJson.run { ler(escrever("SlimFit · 07:00", dificil, dificil.cards[1].numeroPulseira to 1))!! }
        TelaAulaAoVivo(q.estado, q.titulo, {}, {}, {}, somenteVer = true, viradoNaPrincipal = q.virado)
    }
    tela("31-espelho-sem-contato") {
        val parado = AcompanhaEspelho().run { recebeu(RetratoEspelho(QuadroEspelho("SlimFit · 07:00", oito), 0), 0); exibir(20_000)!! }
        TelaAulaAoVivo(parado.quadro.estado, parado.quadro.titulo, {}, {}, {}, aviso = parado.aviso, somenteVer = true)
    }

    // --------------------------------------------- pulseiras e configurações
    val agora = 100_000L
    fun mac(n: Int) = "C4:8A:1F:00:00:%02X".format(n)
    fun d(n: Int, bpm: Int?, rssi: Int, bat: Int, semContato: Boolean = false) =
        DispositivoDetectado(IdSensor.Ble(mac(n)), "HW9", rssi, bpm, bat, conectado = true, semContato = semContato, ultimoSinalMs = agora)
    val cadastro = (40..52).map { n -> PulseiraNuvem("$n", n, "HW9", if (n in listOf(48, 49)) null else mac(n), n != 51, 70, if (n == 47) null else 50_000L) }
    val ligadas = listOf(d(40, 121, -52, 80), d(41, 148, -66, 64), d(42, 162, -75, 12), d(43, 96, -88, 55), d(44, null, -60, 90, semContato = true), d(90, 88, -48, 77), d(91, 74, -71, 60))
    val usos = nove.take(6).mapIndexed { i, n -> 40 + i to UsoPulseira(n.substringBefore(' '), 182) }.toMap()
    fun pulseiras(nome: String, escolhida: String?, estado: EstadoReceptor, cadastradas: List<PulseiraNuvem> = cadastro, msg: String? = null, vistas: List<DispositivoDetectado> = ligadas, comBanco: Boolean = true, ouvindo: String? = "Ouvindo 14 aparelhos Bluetooth · busca 1 · Chromecast, Android 14", surdo: Boolean = false, teste: ResultadoAnuncio? = null) = tela(nome) {
        TelaPulseiras(
            estado, PainelPulseiras.montar(cadastradas, vistas, usos, agora), agora, msg, {}, {},
            if (comBanco) ({}) else null, if (comBanco) ({}) else null, escolhida, {}, ouvindo = ouvindo, surdo = surdo, teste = teste, aoTestar = {},
        )
    }
    pulseiras("40-pulseiras", "n:42", EstadoReceptor.Ativo(6))
    pulseiras("40b-pulseiras-nova", "ble:${mac(90)}", EstadoReceptor.Ativo(6), cadastro.take(4), msg = "Pronto: a pulseira 44 está sem sensor. O sensor aparece em Novas.")
    pulseiras("40c-pulseiras-dela", "n:104", EstadoReceptor.Ativo(6), cadastro + PulseiraNuvem("104", 104, "Polar H10", mac(104), true, 88, 50_000L, "u", "Fernanda Alves"), vistas = ligadas + d(104, 132, -58, 88))
    pulseiras("40d-pulseiras-surdo", "n:49", EstadoReceptor.Ativo(0), vistas = emptyList(), ouvindo = "Nenhum Bluetooth por perto · busca 2 · falhas ao conectar: 3 (código 133) · Chromecast HD, Android 14", surdo = true)
    pulseiras("40g-pulseiras-nao-conecta", "n:44", EstadoReceptor.Ativo(6), vistas = ligadas.map { if (it.sensor == IdSensor.Ble(mac(44))) it.copy(conectado = false, semContato = false, falhas = 2, codigoFalha = 133) else it }, ouvindo = "Ouvindo 16 aparelhos Bluetooth · melhor pulseira -59 dBm · busca 1 · falhas ao conectar: 2 (código 133) · Intelbras IZY Play, Android 11")
    val livre46 = ligadas + d(46, 84, -61, 53)
    pulseiras("40h-pulseiras-livre", "n:46", EstadoReceptor.Ativo(6), vistas = livre46)
    val anuncio = TesteAnuncio(mac(46), 0, 89).apply { repeat(12) { receber(byteArrayOf(2, 1, 6, 3, 3, 0x0D, 0x18, 9, -1, 72, 19, 1, 0, 88, 53, 7, 12, 9, 48, 57, 53, 45, 48, 48, 49, 50, 51, 52, 53), null) } }.resultado()
    pulseiras("40i-pulseiras-teste", "n:46", EstadoReceptor.Ativo(6), vistas = livre46, teste = anuncio)
    pulseiras("40j-pulseiras-teste-espera", "n:46", EstadoReceptor.Ativo(6), vistas = livre46, teste = TesteAnuncio(mac(46), 0, null).resultado())
    pulseiras("40k-pulseiras-anuncio", "n:46", EstadoReceptor.Ativo(12), vistas = (40..52).filter { it != 51 }.map { d(it, if (it > 48) null else 76 + it * 7 % 40, -60, 59, semContato = it > 48).copy(semConexao = true) }, ouvindo = "Ouvindo 16 aparelhos Bluetooth · melhor pulseira -59 dBm · busca 1 · 12 lidas sem conectar · Box R Lite 4K, Android 14")
    pulseiras("40e-pulseiras-sem-bluetooth", "n:48", EstadoReceptor.Indisponivel("O Bluetooth está desligado."), vistas = emptyList())
    pulseiras("40f-pulseiras-vazia", null, EstadoReceptor.Procurando, emptyList(), vistas = emptyList())
    tela("41-avulsa") { TelaAulaAvulsa(listOf(OpcaoTipoAula("1", "SlimFit", Zona.Z4), OpcaoTipoAula("2", "Funcional", Zona.Z3), OpcaoTipoAula("3", "Evento especial", Zona.Z5)), null, false, { _, _ -> }, {}) }
    tela("41b-avulsa-5-tipos") { TelaAulaAvulsa(listOf("SlimFit", "Funcional", "Evento especial", "Alongamento", "HIIT").mapIndexed { i, n -> OpcaoTipoAula("$i", n, Zona.entries[i]) }, "Sem conexão com o servidor. Confira a internet da TV.", false, { _, _ -> }, {}) }
    tela("42-reabrir") { TelaReabrirAula("Funcional · 06:30", null, false, {}, {}, {}) }
    val versao = "SlimFit Pulse 0.14.0"
    tela("43-configuracao-login") { TelaConfiguracao(ConfiguracaoUi(versao = versao, erro = "E-mail ou senha incorretos."), { _, _ -> }, {}, {}, {}, {}, {}, pronta = false) }
    tela("43b-configuracao") {
        TelaConfiguracao(
            ConfiguracaoUi(conectadaComo = "tv.sala@exemplo.com", receptores = listOf(OpcaoReceptor("r1", "TV box da sala", "Sala principal"), OpcaoReceptor("r2", "TV da recepção", "Sala principal", espelho = true)), receptorAtual = "r1", versao = versao),
            { _, _ -> }, {}, {}, {}, {}, {}, pronta = true, aoProcurarAtualizacao = {},
        )
    }
    val doTeste = ligadas.take(2).map { it.copy(ultimoSinalMs = agora) } + d(92, null, -84, 40).copy(conectado = false)
    tela("44-teste") { TelaTesteSinal(EstadoReceptor.Ativo(2), doTeste, doTeste[0].sensor, PerfilTeste(), {}, {}, {}, {}, {}, agora, numeroDe = { if (it == doTeste[0].sensor) 40 else null }) }
    tela("44b-teste-sem-permissao", 2400, 1080, 1.5f) { TelaTesteSinal(EstadoReceptor.Indisponivel("Falta a permissão de Bluetooth (Dispositivos próximos)."), emptyList(), null, PerfilTeste(), {}, {}, {}, {}, {}, agora) }
}
