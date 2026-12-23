package br.com.slimfit.pulse.nuvem

import br.com.slimfit.pulse.dominio.Zona
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FilaOfflineTest {
    private val res = ResultadoAluna("p1", 12.34, 300.0, Zona.entries.associateWith { 1.5 }, 20.0, 30.0)

    @Test fun `sobrevive a TV desligada`() {
        val arq = FilaEmMemoria()
        FilaOffline(arq).apply {
            adicionar(Operacao.Iniciar("a1", 1000))
            adicionar(Operacao.Leituras(listOf(LeituraNuvem("p1", 5000, 120), LeituraNuvem("p2", 5000, 131)), "r1"))
            adicionar(Operacao.Finalizar("a1", 9000, listOf(res)))
        }
        val de = FilaOffline(arq)
        assertEquals(3, de.pendentes)
        assertTrue(de.temFinalizar("a1")) // depois de religar a TV, não reabre a aula
        assertFalse(de.temFinalizar("a2"))
        assertEquals(2, de.leiturasPendentes)
        val enviadas = mutableListOf<Operacao>()
        runTest { assertTrue(de.enviar { enviadas += it }) }
        assertEquals(Operacao.Iniciar("a1", 1000), enviadas[0])
        assertEquals(Operacao.Leituras(listOf(LeituraNuvem("p1", 5000, 120), LeituraNuvem("p2", 5000, 131)), "r1"), enviadas[1])
        val f = enviadas[2] as Operacao.Finalizar
        assertEquals(12.34, f.resultados.single().pontos)
        assertEquals(1.5, f.resultados.single().minPorZona[Zona.Z3])
        assertEquals(0, FilaOffline(arq).pendentes)
        assertFalse(de.temFinalizar("a1"))
    }

    @Test fun `para sem internet e continua depois, na mesma ordem`() = runTest {
        val fila = FilaOffline(FilaEmMemoria())
        fila.adicionar(Operacao.Iniciar("a1", 1))
        fila.adicionar(Operacao.Iniciar("a2", 2))
        var online = false
        val ok = mutableListOf<String>()
        val executar: suspend (Operacao) -> Unit = {
            if (!online) throw SemConexao(java.io.IOException("offline"))
            ok += (it as Operacao.Iniciar).aulaId
        }
        assertFalse(fila.enviar(executar))
        assertEquals(2, fila.pendentes)
        online = true
        assertTrue(fila.enviar(executar))
        assertEquals(listOf("a1", "a2"), ok)
    }

    @Test fun `erro de regra descarta e segue`() = runTest {
        val fila = FilaOffline(FilaEmMemoria())
        fila.adicionar(Operacao.Iniciar("ruim", 1))
        fila.adicionar(Operacao.Iniciar("boa", 2))
        val ok = mutableListOf<String>()
        assertTrue(fila.enviar {
            val id = (it as Operacao.Iniciar).aulaId
            if (id == "ruim") throw ErroSupabase(400, "23514", "horário inválido")
            ok += id
        })
        assertEquals(listOf("boa"), ok)
        assertEquals(null, fila.ultimoErro) // a última deu certo
    }

    @Test fun `erro 500 nao descarta`() = runTest {
        val fila = FilaOffline(FilaEmMemoria())
        fila.adicionar(Operacao.Iniciar("a1", 1))
        assertFalse(fila.enviar { throw ErroSupabase(503, null, "fora") })
        assertEquals(1, fila.pendentes)
    }

    @Test fun `mudancas feitas sem internet sobrevivem e vao na ordem`() = runTest {
        val arq = FilaEmMemoria()
        val ops = listOf(
            Operacao.CriarAvulsa("a1", "s1", "t1", 50, 60_000),
            Operacao.Vincular("p1", "a1", "u1", "pu1", "Ana Teste"),
            Operacao.Desvincular("a1", "u2"),
            Operacao.Finalizar("a1", 9000, listOf(res.copy(sinal = br.com.slimfit.pulse.aula.QualidadeSinal(2700, 300, 60, 4, -81, 12)))),
        )
        FilaOffline(arq).apply { ops.forEach(::adicionar) }
        val fila = FilaOffline(arq)
        assertTrue(fila.temMudancas)
        val enviadas = mutableListOf<Operacao>()
        fila.enviar { enviadas += it }
        assertEquals(ops, enviadas)
        assertFalse(fila.temMudancas)
    }

    @Test fun `recusa de uma aluna nao leva os batimentos das outras`() = runTest {
        val fila = FilaOffline(FilaEmMemoria())
        fila.adicionar(Operacao.Vincular("ruim", "a1", "u1", "pu1", "Bia Teste"))
        fila.adicionar(Operacao.Leituras(listOf(LeituraNuvem("p1", 1000, 120), LeituraNuvem("ruim", 1000, 130), LeituraNuvem("p1", 6000, 121)), "r1"))
        assertTrue(fila.temMudancas)
        val ok = mutableListOf<LeituraNuvem>()
        assertTrue(fila.enviar { op ->
            if (op is Operacao.Vincular) throw ErroSupabase(400, "23514", "termo pendente")
            val l = (op as Operacao.Leituras).leituras
            if (l.any { it.participacaoId == "ruim" }) throw ErroSupabase(409, "23503", "não existe")
            ok += l
        })
        assertEquals(listOf(1000L, 6000L), ok.map { it.tsMs })
        assertEquals("Bia ficou fora da aula: termo pendente", fila.vinculoRecusado)
    }

    // ------------------------------------------------ rodada de testes (D75)

    @Test fun `login da TV recusado nao perde o que estava na fila`() = runTest {
        val srv = okhttp3.mockwebserver.MockWebServer().also { it.start() }
        srv.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest) = okhttp3.mockwebserver.MockResponse().apply {
                when {
                    request.path!!.contains("refresh_token") -> setResponseCode(400).setBody("""{"error_code":"refresh_token_not_found","msg":"Invalid Refresh Token"}""")
                    request.path!!.contains("password") -> setBody("""{"access_token":"t2","refresh_token":"r2","expires_in":3600,"user":{"id":"u"}}""")
                    else -> setBody("{}")
                }
            }
        }
        val c = ClienteSupabase(srv.url("/").toString(), "k", SessaoEmMemoria(Sessao("t", "r", 0, "u", "tv@exemplo.test")))
        val fila = FilaOffline(FilaEmMemoria())
        fila.adicionar(Operacao.Iniciar("a1", 1))
        fila.adicionar(Operacao.Finalizar("a1", 2, emptyList()))
        assertFalse(fila.enviar(RepositorioTv(c)))
        assertEquals(2, fila.pendentes)
        c.entrar("tv@exemplo.test", "nova")
        assertTrue(fila.enviar(RepositorioTv(c)))
        srv.shutdown()
    }

    /** Guarda quantas vezes o arquivo inteiro foi reescrito. */
    private class Contado : ArmazenamentoFila {
        val texto = StringBuilder()
        var inteiras = 0
        override fun ler() = texto.toString()
        override fun gravar(conteudo: String): Boolean { inteiras++; texto.setLength(0); texto.append(conteudo); return true }
        override fun acrescentar(texto: String): Boolean { this.texto.append(texto); return true }
    }

    @Test fun `um dia sem internet sai da fila em lotes, sem reescrever o arquivo a cada envio`() = runTest {
        val arq = Contado()
        val fila = FilaOffline(arq)
        repeat(2_000) { n -> fila.adicionar(Operacao.Leituras((0 until 27).map { LeituraNuvem("p${it % 9}", n * 15_000L + it / 9 * 5_000, 140) }, "r1")) }
        var pedidos = 0
        var leituras = 0
        assertTrue(fila.enviar { pedidos++; leituras += (it as Operacao.Leituras).leituras.size })
        assertEquals(54_000, leituras)
        assertTrue(pedidos <= 112, "pedidos: $pedidos")
        assertTrue(arq.inteiras <= 12, "reescritas: ${arq.inteiras}")
        assertEquals("", arq.texto.toString())
    }

    @Test fun `le a fila da versao anterior e aguenta uma linha pela metade`() = runTest {
        val velha = FilaEmMemoria("""[{"op":"iniciar","aula":"a1","ms":1},{"op":"desvincular","aula":"a1","usuario":"u1"}]""")
        FilaOffline(velha).adicionar(Operacao.Iniciar("a2", 2))
        velha.conteudo += "\n{\"op\":\"inic" // faltou luz aqui
        FilaOffline(velha).adicionar(Operacao.Iniciar("a3", 3))
        val lidas = mutableListOf<Operacao>()
        FilaOffline(velha).enviar { lidas += it }
        assertEquals(listOf(Operacao.Iniciar("a1", 1), Operacao.Desvincular("a1", "u1"), Operacao.Iniciar("a2", 2), Operacao.Iniciar("a3", 3)), lidas)
    }

    @Test fun `parou no meio do envio, religou, e nao manda de novo o que ja foi`() = runTest {
        val arq = FilaEmMemoria()
        val fila = FilaOffline(arq)
        (1..5).forEach { fila.adicionar(Operacao.Iniciar("a$it", it.toLong())) }
        var n = 0
        assertFalse(fila.enviar { if (++n > 2) throw SemConexao(java.io.IOException("caiu")) })
        val lidas = mutableListOf<String>()
        FilaOffline(arq).enviar { lidas += (it as Operacao.Iniciar).aulaId }
        assertEquals(listOf("a3", "a4", "a5"), lidas)
    }

    @Test fun `aula apagada na gestao e criada de novo antes de mandar o resto`() = runTest {
        val fila = FilaOffline(FilaEmMemoria())
        fila.adicionar(Operacao.Vincular("p1", "a1", "u1", "pu1", "Ana Teste"))
        fila.adicionar(Operacao.Iniciar("a1", 1))
        val nova = Operacao.CriarAvulsa("a1", "s1", "t1", 50, 1)
        val ok = mutableListOf<Operacao>()
        var existe = false
        assertTrue(fila.mandar({ nova }) {
            if (it is Operacao.CriarAvulsa) existe = true
            else if (!existe) throw ErroSupabase(500, "P0002", "aula não encontrada")
            ok += it
        })
        assertEquals(listOf(nova, Operacao.Vincular("p1", "a1", "u1", "pu1", "Ana Teste"), Operacao.Iniciar("a1", 1)), ok)
        assertEquals(null, fila.vinculoRecusado)
    }

    @Test fun `aula que nao da para recriar nao trava a fila`() = runTest {
        val fila = FilaOffline(FilaEmMemoria())
        fila.adicionar(Operacao.Finalizar("sumiu", 1, emptyList()))
        fila.adicionar(Operacao.Iniciar("a2", 2))
        val ok = mutableListOf<Operacao>()
        assertTrue(fila.enviar { if ((it as? Operacao.Finalizar) != null) throw ErroSupabase(500, "P0002", "aula não encontrada"); ok += it })
        assertEquals(listOf<Operacao>(Operacao.Iniciar("a2", 2)), ok)
        assertEquals("sumiu", fila.tirarFimRecusado())
        assertEquals(null, fila.tirarFimRecusado())
    }

    /** Memória do aparelho que enche e depois libera espaço. */
    private class Disco : ArmazenamentoFila {
        var t = ""
        var cheio = false
        override fun ler() = t
        override fun gravar(conteudo: String): Boolean { if (!cheio) t = conteudo; return !cheio }
        override fun acrescentar(texto: String): Boolean { if (!cheio) t += texto; return !cheio }
    }

    @Test fun `memoria cheia por um instante nao apaga o fim da aula`() = runTest {
        val d = Disco()
        val f = FilaOffline(d)
        f.adicionar(Operacao.Iniciar("a1", 1))
        d.cheio = true
        f.adicionar(Operacao.Leituras(listOf(LeituraNuvem("p", 1000, 100)), null))
        d.cheio = false
        f.adicionar(Operacao.Finalizar("a1", 2, emptyList()))
        var n = 0
        f.enviar { if (++n > 2) throw SemConexao(java.io.IOException("caiu")) } // foram o início e os batimentos
        assertTrue(FilaOffline(d).temFinalizar("a1"), "religou e o fim sumiu: ${d.t}")
    }

    @Test fun `memoria cheia no envio nao manda de novo nem perde depois de religar`() = runTest {
        val d = Disco()
        val f = FilaOffline(d)
        listOf("a1", "a2", "a3").forEach { f.adicionar(Operacao.Iniciar(it, 1)) }
        d.cheio = true
        var n = 0
        f.enviar { if (++n > 1) throw SemConexao(java.io.IOException("caiu")) }
        d.cheio = false
        n = 0
        f.enviar { if (++n > 1) throw SemConexao(java.io.IOException("caiu")) }
        val vistas = mutableListOf<String>()
        FilaOffline(d).enviar { vistas += (it as Operacao.Iniciar).aulaId }
        assertEquals(listOf("a3"), vistas)
    }

    private fun respostaQueNaoERecusa(status: Int, corpo: String) = runTest {
        val srv = MockWebServer().also { it.start() }
        srv.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setResponseCode(status).setBody(corpo)
        }
        val c = ClienteSupabase(srv.url("/").toString(), "k", SessaoEmMemoria(Sessao("t", "r", Long.MAX_VALUE, "u", "e")))
        val f = FilaOffline(FilaEmMemoria())
        f.adicionar(Operacao.Iniciar("a1", 1))
        f.adicionar(Operacao.Finalizar("a1", 2, emptyList()))
        f.enviar(RepositorioTv(c))
        srv.shutdown()
        assertEquals(2, f.pendentes, "HTTP $status não é regra do banco: ${f.ultimoErro}")
    }

    @Test fun `projeto suspenso nao descarta a aula`() = respostaQueNaoERecusa(402, """{"message":"Service for this project is restricted"}""")
    @Test fun `funcao que falta durante uma atualizacao do banco nao descarta a aula`() = respostaQueNaoERecusa(404, """{"code":"PGRST202","message":"Could not find the function"}""")
    @Test fun `tabela em mudanca nao descarta a aula`() = respostaQueNaoERecusa(404, """{"code":"42P01","message":"relation does not exist"}""")
    @Test fun `bloqueio no caminho nao descarta a aula`() = respostaQueNaoERecusa(403, "<html>403 Forbidden</html>")
}
