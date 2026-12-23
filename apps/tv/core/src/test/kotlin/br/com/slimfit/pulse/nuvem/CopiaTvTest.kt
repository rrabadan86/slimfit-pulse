package br.com.slimfit.pulse.nuvem

import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CopiaTvTest {
    private val dez = 1_797_933_600_000L // 22/12/2026 10:00 UTC, 7:00 em Goiânia
    private val min = 60_000L
    private val fuso = ZoneId.of("America/Sao_Paulo")

    private fun json(aulas: String = aula("a1", "agendada", "2026-12-22T10:00:00+00:00", 1)) = ClienteSupabase.JSON_LEITOR.parseToJsonElement(
        """{"aulas":[$aulas],
        "alunas":[{"id":"u1","nome":"Ana Teste","foto_url":null,"nascimento":"1990-01-01","sexo":"F","peso_kg":60,"fc_max":180,"liberada":true,"fc_limite":130,"horarios":{"07:00":6}},
                  {"id":"u2","nome":"Bia Teste","foto_url":"f/2.jpg","nascimento":null,"sexo":null,"peso_kg":null,"fc_max":null,"liberada":true},
                  {"id":"u3","nome":"Carla Teste","liberada":false}],
        "pulseiras":[{"id":"p43","numero":43,"modelo":"HW9","ble_id":"AA:43","status":"ativa","dona_id":null,"dona":null},
                     {"id":"p44","numero":44,"modelo":"HW9","ble_id":null,"status":"ativa","dona_id":null,"dona":null},
                     {"id":"p100","numero":100,"modelo":"Polar","ble_id":"AA:10","status":"ativa","dona_id":"u2","dona":{"nome":"Bia Teste"}}],
        "tipos":[{"id":"t1","nome":"SlimFit","zona_alvo":4,"pontos_por_zona":{"1":0,"2":1,"3":2,"4":3,"5":2}}]}""",
    ).jsonObject

    private fun aula(id: String, status: String, inicio: String, vagas: Int = 9) =
        """{"id":"$id","sala_id":"s1","status":"$status","inicio_previsto":"$inicio","duracao_min":50,"iniciada_em":null,"vagas":$vagas,"avulsa":false,
        "tipo":{"nome":"SlimFit","zona_alvo":4,"pontos_por_zona":{"4":3}},"participantes":[]}"""

    private fun nova(arq: FilaEmMemoria = FilaEmMemoria(), j: kotlinx.serialization.json.JsonObject = json()) = CopiaTv(arq).apply { substituir("s1", j, dez) }

    @Test fun `vincula, inicia e continua depois de religar sem internet`() {
        val arq = FilaEmMemoria()
        val c = nova(arq)
        val p = c.vincular("a1", "u1", "p43") { "id-da-tv" }
        assertEquals("id-da-tv", p.participacaoId)
        assertEquals(43 to "AA:43", p.pulseiraNumero to p.bleId)
        assertEquals(130, p.fcLimite)
        c.iniciar("a1", dez + min)
        val religada = CopiaTv(arq).atual!!
        assertEquals(c.atual, religada)
        assertEquals(130 to mapOf("07:00" to 6), religada.alunas.first { it.id == "u1" }.let { it.fcLimite to it.horarios })
        assertEquals(EstadoVez.EM_ANDAMENTO, religada.vez(dez + 5 * min)?.estado)
        val d = religada.aula("a1")!!
        assertEquals(dez + min, d.iniciadaEmMs)
        assertEquals(LocalDate.of(1990, 1, 1), d.participantes.single().nascimento)
        CopiaTv(arq).finalizar("a1")
        assertNull(CopiaTv(arq).atual!!.vez(dez + 6 * min))
    }

    @Test fun `trocar a pulseira mantem a participacao`() {
        val c = nova()
        c.vincular("a1", "u1", "p43") { "x1" }
        val p = c.vincular("a1", "u1", "p44") { "x2" }
        assertEquals("x1" to 44, p.participacaoId to p.pulseiraNumero)
        assertEquals(1, c.atual!!.aula("a1")!!.participantes.size)
    }

    @Test fun `mesmas regras do banco`() {
        val c = nova()
        fun recusa(parte: String, f: () -> Unit) = assertTrue(assertThrows<RecusaLocal> { f() }.message!!.contains(parte))
        recusa("termo") { c.vincular("a1", "u3", "p43") { "x" } }
        recusa("de outra aluna") { c.vincular("a1", "u1", "p100") { "x" } }
        recusa("ainda não está na TV") { c.vincular("a1", "nova", "p43") { "x" } }
        c.vincular("a1", "u1", "p43") { "x1" }
        recusa("já está com Ana") { c.vincular("a1", "u2", "p43") { "x" } }
        recusa("Turma cheia") { c.vincular("a1", "u2", "p44") { "x" } }
        c.desvincular("a1", "u1")
        c.vincular("a1", "u2", "p100") { "x2" }
        recusa("aula marcada às 07:00") { c.criarAvulsa("av", "t1", 50, dez - 30 * min) }
        recusa("não tem os dados") { CopiaTv(FilaEmMemoria()).criarAvulsa("av", "t1", 50, dez) }
    }

    @Test fun `avulsa vira a aula da vez`() {
        val c = nova()
        val d = c.criarAvulsa("av", "t1", 50, dez - 60 * min + 20_000)
        assertEquals(dez - 60 * min, d.inicioPrevistoMs)
        assertEquals(2, d.vagas)
        assertEquals("av" to EstadoVez.ABERTA, c.atual!!.vez(dez - 59 * min)?.let { it.aulaId to it.estado })
        assertEquals(listOf("av", "a1"), c.atual!!.resumos(LocalDate.of(2026, 12, 22), fuso, emptyList()).map { it.id })
    }

    @Test fun `abre 15 min antes e passa para a proxima`() {
        val c = nova(j = json(aula("a1", "agendada", "2026-12-22T10:00:00Z") + "," + aula("a2", "agendada", "2026-12-23T10:00:00Z"))).atual!!
        assertEquals(EstadoVez.FECHADA, c.vez(dez - 16 * min)?.estado)
        assertEquals(EstadoVez.ABERTA, c.vez(dez - 14 * min)?.estado)
        assertEquals("a2", c.vez(dez + 51 * min)?.aulaId)
        assertEquals(1, c.resumos(LocalDate.of(2026, 12, 23), fuso, emptyList()).size)
    }

    @Test fun `aula finalizada na TV nao volta com a copia do banco`() {
        val c = nova()
        c.substituir("s1", json(), dez, encerradas = setOf("a1"))
        assertNull(c.atual!!.vez(dez))
    }

    @Test fun `relogio que voltou no tempo e percebido`() {
        val c = nova().atual!!
        assertTrue(c.relogioErrado(0))
        assertEquals(false, c.relogioErrado(dez + min))
    }
}
