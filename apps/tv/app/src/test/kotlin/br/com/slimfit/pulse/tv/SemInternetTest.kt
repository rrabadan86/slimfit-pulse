package br.com.slimfit.pulse.tv

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import br.com.slimfit.pulse.aula.FaseAula
import br.com.slimfit.pulse.nuvem.ClienteSupabase
import br.com.slimfit.pulse.nuvem.CopiaTv
import br.com.slimfit.pulse.nuvem.FilaOffline
import br.com.slimfit.pulse.nuvem.Operacao
import br.com.slimfit.pulse.nuvem.Sessao
import br.com.slimfit.pulse.tv.nuvem.ConfigTv
import br.com.slimfit.pulse.tv.nuvem.FilaEmArquivo
import br.com.slimfit.pulse.tv.nuvem.SessaoAndroid
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** A TV liga sem internet, com a cópia de ontem à noite: vincula, dá a aula, é desligada no meio e retoma (D72). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SemInternetTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val agora = System.currentTimeMillis()
    private val proxy = listOf("http.proxyHost", "https.proxyHost", "http.proxyPort", "https.proxyPort").associateWith { System.getProperty(it) }

    @Before fun semRede() {
        // Nada sai do teste: todo pedido bate numa porta fechada.
        proxy.keys.forEach { System.setProperty(it, if (it.endsWith("Host")) "127.0.0.1" else "9") }
    }

    @After fun redeDeVolta() = proxy.forEach { (k, v) -> if (v == null) System.clearProperty(k) else System.setProperty(k, v) }

    private fun esperar(oQue: String, pronto: () -> Boolean) {
        repeat(600) {
            if (pronto()) return
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            Thread.sleep(10)
        }
        throw AssertionError("não aconteceu: $oQue")
    }

    private fun preparar(copiaEmMs: Long = agora - 3_600_000, inicioMs: Long = agora + 5 * 60_000) {
        SessaoAndroid(app).gravar(Sessao("t", "r", agora + 86_400_000, "uid", "tv@exemplo.test"))
        ConfigTv(app).apply { receptorId = "rec"; salaId = "s1"; receptorNome = "TV" }
        CopiaTv(FilaEmArquivo(app, "copia.json")).substituir("s1", ClienteSupabase.JSON_LEITOR.parseToJsonElement(
            """{"aulas":[{"id":"a1","sala_id":"s1","status":"agendada","inicio_previsto":"${java.time.Instant.ofEpochMilli(inicioMs)}","duracao_min":50,"vagas":9,
               "tipo":{"nome":"SlimFit","zona_alvo":4,"pontos_por_zona":{"4":3}},"participantes":[]}],
               "alunas":[{"id":"u1","nome":"Ana Teste","liberada":true}],
               "pulseiras":[{"id":"p43","numero":43,"modelo":"HW9","ble_id":"AA:00:00:00:00:43","status":"ativa"},{"id":"p44","numero":44,"modelo":"HW9","ble_id":"AA:00:00:00:00:44","status":"ativa"}],
               "tipos":[{"id":"t1","nome":"SlimFit","zona_alvo":4,"pontos_por_zona":{"4":3}}]}""",
        ).jsonObject, copiaEmMs)
    }

    @Test fun `liga sem internet, vincula, inicia, religa e retoma`() {
        assumeTrue(BuildConfig.SUPABASE_URL.isNotBlank())
        preparar()
        val vm = AppViewModel(app)
        esperar("aula da vez da cópia, já sabendo que está sem internet") { vm.preAula.value.let { it.podeIniciar && !it.online } }
        assertTrue(vm.preAula.value.podeAdicionar)

        vm.abrirAdicionarAluna()
        esperar("lista de alunas") { vm.alunas.value.isNotEmpty() }
        val ana = vm.alunas.value.single()
        vm.escolherAluna(ana)
        vm.escolherPulseira(ana, vm.opcoesPulseira(ana.id).first { it.numero == 43 })
        esperar("Ana na aula") { vm.preAula.value.alunas.singleOrNull()?.numero == 43 }

        vm.iniciarAula()
        esperar("ao vivo") { (vm.tela.value as? Tela.AulaReal)?.sessao?.estado?.value?.fase == FaseAula.AO_VIVO }

        // Faltou luz: outro ViewModel, os mesmos arquivos, ainda sem internet.
        val outra = AppViewModel(app)
        esperar("aula retomada") { (outra.tela.value as? Tela.AulaReal)?.sessao?.estado?.value?.fase == FaseAula.AO_VIVO }
        assertEquals("Ana Teste", (outra.tela.value as Tela.AulaReal).sessao.estado.value.cards.single().nome)
        outra.finalizarAula()
        esperar("fim na fila") { FilaOffline(FilaEmArquivo(app)).temFinalizar("a1") }

        val ops = mutableListOf<Operacao>()
        runBlocking { FilaOffline(FilaEmArquivo(app)).enviar { ops += it } }
        assertEquals(listOf("Vincular", "Iniciar", "Finalizar"), ops.filter { it !is Operacao.Leituras }.map { it::class.simpleName })
        val id = (ops.first() as Operacao.Vincular).participacaoId
        assertEquals(id, (ops.last() as Operacao.Finalizar).resultados.single().participacaoId)
    }

    @Test fun `avulsa sem internet`() {
        assumeTrue(BuildConfig.SUPABASE_URL.isNotBlank())
        preparar(inicioMs = agora - 2 * 3_600_000) // a de hoje já passou
        val vm = AppViewModel(app)
        esperar("botão de avulsa") { vm.preAula.value.let { it.podeAvulsa && !it.online } }
        vm.abrirAulaAvulsa()
        esperar("tipos") { vm.tiposAvulsa.value?.isNotEmpty() == true }
        vm.criarAulaAvulsa("t1", 50)
        esperar("avulsa na tela") { vm.preAula.value.podeIniciar && vm.tela.value == Tela.PreAula }
        assertTrue(vm.preAula.value.titulo!!.contains("avulsa"))
        assertTrue(FilaOffline(FilaEmArquivo(app)).temMudancas)
    }

    @Test fun `relogio errado nao deixa iniciar e diz o que fazer`() {
        assumeTrue(BuildConfig.SUPABASE_URL.isNotBlank())
        preparar(copiaEmMs = agora + 30L * 86_400_000)
        val vm = AppViewModel(app)
        esperar("aviso do relógio") { vm.preAula.value.alerta?.contains("relógio") == true }
        assertTrue(!vm.preAula.value.podeIniciar && !vm.preAula.value.podeAvulsa)
    }
}
