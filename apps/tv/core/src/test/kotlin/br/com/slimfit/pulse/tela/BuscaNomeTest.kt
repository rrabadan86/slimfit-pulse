package br.com.slimfit.pulse.tela

import kotlin.test.Test
import kotlin.test.assertEquals

class BuscaNomeTest {
    private val nomes = listOf("Ana Paula Souza", "Bruna Corrêa", "Júlia Maria Anjos", "Mariana Lima")
    private fun acha(t: String) = BuscaNome.filtrar(nomes, t) { it }

    @Test fun `ignora acentos e maiusculas`() {
        assertEquals(listOf("Bruna Corrêa"), acha("CORREA"))
        assertEquals(listOf("Júlia Maria Anjos"), acha("julia"))
    }

    @Test fun `procura em qualquer palavra, primeiro nome na frente`() {
        assertEquals(listOf("Ana Paula Souza", "Júlia Maria Anjos"), acha("AN"))
        assertEquals(listOf("Ana Paula Souza"), acha("ANA S"))
        assertEquals(nomes, acha(" "))
        assertEquals(emptyList(), acha("XYZ"))
    }

    @Test fun `so acende letras que levam a alguem`() {
        assertEquals("ABCJLMPS".toSet(), BuscaNome.proximasLetras(nomes, "") { it })
        assertEquals(setOf('N'), BuscaNome.proximasLetras(nomes, "A") { it })
        assertEquals(setOf('P', 'S', 'A'), BuscaNome.proximasLetras(listOf("Ana Paula Souza"), "ANA ") { it })
    }
}
