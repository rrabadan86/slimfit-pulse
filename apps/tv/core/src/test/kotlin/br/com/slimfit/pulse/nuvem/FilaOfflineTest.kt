package br.com.slimfit.pulse.nuvem

import br.com.slimfit.pulse.dominio.Zona
import kotlinx.coroutines.test.runTest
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
}
