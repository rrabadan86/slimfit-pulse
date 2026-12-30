package br.com.slimfit.pulse.receiver

import br.com.slimfit.pulse.receiver.ConexoesBle.Decisao
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class ConexoesBleTest {
    private val nivel = mapOf("aula1" to 2, "aula2" to 2, "studio" to 1, "rua" to 0)
    private fun decidir(conectados: List<String>, novo: String, max: Int = 2) =
        ConexoesBle.decidir(conectados, novo, max) { nivel[it] ?: 0 }

    @Test
    fun `com lugar, qualquer um conecta`() = assertEquals(Decisao.Conectar, decidir(listOf("aula1"), "rua"))

    @Test
    fun `cheio, quem esta na aula tira o de menor prioridade`() {
        assertEquals(Decisao.Trocar("rua"), decidir(listOf("studio", "rua"), "aula1"))
        assertEquals(Decisao.Trocar("studio"), decidir(listOf("studio", "aula2"), "aula1"))
        assertEquals(Decisao.Trocar("rua"), decidir(listOf("aula1", "rua"), "studio"))
    }

    @Test
    fun `aparelho que aguenta menos - a da aula que falhou tira uma que ninguem usa`() {
        val quatro = listOf("studio", "aula2", "s2", "s3")
        fun d(novo: String, falhas: Int, conectados: List<String> = quatro) =
            ConexoesBle.decidirComFalhas(conectados, novo, 12, falhas) { nivel[it] ?: 1 }
        assertEquals(Decisao.Conectar, d("aula1", falhas = 1))
        assertEquals(Decisao.Trocar("studio"), d("aula1", falhas = 2))
        assertEquals(Decisao.Conectar, d("s4", falhas = 5), "livre não tira ninguém")
        assertEquals(Decisao.Conectar, d("aula1", falhas = 5, conectados = listOf("studio")), "com uma só, o problema é outro")
        assertEquals(Decisao.Conectar, ConexoesBle.decidirComFalhas(List(5) { "a$it" }, "aula1", 12, 3) { 2 }, "todas da aula: só tenta de novo")
    }

    @Test
    fun `cheio, ninguem sai para alguem igual ou menor`() {
        assertEquals(Decisao.Esperar, decidir(listOf("aula1"), "aula2", max = 1))
        assertEquals(Decisao.Esperar, decidir(listOf("rua"), "outro da rua", max = 1))
        assertEquals(Decisao.Esperar, decidir(listOf("aula1", "studio"), "rua"))
    }
}
