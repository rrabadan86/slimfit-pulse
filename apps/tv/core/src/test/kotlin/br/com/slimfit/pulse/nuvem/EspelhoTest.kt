package br.com.slimfit.pulse.nuvem

import br.com.slimfit.pulse.aula.AulaAoVivo
import br.com.slimfit.pulse.aula.FaseAula
import br.com.slimfit.pulse.simulacao.DemoSimulacao
import br.com.slimfit.pulse.simulacao.SimuladorBatimentos
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EspelhoTest {
    private val estado = AulaAoVivo(DemoSimulacao.tipoSlimFit, DemoSimulacao.participantes, DemoSimulacao.numeroPorSensor).let { aula ->
        val sim = SimuladorBatimentos(DemoSimulacao.pulseiras, semente = 42, inicioMs = 0)
        aula.iniciar(0)
        for (t in 1..600) sim.passo(1000, t * 1000L).forEach(aula::registrar)
        aula.estado(600_000)
    }
    private fun retrato(e: br.com.slimfit.pulse.aula.EstadoAula = estado, idade: Long = 0) =
        RetratoEspelho(EspelhoJson.ler(ClienteSupabase.JSON_LEITOR.parseToJsonElement(EspelhoJson.escrever("SlimFit", e).toString()).obj)!!, idade)

    @Test
    fun `a espelho recebe o mesmo que a principal mostra`() {
        val foto = "https://x.supabase.co/storage/v1/object/sign/fotos/a001/ana-1.jpg?token=abc"
        val original = estado.copy(cards = estado.cards.mapIndexed { i, c -> if (i == 0) c.copy(fotoUrl = foto) else c })
        val lido = retrato(original).quadro.estado
        assertEquals("a001/ana-1.jpg", lido.cards[0].fotoUrl)
        assertEquals(original.fase, lido.fase)
        assertEquals(original.decorridoMs, lido.decorridoMs)
        assertEquals(original.tipo.zonaAlvo, lido.tipo.zonaAlvo)
        original.cards.zip(lido.cards).forEach { (a, b) ->
            assertEquals(listOf(a.numeroPulseira, a.nome, a.primeiroNome, a.bpm, a.zona, a.naZonaAlvo, a.tendencia, a.segundosPorZona, a.segundosAlvo, a.bateriaPct, a.sinal, a.alerta),
                listOf(b.numeroPulseira, b.nome, b.primeiroNome, b.bpm, b.zona, b.naZonaAlvo, b.tendencia, b.segundosPorZona, b.segundosAlvo, b.bateriaPct, b.sinal, b.alerta))
            assertTrue(abs(a.pontos - b.pontos) < 0.06 && abs(a.calorias - b.calorias) < 0.06)
            assertEquals(a.historicoPct.size, b.historicoPct.size)
        }
    }

    @Test
    fun `retrato pequeno e sem dados do cadastro`() {
        val texto = EspelhoJson.escrever("SlimFit", estado).toString()
        println("retrato de ${estado.cards.size} alunas: ${texto.length} bytes")
        assertTrue(texto.length < 10_000)
        listOf("idade", "recorde", "fcMax", "endereco").forEach { assertTrue(it !in texto, it) }
    }

    @Test
    fun `formato desconhecido nao derruba a tela`() = assertNull(EspelhoJson.ler(ClienteSupabase.JSON_LEITOR.parseToJsonElement("""{"fase":"NOVA"}""").obj))

    @Test
    fun `cronometro anda entre um retrato e outro`() {
        val a = AcompanhaEspelho()
        a.recebeu(retrato(idade = 1_000), 50_000)
        assertEquals(601_000, a.exibir(50_000)!!.quadro.estado.decorridoMs)
        assertEquals(602_500, a.exibir(51_500)!!.quadro.estado.decorridoMs)
        assertNull(a.exibir(51_500)!!.aviso)
        a.recebeu(retrato(idade = 0), 52_000)
        assertEquals(602_500, a.exibir(52_000)!!.quadro.estado.decorridoMs, "o cronômetro não volta")
        a.recebeu(retrato(estado.copy(decorridoMs = 5_000)), 53_000)
        assertEquals(5_000, a.exibir(53_000)!!.quadro.estado.decorridoMs, "aula recomeçada volta ao zero")
    }

    @Test
    fun `sem contato para os numeros, avisa e desiste depois de dez minutos`() {
        val a = AcompanhaEspelho()
        a.recebeu(retrato(), 0)
        val x = assertNotNull(a.exibir(20_000))
        assertTrue("TV principal" in x.aviso!!)
        assertTrue(x.quadro.estado.cards.all { it.bpm == null && it.sinal == 0 })
        assertEquals(estado.cards.map { it.pontos.toInt() }, x.quadro.estado.cards.map { it.pontos.toInt() })
        assertEquals(612_000, a.exibir(60_000)!!.quadro.estado.decorridoMs)
        a.falhou()
        assertTrue("sem internet" in a.exibir(20_000)!!.aviso!!)
        assertNull(a.exibir(601_000))
    }

    @Test
    fun `aula fechada na principal sai da tela e o podio nao mostra aviso`() {
        val a = AcompanhaEspelho()
        a.recebeu(retrato(estado.copy(fase = FaseAula.FINALIZADA)), 0)
        assertNull(a.exibir(60_000)!!.aviso)
        a.recebeu(null, 61_000)
        assertNull(a.exibir(61_000))
    }
}
