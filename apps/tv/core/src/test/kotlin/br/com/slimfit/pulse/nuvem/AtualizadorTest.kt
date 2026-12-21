package br.com.slimfit.pulse.nuvem

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.security.MessageDigest
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AtualizadorTest {
    private lateinit var srv: MockWebServer
    private lateinit var repo: RepositorioTv
    @TempDir lateinit var pasta: File

    private val apk = ByteArray(300_000) { (it % 251).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }

    @BeforeEach fun antes() = runTest {
        srv = MockWebServer().also { it.start() }
        val c = ClienteSupabase(srv.url("/").toString(), "chave", SessaoEmMemoria())
        srv.enqueue(MockResponse().setBody("""{"access_token":"t","refresh_token":"r","expires_in":3600,"user":{"id":"u"}}"""))
        c.entrar("tv@exemplo.com", "x")
        srv.takeRequest()
        repo = RepositorioTv(c)
    }

    @AfterEach fun depois() = srv.shutdown()

    private fun versao(code: Int, hash: String = sha) = MockResponse().setBody(
        """[{"version_code":$code,"versao":"0.4.1","caminho":"acad/$code-0.4.1.apk","tamanho_bytes":${apk.size},"sha256":"$hash","notas":"pódio"}]""",
    )
    private fun assinatura(code: Int) = MockResponse().setBody("""[{"path":"acad/$code-0.4.1.apk","signedURL":"/object/sign/apps-tv/acad/$code-0.4.1.apk?token=abc"}]""")
    private fun arquivo(bytes: ByteArray) = MockResponse().setBody(Buffer().write(bytes))

    @Test fun `baixa a versao nova e confere o arquivo`() = runTest {
        srv.enqueue(versao(9)); srv.enqueue(assinatura(9)); srv.enqueue(arquivo(apk))
        val passos = mutableListOf<EstadoAtualizacao>()
        val e = Atualizador(repo, pasta, versaoAtual = 8).verificar { passos += it }
        val pronta = assertIs<EstadoAtualizacao.Pronta>(e)
        assertEquals("0.4.1", pronta.versao)
        assertEquals("pódio", pronta.notas)
        assertTrue(apk.contentEquals(pronta.arquivo.readBytes()))
        assertTrue(passos.any { it is EstadoAtualizacao.Baixando && it.pct == 100 })
        srv.takeRequest()
        srv.takeRequest()
        assertEquals("/storage/v1/object/sign/apps-tv/acad/9-0.4.1.apk?token=abc", srv.takeRequest().path)

        // Na próxima verificação não baixa de novo.
        srv.enqueue(versao(9))
        assertIs<EstadoAtualizacao.Pronta>(Atualizador(repo, pasta, versaoAtual = 8).verificar())
        assertEquals(4, srv.requestCount - 1) // login + 3 da primeira + 1 consulta agora
    }

    @Test fun `arquivo que nao confere e descartado`() = runTest {
        srv.enqueue(versao(9, hash = "0".repeat(64))); srv.enqueue(assinatura(9)); srv.enqueue(arquivo(apk))
        assertIs<EstadoAtualizacao.Erro>(Atualizador(repo, pasta, versaoAtual = 8).verificar())
        assertEquals(0, pasta.listFiles()!!.size)
    }

    @Test fun `ja esta na versao mais nova`() = runTest {
        File(pasta, "slimfit-8.apk").writeText("velho")
        srv.enqueue(versao(8))
        assertEquals(EstadoAtualizacao.Nenhuma, Atualizador(repo, pasta, versaoAtual = 8).verificar())
        assertEquals(0, pasta.listFiles()!!.size, "apaga o APK que já foi instalado")
    }
}
