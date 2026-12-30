package br.com.slimfit.pulse.tela

import br.com.slimfit.pulse.nuvem.PulseiraNuvem
import br.com.slimfit.pulse.receiver.DispositivoDetectado
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.tela.CartaoPulseira.Situacao
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PainelPulseirasTest {
    private val agora = 1_000_000L
    private fun p(n: Int, mac: String?, ativa: Boolean = true) = PulseiraNuvem("p$n", n, "HW9", mac, ativa, 50, 5L)
    private fun d(mac: String, bpm: Int? = 100, rssi: Int = -60, conectado: Boolean = true, semContato: Boolean = false, ha: Long = 0) =
        DispositivoDetectado(IdSensor.Ble(mac), "HW9", rssi, bpm, 80, conectado, semContato, agora - ha)

    @Test
    fun `cada numero com a sua situacao e as novas no fim, a mais perto primeiro`() {
        val r = PainelPulseiras.montar(
            listOf(p(43, null), p(41, "AA:01"), p(40, "aa:00"), p(42, "AA:02"), p(44, "AA:04", ativa = false), p(45, "AA:05")),
            listOf(d("AA:00"), d("AA:01", semContato = true), d("AA:02", ha = 11_000), d("AA:05", conectado = false), d("FF:01", rssi = -80), d("FF:02", rssi = -50)),
            mapOf(40 to UsoPulseira("Ana", 180)), agora,
        )
        assertEquals(listOf(40, 41, 42, 43, 44, 45, null, null), r.map { it.numero })
        assertEquals(
            listOf(Situacao.LIGADA, Situacao.SEM_CONTATO, Situacao.DESLIGADA, Situacao.SEM_SENSOR, Situacao.MANUTENCAO, Situacao.CONECTANDO, Situacao.LIGADA, Situacao.LIGADA),
            r.map { it.situacao },
        )
        assertEquals("Ana", r[0].uso?.nome)
        assertEquals(100, r[0].bpm)
        assertNull(r[1].bpm, "sem contato com a pele, o número não vale")
        assertEquals(50, r[2].bateria, "desligada mostra a última bateria conhecida")
        assertEquals(listOf("ble:FF:02", "ble:FF:01"), r.takeLast(2).map { it.chave })
        assertEquals(r.size, r.map { it.chave }.toSet().size)
    }

    @Test
    fun `sensor proprio mostra de quem e`() {
        val r = PainelPulseiras.montar(listOf(p(40, "AA:00"), p(104, "AA:01").copy(donaId = "u1", donaNome = "Fernanda Alves")), emptyList(), emptyMap(), agora)
        assertEquals(listOf(null, "Fernanda"), r.map { it.dona })
    }

    @Test
    fun `ultima vez vista`() {
        val fuso = ZoneId.of("America/Sao_Paulo")
        fun ms(t: String) = Instant.parse(t).toEpochMilli()
        val hoje = ms("2026-12-22T21:00:00Z")
        assertEquals("vista hoje 17:34", PainelPulseiras.vista(ms("2026-12-22T20:34:00Z"), hoje, fuso))
        assertEquals("vista ontem 23:10", PainelPulseiras.vista(ms("2026-12-22T02:10:00Z"), hoje, fuso))
        assertEquals("vista 19/12", PainelPulseiras.vista(ms("2026-12-19T20:00:00Z"), hoje, fuso))
        assertEquals("sem sinal ainda", PainelPulseiras.vista(null, hoje, fuso))
    }

    @Test
    fun `ligada que nao conecta diz por que`() {
        val d = DispositivoDetectado(IdSensor.Ble("AA:00:00:00:00:77"), "HW807", -60, null, null, conectado = false, ultimoSinalMs = 1_000, falhas = 2, codigoFalha = 133)
        fun cartao(x: DispositivoDetectado) = PainelPulseiras.montar(emptyList(), listOf(x), emptyMap(), 1_000).single()
        assertEquals("2 tentativas, código 133", cartao(d).falha)
        assertEquals("1 tentativa, sem resposta", cartao(d.copy(falhas = 1, codigoFalha = -1)).falha)
        assertEquals(null, cartao(d.copy(conectado = true)).falha)
    }
}
