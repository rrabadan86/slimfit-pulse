package br.com.slimfit.pulse.nuvem

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClienteSupabaseTest {
    private lateinit var srv: MockWebServer
    private var agora = 1_000_000L
    private val sessoes = SessaoEmMemoria()
    private lateinit var c: ClienteSupabase

    private fun login(token: String, refresh: String, expira: Int = 3600) =
        """{"access_token":"$token","refresh_token":"$refresh","expires_in":$expira,"user":{"id":"uid-1"}}"""

    @BeforeEach fun antes() {
        srv = MockWebServer().also { it.start() }
        c = ClienteSupabase(srv.url("/").toString(), "chave-publica", sessoes, relogio = { agora })
    }

    @AfterEach fun depois() = srv.shutdown()

    @Test fun `login guarda a sessao e as chamadas usam o token`() = runTest {
        srv.enqueue(MockResponse().setBody(login("t1", "r1")))
        srv.enqueue(MockResponse().setBody("""[{"aula_id":"a1","estado":"aberta","abre_em":"2026-12-22T09:45:00+00:00","proxima_id":null}]"""))
        val s = c.entrar(" TV@Exemplo.com ", "senha")
        assertEquals("tv@exemplo.com", s.email)
        assertEquals("uid-1", s.usuarioAuthId)
        val r1 = srv.takeRequest()
        assertEquals("/auth/v1/token?grant_type=password", r1.path)
        assertEquals("chave-publica", r1.getHeader("apikey"))

        val vez = RepositorioTv(c).aulaDaVez("sala-1")!!
        assertEquals(EstadoVez.ABERTA, vez.estado)
        val r2 = srv.takeRequest()
        assertEquals("/rest/v1/rpc/aula_da_vez", r2.path)
        assertEquals("Bearer t1", r2.getHeader("Authorization"))
        assertEquals("""{"p_sala":"sala-1"}""", r2.body.readUtf8())
    }

    @Test fun `token perto de expirar e renovado antes da chamada`() = runTest {
        srv.enqueue(MockResponse().setBody(login("t1", "r1", expira = 30)))
        srv.enqueue(MockResponse().setBody(login("t2", "r2")))
        srv.enqueue(MockResponse().setBody("[]"))
        c.entrar("tv@exemplo.com", "x")
        c.selecionar("pulseiras?select=id")
        srv.takeRequest()
        val renovar = srv.takeRequest()
        assertEquals("/auth/v1/token?grant_type=refresh_token", renovar.path)
        assertTrue(renovar.body.readUtf8().contains("r1"))
        assertEquals("Bearer t2", srv.takeRequest().getHeader("Authorization"))
        assertEquals("r2", sessoes.ler()!!.tokenRenovacao)
    }

    @Test fun `401 renova e repete uma vez`() = runTest {
        srv.enqueue(MockResponse().setBody(login("t1", "r1")))
        srv.enqueue(MockResponse().setResponseCode(401).setBody("""{"code":"PGRST301","message":"JWT expired"}"""))
        srv.enqueue(MockResponse().setBody(login("t2", "r2")))
        srv.enqueue(MockResponse().setBody("3"))
        c.entrar("tv@exemplo.com", "x")
        val r = c.rpc("tv_sinal", buildJsonObject { put("p_receptor", "r") })
        assertEquals("3", r.toString())
        assertEquals(4, srv.requestCount)
    }

    @Test fun `refresh revogado desconecta a TV`() = runTest {
        srv.enqueue(MockResponse().setBody(login("t1", "r1", expira = 10)))
        srv.enqueue(MockResponse().setResponseCode(400).setBody("""{"error_code":"refresh_token_not_found","msg":"Invalid Refresh Token"}"""))
        c.entrar("tv@exemplo.com", "x")
        assertFailsWith<ErroSupabase> { c.selecionar("pulseiras") }
        assertNull(sessoes.ler())
        assertFailsWith<NaoConectada> { c.selecionar("pulseiras") }
    }

    @Test fun `erros chegam em portugues e dizem se adianta repetir`() = runTest {
        srv.enqueue(MockResponse().setResponseCode(400).setBody("""{"error_code":"invalid_credentials","msg":"Invalid login credentials"}"""))
        val e = assertFailsWith<ErroSupabase> { c.entrar("tv@exemplo.com", "errada") }
        assertEquals("e-mail ou senha incorretos", e.mensagem)

        srv.enqueue(MockResponse().setBody(login("t1", "r1")))
        c.entrar("tv@exemplo.com", "x")
        srv.enqueue(MockResponse().setResponseCode(400).setBody("""{"code":"23514","message":"pulseira 49 está em manutenção"}"""))
        val regra = assertFailsWith<ErroSupabase> { c.rpc("equipe_vincular") }
        assertEquals("pulseira 49 está em manutenção", regra.mensagem)
        assertTrue(regra.definitivo)

        srv.enqueue(MockResponse().setResponseCode(503).setBody("fora"))
        assertFalse(assertFailsWith<ErroSupabase> { c.rpc("x") }.definitivo)
    }

    @Test fun `sem servidor vira SemConexao`() = runTest {
        srv.enqueue(MockResponse().setBody(login("t1", "r1")))
        c.entrar("tv@exemplo.com", "x")
        srv.shutdown()
        assertFailsWith<SemConexao> { c.rpc("aula_da_vez") }
    }

    @Test fun `urls assinadas das fotos`() = runTest {
        srv.enqueue(MockResponse().setBody(login("t1", "r1")))
        srv.enqueue(MockResponse().setBody("""[{"path":"a/1.jpg","signedURL":"/object/sign/fotos/a/1.jpg?token=x","error":null}]"""))
        c.entrar("tv@exemplo.com", "x")
        val m = c.urlsAssinadas("fotos", listOf("a/1.jpg"))
        assertEquals(srv.url("/").toString().trimEnd('/') + "/storage/v1/object/sign/fotos/a/1.jpg?token=x", m["a/1.jpg"])
    }

    @Test fun `le os dados da aula`() {
        val j = ClienteSupabase.JSON_LEITOR.parseToJsonElement(
            """{"id":"a1","sala_id":"s1","status":"em_andamento","inicio_previsto":"2026-12-22T10:00:00+00:00",
               "duracao_min":60,"iniciada_em":"2026-12-22T10:02:00.5+00:00","finalizada_em":null,"vagas":9,
               "tipo":{"nome":"SlimFit","zona_alvo":4,"pontos_por_zona":{"1":0,"2":1,"3":2,"4":3,"5":2}},
               "participantes":[{"participacao_id":"p1","usuario_id":"u1","nome":"Ana","foto_url":null,"nascimento":"1990-05-01",
                 "sexo":"F","peso_kg":62.5,"fc_max":182,"pulseira_id":"pu1","pulseira_numero":43,"ble_id":"F7:F1:79:9B:7E:76","ant_id":null}]}""",
        ).obj
        val a = RepositorioTv.lerAula(j)
        assertEquals(StatusAula.EM_ANDAMENTO, a.status)
        assertEquals(60, a.duracaoMin)
        assertEquals(3.0, a.tipo.pontosPorMinuto[br.com.slimfit.pulse.dominio.Zona.Z4])
        assertEquals(1_797_933_720_500L, a.iniciadaEmMs)
        assertEquals(43, a.participantes.single().pulseiraNumero)
        assertEquals(62.5, a.participantes.single().pesoKg)
        assertEquals(false, a.avulsa)
    }

    @Test
    fun `aula avulsa (D39) - sem grade, sem vagas`() {
        val a = RepositorioTv.lerAula(
            ClienteSupabase.JSON_LEITOR.parseToJsonElement(
                """{"id":"a2","sala_id":"s1","status":"agendada","inicio_previsto":"2026-12-21T22:00:00+00:00","duracao_min":45,
                   "iniciada_em":null,"finalizada_em":null,"vagas":null,"avulsa":true,
                   "tipo":{"nome":"SlimFit","zona_alvo":4,"pontos_por_zona":{"1":0,"2":1,"3":2,"4":3,"5":4}},"participantes":[]}""",
            ).obj,
        )
        assertEquals(true, a.avulsa)
        assertEquals(45, a.duracaoMin)
        val r = RepositorioTv.lerResumo(
            ClienteSupabase.JSON_LEITOR.parseToJsonElement(
                """{"id":"a2","grade_id":null,"inicio_previsto":"2026-12-21T22:00:00+00:00","duracao_min":45,"status":"agendada",
                   "iniciada_em":null,"finalizada_em":null,"tipos_aula":{"nome":"SlimFit","zona_alvo":4},"grades":null,"participacoes":[{"count":2}]}""",
            ).obj,
        )
        assertEquals(true, r.avulsa)
        assertEquals(2, r.alunas)
    }
}
