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
    fun `cheio, ninguem sai para alguem igual ou menor`() {
        assertEquals(Decisao.Esperar, decidir(listOf("aula1"), "aula2", max = 1))
        assertEquals(Decisao.Esperar, decidir(listOf("rua"), "outro da rua", max = 1))
        assertEquals(Decisao.Esperar, decidir(listOf("aula1", "studio"), "rua"))
    }
}
