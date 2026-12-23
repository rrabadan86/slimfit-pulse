package br.com.slimfit.pulse.tv

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import br.com.slimfit.pulse.aula.FaseAula
import br.com.slimfit.pulse.nuvem.*
import br.com.slimfit.pulse.tv.nuvem.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.net.*
import java.time.Duration
import java.time.Instant

/** O servidor falha, recusa ou muda no meio da aula, e nada se perde (rodada de testes, D75). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ServidorFalhaTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val agora = System.currentTimeMillis()
    private val chaves = listOf("http.proxyHost", "https.proxyHost", "http.proxyPort", "https.proxyPort")
    private val velhas = chaves.associateWith { System.getProperty(it) }
    private var srv: ServerSocket? = null
    @Volatile private var resposta: (String) -> Pair<Int, String> = { 503 to "upstream" }
    private val vistos = java.util.Collections.synchronizedList(mutableListOf<String>())

    @Before fun semRede() { chaves.forEach { System.setProperty(it, if (it.endsWith("Host")) "127.0.0.1" else "9") } }
    @After fun volta() { srv?.close(); velhas.forEach { (k, v) -> if (v == null) System.clearProperty(k) else System.setProperty(k, v) } }

    private fun passar(ms: Long) { repeat((ms / 100).toInt()) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); Thread.sleep(8) } }
    private fun esperar(o: String, p: () -> Boolean) { repeat(600) { if (p()) return; passar(100) }; throw AssertionError("não aconteceu: $o") }

    private fun aula(status: String, ble: String = "AA:00:00:00:00:43", part: Boolean = true) =
        """{"id":"a1","sala_id":"s1","status":"$status","inicio_previsto":"${Instant.ofEpochMilli(agora - 600_000)}","duracao_min":50,"iniciada_em":${if (status == "em_andamento") "\"${Instant.ofEpochMilli(agora - 600_000)}\"" else "null"},"vagas":9,
        "tipo":{"nome":"SlimFit","zona_alvo":4,"pontos_por_zona":{"4":3}},"participantes":[${if (part) """{"participacao_id":"x1","usuario_id":"u1","nome":"Ana Teste","pulseira_id":"p43","pulseira_numero":43,"ble_id":"$ble"}""" else ""}]}"""

    private fun preparar(status: String) {
        SessaoAndroid(app).gravar(Sessao("t", "r", agora + 86_400_000, "uid", "tv@exemplo.test"))
        ConfigTv(app).apply { receptorId = "rec"; salaId = "s1"; receptorNome = "TV" }
        CopiaTv(FilaEmArquivo(app, "copia.json")).substituir("s1", ClienteSupabase.JSON_LEITOR.parseToJsonElement(
            """{"aulas":[${aula(status)}],"alunas":[{"id":"u1","nome":"Ana Teste","liberada":true},{"id":"u2","nome":"Bia Teste","liberada":true}],
            "pulseiras":[{"id":"p43","numero":43,"modelo":"HW9","ble_id":"AA:00:00:00:00:43","status":"ativa"},{"id":"p44","numero":44,"modelo":"HW9","ble_id":"AA:00:00:00:00:44","status":"ativa"}],
            "tipos":[{"id":"t1","nome":"SlimFit","zona_alvo":4,"pontos_por_zona":{"4":3}}]}""").jsonObject, agora - 60_000)
    }

    /** Troca o servidor do ViewModel por um local; o de produção nunca é alcançado (proxy fechado). */
    private fun ligarServidorFalso(vm: AppViewModel) {
        val s = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")); srv = s
        Thread { while (!s.isClosed) runCatching { s.accept().use { k ->
            val i = k.getInputStream(); val cab = StringBuilder()
            while (!cab.endsWith("\r\n\r\n")) { val b = i.read(); if (b < 0) break; cab.append(b.toChar()) }
            val n = Regex("(?i)content-length: (\\d+)").find(cab)?.groupValues?.get(1)?.toInt() ?: 0
            repeat(n) { i.read() }
            val p = cab.toString().substringAfter(' ').substringBefore(' '); vistos += p
            val (c, b) = resposta(p); val y = b.toByteArray()
            k.getOutputStream().apply { write("HTTP/1.1 $c X\r\nContent-Length: ${y.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(y); flush() }
        } } }.apply { isDaemon = true }.start()
        val c = ClienteSupabase("http://127.0.0.1:${s.localPort}", "k", SessaoAndroid(app))
        for ((n, v) in listOf("cliente" to c, "repo" to RepositorioTv(c))) AppViewModel::class.java.getDeclaredField(n).apply { isAccessible = true }.set(vm, v)
    }

    @Test fun `servidor 503 antes da aula`() {
        preparar("agendada")
        val vm = AppViewModel(app)
        esperar("cópia") { vm.preAula.value.let { it.podeIniciar && !it.online } }
        ligarServidorFalso(vm); passar(45_000)
        val u = vm.preAula.value
        assertTrue("podeIniciar=${u.podeIniciar} situacao='${u.situacao}' online=${u.online} alerta=${u.alerta}", u.podeIniciar)
    }

    @Test fun `servidor 503 no meio da aula`() {
        preparar("em_andamento")
        val vm = AppViewModel(app)
        esperar("retomada") { (vm.tela.value as? Tela.AulaReal)?.sessao?.estado?.value?.fase == FaseAula.AO_VIVO }
        ligarServidorFalso(vm); passar(45_000)
        vm.abrirAdicionarAluna(); passar(500)
        assertEquals("aviso=${vm.avisoAula.value}", Tela.EscolherAluna, vm.tela.value)
    }

    @Test fun `sensor do mesmo numero trocado na gestao no meio da aula`() {
        preparar("em_andamento")
        FilaEmArquivo(app, "totais_aula.json").gravar("""{"aula":"a1","ms":${agora - 5_000},"alunas":{"x1":{"cal":300,"pts":88,"alvo":1500,"ativos":1700,"zonas":{},"hist":[]}}}""")
        val vm = AppViewModel(app)
        esperar("retomada com 88") { (vm.tela.value as? Tela.AulaReal)?.sessao?.estado?.value?.cards?.singleOrNull()?.pontos == 88.0 }
        resposta = { p -> when { p.contains("aula_da_vez") -> 200 to """[{"aula_id":"a1","estado":"em_andamento"}]"""; p.contains("tv_aula") -> 200 to aula("em_andamento", "BB:00:00:00:00:43"); else -> 503 to "" } }
        ligarServidorFalso(vm); passar(45_000)
        assertEquals("pontos", 88.0, (vm.tela.value as Tela.AulaReal).sessao.estado.value.cards.single().pontos, 0.01)
    }

    @Test fun `fim recusado pelo banco traz a aula de volta, com os totais`() {
        preparar("em_andamento")
        FilaEmArquivo(app, "totais_aula.json").gravar("""{"aula":"a1","ms":${agora - 5_000},"alunas":{"x1":{"cal":300,"pts":88,"alvo":1500,"ativos":1700,"zonas":{},"hist":[]}}}""")
        val vm = AppViewModel(app)
        esperar("retomada") { (vm.tela.value as? Tela.AulaReal)?.sessao?.estado?.value?.fase == FaseAula.AO_VIVO }
        resposta = { p -> when { p.contains("aula_da_vez") -> 200 to """[{"aula_id":"a1","estado":"em_andamento"}]"""; p.contains("rpc/tv_aula") -> 200 to aula("em_andamento")
            p.contains("tv_finalizar") -> 400 to """{"code":"23514","message":"horário inválido (confira o relógio da TV)"}"""; else -> 503 to "" } }
        ligarServidorFalso(vm); passar(25_000)
        vm.finalizarAula(); passar(3_000); vm.proximaAula()
        esperar("a aula volta") { (vm.tela.value as? Tela.AulaReal)?.sessao?.estado?.value?.let { it.fase == FaseAula.AO_VIVO && it.cards.singleOrNull()?.pontos == 88.0 } == true }
    }

    @Test fun `aula encerrada pela gestao com a TV ao vivo - a TV segue nela`() {
        preparar("em_andamento")
        val vm = AppViewModel(app)
        esperar("retomada") { (vm.tela.value as? Tela.AulaReal)?.sessao?.estado?.value?.fase == FaseAula.AO_VIVO }
        resposta = { p -> if (p.contains("aula_da_vez")) 200 to "[]" else 503 to "" }
        ligarServidorFalso(vm); passar(45_000)
        vm.abrirAdicionarAluna()
        assertEquals(Tela.EscolherAluna, vm.tela.value)
    }
}
