package br.com.slimfit.pulse.dominio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ZonaTest {
    @Test
    fun `limites inferiores inclusivos`() {
        assertNull(Zona.porPercentual(49.9))
        assertEquals(Zona.Z1, Zona.porPercentual(50.0))
        assertEquals(Zona.Z1, Zona.porPercentual(59.99))
        assertEquals(Zona.Z2, Zona.porPercentual(60.0))
        assertEquals(Zona.Z3, Zona.porPercentual(70.0))
        assertEquals(Zona.Z4, Zona.porPercentual(89.99))
        assertEquals(Zona.Z5, Zona.porPercentual(90.0))
        assertEquals(Zona.Z5, Zona.porPercentual(115.0))
        assertNull(Zona.porPercentual(Double.NaN))
    }

    @Test
    fun `texto do card e faixa`() {
        assertEquals("ZONA 4 · INTENSA", Zona.Z4.texto)
        assertEquals("80–90%", Zona.Z4.faixa)
        assertEquals("90–100%", Zona.Z5.faixa)
    }
}

class FisiologiaTest {
    @Test
    fun tanaka() {
        assertEquals(187, Fisiologia.fcMaxTanaka(30))
        assertEquals(177, Fisiologia.fcMaxTanaka(45))
        assertFailsWith<IllegalArgumentException> { Fisiologia.fcMaxTanaka(0) }
    }

    @Test
    fun `keytel igual ao packages-shared`() {
        val f = PerfilFisiologico(35, 65.0, Sexo.F, 184)
        val m = PerfilFisiologico(35, 80.0, Sexo.M, 184)
        assertEquals(9.813, Fisiologia.kcalPorMinutoKeytel(150, f), 0.01)
        assertEquals(14.938, Fisiologia.kcalPorMinutoKeytel(150, m), 0.01)
        assertEquals(0.0, Fisiologia.kcalPorMinutoKeytel(40, PerfilFisiologico(20, 120.0, Sexo.F, 194)))
    }
}

class FiltroBatimentosTest {
    private fun s(seg: Int) = seg * 1000L

    @Test
    fun `descarta salto de 90 para 190 em 1 s`() {
        val f = FiltroBatimentos()
        assertTrue(f.aceitar(90, s(0)))
        assertTrue(f.aceitar(92, s(1)))
        assertFalse(f.aceitar(190, s(2)))
        assertEquals(92, f.valorEm(s(2)))
        assertTrue(f.aceitar(93, s(3)))
    }

    @Test
    fun `fora da faixa fisiologica`() {
        val f = FiltroBatimentos()
        assertFalse(f.aceitar(0, 0))
        assertFalse(f.aceitar(255, 0))
        assertNull(f.valorEm(0))
    }

    @Test
    fun `aceita novo patamar confirmado`() {
        val f = FiltroBatimentos()
        f.aceitar(80, s(0))
        assertFalse(f.aceitar(150, s(1)))
        assertFalse(f.aceitar(152, s(2)))
        assertTrue(f.aceitar(151, s(3)))
        assertEquals(151, f.valorEm(s(3)))
    }

    @Test
    fun `segura ate 10 s e depois fica sem sinal`() {
        val f = FiltroBatimentos()
        f.aceitar(140, s(0))
        assertEquals(140, f.valorEm(s(10)))
        assertNull(f.valorEm(s(11)))
    }

    @Test
    fun `ignora leitura fora de ordem`() {
        val f = FiltroBatimentos()
        f.aceitar(140, s(5))
        assertFalse(f.aceitar(141, s(4)))
    }
}
