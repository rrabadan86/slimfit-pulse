package br.com.slimfit.pulse.tv

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import br.com.slimfit.pulse.aula.FaseAula
import br.com.slimfit.pulse.nuvem.*
import br.com.slimfit.pulse.tv.nuvem.*
import br.com.slimfit.pulse.tv.ui.*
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

/** Casos da segunda rodada de testes (D82): trocas pelo celular, relógio errado, fim recusado e aula que ficou para trás. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SegundaRodadaTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val agora = System.currentTimeMillis()
    private val chaves = listOf("http.proxyHost", "https.proxyHost", "http.proxyPort", "https.proxyPort")
    private val velhas = chaves.associateWith { System.getProperty(it) }
    private var srv: ServerSocket? = null
    /** A hora que o servidor diz ter. */
    @Volatile private var hora: Long? = null
    @Volatile private var resposta: (String) -> Pair<Int, String> = { 503 to "upstream" }

    @Before fun semRede() { chaves.forEach { System.setProperty(it, if (it.endsWith("Host")) "127.0.0.1" else "9") } }
    @After fun volta() { srv?.close(); velhas.forEach { (k, v) -> if (v == null) System.clearProperty(k) else System.setProperty(k, v) } }

    private fun passar(ms: Long) { repeat((ms / 100).toInt()) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); Thread.sleep(8) } }
    private fun esperar(o: String, p: () -> Boolean) { repeat(600) { if (p()) return; passar(100) }; throw AssertionError("não aconteceu: $o") }

    private val ini = agora - 600_000
    private fun p(id: String, u: String, nome: String, n: Int) = """{"participacao_id":"$id","usuario_id":"$u","nome":"$nome","pulseira_id":"p$n","pulseira_numero":$n,"ble_id":"AA:00:00:00:00:$n"}"""
    private fun aula(parts: String, status: String = "em_andamento", iniMs: Long = ini, id: String = "a1") =
        """{"id":"$id","sala_id":"s1","status":"$status","inicio_previsto":"${Instant.ofEpochMilli(iniMs)}","duracao_min":50,"iniciada_em":${if (status == "em_andamento") "\"${Instant.ofEpochMilli(iniMs)}\"" else "null"},"vagas":9,"tipo":{"nome":"SlimFit","zona_alvo":4,"pontos_por_zona":{"4":3}},"participantes":[$parts]}"""
    private fun copia(aulas: String) = """{"aulas":[$aulas],"alunas":[{"id":"u1","nome":"Ana Teste","liberada":true},{"id":"u2","nome":"Bia Teste","liberada":true},{"id":"u3","nome":"Carla Teste","liberada":true}],
            "pulseiras":[${(43..47).joinToString(",") { """{"id":"p$it","numero":$it,"modelo":"HW9","ble_id":"AA:00:00:00:00:$it","status":"ativa"}""" }}],
            "tipos":[{"id":"t1","nome":"SlimFit","zona_alvo":4,"pontos_por_zona":{"4":3}}]}"""
    private fun pulseiras() = "[" + (43..47).joinToString(",") { """{"id":"p$it","numero":$it,"modelo":"HW9","ble_id":"AA:00:00:00:00:$it","status":"ativa"}""" } + "]"

    private fun preparar(aulas: String, em: Long = agora - 60_000) {
        SessaoAndroid(app).gravar(Sessao("t", "r", agora + 86_400_000, "uid", "tv@exemplo.test"))
        ConfigTv(app).apply { receptorId = "rec"; salaId = "s1"; receptorNome = "TV" }
        CopiaTv(FilaEmArquivo(app, "copia.json")).substituir("s1", ClienteSupabase.JSON_LEITOR.parseToJsonElement(copia(aulas)).jsonObject, em)
    }
    private fun totais(vararg t: Pair<String, Int>) = FilaEmArquivo(app, "totais_aula.json").gravar(
        """{"aula":"a1","ms":${agora - 5_000},"alunas":{${t.joinToString(",") { """"${it.first}":{"cal":300,"pts":${it.second},"alvo":1500,"ativos":1700,"zonas":{},"hist":[]}""" }}}}""")

    private fun ligarServidorFalso(vm: AppViewModel) {
        val s = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")); srv = s
        Thread { while (!s.isClosed) runCatching { s.accept().use { k ->
            val i = k.getInputStream(); val cab = StringBuilder()
            while (!cab.endsWith("\r\n\r\n")) { val b = i.read(); if (b < 0) break; cab.append(b.toChar()) }
            val n = Regex("(?i)content-length: (\\d+)").find(cab)?.groupValues?.get(1)?.toInt() ?: 0
            repeat(n) { i.read() }
            val (c, b) = resposta(cab.toString().substringAfter(' ').substringBefore(' ')); val y = b.toByteArray()
            k.getOutputStream().apply { write("HTTP/1.1 $c X\r\n${hora?.let { "Date: ${java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(Instant.ofEpochMilli(it).atOffset(java.time.ZoneOffset.UTC))}\r\n" } ?: ""}Content-Length: ${y.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(y); flush() }
        } } }.apply { isDaemon = true }.start()
        val relogio = AppViewModel::class.java.getDeclaredField("relogio").apply { isAccessible = true }.get(vm) as br.com.slimfit.pulse.aula.RelogioAula
        val c = ClienteSupabase("http://127.0.0.1:${s.localPort}", "k", SessaoAndroid(app), aoSaberHora = relogio::acertar)
        for ((n, v) in listOf("cliente" to c, "repo" to RepositorioTv(c))) AppViewModel::class.java.getDeclaredField(n).apply { isAccessible = true }.set(vm, v)
    }
    private fun cards(vm: AppViewModel) = (vm.tela.value as Tela.AulaReal).sessao.estado.value.cards.map { Triple(it.numeroPulseira, it.nome, it.pontos) }
    private fun aoVivo(vm: AppViewModel) = esperar("ao vivo") { (vm.tela.value as? Tela.AulaReal)?.sessao?.estado?.value?.let { it.fase == FaseAula.AO_VIVO && it.cards.any { c -> c.pontos > 0 } } == true }

    /** Servidor com a turma em [turma]. */
    private fun servir(turma: () -> String, fila: Pair<Int, String> = 200 to "{}") { resposta = { x -> when {
        x.contains("aula_da_vez") -> 200 to """[{"aula_id":"a1","estado":"em_andamento"}]"""
        x.contains("rpc/tv_aula") -> 200 to aula(turma())
        x.contains("tv_copia") -> 200 to copia(aula(turma()))
        x.contains("equipe_vincular") -> 200 to "{}"
        x.contains("/pulseiras?") -> 200 to pulseiras()
        x.contains("tv_finalizar") || x.contains("tv_iniciar") -> fila
        x.contains("tv_reabrir") || x.contains("leituras_fc") -> 200 to "{}"
        else -> 503 to "" } } }

    @Test fun `pulseira largada pelo celular e dada a outra antes da sincronia - ninguem some nem troca os pontos`() {
        val ana = p("x1", "u1", "Ana Teste", 43); val bia = p("x2", "u2", "Bia Teste", 44)
        preparar(aula("$ana,$bia")); totais("x1" to 50, "x2" to 90)
        val vm = AppViewModel(app); aoVivo(vm)
        var turma = "$ana,$bia"
        servir({ turma }); ligarServidorFalso(vm); passar(35_000)
        // Bia trocou para a 45 pelo celular; a professora põe a Carla na 46 e passa a 44 para a Ana.
        turma = "$ana,${p("x2", "u2", "Bia Teste", 45)},${p("x3", "u3", "Carla Teste", 46)}"
        vm.escolherPulseira(OpcaoAluna("u3", "Carla Teste", null), OpcaoPulseira("p46", 46, true, false)); passar(1_500)
        assertTrue("a TV oferece a 44 para a Ana", vm.opcoesPulseira("u1").any { it.numero == 44 })
        turma = "${p("x1", "u1", "Ana Teste", 44)},${p("x2", "u2", "Bia Teste", 45)},${p("x3", "u3", "Carla Teste", 46)}"
        vm.escolherPulseira(OpcaoAluna("u1", "Ana Teste", null), OpcaoPulseira("p44", 44, true, false)); passar(45_000)
        assertEquals(listOf(Triple(44, "Ana Teste", 50.0), Triple(45, "Bia Teste", 90.0), Triple(46, "Carla Teste", 0.0)), cards(vm))
    }

    @Test fun `aluna saiu e entrou pelo celular com a TV sem internet - os pontos continuam quando a rede volta`() {
        preparar(aula(p("x1", "u1", "Ana Teste", 43))); totais("x1" to 88)
        val vm = AppViewModel(app); aoVivo(vm)
        servir({ p("x9", "u1", "Ana Teste", 43) }); ligarServidorFalso(vm); passar(45_000)
        assertEquals(listOf(Triple(43, "Ana Teste", 88.0)), cards(vm))
    }

    @Test fun `fim recusado e a professora toca em Retomar`() {
        preparar(aula(p("x1", "u1", "Ana Teste", 43))); totais("x1" to 88)
        val vm = AppViewModel(app); aoVivo(vm)
        servir({ p("x1", "u1", "Ana Teste", 43) }, 400 to """{"code":"23514","message":"horário inválido (confira o relógio da TV)"}""")
        ligarServidorFalso(vm); passar(25_000)
        vm.finalizarAula(); passar(3_000)
        assertTrue("botão oferecido", vm.podeReabrirAulaAberta())
        vm.abrirReabrirAulaAberta(); vm.reabrir(zerar = false); passar(5_000)
        assertEquals(listOf(Triple(43, "Ana Teste", 88.0)), cards(vm))
    }

    @Test fun `com internet e relogio 3 h atrasado a TV nao pode abrir a aula com a hora errada`() {
        val real = agora + 3 * 3_600_000L // a hora certa; a TV acha que é 3 h antes
        val a = aula(p("x1", "u1", "Ana Teste", 43), iniMs = real - 600_000)
        preparar(a, em = real - 300_000)
        val vm = AppViewModel(app)
        resposta = { x -> when { x.contains("aula_da_vez") -> 200 to """[{"aula_id":"a1","estado":"em_andamento"}]"""; x.contains("rpc/tv_aula") -> 200 to a; x.contains("tv_copia") -> 200 to copia(a); else -> 503 to "" } }
        ligarServidorFalso(vm); passar(45_000)
        val e = (vm.tela.value as? Tela.AulaReal)?.sessao?.estado?.value
        assertNull("abriu com decorrido=${e?.decorridoMs?.div(60_000)} min", e)
    }

    @Test fun `gestao encerra, a internet cai, e + Aluna continua na aula da tela`() {
        val a1 = aula(p("x1", "u1", "Ana Teste", 43)); val a2 = aula("", "agendada", agora + 3_000_000, "a2")
        preparar(a1); totais("x1" to 88)
        val vm = AppViewModel(app); aoVivo(vm)
        resposta = { x -> when { x.contains("aula_da_vez") -> 200 to """[{"aula_id":"a2","estado":"fechada"}]"""; x.contains("rpc/tv_aula") -> 200 to a2; x.contains("tv_copia") -> 200 to copia(a2)
            x.contains("/pulseiras?") -> 200 to pulseiras(); else -> 200 to "[]" } }
        ligarServidorFalso(vm); passar(330_000)
        passar(1_000); esperar("cópia nova") { CopiaTv(FilaEmArquivo(app, "copia.json")).atual!!.aulas.any { it.id == "a2" } }
        resposta = { 503 to "" }; passar(30_000)
        vm.abrirAdicionarAluna(); esperar("alunas") { vm.alunas.value.isNotEmpty() }
        vm.escolherPulseira(OpcaoAluna("u3", "Carla Teste", null), OpcaoPulseira("p46", 46, true, false)); passar(2_000)
        val s = AppViewModel::class.java.getDeclaredField("sessao").apply { isAccessible = true }.get(vm) as SessaoAula
        assertEquals(listOf(43, 46), s.estado.value.cards.map { it.numeroPulseira })
    }

    @Test fun `duas aulas seguidas sem internet - cada uma com o seu inicio, fim e alunas`() {
        preparar(aula(p("x1", "u1", "Ana Teste", 43)) + "," + aula(p("y2", "u2", "Bia Teste", 43), "agendada", agora + 300_000, "a2")); totais("x1" to 88)
        val vm = AppViewModel(app); aoVivo(vm); passar(3_000)
        vm.finalizarAula(); passar(500); vm.proximaAula(); passar(500)
        esperar("a2 pronta") { vm.preAula.value.podeIniciar && vm.preAula.value.alunas.singleOrNull()?.nome == "Bia Teste" }
        vm.iniciarAula(); passar(12_000)
        assertEquals(listOf(Triple(43, "Bia Teste", 0.0)), cards(vm))
        // religa no meio da segunda
        val outra = AppViewModel(app); esperar("a2 retomada") { (outra.tela.value as? Tela.AulaReal)?.sessao?.aulaId == "a2" }
        val ops = mutableListOf<Operacao>()
        kotlinx.coroutines.runBlocking { FilaOffline(FilaEmArquivo(app)).enviar { ops += it } }
        val m = ops.filter { it !is Operacao.Leituras }
        assertEquals(listOf("Finalizar", "Iniciar"), m.map { it::class.simpleName })
        assertEquals(88.0, (m[0] as Operacao.Finalizar).resultados.single().pontos, 0.01)
        assertEquals("a2", (m[1] as Operacao.Iniciar).aulaId)
    }

    @Test fun `relogio 3 h atrasado com internet - a TV usa a hora do servidor e retoma a aula certa`() {
        val real = agora + 3 * 3_600_000L
        hora = real
        val a = aula(p("x1", "u1", "Ana Teste", 43), iniMs = real - 600_000)
        preparar(a, em = real - 300_000)
        val vm = AppViewModel(app)
        servir({ p("x1", "u1", "Ana Teste", 43) })
        val turma = resposta
        resposta = { x -> if (x.contains("rpc/tv_aula")) 200 to a else if (x.contains("tv_copia")) 200 to copia(a) else turma(x) }
        ligarServidorFalso(vm); passar(45_000)
        val e = (vm.tela.value as Tela.AulaReal).sessao.estado.value
        assertTrue("decorrido ${e.decorridoMs / 60_000} min", e.decorridoMs / 60_000 in 9..12)
    }

    @Test fun `faltou luz no meio da aula e a TV so voltou horas depois - os totais guardados vao para o banco`() {
        val inicio = agora - 5 * 3_600_000L
        preparar(aula(p("x1", "u1", "Ana Teste", 43), iniMs = inicio) + "," + aula("", "agendada", agora + 300_000, "a2"))
        val parou = inicio + 40 * 60_000
        FilaEmArquivo(app, "totais_aula.json").gravar("""{"aula":"a1","ms":$parou,"alunas":{"x1":{"usuario":"u1","cal":300,"pts":88,"alvo":1500,"ativos":2400,"zonas":{"Z4":1500},"hist":[]}}}""")
        val vm = AppViewModel(app); passar(3_000)
        esperar("a seguinte é a da vez") { vm.preAula.value.podeIniciar }
        val ops = mutableListOf<Operacao>()
        kotlinx.coroutines.runBlocking { FilaOffline(FilaEmArquivo(app)).enviar { ops += it } }
        val fim = ops.single() as Operacao.Finalizar
        assertEquals("a1" to parou, fim.aulaId to fim.quandoMs)
        val r = fim.resultados.single()
        assertEquals(listOf("u1", 88.0, 300.0, 25.0, 40.0), listOf(r.usuarioId, r.pontos, r.calorias, r.minAlvo, r.minAtivos))
        // Religar de novo não manda outra vez.
        FilaEmArquivo(app).gravar("")
        AppViewModel(app); passar(3_000)
        assertEquals(0, FilaOffline(FilaEmArquivo(app)).pendentes)
    }

    @Test fun `saiu e entrou pelo celular com a TV desligada - os totais voltam pela aluna`() {
        preparar(aula(p("x9", "u1", "Ana Teste", 44)))
        FilaEmArquivo(app, "totais_aula.json").gravar("""{"aula":"a1","ms":${agora - 5_000},"alunas":{"x1":{"usuario":"u1","cal":300,"pts":88,"alvo":1500,"ativos":1700,"zonas":{},"hist":[]}}}""")
        val vm = AppViewModel(app); aoVivo(vm)
        assertEquals(listOf(Triple(44, "Ana Teste", 88.0)), cards(vm))
    }
}
