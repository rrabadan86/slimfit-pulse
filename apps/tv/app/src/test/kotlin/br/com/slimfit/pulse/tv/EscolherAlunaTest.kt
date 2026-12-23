package br.com.slimfit.pulse.tv

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.test.platform.app.InstrumentationRegistry
import br.com.slimfit.pulse.tv.ui.OpcaoAluna
import br.com.slimfit.pulse.tv.ui.OpcaoPulseira
import br.com.slimfit.pulse.tv.ui.TelaEscolherAluna
import br.com.slimfit.pulse.tv.ui.TelaEscolherPulseira
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Adicionar aluna só com as setas e o OK do controle remoto (D59). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class EscolherAlunaTest : ControleRemoto() {
    private var escolhida: String? = null

    private fun abrir(nomes: List<String>) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val alunas = mutableStateOf(emptyList<OpcaoAluna>())
        tela = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        tela.setContent { TelaEscolherAluna(alunas.value, null, { escolhida = it.nome }, {}) }
        esperar()
        // Como na TV: a lista chega da internet depois de a tela abrir.
        alunas.value = nomes.map { OpcaoAluna(it, it, null) }
        esperar()
    }

    @Test
    fun `pulseira - o foco ja comeca na primeira`() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        var numero = 0
        tela = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val opcoes = listOf(47, 49).map { OpcaoPulseira("$it", it, ligada = true, semId = false) }
        tela.setContent { TelaEscolherPulseira("Pulseira", "", opcoes, null, { numero = it.numero }, {}) }
        esperar()
        teclar(OK)
        assertEquals(47, numero)
    }

    @Test
    fun `sensor novo - de cima se chega em E de uma aluna`() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        var deAluna = 0
        tela = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val opcoes = (40..52).map { OpcaoPulseira("$it", it, ligada = false, semId = true) }
        tela.setContent { TelaEscolherPulseira("Vincular", "", opcoes, null, {}, {}, aoSerDeAluna = { deAluna++ }) }
        esperar()
        teclar(*IntArray(5) { DIREITA }, CIMA)
        teclar(ESQUERDA, OK)
        assertEquals(1, deAluna)
    }

    @Test
    fun `muitas alunas - digita a letra e vai ate o nome`() {
        abrir(('A'..'T').map { "${it}na Souza" })
        // Começa no A; desce para G e M, que tem a Mna; OK digita.
        teclar(BAIXO, BAIXO, OK)
        teclar(*IntArray(6) { DIREITA }, OK)
        assertEquals("Mna Souza", escolhida)
    }

    @Test
    fun `letra sem ninguem nao muda a busca`() {
        abrir(('A'..'F').flatMap { listOf("${it}na Lima", "${it}va Lima") })
        // G não leva a ninguém: a lista continua inteira.
        teclar(BAIXO, OK, CIMA)
        teclar(*IntArray(6) { DIREITA }, OK)
        assertEquals("Ana Lima", escolhida)
    }

    @Test
    fun `poucas alunas - o foco ja comeca no primeiro nome`() {
        abrir(listOf("Bruna Lima", "Carla Souza"))
        teclar(OK)
        assertEquals("Bruna Lima", escolhida)
    }

    @Test
    fun `digitar com poucas alunas nao tira o foco do teclado`() {
        abrir(listOf("Ana Lima", "Bruna Lima", "Carla Souza"))
        // Vai ao A pela esquerda, anda até o C e digita: só a Carla sobra, e o foco continua no C.
        teclar(*IntArray(6) { ESQUERDA }, DIREITA, DIREITA, OK, OK)
        assertEquals(null, escolhida)
        teclar(*IntArray(4) { DIREITA }, OK)
        assertEquals("Carla Souza", escolhida)
    }
}
