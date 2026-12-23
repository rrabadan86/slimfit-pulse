package br.com.slimfit.pulse.aula

import br.com.slimfit.pulse.dominio.PerfilFisiologico
import br.com.slimfit.pulse.dominio.Sexo
import br.com.slimfit.pulse.dominio.TipoAula
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.receiver.LeituraPulseira
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Regras do visual novo (D83 a D85). FC máx 200: 170 bpm = 85%, zona 4. */
class DesafioTest {
    private val tipo = TipoAula("SlimFit", Zona.Z4, mapOf(Zona.Z2 to 1.0, Zona.Z3 to 2.0, Zona.Z4 to 3.0, Zona.Z5 to 4.0))
    private fun aluna(n: Int, ficha: FichaAluna = FichaAluna()) = Participante(n, IdSensor.Simulado(n), "Aluna $n", PerfilFisiologico(30, 60.0, Sexo.F, 200), ficha = ficha)

    /** Aula em que cada segundo tem um bpm por aluna. */
    private inner class Aula(vararg val alunas: Participante, duracao: Int = 50) {
        val aula = AulaAoVivo(tipo, alunas.toList(), duracaoPrevistaMin = duracao).apply { iniciar(0) }
        var s = 0
        fun andar(segundos: Int, vararg bpm: Int?): EstadoAula {
            repeat(segundos) {
                s++
                alunas.forEachIndexed { i, p -> bpm[i]?.let { aula.registrar(LeituraPulseira(p.sensor, it, s * 1000L)) } }
            }
            return aula.estado(s * 1000L)
        }
    }

    @Test
    fun `limite avisa depois de 5 s acima e some apos 10 s de volta`() {
        val a = Aula(aluna(40, FichaAluna(limiteBpm = 130)))
        fun EstadoAula.card() = cards.single()
        assertEquals("No seu ritmo", a.andar(20, 124).card().frase)
        assertFalse(a.andar(3, 134).card().acimaDoLimite, "um pico curto não avisa")
        val c = a.andar(12, 134).card()
        assertTrue(c.acimaDoLimite)
        assertEquals("Baixe para 130", c.frase)
        val baixando = a.andar(5, 121).card()
        assertTrue(baixando.acimaDoLimite)
        assertEquals("Isso, continue", baixando.frase)
        val volta = a.andar(12, 121).card()
        assertFalse(volta.acimaDoLimite)
        assertEquals("No seu ritmo", volta.frase)
    }

    @Test
    fun `perto do limite avisa antes, sem piscar`() {
        val a = Aula(aluna(40, FichaAluna(limiteBpm = 130)))
        fun EstadoAula.card() = cards.single()
        assertFalse(a.andar(10, 124).card().pertoDoLimite)
        val perto = a.andar(1, 125).card()
        assertTrue(perto.pertoDoLimite && !perto.acimaDoLimite)
        assertEquals("Perto do limite", perto.frase)
        assertTrue(a.andar(3, 123).card().pertoDoLimite, "oscilar 2 bpm não apaga o aviso")
        assertFalse(a.andar(1, 121).card().pertoDoLimite)
        val passou = a.andar(8, 134).card()
        assertTrue(passou.acimaDoLimite && !passou.pertoDoLimite, "um aviso de cada vez")
        assertFalse(Aula(aluna(41)).andar(20, 170).card().pertoDoLimite, "quem não tem limite nunca recebe")
    }

    @Test
    fun `limite mudado no meio da aula vale na hora`() {
        val a = Aula(aluna(40))
        assertEquals("Suba 15%", a.andar(20, 130).cards.single().frase)
        a.aula.mudarLimite(40, 120)
        assertEquals("Baixe para 120", a.andar(8, 130).cards.single().frase)
        a.aula.mudarLimite(40, null)
        assertEquals("Suba 15%", a.andar(1, 130).cards.single().frase)
    }

    @Test
    fun `frase do card diz o que fazer`() {
        val a = Aula(aluna(40))
        assertEquals("Suba 5%", a.andar(10, 150).cards.single().frase)
        assertTrue(a.andar(76, 170).cards.single().frase.matches(Regex("No alvo 1:1\\d")))
        assertEquals("Alivie um pouco", a.andar(15, 184).cards.single().frase)
        fun f(final: Boolean, pts: Double, rec: Double?, lim: Int? = null) = Desafio.frase(75.0, Zona.Z3, Zona.Z4, 0, lim, false, false, 130, false, final, pts, rec)
        assertEquals("Suba 5%", f(false, 91.0, 100.0))
        assertEquals("Recorde em 9 pts", f(true, 91.0, 100.0))
        assertEquals("Recorde em 1 pt", f(true, 99.0, 100.0))
        assertEquals("Novo recorde!", f(true, 101.0, 100.0))
        assertEquals("Suba 5%", f(true, 80.0, 100.0))
        assertEquals("No seu ritmo", f(true, 99.0, 100.0, lim = 160), "quem tem limite não é empurrada para o recorde")
    }

    @Test
    fun `desafio do dia e meta da turma`() {
        assertEquals(listOf(20, 12, 24), listOf(50, 30, 60).map(Desafio::minutosNoAlvo))
        assertEquals(210, Desafio.metaDaTurma(listOf(80.0, 120.0)))
        assertEquals(315, Desafio.metaDaTurma(listOf(80.0, 120.0, null)), "a nova conta com a média das colegas")
        assertNull(Desafio.metaDaTurma(listOf(null, null)))
        assertNull(Desafio.metaDaTurma(emptyList()))
    }

    @Test
    fun `quem faltou sai da meta depois de 10 min`() {
        val h = FichaAluna(historico = HistoricoAluna(5, 100.0))
        val a = Aula(aluna(40, h), aluna(41, h))
        assertEquals(210, a.andar(60, 150, null).metaTurma)
        assertEquals(105, a.andar(9 * 60, 150, null).metaTurma)
    }

    @Test
    fun `todas no alvo pede 10 s juntas e espera 10 min para repetir`() {
        val a = Aula(aluna(40), aluna(41))
        assertNull(a.andar(60, 170, 150).todasEmMs)
        assertNull(a.andar(8, 170, 170).todasEmMs)
        val e = generateSequence { a.andar(1, 170, 170) }.take(8).first { it.todasEmMs != null }
        assertTrue(e.todasNoAlvo)
        assertTrue(a.andar(3, 170, 170).todasNoAlvo)
        assertFalse(a.andar(1, 170, 170).todasNoAlvo, "some depois de 4 s")
        val primeira = e.todasEmMs
        a.andar(20, 150, 150)
        assertEquals(primeira, a.andar(60, 170, 170).todasEmMs)
        assertTrue(a.andar(9 * 60, 170, 170).todasEmMs!! >= primeira!! + 600_000)
    }

    @Test
    fun `todas no alvo nao depende de quem tem limite nem cobre o aviso`() {
        val a = Aula(aluna(40), aluna(41), aluna(42, FichaAluna(limiteBpm = 130)))
        assertTrue(a.andar(18, 170, 170, 120).todasEmMs != null)
        val b = Aula(aluna(40), aluna(41), aluna(42, FichaAluna(limiteBpm = 130)))
        assertNull(b.andar(60, 170, 170, 150).todasEmMs)
        val sozinha = Aula(aluna(40))
        assertNull(sozinha.andar(60, 170).todasEmMs)
    }

    @Test
    fun `reta final sao os ultimos 5 min`() {
        val a = Aula(aluna(40), duracao = 10)
        assertNull(a.andar(299, 150).restanteMs)
        assertEquals(300_000, a.andar(1, 150).restanteMs)
        assertEquals(1_000, a.andar(299, 150).restanteMs)
        assertNull(a.andar(5, 150).restanteMs)
    }

    @Test
    fun `conquistas so com o que aconteceu`() {
        fun c(pts: Double, alvo: Int = 0, ativos: Int = 1200, rec: Double? = null, h: HistoricoAluna? = null, lim: Boolean = false) = Desafio.conquista(pts, alvo, ativos, rec, h, lim)
        assertNull(c(0.0, ativos = 0))
        assertEquals("Novo recorde: 101 pts", c(101.0, rec = 100.0, h = HistoricoAluna(9, 80.0, 90.0, 5)))
        assertEquals("Primeira aula", c(20.0, h = HistoricoAluna(0)))
        assertEquals("Melhor aula do mês", c(95.0, rec = 100.0, h = HistoricoAluna(9, 80.0, 90.0, 5)))
        assertEquals("6 semanas seguidas", c(50.0, rec = 100.0, h = HistoricoAluna(9, 80.0, 90.0, 5)))
        assertEquals("12 min no alvo", c(50.0, alvo = 12 * 60, h = HistoricoAluna(9, 80.0, 90.0, 1)))
        assertEquals("20 min de treino", c(50.0, alvo = 12 * 60, lim = true))
    }

    @Test
    fun `boas vindas`() {
        assertEquals("Hoje é a sua 9ª aula no mês", Desafio.boasVindas(8, HistoricoAluna(40)))
        assertEquals("Boa primeira aula!", Desafio.boasVindas(0, HistoricoAluna(0)))
        assertEquals("Boa aula!", Desafio.boasVindas(null, null))
    }
}
