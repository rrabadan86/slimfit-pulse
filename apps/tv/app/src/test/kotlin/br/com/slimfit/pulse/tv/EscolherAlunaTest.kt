package br.com.slimfit.pulse.tv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.platform.app.InstrumentationRegistry
import br.com.slimfit.pulse.receiver.DispositivoDetectado
import br.com.slimfit.pulse.receiver.EstadoReceptor
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.tv.ui.OpcaoAluna
import br.com.slimfit.pulse.tv.ui.OpcaoPulseira
import br.com.slimfit.pulse.tv.ui.TelaEscolherAluna
import br.com.slimfit.pulse.tv.ui.TelaEscolherPulseira
import br.com.slimfit.pulse.tv.ui.PerfilTeste
import br.com.slimfit.pulse.tv.ui.TelaTesteSinal
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Adicionar aluna só com as setas e o OK do controle remoto (D59). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class EscolherAlunaTest {
    private var escolhida: String? = null
    private lateinit var tela: ComponentActivity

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
    fun `desvincular pulseira - o primeiro OK so pergunta`() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val sensor = IdSensor.Ble("C4:8A:1F:00:00:01")
        val lista = listOf(DispositivoDetectado(sensor, "HW9", -58, 132, 80, conectado = true, ultimoSinalMs = 0))
        val desfeitos = mutableListOf<IdSensor>()
        tela = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        tela.setContent {
            TelaTesteSinal(
                EstadoReceptor.Ativo(1), lista, sensor, PerfilTeste(), {}, {}, {}, {}, {}, 0L,
                numeroDe = { 47 }, aoVincular = {}, aoDesvincular = { desfeitos += it },
            )
        }
        esperar()
        tela.window.decorView.requestFocus()
        esperar()
        // Pulseira → idade → sexo → trocar número → desvincular.
        teclar(BAIXO, BAIXO, BAIXO, BAIXO, OK)
        assertEquals(emptyList<IdSensor>(), desfeitos)
        teclar(OK)
        assertEquals(listOf<IdSensor>(sensor), desfeitos)
    }

    /** Entrega as mudanças de estado ao Compose e deixa montar, medir e desenhar. */
    private fun esperar() = repeat(3) {
        Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        // O Android simulado não mede nem desenha sozinho depois da primeira vez.
        tela.window.decorView.run {
            forceLayout()
            measure(MeasureSpec.makeMeasureSpec(1280, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(720, MeasureSpec.EXACTLY))
            layout(0, 0, 1280, 720)
            draw(Canvas(quadro))
        }
    }

    /** Como a janela do Android: a tela trata a tecla; seta que ninguém tratou move o foco. */
    private fun teclar(vararg teclas: Int) = teclas.forEach {
        val tratou = tela.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, it))
        tela.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, it))
        val direcao = DIRECOES[it]
        if (!tratou && direcao != null) {
            val raiz = tela.window.decorView as ViewGroup
            val atual = raiz.findFocus()
            val proxima = atual?.focusSearch(direcao)
            val area = Rect().also { r -> atual?.getFocusedRect(r); if (atual != null && proxima != null) { raiz.offsetDescendantRectToMyCoords(atual, r); raiz.offsetRectIntoDescendantCoords(proxima, r) } }
            proxima?.requestFocus(direcao, area)
        }
        esperar()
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

    private val quadro = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)

    private companion object {
        const val BAIXO = KeyEvent.KEYCODE_DPAD_DOWN
        const val CIMA = KeyEvent.KEYCODE_DPAD_UP
        const val ESQUERDA = KeyEvent.KEYCODE_DPAD_LEFT
        const val DIREITA = KeyEvent.KEYCODE_DPAD_RIGHT
        const val OK = KeyEvent.KEYCODE_DPAD_CENTER
        val DIRECOES = mapOf(BAIXO to View.FOCUS_DOWN, CIMA to View.FOCUS_UP, ESQUERDA to View.FOCUS_LEFT, DIREITA to View.FOCUS_RIGHT)
    }
}
