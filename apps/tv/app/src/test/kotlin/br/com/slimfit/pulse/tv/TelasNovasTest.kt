package br.com.slimfit.pulse.tv

import androidx.compose.runtime.mutableStateOf
import br.com.slimfit.pulse.aula.AulaAoVivo
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.receiver.EstadoReceptor
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.simulacao.DemoSimulacao
import br.com.slimfit.pulse.tela.CartaoPulseira
import br.com.slimfit.pulse.tela.CartaoPulseira.Situacao
import br.com.slimfit.pulse.tv.ui.AlunaPreAula
import br.com.slimfit.pulse.tv.ui.AulaDoDia
import br.com.slimfit.pulse.tv.ui.ItemMenu
import br.com.slimfit.pulse.tv.ui.LinhaResultadoUi
import br.com.slimfit.pulse.tv.ui.PreAulaUi
import br.com.slimfit.pulse.tv.ui.TelaAulaAoVivo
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
    private val marcada = mutableStateOf<String?>(null)

    private fun pulseiras(lista: List<CartaoPulseira>) {
        cartoes.value = lista
        mostrar {
            TelaPulseiras(
                EstadoReceptor.Ativo(1), cartoes.value, 0L, null, { feitos += "menu $it" }, {},
                { feitos += "numero ${it.endereco.takeLast(2)}" }, { feitos += "desvincular ${it.endereco.takeLast(2)}" },
                marcada.value, { marcada.value = it },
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
        assertEquals("numero 45", feitos.last())
    }

    @Test
    fun `pulseiras - esquerda no painel volta para o cartao marcado`() {
        pulseiras((40..51).map(::numero))
        teclar(BAIXO, BAIXO, OK, ESQUERDA, DIREITA)
        assertEquals("n:49", marcada.value)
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
    fun `pulseiras - esquerda no primeiro cartao chega ao menu`() {
        pulseiras((40..43).map(::numero))
        teclar(ESQUERDA, CIMA, CIMA, CIMA, OK)
        assertEquals(listOf("menu INICIO"), feitos)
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
        teclar(CIMA, DIREITA, DIREITA, OK, BAIXO, CIMA)
        teclar(*IntArray(4) { DIREITA }, ESQUERDA, ESQUERDA, OK, BAIXO, OK, OK)
        assertEquals(listOf("numero 40"), feitos)
    }

    private fun inicio(podeIniciar: Boolean, alunas: Int = 0, titulo: String? = "SlimFit · 18:15", dia: IntRange = 6..12, atualizacao: String? = null) = mostrar {
        TelaPreAula(
            PreAulaUi(
                titulo = titulo, podeIniciar = podeIniciar, podeAdicionar = titulo != null, podeAvulsa = true, hora = "18:04",
                alunas = (0 until alunas).map { AlunaPreAula(40 + it, "Aluna $it", null, true, false) },
                dia = dia.map { AulaDoDia("%02d:00".format(it), "SlimFit", 3, 9, "50 min", passada = it < 11, id = "$it", daVez = it == 11) },
            ),
            { feitos += "iniciar" }, { feitos += "adicionar" }, { feitos += "menu $it" },
            aoTocarAluna = { feitos += "aluna ${it.numero}" }, aoTocarAulaDia = { feitos += "aula ${it.hora}" },
            atualizacao = atualizacao, aoAtualizar = { feitos += "atualizar" }, aoAulaAvulsa = { feitos += "avulsa" },
        )
    }

    @Test
    fun `inicio - comeca em Iniciar aula`() {
        inicio(podeIniciar = true, alunas = 6)
        teclar(OK)
        teclar(ESQUERDA, OK)
        assertEquals(listOf("iniciar", "adicionar"), feitos)
    }

    @Test
    fun `inicio - sem aula para iniciar comeca no menu`() {
        inicio(podeIniciar = false)
        teclar(BAIXO, OK)
        assertEquals(listOf("menu PULSEIRAS"), feitos)
    }

    // Relato do Rodrigo no Chromecast: fora do horário da aula, a seta para cima caía no menu.
    @Test
    fun `inicio - sem alunas, o controle chega em Aula avulsa`() {
        inicio(podeIniciar = false, dia = 9..12)
        teclar(DIREITA, OK, CIMA, OK, BAIXO, OK)
        assertEquals(listOf("adicionar", "avulsa", "adicionar"), feitos)
        teclar(BAIXO, CIMA, CIMA, OK)
        assertEquals("avulsa", feitos.last())
        teclar(ESQUERDA, OK, BAIXO, OK)
        assertEquals("menu PULSEIRAS", feitos.last())
    }

    @Test
    fun `inicio - com alunas, sobe pelos cards ate Aula avulsa`() {
        for (iniciar in listOf(false, true)) for (n in listOf(1, 9)) {
            feitos.clear()
            inicio(podeIniciar = iniciar, alunas = n)
            if (!iniciar) teclar(DIREITA)
            // O primeiro card é o mais longe do botão.
            teclar(CIMA, *IntArray(4) { ESQUERDA })
            teclar(DIREITA, *IntArray(6) { CIMA })
            teclar(OK)
            assertEquals("$n alunas, iniciar=$iniciar", listOf("avulsa"), feitos)
        }
    }

    @Test
    fun `inicio - sem aula nenhuma e com atualizacao, chega nos dois botoes`() {
        inicio(podeIniciar = false, titulo = null, atualizacao = "0.13.0")
        teclar(DIREITA, OK, ESQUERDA, OK, BAIXO, OK, CIMA, OK)
        assertEquals(listOf("avulsa", "atualizar", "aula", "avulsa"), feitos.map { it.substringBefore(' ') })
    }

    @Test
    fun `inicio - a faixa do dia rola ate a primeira aula`() {
        inicio(podeIniciar = true)
        teclar(BAIXO)
        teclar(*IntArray(5) { ESQUERDA }, OK)
        assertEquals(1, feitos.size)
        assertEquals("aula", feitos[0].substringBefore(' '))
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
    fun `espelho - no inicio so o menu, sem Pulseiras`() {
        mostrar {
            TelaPreAula(PreAulaUi(titulo = "SlimFit · 18:15", espelho = true), { feitos += "iniciar" }, { feitos += "adicionar" }, { feitos += "menu $it" })
        }
        teclar(DIREITA, OK, ESQUERDA, BAIXO, OK)
        assertEquals(listOf("menu CONFIGURACOES"), feitos)
    }

    @Test
    fun `aula avulsa - escolhe a duracao e cria so com o controle`() {
        val tipos = listOf(Zona.Z4, Zona.Z3).map { br.com.slimfit.pulse.tv.ui.OpcaoTipoAula(it.name, "SlimFit", it) }
        mostrar { br.com.slimfit.pulse.tv.ui.TelaAulaAvulsa(tipos, null, false, { t, m -> feitos += "$t $m" }, { feitos += "voltar" }) }
        teclar(DIREITA, OK, BAIXO, OK, BAIXO, OK)
        assertEquals(1, feitos.size)
        assertEquals("Z3", feitos[0].substringBefore(' '))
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
}
