package br.com.slimfit.pulse.receiver

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DescobertaBleTest {
    @Test
    fun `aceita quem anuncia 0x180D mesmo sem nome`() {
        assertTrue(DescobertaBle.pareceMonitorCardiaco(null, anunciaHeartRate = true))
    }

    @Test
    fun `aceita nomes de pulseiras conhecidas sem o UUID no anuncio`() {
        assertTrue(DescobertaBle.pareceMonitorCardiaco("COOSPO HW9 123456", false))
        assertTrue(DescobertaBle.pareceMonitorCardiaco("hw9 0A1B", false))
        assertTrue(DescobertaBle.pareceMonitorCardiaco("Polar H10 ABCD", false))
    }

    @Test
    fun `ignora outros aparelhos`() {
        assertFalse(DescobertaBle.pareceMonitorCardiaco(null, false))
        assertFalse(DescobertaBle.pareceMonitorCardiaco("JBL Flip 5", false))
        assertFalse(DescobertaBle.pareceMonitorCardiaco("Mi Smart Band", false))
    }

    @Test
    fun `barras de sinal na escala dos cards`() {
        assertEquals(3, DescobertaBle.barrasSinal(-55))
        assertEquals(2, DescobertaBle.barrasSinal(-75))
        assertEquals(1, DescobertaBle.barrasSinal(-90))
        assertEquals(3, DescobertaBle.barrasSinal(null))
    }
}
