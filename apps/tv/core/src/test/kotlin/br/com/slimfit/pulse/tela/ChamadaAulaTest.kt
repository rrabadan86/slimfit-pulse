package br.com.slimfit.pulse.tela

import br.com.slimfit.pulse.nuvem.EstadoVez
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class ChamadaAulaTest {
    private val fuso = ZoneId.of("America/Sao_Paulo")
    /** Terça, 22/12/2026, no horário de Goiânia. */
    private fun ms(hora: String, dia: Int = 22) = Instant.parse("2026-12-%02dT%s:00-03:00".format(dia, hora)).toEpochMilli()
    private val sete = ms("07:00")

    @Test
    fun `nome com a hora falada`() {
        assertEquals("SlimFit das 7h", ChamadaAula.daHora("SlimFit", sete, fuso))
        assertEquals("SlimFit das 18h15", ChamadaAula.daHora("SlimFit", ms("18:15"), fuso))
        assertEquals("Funcional da 1h30", ChamadaAula.daHora("Funcional", ms("01:30"), fuso))
        assertEquals("SlimFit das 13h", ChamadaAula.daHora("SlimFit", ms("13:00"), fuso))
    }

    @Test
    fun `chegada - contagem, hora de comecar e em andamento`() {
        fun na(estado: EstadoVez, agora: Long, iniciada: Long? = null, inicio: Long = sete) = ChamadaAula.naChegada("SlimFit", estado, inicio, iniciada, agora, fuso)
        assertEquals("SlimFit das 7h começa em" to "8:40", na(EstadoVez.ABERTA, sete - 520_000))
        assertEquals("SlimFit das 7h" to "É hora!", na(EstadoVez.ABERTA, sete + 60_000))
        assertEquals("SlimFit das 7h em andamento há" to "12 min", na(EstadoVez.EM_ANDAMENTO, sete + 15 * 60_000, iniciada = sete + 3 * 60_000))
        assertEquals("0 min", na(EstadoVez.EM_ANDAMENTO, sete, iniciada = sete + 5_000).second, "o relógio da TV pode estar atrás do banco")
        assertEquals("SlimFit amanhã às" to "7h", na(EstadoVez.FECHADA, sete, inicio = ms("07:00", 23)))
    }

    @Test
    fun `dia - quanto falta para abrir, para comecar, ou qual e a proxima`() {
        fun no(estado: EstadoVez, agora: Long, abre: Long? = null, inicio: Long = sete) = ChamadaAula.noDia("SlimFit", estado, inicio, abre, agora, fuso)
        assertEquals("SlimFit das 7h abre em 13 min", no(EstadoVez.FECHADA, ms("06:32"), abre = ms("06:45")))
        assertEquals("A próxima é SlimFit hoje às 7h", no(EstadoVez.FECHADA, ms("05:00"), abre = ms("06:45")))
        assertEquals("A próxima é SlimFit amanhã às 7h", no(EstadoVez.FECHADA, sete, abre = ms("06:45", 23), inicio = ms("07:00", 23)))
        assertEquals("A próxima é SlimFit quinta-feira, 24/12 às 7h", no(EstadoVez.FECHADA, sete, abre = ms("06:45", 24), inicio = ms("07:00", 24)))
        assertEquals("SlimFit das 7h começa em 9 min", no(EstadoVez.ABERTA, sete - 520_000))
        assertEquals("SlimFit das 7h: é hora de começar", no(EstadoVez.ABERTA, sete))
        assertEquals("SlimFit das 7h em andamento", no(EstadoVez.EM_ANDAMENTO, sete + 1))
    }
}
