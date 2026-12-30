package br.com.slimfit.pulse.nuvem

import br.com.slimfit.pulse.aula.FaseAula
import br.com.slimfit.pulse.dominio.Sexo
import br.com.slimfit.pulse.dominio.TipoAula
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.receiver.LeituraPulseira
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.delay
import org.junit.jupiter.api.Test
import java.time.LocalDate
import br.com.slimfit.pulse.aula.TotaisAluna
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SessaoAulaTest {
    private val inicio = 1_797_933_600_000L // 22/12/2026 10:00 UTC
    private val tipo = TipoAula("SlimFit", Zona.Z4, Zona.entries.associateWith { if (it == Zona.Z4) 3.0 else 1.0 })

    private fun part(n: Int, ble: String?, nome: String) = ParticipanteNuvem(
        "part-$n", "u-$n", nome, null, LocalDate.of(1990, 1, 1), Sexo.F, 60.0, 180, "pu-$n", n, ble,
    )

    private fun dados(status: StatusAula = StatusAula.AGENDADA, iniciada: Long? = null) = DadosAula(
        "aula-1", "sala", status, inicio, 50, iniciada, 9, tipo,
        listOf(part(43, "AA:00:00:00:00:43", "Ana Teste"), part(44, null, "Bia Teste")),
    )

    /** Pulseira 43 manda 150 bpm (83% de 180 = Z4) a cada segundo. */
    private fun leituras(escopo: TestScope): Flow<LeituraPulseira> = flow {
        while (true) {
            emit(LeituraPulseira(IdSensor.Ble("AA:00:00:00:00:43"), 150, inicio + escopo.testScheduler.currentTime))
            delay(1000)
        }
    }

    @Test fun `manda leituras a cada 5 s e o resultado no fim`() {
        val d = StandardTestDispatcher()
        val escopo = TestScope(d)
        val fila = FilaOffline(FilaEmMemoria())
        val s = SessaoAula(
            escopo, dados(), { leituras(escopo) }, emptyMap(), fila, "rec-1",
            relogio = { inicio + escopo.testScheduler.currentTime }, hoje = LocalDate.of(2026, 12, 22), trilho = escopo.testScheduler.let { StandardTestDispatcher(it) },
        )
        escopo.runCurrent()
        s.iniciar()
        escopo.advanceTimeBy(60_500)
        s.finalizar()
        escopo.advanceTimeBy(3_000)
        escopo.runCurrent()

        val ops = mutableListOf<Operacao>()
        kotlinx.coroutines.test.runTest { fila.enviar { ops += it } }
        assertTrue(ops.first() is Operacao.Iniciar)
        val leit = ops.filterIsInstance<Operacao.Leituras>().flatMap { it.leituras }
        assertTrue(leit.size in 11..13, "≈12 leituras em 1 min: ${leit.size}")
        assertTrue(leit.all { it.participacaoId == "part-43" && it.bpm == 150 }, "Bia (sem ID Bluetooth) não manda nada")
        assertEquals("rec-1", ops.filterIsInstance<Operacao.Leituras>().first().receptorId)
        val fim = ops.last() as Operacao.Finalizar
        val ana = fim.resultados.first { it.participacaoId == "part-43" }
        assertTrue(ana.minAlvo in 0.9..1.05, "≈1 min na Z4: ${ana.minAlvo}")
        assertTrue(ana.pontos in 2.7..3.15, "≈3 pontos: ${ana.pontos}")
        assertEquals(0.0, fim.resultados.first { it.participacaoId == "part-44" }.pontos)
        assertEquals(FaseAula.FINALIZADA, s.estado.value.fase)
        escopo.cancel()
    }

    @Test fun `retoma aula que ja estava em andamento`() {
        val escopo = TestScope(StandardTestDispatcher())
        val s = SessaoAula(
            escopo, dados(StatusAula.EM_ANDAMENTO, iniciada = inicio - 600_000), { leituras(escopo) }, emptyMap(),
            FilaOffline(FilaEmMemoria()), null, relogio = { inicio + escopo.testScheduler.currentTime },
            hoje = LocalDate.of(2026, 12, 22), trilho = escopo.testScheduler.let { StandardTestDispatcher(it) },
        )
        escopo.advanceTimeBy(1_000)
        assertEquals(FaseAula.AO_VIVO, s.estado.value.fase)
        assertTrue(s.estado.value.decorridoMs >= 600_000, "cronômetro conta desde o início real")
        escopo.cancel()
    }

    @Test fun `aluna adicionada com a aula ao vivo ganha card`() {
        val escopo = TestScope(StandardTestDispatcher())
        val s = SessaoAula(
            escopo, dados(), { leituras(escopo) }, emptyMap(), FilaOffline(FilaEmMemoria()), null,
            relogio = { inicio + escopo.testScheduler.currentTime }, hoje = LocalDate.of(2026, 12, 22), trilho = escopo.testScheduler.let { StandardTestDispatcher(it) },
        )
        escopo.runCurrent()
        s.iniciar()
        s.adicionar(part(47, "AA:00:00:00:00:47", "Carla Teste"))
        escopo.advanceTimeBy(1_000)
        assertEquals(listOf(43, 44, 47), s.estado.value.cards.map { it.numeroPulseira })
        s.remover(44)
        escopo.advanceTimeBy(1_000)
        assertEquals(listOf(43, 47), s.estado.value.cards.map { it.numeroPulseira })
        escopo.cancel()
    }

    @Test fun `TV reiniciada no meio da aula continua os pontos de onde parou`() {
        val guardado = FilaEmMemoria()
        // 1ª vida da TV: 2 min de aula na Z4.
        val e1 = TestScope(StandardTestDispatcher())
        val s1 = SessaoAula(
            e1, dados(), { leituras(e1) }, emptyMap(), FilaOffline(FilaEmMemoria()), null,
            relogio = { inicio + e1.testScheduler.currentTime }, hoje = LocalDate.of(2026, 12, 22),
            trilho = StandardTestDispatcher(e1.testScheduler), totais = guardado,
        )
        e1.runCurrent()
        s1.iniciar()
        e1.advanceTimeBy(120_500)
        val antes = s1.estado.value.cards.first { it.numeroPulseira == 43 }
        e1.cancel() // queda de energia
        assertTrue(antes.pontos > 5.5, "≈6 pontos em 2 min: ${antes.pontos}")

        // 2ª vida: a aula está em andamento no banco; retoma os totais guardados (até 10 s atrás).
        val e2 = TestScope(StandardTestDispatcher())
        val s2 = SessaoAula(
            e2, dados(StatusAula.EM_ANDAMENTO, iniciada = inicio), { leituras(e2) }, emptyMap(), FilaOffline(FilaEmMemoria()), null,
            relogio = { inicio + 180_000 + e2.testScheduler.currentTime }, hoje = LocalDate.of(2026, 12, 22),
            trilho = StandardTestDispatcher(e2.testScheduler), totais = guardado,
        )
        e2.advanceTimeBy(1_000)
        val depois = s2.estado.value.cards.first { it.numeroPulseira == 43 }
        assertTrue(depois.pontos >= antes.pontos - 0.6, "retomou ${depois.pontos} de ${antes.pontos}")
        assertTrue(depois.segundosAlvo >= antes.segundosAlvo - 11)
        assertTrue(depois.calorias >= antes.calorias * 0.9)
        assertEquals(0.0, s2.estado.value.cards.first { it.numeroPulseira == 44 }.pontos)
        e2.cancel()
    }

    @Test fun `totais de outra aula sao ignorados`() {
        val guardado = FilaEmMemoria("""{"aula":"outra","ms":1,"alunas":{"part-43":{"cal":99,"pts":42,"alvo":600,"ativos":600,"zonas":{"Z4":600},"hist":[]}}}""")
        val e = TestScope(StandardTestDispatcher())
        val s = SessaoAula(
            e, dados(StatusAula.EM_ANDAMENTO, iniciada = inicio), { leituras(e) }, emptyMap(), FilaOffline(FilaEmMemoria()), null,
            relogio = { inicio + e.testScheduler.currentTime }, hoje = LocalDate.of(2026, 12, 22),
            trilho = StandardTestDispatcher(e.testScheduler), totais = guardado,
        )
        e.advanceTimeBy(1_000)
        assertTrue(s.estado.value.cards.first { it.numeroPulseira == 43 }.pontos < 1.0)
        e.cancel()
    }
    @Test fun `aula retomada depois de finalizada continua com os totais do banco`() {
        val doBanco = TotaisAluna(calorias = 120.0, pontos = 30.0, segundosAlvo = 600, segundosAtivos = 900,
            segundosPorZona = Zona.entries.associateWith { if (it == Zona.Z4) 600 else 75 })
        val d = dados(StatusAula.EM_ANDAMENTO, iniciada = inicio).let { x ->
            x.copy(participantes = x.participantes.map { if (it.pulseiraNumero == 43) it.copy(totais = doBanco) else it })
        }
        val e = TestScope(StandardTestDispatcher())
        val s = SessaoAula(
            e, d, { leituras(e) }, emptyMap(), FilaOffline(FilaEmMemoria()), null,
            relogio = { inicio + 1_200_000 + e.testScheduler.currentTime }, hoje = LocalDate.of(2026, 12, 22),
            trilho = StandardTestDispatcher(e.testScheduler), totais = FilaEmMemoria(""),
        )
        e.advanceTimeBy(1_000)
        val c = s.estado.value.cards.first { it.numeroPulseira == 43 }
        assertTrue(c.pontos >= 30.0 && c.pontos < 31.0, "pontos ${c.pontos}")
        assertTrue(c.segundosAlvo >= 600)
        assertTrue(c.calorias >= 120.0)
        assertEquals(0.0, s.estado.value.cards.first { it.numeroPulseira == 44 }.pontos)
        e.cancel()
    }

    @Test fun `lerAula traz os totais da participacao`() {
        val json = ClienteSupabase.JSON_LEITOR.parseToJsonElement(
            """{"id":"a","sala_id":"s","status":"em_andamento","inicio_previsto":"2026-12-22T10:00:00Z","duracao_min":50,
               "iniciada_em":"2026-12-22T10:00:00Z","vagas":9,"tipo":{"nome":"SlimFit","zona_alvo":4,"pontos_por_zona":{"4":3}},
               "participantes":[
                 {"participacao_id":"p1","usuario_id":"u1","nome":"Ana","pulseira_id":"pu1","pulseira_numero":43,
                  "pontos":12.5,"calorias":80.1,"min_zona":{"1":0,"2":1,"3":2,"4":10,"5":0.5},"min_alvo":10,"min_ativos":13.5},
                 {"participacao_id":"p2","usuario_id":"u2","nome":"Bia","pulseira_id":"pu2","pulseira_numero":44,
                  "pontos":0,"calorias":0,"min_zona":{"1":0,"2":0,"3":0,"4":0,"5":0},"min_alvo":0,"min_ativos":0}]}"""
        ).obj
        val d = RepositorioTv.lerAula(json)
        val t = d.participantes[0].totais!!
        assertEquals(12.5, t.pontos)
        assertEquals(600, t.segundosPorZona[Zona.Z4])
        assertEquals(30, t.segundosPorZona[Zona.Z5])
        assertEquals(810, t.segundosAtivos)
        assertEquals(null, d.participantes[1].totais)
    }

    // ------------------------------------------------ rodada de testes (D75)

    private fun sessao(e: TestScope, relogio: () -> Long = { inicio + e.testScheduler.currentTime }, fila: FilaOffline = FilaOffline(FilaEmMemoria()),
                       guardado: ArmazenamentoFila? = null, d: DadosAula = dados(), leituras: Flow<LeituraPulseira> = leituras(e)) =
        SessaoAula(e, d, { leituras }, emptyMap(), fila, null, relogio = relogio, hoje = LocalDate.of(2026, 12, 22),
            trilho = StandardTestDispatcher(e.testScheduler), totais = guardado).also { e.runCurrent() }

    @Test fun `a TV acerta o relogio no meio da aula e nada para`() {
        val e = TestScope(StandardTestDispatcher())
        var salto = 0L
        val r = br.com.slimfit.pulse.aula.RelogioAula({ inicio + e.testScheduler.currentTime + salto }, { e.testScheduler.currentTime })
        r.prender()
        val s = sessao(e, r::agora, leituras = flow { while (true) { emit(LeituraPulseira(IdSensor.Ble("AA:00:00:00:00:43"), if (salto == 0L) 150 else 140, r.agora())); delay(1000) } })
        s.iniciar()
        e.advanceTimeBy(600_500)
        val antes = s.estado.value.cards.first { it.numeroPulseira == 43 }
        salto = -40 * 60_000L
        e.advanceTimeBy(600_000)
        val c = s.estado.value.cards.first { it.numeroPulseira == 43 }
        e.cancel()
        assertEquals(140, c.bpm)
        assertTrue(c.segundosAtivos >= antes.segundosAtivos + 590, "ativos ${antes.segundosAtivos} -> ${c.segundosAtivos}")
        assertEquals(1_200, s.estado.value.decorridoMs / 1000)
        r.soltar()
        assertEquals(inicio + e.testScheduler.currentTime + salto, r.agora())
    }

    @Test fun `mesmo numero com outro sensor mantem os totais`() {
        val e = TestScope(StandardTestDispatcher())
        val s = sessao(e)
        s.iniciar()
        e.advanceTimeBy(600_500)
        val antes = s.estado.value.cards.first { it.numeroPulseira == 43 }.pontos
        s.trocarPulseiras(listOf(43 to part(43, "BB:00:00:00:00:43", "Ana Teste")))
        e.advanceTimeBy(1_000)
        val depois = s.estado.value.cards.first { it.numeroPulseira == 43 }.pontos
        e.cancel()
        assertTrue(antes > 20)
        assertEquals(antes, depois, 0.2)
    }

    @Test fun `duas alunas trocam de pulseira entre si e cada uma fica com o que fez`() {
        val e = TestScope(StandardTestDispatcher())
        val fila = FilaOffline(FilaEmMemoria())
        val s = sessao(e, fila = fila)
        s.iniciar()
        e.advanceTimeBy(600_500)
        s.trocarPulseiras(listOf(43 to part(44, null, "Ana Teste").copy(participacaoId = "part-43", usuarioId = "u-43"), 44 to part(43, "AA:00:00:00:00:43", "Bia Teste").copy(participacaoId = "part-44", usuarioId = "u-44")))
        e.advanceTimeBy(300_000)
        s.finalizar()
        e.advanceTimeBy(3_000)
        e.cancel()
        val fim = mutableListOf<Operacao>()
        kotlinx.coroutines.runBlocking { fila.enviar { fim += it } }
        val r = (fim.last() as Operacao.Finalizar).resultados.associateBy { it.participacaoId }
        assertEquals(10.0, r.getValue("part-43").minAtivos, 0.3)
        assertEquals(5.0, r.getValue("part-44").minAtivos, 0.3)
        assertEquals("u-43", r.getValue("part-43").usuarioId)
    }

    @Test fun `os totais ficam no aparelho depois do fim, para a aula voltar se o banco recusar`() {
        val guardado = FilaEmMemoria()
        val e = TestScope(StandardTestDispatcher())
        val fila = FilaOffline(FilaEmMemoria())
        var noAviso = false
        val s = sessao(e, guardado = guardado, fila = fila)
        s.iniciar()
        e.advanceTimeBy(600_500)
        s.finalizar(aoGuardar = { noAviso = fila.temFinalizar("aula-1") })
        e.advanceTimeBy(3_000)
        val pontos = s.estado.value.cards.first { it.numeroPulseira == 43 }.pontos
        e.cancel()
        assertTrue(noAviso)

        val e2 = TestScope(StandardTestDispatcher())
        val volta = sessao(e2, { inicio + 660_000 + e2.testScheduler.currentTime }, guardado = guardado, d = dados(StatusAula.EM_ANDAMENTO, iniciada = inicio), leituras = kotlinx.coroutines.flow.emptyFlow())
        e2.advanceTimeBy(1_000)
        assertEquals(pontos, volta.estado.value.cards.first { it.numeroPulseira == 43 }.pontos, 0.01)
        e2.cancel()

        // Recomeçada do zero depois disso: o que ficou guardado não vale mais.
        val e3 = TestScope(StandardTestDispatcher())
        val zero = sessao(e3, { inicio + 720_000 + e3.testScheduler.currentTime }, guardado = guardado, d = dados(StatusAula.EM_ANDAMENTO, iniciada = inicio + 700_000), leituras = kotlinx.coroutines.flow.emptyFlow())
        e3.advanceTimeBy(1_000)
        assertEquals(0.0, zero.estado.value.cards.first { it.numeroPulseira == 43 }.pontos)
        e3.cancel()
    }

    @Test fun `sensor vinculado no meio da aula - o aviso some e o batimento chega`() {
        val escopo = TestScope(StandardTestDispatcher())
        val daBia = flow {
            while (true) { emit(LeituraPulseira(IdSensor.Ble("AA:00:00:00:00:44"), 140, inicio + escopo.testScheduler.currentTime)); delay(1000) }
        }
        val s = SessaoAula(
            escopo, dados(), { daBia }, emptyMap(), FilaOffline(FilaEmMemoria()), "rec-1",
            relogio = { inicio + escopo.testScheduler.currentTime }, hoje = LocalDate.of(2026, 12, 22), trilho = StandardTestDispatcher(escopo.testScheduler),
        )
        fun card(n: Int) = s.estado.value.cards.first { it.numeroPulseira == n }
        escopo.runCurrent()
        s.iniciar()
        escopo.advanceTimeBy(5_000)
        assertTrue(card(44).semSensor && card(44).bpm == null)
        assertTrue(!card(43).semSensor, "tem sensor, só não chegou sinal")
        s.trocarPulseiras(listOf(44 to part(44, "AA:00:00:00:00:44", "Bia Teste")))
        escopo.advanceTimeBy(5_000)
        assertEquals(140, card(44).bpm)
        assertTrue(!card(44).semSensor)
        escopo.cancel()
    }
}
