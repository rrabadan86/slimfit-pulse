package br.com.slimfit.pulse.receiver

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FilaConexoesTest {
    private val fila = FilaConexoes()
    private val nivel = mapOf("aula" to 2, "p1" to 1, "p2" to 1, "p3" to 1)
    private fun proxima(agora: Long, vararg quem: String) = fila.proxima(quem.toList(), agora) { nivel[it] ?: 0 }

    @Test
    fun `uma por vez, primeiro quem esta na aula`() {
        assertEquals("aula", proxima(0, "rua", "p1", "aula"))
        fila.comecou("aula", 0)
        assertNull(proxima(100, "rua", "p1"), "a da aula ainda está conectando")
        fila.conectou("aula")
        assertEquals("p1", proxima(200, "rua", "p1"))
    }

    @Test
    fun `quem falha da a vez e volta depois`() {
        fila.comecou("p1", 0)
        assertTrue(fila.falhou("p1", 133, 1_000))
        assertEquals("p2", proxima(1_100, "p1", "p2"))
        assertNull(proxima(1_100, "p1"), "acabou de falhar")
        assertEquals("p1", proxima(4_000, "p1"))
        assertEquals("p2", proxima(4_000, "p1", "p2"), "quem nunca tentou vai antes")
    }

    @Test
    fun `falhando sempre, a da aula nao trava as outras`() {
        var agora = 0L
        val vezes = mutableListOf<String>()
        repeat(12) {
            val e = proxima(agora, "aula", "p1", "p2", "p3") ?: run { agora += 1_000; return@repeat }
            vezes += e
            fila.comecou(e, agora)
            agora += 2_000
            fila.falhou(e, 133, agora)
        }
        assertTrue(vezes.containsAll(listOf("aula", "p1", "p2", "p3")), "$vezes")
    }

    @Test
    fun `o android nao respondeu - vence o prazo`() {
        fila.comecou("p1", 0)
        assertNull(fila.vencida(FilaConexoes.PRAZO_MS))
        assertEquals("p1", fila.vencida(FilaConexoes.PRAZO_MS + 1))
    }

    @Test
    fun `queda de quem ja estava conectada nao conta como falha`() {
        fila.comecou("p1", 0)
        fila.conectou("p1")
        assertFalse(fila.falhou("p1", 8, 60_000))
        assertEquals(0, fila.falhas("p1"))
    }

    @Test
    fun `conectar zera as falhas`() {
        fila.comecou("p1", 0); fila.falhou("p1", FilaConexoes.INCOMPLETA, 0)
        assertEquals(1, fila.falhas("p1"))
        assertEquals("resposta incompleta", FilaConexoes.motivo(fila.codigo("p1")))
        fila.comecou("p1", 5_000); fila.conectou("p1")
        assertEquals(0, fila.falhas("p1"))
        assertNull(fila.codigo("p1"))
    }

    @Test
    fun `dez pulseiras ligadas juntas conectam todas, uma de cada vez`() {
        val todas = (40..49).map { "$it" }
        val prontas = mutableListOf<String>()
        var agora = 0L
        while (prontas.size < 10 && agora < 60_000) {
            fila.proxima(todas - prontas.toSet(), agora) { 1 }?.let { e ->
                fila.comecou(e, agora)
                agora += 1_000
                // A 41, a 42 e a 44 respondem pela metade na primeira vez, como na sala.
                if (e in listOf("41", "42", "44") && fila.falhas(e) == 0) fila.falhou(e, FilaConexoes.INCOMPLETA, agora)
                else { fila.conectou(e); prontas += e }
            } ?: run { agora += 500 }
        }
        assertEquals(todas.toSet(), prontas.toSet())
        assertTrue(agora <= 20_000, "$agora ms")
    }

    @Test
    fun `resposta sem batimentos so descarta desconhecida que repete`() {
        assertFalse(DescobertaBle.podeDescartar(temNumero = true, anunciaHeartRate = false, vezes = 50))
        assertFalse(DescobertaBle.podeDescartar(temNumero = false, anunciaHeartRate = true, vezes = 50))
        assertFalse(DescobertaBle.podeDescartar(temNumero = false, anunciaHeartRate = false, vezes = 2))
        assertTrue(DescobertaBle.podeDescartar(temNumero = false, anunciaHeartRate = false, vezes = 3))
    }
}
