package br.com.slimfit.pulse.aula

import br.com.slimfit.pulse.dominio.PerfilFisiologico
import br.com.slimfit.pulse.dominio.Sexo
import br.com.slimfit.pulse.dominio.TipoAula
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.receiver.LeituraPulseira
import br.com.slimfit.pulse.simulacao.DemoSimulacao
import br.com.slimfit.pulse.simulacao.SimuladorBatimentos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AulaAoVivoTest {
    private val tipo = TipoAula("SlimFit", Zona.Z4, mapOf(Zona.Z2 to 1.0, Zona.Z3 to 2.0, Zona.Z4 to 3.0, Zona.Z5 to 4.0))
    private val ana = Participante(41, IdSensor.Simulado(41), "Ana Paula Exemplo", PerfilFisiologico(30, 60.0, Sexo.F, 200))
    private val bia = Participante(40, IdSensor.Simulado(40), "Bia", PerfilFisiologico(30, 60.0, Sexo.F, 200))
    private fun s(seg: Int) = seg * 1000L
    private fun leitura(p: Participante, bpm: Int, seg: Int) = LeituraPulseira(p.sensor, bpm, s(seg), bateriaPct = 80, rssiDbm = -60)

    @Test
    fun `cards em ordem de pulseira com nome e iniciais`() {
        val aula = AulaAoVivo(tipo, listOf(ana, bia))
        val e = aula.estado(s(1))
        assertEquals(listOf(40, 41), e.cards.map { it.numeroPulseira })
        assertEquals("Ana", e.cards[1].primeiroNome)
        assertEquals("AP", e.cards[1].iniciais)
        assertEquals(FaseAula.AGUARDANDO, e.fase)
    }

    @Test
    fun `dez minutos em Z4 acumulam pontos, calorias e minutos na zona-alvo`() {
        val aula = AulaAoVivo(tipo, listOf(ana))
        aula.registrar(leitura(ana, 170, 0))
        aula.iniciar(s(0))
        for (t in 1..600) aula.registrar(leitura(ana, 170, t))
        val c = aula.estado(s(600)).cards.single()
        assertEquals(Zona.Z4, c.zona)
        assertTrue(c.naZonaAlvo)
        assertEquals(10, c.minutosAlvo)
        assertEquals(600, c.segundosAtivos)
        assertEquals(30.0, c.pontos, 0.01)
        assertTrue(c.calorias > 80)
        assertEquals(3, c.sinal)
    }

    @Test
    fun `nada acumula antes de iniciar`() {
        val aula = AulaAoVivo(tipo, listOf(ana))
        for (t in 0..60) aula.registrar(leitura(ana, 170, t))
        val c = aula.estado(s(60)).cards.single()
        assertEquals(170, c.bpm)
        assertEquals(0.0, c.pontos)
        assertEquals(0, c.segundosAlvo)
    }

    @Test
    fun `queda de ate 10 s mantem o card, depois fica sem sinal e nao pontua`() {
        val aula = AulaAoVivo(tipo, listOf(ana))
        aula.iniciar(s(0))
        aula.registrar(leitura(ana, 170, 0))
        assertEquals(170, aula.estado(s(10)).cards.single().bpm)
        val c = aula.estado(s(60)).cards.single()
        assertNull(c.bpm)
        assertNull(c.zona)
        assertEquals(0, c.sinal)
        assertEquals(10 * 3.0 / 60, c.pontos, 0.001) // segundos (0, 10]
    }

    @Test
    fun `pico impossivel nao muda a zona`() {
        val aula = AulaAoVivo(tipo, listOf(ana))
        aula.registrar(leitura(ana, 120, 0))
        aula.registrar(leitura(ana, 199, 1))
        assertEquals(120, aula.estado(s(1)).cards.single().bpm)
    }

    @Test
    fun `alerta acima de 95 por cento por mais de 2 min`() {
        val aula = AulaAoVivo(tipo, listOf(ana))
        aula.iniciar(s(0))
        for (t in 0..100) aula.registrar(leitura(ana, 193, t))
        assertFalse(aula.estado(s(100)).cards.single().alerta)
        for (t in 101..122) aula.registrar(leitura(ana, 193, t))
        assertTrue(aula.estado(s(122)).cards.single().alerta)
    }

    @Test
    fun `tendencia subindo e descendo`() {
        val aula = AulaAoVivo(tipo, listOf(ana))
        for (t in 0..15) aula.registrar(leitura(ana, 120 + t * 2, t))
        assertEquals(Tendencia.SUBINDO, aula.estado(s(15)).cards.single().tendencia)
        for (t in 16..30) aula.registrar(leitura(ana, 150 - (t - 15) * 2, t))
        assertEquals(Tendencia.DESCENDO, aula.estado(s(30)).cards.single().tendencia)
    }

    @Test
    fun `pulseira cadastrada ligada sem aluna gera aviso`() {
        val aula = AulaAoVivo(tipo, listOf(ana), numeroPorSensor = mapOf(IdSensor.Simulado(47) to 47))
        aula.registrar(LeituraPulseira(IdSensor.Simulado(47), 80, s(5)))
        aula.registrar(LeituraPulseira(IdSensor.Simulado(99), 80, s(5))) // desconhecida: ignora
        assertEquals(listOf(47), aula.estado(s(6)).pulseirasSemAluna)
        assertEquals(emptyList(), aula.estado(s(30)).pulseirasSemAluna)
    }

    @Test
    fun `cronometro e pergunta de finalizar 10 min apos o previsto`() {
        val aula = AulaAoVivo(tipo, listOf(ana), duracaoPrevistaMin = 50)
        aula.iniciar(s(100))
        assertEquals(s(60), aula.estado(s(160)).decorridoMs)
        assertFalse(aula.estado(s(100) + 60 * 60_000).perguntarFinalizar)
        assertTrue(aula.estado(s(101) + 60 * 60_000).perguntarFinalizar)
        aula.finalizar(s(200) + 60 * 60_000)
        val fim = aula.estado(s(500) + 60 * 60_000)
        assertEquals(FaseAula.FINALIZADA, fim.fase)
        assertFalse(fim.perguntarFinalizar)
        assertEquals(s(100) + 60 * 60_000, fim.decorridoMs)
    }

    @Test
    fun `turma simulada inteira por 20 min`() {
        val aula = AulaAoVivo(DemoSimulacao.tipoSlimFit, DemoSimulacao.participantes, DemoSimulacao.numeroPorSensor)
        val sim = SimuladorBatimentos(DemoSimulacao.pulseiras, 42, 0)
        aula.iniciar(0)
        var viuSemAluna = false
        for (t in 1..1200) {
            sim.passo(1000, s(t)).forEach(aula::registrar)
            if (aula.estado(s(t)).pulseirasSemAluna == listOf(49)) viuSemAluna = true
        }
        val e = aula.estado(s(1200))
        assertEquals(9, e.cards.size)
        assertTrue(viuSemAluna)
        assertTrue(e.cards.all { it.pontos > 0 && it.calorias > 0 })
        assertTrue(e.cards.count { it.segundosAlvo > 0 } >= 7)
        assertEquals(PONTOS_HISTORICO, e.cards.first().historicoPct.size)
    }

    // ----------------------------------------------------------- verso do card (D38)

    @Test
    fun `verso mostra posicao por pontos, pico e media da aula`() {
        val aula = AulaAoVivo(tipo, listOf(ana, bia))
        aula.iniciar(s(0))
        for (t in 0..120) {
            aula.registrar(leitura(ana, 150, t))
            aula.registrar(leitura(bia, if (t < 60) 160 else 180, t))
        }
        val cards = aula.estado(s(120)).cards.associateBy { it.numeroPulseira }
        assertEquals(1, cards.getValue(40).ficha.posicao) // Bia foi mais forte
        assertEquals(2, cards.getValue(41).ficha.posicao)
        assertEquals(150, cards.getValue(41).ficha.picoBpm)
        assertEquals(150, cards.getValue(41).ficha.mediaBpm)
        assertTrue((cards.getValue(40).ficha.picoBpm ?: 0) >= 175)
        assertEquals(0, cards.getValue(41).ficha.segundosSemLeitura)
    }

    @Test
    fun `sem pontos nao tem posicao`() {
        val aula = AulaAoVivo(tipo, listOf(ana))
        aula.registrar(leitura(ana, 150, 0))
        assertNull(aula.estado(s(1)).cards.single().ficha.posicao)
    }

    @Test
    fun `conta as quedas de sinal durante a aula`() {
        val aula = AulaAoVivo(tipo, listOf(ana))
        aula.iniciar(s(0))
        for (t in 0..20) aula.registrar(leitura(ana, 150, t))
        aula.estado(s(40)) // 20 s sem leitura: caiu
        for (t in 41..60) aula.registrar(leitura(ana, 150, t))
        aula.estado(s(90)) // caiu de novo
        val f = aula.estado(s(90)).cards.single().ficha
        assertEquals(2, f.quedas)
        assertEquals(30, f.segundosSemLeitura)
    }

    /** 150 bpm até 60 s, [buraco] s sem leitura e volta a 150 até completar 200 s. */
    private fun comBuraco(buraco: Int): EstadoCard {
        val aula = AulaAoVivo(tipo, listOf(ana))
        aula.iniciar(s(0))
        for (t in 0..200) if (t !in 61 until 61 + buraco) aula.registrar(leitura(ana, 150, t))
        return aula.estado(s(200)).cards.single()
    }

    @Test
    fun `queda curta e completada e a aluna nao perde pontos`() {
        val cheio = comBuraco(0)
        val c = comBuraco(45)
        assertEquals(cheio.pontos, c.pontos, 0.001)
        assertEquals(cheio.calorias, c.calorias, 0.001)
        assertEquals(1, c.qualidade.quedas)
        assertTrue(c.qualidade.estimados in 34..36, "os 10 s do filtro já contavam: ${c.qualidade}")
        assertEquals(c.qualidade.estimados, c.qualidade.sem)
        assertEquals(200, c.qualidade.com + c.qualidade.sem)
        assertEquals(0, cheio.qualidade.sem)
    }

    @Test
    fun `queda acima de 1 min nao conta`() {
        val cheio = comBuraco(0)
        val c = comBuraco(75)
        assertEquals(0, c.qualidade.estimados)
        assertTrue(c.qualidade.sem in 64..66, "${c.qualidade}")
        assertTrue(cheio.segundosAtivos - c.segundosAtivos in 64..66)
    }

    @Test
    fun `o buraco e completado em linha reta entre o antes e o depois`() {
        val aula = AulaAoVivo(tipo, listOf(ana))
        aula.iniciar(s(0))
        for (t in 0..30) aula.registrar(leitura(ana, 120, t))
        for (t in 70..75) aula.registrar(leitura(ana, 170, t))
        val c = aula.estado(s(75)).cards.single()
        assertTrue(c.segundosPorZona.values.count { it >= 5 } >= 3, "passou pelas zonas do meio: ${c.segundosPorZona}")
        assertEquals(75, c.segundosPorZona.values.sum())
        assertEquals(170, c.ficha.picoBpm)
    }

    @Test
    fun `atraso no comeco e pulseira tirada antes do fim nao viram queda ruim`() {
        val aula = AulaAoVivo(tipo, listOf(ana))
        aula.iniciar(s(0))
        for (t in 100..200) aula.registrar(leitura(ana, 150, t))
        aula.finalizar(s(260))
        val q = aula.estado(s(260)).cards.single().qualidade
        assertEquals(0, q.sem)
        assertEquals(0, q.estimados)
        assertTrue(q.semNoFim in 49..51, "$q")
    }

    @Test
    fun `qualidade continua depois de restaurar e recomeca ao trocar de pulseira`() {
        val aula = AulaAoVivo(tipo, listOf(ana))
        aula.iniciar(s(0))
        aula.restaurar(41, TotaisAluna(1.0, 1.0, 0, 0, emptyMap(), qualidade = QualidadeSinal(com = 100, sem = 20, estimados = 5, quedas = 2, rssi = -80)))
        for (t in 0..100) aula.registrar(LeituraPulseira(ana.sensor, 150, s(t), rssiDbm = -60))
        val q = aula.estado(s(100)).cards.single().qualidade
        assertEquals(2, q.quedas)
        assertEquals(20, q.sem)
        assertEquals(-70, q.rssi)
        aula.trocarPulseira(41, ana.copy(numeroPulseira = 47, sensor = IdSensor.Simulado(47)))
        assertEquals(QualidadeSinal(), aula.estado(s(100)).cards.single().qualidade)
    }

    @Test
    fun `serie e firmware da pulseira chegam ao verso`() {
        val aula = AulaAoVivo(tipo, listOf(ana))
        aula.registrar(LeituraPulseira(ana.sensor, 120, s(0), bateriaPct = 70, rssiDbm = -62, serie = "C8D20047", firmware = "2.1.9"))
        val f = aula.estado(s(1)).cards.single().ficha
        assertEquals("C8D20047", f.serie)
        assertEquals("2.1.9", f.firmware)
        assertEquals(-62, f.rssiDbm)
    }

    @Test
    fun `trocar de pulseira no meio da aula mantem os pontos da aluna`() {
        val aula = AulaAoVivo(tipo, listOf(ana))
        aula.iniciar(s(0))
        for (t in 0..120) aula.registrar(leitura(ana, 170, t))
        val antes = aula.estado(s(120)).cards.single().pontos
        val nova = ana.copy(numeroPulseira = 7, sensor = IdSensor.Simulado(7))
        aula.trocarPulseira(41, nova)
        val c = aula.estado(s(121)).cards.single()
        assertEquals(7, c.numeroPulseira)
        assertTrue(c.pontos >= antes)
        assertNull(c.ficha.serie)
        for (t in 122..180) aula.registrar(leitura(nova, 170, t))
        assertTrue(aula.estado(s(180)).cards.single().pontos > antes)
    }
}
