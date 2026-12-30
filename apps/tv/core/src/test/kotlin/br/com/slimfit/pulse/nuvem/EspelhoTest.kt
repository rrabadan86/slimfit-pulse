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
    fun `meta, reta final, avisos e lugares chegam na espelho sem o limite de ninguem`() {
        val e = estado.copy(
            metaTurma = 900, restanteMs = 90_000, todasEmMs = 599_000,
            cards = estado.cards.mapIndexed { i, c -> c.copy(acimaDoLimite = i == 2, pertoDoLimite = i == 3, semSensor = i == 4, conquista = "Primeira aula".takeIf { i == 1 }, ficha = c.ficha.copy(posicao = i + 1)) },
        )
        val lido = retrato(e).quadro.estado
        assertEquals(listOf<Any?>(900, 90_000L, 599_000L), listOf(lido.metaTurma, lido.restanteMs, lido.todasEmMs))
        assertEquals(e.cards.map { listOf(it.frase, it.acimaDoLimite, it.pertoDoLimite, it.semSensor, it.conquista) }, lido.cards.map { listOf(it.frase, it.acimaDoLimite, it.pertoDoLimite, it.semSensor, it.conquista) })
        assertEquals(listOf(1, 2, 3, null), lido.cards.take(4).map { it.ficha.posicao })
        assertTrue("limite" !in EspelhoJson.escrever("SlimFit", e).toString())
        val a = AcompanhaEspelho()
        a.recebeu(retrato(e), 0)
        assertEquals(88_000, a.exibir(2_000)!!.quadro.estado.restanteMs, "a contagem anda entre um retrato e outro")
        val semContato = a.exibir(30_000)!!.quadro.estado
        assertTrue(semContato.cards.none { it.acimaDoLimite || it.pertoDoLimite || it.frase.isNotEmpty() })
    }

    @Test
    fun `retrato pequeno e sem dados do cadastro`() {
        val texto = EspelhoJson.escrever("SlimFit", estado).toString()
        println("retrato de ${estado.cards.size} alunas: ${texto.length} bytes")
        assertTrue(texto.length < 10_000)
        listOf("idade", "recorde", "fcMax", "endereco").forEach { assertTrue(it !in texto, it) }
    }

    @Test
    fun `card virado na principal leva so os dados dele, e do lado mostrado`() {
        val n = estado.cards[1].numeroPulseira
        val e = estado.copy(cards = estado.cards.map { it.copy(ficha = it.ficha.copy(idade = 33, recordePontos = 88.0, endereco = "AA:01", modelo = "HW9")) })
        fun ida(lado: Int) = EspelhoJson.escrever("SlimFit", e, n to lado).toString()
        fun volta(s: String) = EspelhoJson.ler(ClienteSupabase.JSON_LEITOR.parseToJsonElement(s).obj)!!
        val aluna = volta(ida(1))
        assertEquals(n to 1, aluna.virado)
        assertEquals(listOf(null, 33, null), aluna.estado.cards.take(3).map { it.ficha.idade })
        assertEquals(e.cards[1].ficha.let { listOf(it.fcMax, it.posicao, it.picoBpm, it.mediaBpm) }, aluna.estado.cards[1].ficha.let { listOf(it.fcMax, it.posicao, it.picoBpm, it.mediaBpm) })
        assertTrue("AA:01" !in ida(1))
        val pulseira = volta(ida(2))
        assertEquals(n to 2, pulseira.virado)
        assertEquals("AA:01", pulseira.estado.cards[1].ficha.endereco)
        assertTrue("idade" !in ida(2))
        assertNull(volta(EspelhoJson.escrever("SlimFit", e, 999 to 1).toString()).virado, "aluna que saiu da aula")
        // Sem contato, o card desvira.
        assertNull(AcompanhaEspelho().run { recebeu(RetratoEspelho(aluna, 0), 0); exibir(20_000)!!.quadro.virado })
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
        // O retrato leva 1 casa: 26,95 vira 27,0.
        estado.cards.zip(x.quadro.estado.cards).forEach { (a, b) -> assertEquals(a.pontos, b.pontos, 0.051) }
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
