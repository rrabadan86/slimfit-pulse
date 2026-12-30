package br.com.slimfit.pulse.tv

import androidx.compose.runtime.mutableStateOf
import br.com.slimfit.pulse.aula.AulaAoVivo
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.receiver.EstadoReceptor
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.receiver.ResultadoAnuncio
import br.com.slimfit.pulse.receiver.TesteAnuncio
import br.com.slimfit.pulse.simulacao.DemoSimulacao
import br.com.slimfit.pulse.tela.CartaoPulseira
import br.com.slimfit.pulse.tela.CartaoPulseira.Situacao
import br.com.slimfit.pulse.tv.ui.AlunaPreAula
import br.com.slimfit.pulse.tv.ui.AulaDoDia
import br.com.slimfit.pulse.tv.ui.ItemMenu
import br.com.slimfit.pulse.tv.ui.LinhaResultadoUi
import br.com.slimfit.pulse.tv.ui.OpcaoAluna
import br.com.slimfit.pulse.tv.ui.PreAulaUi
import br.com.slimfit.pulse.tv.ui.PulseiraLigada
import br.com.slimfit.pulse.tv.ui.TelaAulaAoVivo
import br.com.slimfit.pulse.tv.ui.TelaDeQuem
import br.com.slimfit.pulse.tv.ui.TelaPreAula
import br.com.slimfit.pulse.tv.ui.TelaPulseiras
import br.com.slimfit.pulse.tv.ui.TelaResultadoAula
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Início com menu, Pulseiras e resultado em cards (D63), só com as setas e o OK. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class TelasNovasTest : ControleRemoto() {
    private val feitos = mutableListOf<String>()
    private fun sensor(n: Int) = IdSensor.Ble("C4:8A:1F:00:00:$n")
    private fun numero(n: Int) = CartaoPulseira(n, sensor(n), Situacao.LIGADA, 100, -60, 80, ultimoSinalMs = 0)
    private val nova = CartaoPulseira(null, sensor(99), Situacao.LIGADA, 88, -50, 80, nomeSensor = "HW9", ultimoSinalMs = 0)
    private val cartoes = mutableStateOf(emptyList<CartaoPulseira>())
    private val teste = mutableStateOf<ResultadoAnuncio?>(null)
    private val marcada = mutableStateOf<String?>(null)

    private fun pulseiras(lista: List<CartaoPulseira>) {
        cartoes.value = lista
        mostrar {
            TelaPulseiras(
                EstadoReceptor.Ativo(1), cartoes.value, 0L, null, { feitos += "voltar" }, {},
                { feitos += "numero ${it.endereco.takeLast(2)}" }, { feitos += "desvincular ${it.endereco.takeLast(2)}" },
                marcada.value, { marcada.value = it }, teste = teste.value,
                aoTestar = { s -> feitos += "testar ${s?.endereco?.takeLast(2)}"; teste.value = s?.let { TesteAnuncio(it.endereco, 0, 90).resultado() } },
            )
        }
    }

    @Test
    fun `pulseiras - OK no cartao vai para os botoes e desvincular pergunta antes`() {
        pulseiras((40..47).map(::numero))
        teclar(DIREITA, OK, OK)
        assertEquals(listOf("numero 41"), feitos)
        teclar(BAIXO, OK)
        assertEquals("o primeiro OK só pergunta", 1, feitos.size)
        teclar(OK)
        assertEquals(listOf("numero 41", "desvincular 41"), feitos)
        // Depois de desvincular, o foco volta para o mesmo cartão.
        teclar(BAIXO, OK, OK)
        assertEquals("numero 46", feitos.last())
    }

    @Test
    fun `pulseiras - testar sem conectar e voltar so com o controle`() {
        pulseiras((40..47).map(::numero))
        teclar(DIREITA, OK, BAIXO, BAIXO, OK)
        assertEquals(listOf("testar 41"), feitos)
        teclar(OK, OK)
        assertEquals(listOf("testar 41", "testar null"), feitos)
        teclar(OK, OK)
        assertEquals("numero 41", feitos.last())
    }

    @Test
    fun `pulseiras - esquerda no painel volta para o cartao marcado`() {
        pulseiras((40..51).map(::numero))
        teclar(BAIXO, BAIXO, OK, ESQUERDA, DIREITA)
        assertEquals("n:51", marcada.value)
    }

    @Test
    fun `pulseiras - OK na nova ja pede o numero`() {
        pulseiras(listOf(numero(40), nova))
        teclar(DIREITA, OK)
        assertEquals(listOf("numero 99"), feitos)
    }

    @Test
    fun `pulseiras - se a marcada some, o controle nao fica perdido`() {
        pulseiras(listOf(numero(40), nova))
        teclar(DIREITA)
        cartoes.value = listOf(numero(40))
        esperar()
        assertNotNull(tela.window.decorView.findFocus())
        teclar(BAIXO, OK, OK)
        assertEquals(listOf("numero 40"), feitos)
    }

    @Test
    fun `pulseiras - o Voltar fica no fim dos filtros`() {
        pulseiras((40..43).map(::numero))
        teclar(CIMA, *IntArray(4) { DIREITA }, OK)
        assertEquals(listOf("voltar"), feitos)
    }

    @Test
    fun `pulseiras - filtrar e descer cai no primeiro cartao do filtro`() {
        pulseiras((40..51).map(::numero) + nova)
        teclar(CIMA, DIREITA, DIREITA, OK, BAIXO, OK)
        assertEquals(listOf("numero 99"), feitos)
    }

    @Test
    fun `pulseiras - filtro sem nenhuma nao prende o controle`() {
        pulseiras((40..51).map(::numero))
        teclar(CIMA, DIREITA, DIREITA, OK, BAIXO)
        teclar(*IntArray(4) { ESQUERDA }, OK, BAIXO, OK, OK)
        assertEquals(listOf("numero 40"), feitos)
    }

    // ---------------------------------------------------------------- o dia

    private val ui = mutableStateOf(PreAulaUi())

    private fun aulas(horas: IntRange, vez: Int) = horas.map { AulaDoDia("%02d:00".format(it), "SlimFit", 3, 9, "50 min", passada = it < vez, id = "$it", daVez = it == vez) }

    private fun inicio(atualizacao: String? = null, verDia: Boolean? = null) = mostrar {
        TelaPreAula(
            ui.value, { feitos += "iniciar" }, { feitos += "adicionar" }, { feitos += "menu $it" },
            aoTocarAluna = { feitos += "aluna ${it.numero}" }, aoTocarLigada = { feitos += "ligada ${it.numero}" }, aoTocarLivre = { feitos += "livre $it" },
            atualizacao = atualizacao, aoAtualizar = { feitos += "atualizar" }, aoTocarAulaDia = { feitos += "aula ${it.hora}" }, aoAulaAvulsa = { feitos += "avulsa" },
            verDia = verDia, aoVerDia = { feitos += if (it) "ver o dia" else "ver a chegada" },
        )
    }

    private fun dia(horas: IntRange = 6..12, vez: Int = 11, atualizacao: String? = null) {
        ui.value = PreAulaUi(nome = "SlimFit", horaDaAula = "${vez}h", podeAdicionar = true, podeAvulsa = true, hora = "10:20", dia = aulas(horas, vez))
        inicio(atualizacao)
    }

    @Test
    fun `dia - comeca na aula da vez, e OK abre a chegada`() {
        dia()
        teclar(OK)
        assertEquals(listOf("ver a chegada"), feitos)
    }

    // Relato do Rodrigo no Chromecast: a seta para cima não chegava em Aula avulsa.
    @Test
    fun `dia - de qualquer aula, uma seta para cima chega em Aula avulsa`() {
        for (vez in listOf(6, 9, 12)) for (passos in listOf(0, 1, 3)) for (lado in listOf(ESQUERDA, DIREITA)) {
            feitos.clear()
            dia(vez = vez)
            teclar(*IntArray(passos) { lado }, CIMA, OK)
            assertEquals("vez=$vez, $passos passos", listOf("avulsa"), feitos)
        }
    }

    @Test
    fun `dia - as pilulas do topo e a volta para a fila`() {
        dia()
        teclar(CIMA, DIREITA, OK, DIREITA, OK, BAIXO, OK)
        assertEquals(listOf("menu PULSEIRAS", "menu CONFIGURACOES", "ver a chegada"), feitos)
    }

    @Test
    fun `dia - com versao nova, o botao de atualizar vem primeiro`() {
        dia(atualizacao = "0.15.0")
        teclar(CIMA, OK, DIREITA, OK)
        assertEquals(listOf("atualizar", "avulsa"), feitos)
    }

    @Test
    fun `dia - a fila rola ate a primeira aula, e o topo continua a uma seta`() {
        dia(horas = 5..18, vez = 17)
        teclar(*IntArray(12) { ESQUERDA }, OK)
        assertEquals(listOf("aula 05:00"), feitos)
        // Com a aula da vez fora da tela, descer do topo ainda cai na fila.
        teclar(CIMA, OK, BAIXO, OK)
        assertEquals("avulsa", feitos[1])
        assertEquals("aula", feitos[2].substringBefore(' '))
    }

    @Test
    fun `dia - sem aula nenhuma, os botoes do topo funcionam`() {
        ui.value = PreAulaUi(podeAvulsa = true, hora = "10:20")
        inicio()
        teclar(OK, BAIXO, DIREITA, OK)
        assertEquals(listOf("avulsa", "menu PULSEIRAS"), feitos)
    }

    @Test
    fun `espelho - no dia, so Configuracoes`() {
        ui.value = PreAulaUi(nome = "SlimFit", espelho = true)
        inicio()
        teclar(OK, ESQUERDA, DIREITA, BAIXO, OK)
        assertEquals(listOf("menu CONFIGURACOES", "menu CONFIGURACOES"), feitos)
    }

    // -------------------------------------------------------------- a chegada

    private fun turma(n: Int) = (0 until n).map { AlunaPreAula(40 + it, "Aluna $it", null, true, false, usuarioId = "$it") }

    private fun chegada(alunas: Int, ligadas: List<PulseiraLigada> = emptyList(), podeIniciar: Boolean = alunas > 0) {
        ui.value = PreAulaUi(
            nome = "SlimFit", horaDaAula = "7h", linha = "SlimFit das 7h começa em", grande = "8:40", zonaAlvo = Zona.Z4, desafioMin = 20, aberta = true,
            podeIniciar = podeIniciar, podeAdicionar = true, alunas = turma(alunas), pulseirasLivres = (40 + alunas..52).toList(), ligadas = ligadas, dia = aulas(6..12, 7),
        )
        inicio()
    }

    @Test
    fun `chegada - comeca em Iniciar aula e os tres botoes estao em linha`() {
        chegada(alunas = 6)
        teclar(OK, DIREITA, OK, DIREITA, OK)
        assertEquals(listOf("iniciar", "adicionar", "ver o dia"), feitos)
    }

    @Test
    fun `chegada - dos botoes aos lugares e de volta`() {
        chegada(alunas = 4)
        teclar(CIMA, OK, DIREITA, OK, BAIXO, OK, ESQUERDA, ESQUERDA, OK)
        assertEquals(listOf("aluna 40", "aluna 41", "livre 46", "iniciar"), feitos)
    }

    @Test
    fun `chegada - com mais pulseiras que vagas, o controle chega em todas`() {
        chegada(alunas = 0)
        teclar(CIMA, OK)
        for (linha in 0..2) { repeat(4) { teclar(DIREITA, OK) }; teclar(BAIXO, OK, *IntArray(4) { ESQUERDA }, DIREITA, ESQUERDA) ; teclar(CIMA, *IntArray(linha + 1) { BAIXO }, OK) }
        assertEquals((40..52).toSet(), feitos.filter { it.startsWith("livre") }.map { it.substringAfter(' ').toInt() }.toSet())
    }

    @Test
    fun `chegada - a pulseira que liga chama o foco, e depois ele volta para Iniciar`() {
        chegada(alunas = 2)
        ui.value = ui.value.copy(ligadas = listOf(PulseiraLigada(45, 82, null)))
        esperar()
        teclar(OK)
        ui.value = ui.value.copy(ligadas = emptyList())
        esperar()
        teclar(OK)
        assertEquals(listOf("ligada 45", "iniciar"), feitos)
    }

    @Test
    fun `chegada - quem esta em outro botao nao perde o foco quando uma pulseira liga`() {
        chegada(alunas = 2)
        teclar(DIREITA)
        ui.value = ui.value.copy(ligadas = listOf(PulseiraLigada(45, 82, null)))
        esperar()
        teclar(OK, CIMA, OK)
        assertEquals(listOf("adicionar", "ligada 45"), feitos)
    }

    @Test
    fun `chegada - o sensor dela entra com um OK, mesmo com a turma vazia`() {
        chegada(alunas = 0)
        ui.value = ui.value.copy(ligadas = listOf(PulseiraLigada(104, 90, OpcaoAluna("a", "Fernanda Alves", null))))
        esperar()
        teclar(OK)
        assertEquals(listOf("ligada 104"), feitos)
    }

    @Test
    fun `espelho - na chegada nenhuma tecla mexe na turma`() {
        chegada(alunas = 3)
        ui.value = ui.value.copy(espelho = true, podeIniciar = false, podeAdicionar = false, ligadas = listOf(PulseiraLigada(45, 82, null)))
        inicio()
        teclar(CIMA, OK, DIREITA, OK, BAIXO, OK)
        assertEquals(emptyList<String>(), feitos.filter { it != "ver o dia" })
    }

    // -------------------------------------------------------------- de quem é

    @Test
    fun `de quem e - o foco comeca em quem costuma vir`() {
        val alunas = mutableStateOf<List<OpcaoAluna>?>(null)
        mostrar { TelaDeQuem(45, 82, alunas.value, "7h", null, { feitos += it.nome }, { feitos += "buscar" }, { feitos += "voltar" }) }
        // Como na TV: a lista chega depois de a tela abrir.
        alunas.value = listOf("Ana Lima", "Bruna Lima", "Carla Souza").mapIndexed { i, n -> OpcaoAluna("$i", n, null, 3 - i) }
        esperar()
        teclar(OK)
        assertEquals(listOf("Ana Lima"), feitos)
    }

    @Test
    fun `resultado - comeca em Voltar e troca para calorias sem sair`() {
        mostrar {
            TelaResultadoAula(
                "SlimFit", "", listOf(LinhaResultadoUi("Ana Lima", null, 40, 10.0, 200.0, mapOf(Zona.Z4 to 600))), null, null, { feitos += "voltar" },
            )
        }
        teclar(ESQUERDA, OK)
        assertEquals(emptyList<String>(), feitos)
        teclar(DIREITA, OK)
        assertEquals(listOf("voltar"), feitos)
    }

    @Test
    fun `aula avulsa - escolhe a duracao e cria so com o controle`() {
        val tipos = listOf(Zona.Z4, Zona.Z3).map { br.com.slimfit.pulse.tv.ui.OpcaoTipoAula(it.name, "SlimFit", it) }
        mostrar { br.com.slimfit.pulse.tv.ui.TelaAulaAvulsa(tipos, null, false, { t, m -> feitos += "$t $m" }, { feitos += "voltar" }) }
        teclar(DIREITA, OK, BAIXO, OK, BAIXO, OK)
        assertEquals(listOf("Z3 50"), feitos)
        // De qualquer duração, descer leva a Criar.
        teclar(CIMA, DIREITA, DIREITA, DIREITA, OK, BAIXO, OK)
        assertEquals("Z3 60", feitos.last())
    }

    // Sem cards: o coração deles pulsa sem parar, e o Android simulado espera toda animação terminar.
    private fun aulaSemCards(somenteVer: Boolean) {
        val aula = AulaAoVivo(DemoSimulacao.tipoSlimFit, emptyList(), emptyMap()).apply { iniciar(0) }
        mostrar {
            TelaAulaAoVivo(aula.estado(60_000), "SlimFit · 18:15", {}, { feitos += "finalizar" }, {}, aoAdicionar = { feitos += "adicionar" }, somenteVer = somenteVer)
        }
        teclar(OK, DIREITA, OK, ESQUERDA, OK)
    }

    @Test
    fun `espelho - na aula nenhuma tecla faz nada`() {
        aulaSemCards(somenteVer = true)
        assertEquals(emptyList<String>(), feitos)
    }

    @Test
    fun `principal - as mesmas teclas chegam aos botoes`() {
        aulaSemCards(somenteVer = false)
        assertEquals(listOf("finalizar", "adicionar"), feitos)
    }

    // ------------------------------------------- por cima dos cards da aula

    /** Aula com nove alunas, em que todo card recebe o controle. */
    private fun aulaComCards(minutos: Long = 1): AulaAoVivo {
        val aula = AulaAoVivo(DemoSimulacao.tipoSlimFit, DemoSimulacao.participantes, emptyMap()).apply { iniciar(0) }
        val estado = mutableStateOf(aula.estado(minutos * 60_000))
        mostrar {
            TelaAulaAoVivo(
                estado.value, "SlimFit · 18:15", {}, { feitos += "finalizar"; aula.finalizar(minutos * 60_000); estado.value = aula.estado(minutos * 60_000) }, { feitos += "proxima" },
                aoAdicionar = { feitos += "adicionar" }, aoVirar = { if (it != null) feitos += "virou" }, aoTrocarPulseira = { feitos += "trocar" }, aoTirarDaAula = { feitos += "tirar" },
            )
        }
        return aula
    }

    // Relato do Rodrigo no Chromecast: com a pergunta aberta, as setas andavam pelos cards de trás.
    @Test
    fun `finalizar - as setas ficam na pergunta e chegam nos dois botoes`() {
        aulaComCards()
        teclar(OK) // abre a pergunta, marcada em Continuar
        teclar(BAIXO, CIMA, ESQUERDA, CIMA, BAIXO, DIREITA, DIREITA, BAIXO, CIMA, OK)
        assertEquals(listOf("finalizar"), feitos)
    }

    @Test
    fun `finalizar - continuar fecha a pergunta e o controle volta para a aula`() {
        aulaComCards()
        teclar(OK, DIREITA, ESQUERDA, OK)
        assertEquals(emptyList<String>(), feitos)
        teclar(ESQUERDA, OK)
        assertEquals(listOf("adicionar"), feitos)
    }

    @Test
    fun `finalizar - a pergunta aberta a partir de um card virado tambem prende as setas`() {
        aulaComCards()
        teclar(BAIXO, OK) // vira um card
        assertEquals(listOf("virou"), feitos)
        teclar(*IntArray(4) { CIMA }, *IntArray(3) { DIREITA }, OK)
        teclar(BAIXO, BAIXO, DIREITA, OK)
        assertEquals(listOf("virou", "finalizar"), feitos)
    }

    @Test
    fun `fim da aula - as setas nao caem nos cards escondidos`() {
        aulaComCards()
        teclar(OK, DIREITA, OK)
        teclar(BAIXO, ESQUERDA, BAIXO, DIREITA, CIMA, OK) // só existe Pular
        teclar(ESQUERDA, CIMA, OK)
        assertEquals("finalizar", feitos.first())
        assertEquals(emptyList<String>(), feitos.filter { it in listOf("virou", "adicionar", "trocar", "tirar") })
    }

    // ----------------------------------------- quem passa do limite cresce (D90)

    private fun aulaComLimite(vararg quem: Int, somenteVer: Boolean = false): androidx.compose.runtime.MutableState<Set<Int>> {
        val base = AulaAoVivo(DemoSimulacao.tipoSlimFit, DemoSimulacao.participantes, emptyMap()).apply { iniciar(0) }.estado(60_000)
        val grandes = mutableStateOf(quem.toSet())
        mostrar {
            val e = base.copy(cards = base.cards.mapIndexed { i, c -> if (i in grandes.value) c.copy(bpm = 141, pctFcMax = 80.0, acimaDoLimite = true, frase = "Baixe para 13$i") else c })
            TelaAulaAoVivo(e, "SlimFit · 18:15", {}, { feitos += "finalizar" }, {}, aoAdicionar = { feitos += "adicionar" }, somenteVer = somenteVer, aoVirar = { if (it != null) feitos += "${it.first}/${it.second}" })
        }
        return grandes
    }

    @Test
    fun `limite - com cards de tamanhos diferentes o controle ainda chega em todos e volta ao topo`() {
        val grandes = aulaComLimite()
        for (g in listOf(emptySet(), setOf(6), setOf(4), setOf(0, 8), setOf(1, 4, 7))) {
            grandes.value = g
            esperar()
            feitos.clear()
            // Passeia sempre pelo mesmo caminho sorteado. Dois OK viram o card, ou abrem e fecham a pergunta do topo.
            val sorteio = kotlin.random.Random(7)
            val visitados = mutableSetOf<Int>()
            var passos = 0
            while (visitados.size < 9 && passos++ < 150) {
                teclar(listOf(CIMA, BAIXO, BAIXO, ESQUERDA, DIREITA).random(sorteio), OK, OK)
                feitos.filter { '/' in it }.mapTo(visitados) { it.substringBefore('/').toInt() }
            }
            assertEquals("grandes $g", (40..48).toSet(), visitados)
            teclar(*IntArray(6) { CIMA }, *IntArray(3) { DIREITA }, OK, ESQUERDA, OK)
            assertEquals("a pergunta abre e Continuar fecha", emptyList<String>(), feitos.filter { it == "finalizar" })
        }
    }

    @Test
    fun `limite - crescer nao tira o controle do card em que ele estava`() {
        val grandes = aulaComLimite()
        teclar(BAIXO, OK, OK, OK)
        val onde = feitos.last().substringBefore('/')
        feitos.clear()
        grandes.value = setOf(6)
        esperar()
        teclar(OK)
        assertEquals(listOf("$onde/1"), feitos)
        grandes.value = emptySet()
        esperar()
        teclar(OK)
        assertEquals(listOf("$onde/1", "$onde/2"), feitos)
    }
}
