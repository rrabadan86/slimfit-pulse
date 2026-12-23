package br.com.slimfit.pulse.tela

import kotlin.test.Test
import kotlin.test.assertEquals

class QuemCostumaVirTest {
    @Test
    fun `quem mais vem no horario aparece primeiro, o resto em ordem alfabetica`() {
        val turma = listOf(
            "Zélia" to mapOf("07:00" to 6), "Ana" to mapOf("19:00" to 9), "Érica" to emptyMap(), "Bia" to mapOf("07:00" to 2, "08:00" to 5), "Dora" to emptyMap(),
        )
        assertEquals(listOf("Zélia", "Bia", "Ana", "Dora", "Érica"), QuemCostumaVir.ordenar(turma, "07:00", { it.second }, { it.first }).map { it.first })
    }

    @Test
    fun `aula avulsa fora da grade usa o horario mais perto`() {
        assertEquals(3, QuemCostumaVir.vezes(mapOf("07:00" to 3, "08:00" to 5), "07:12"))
        assertEquals(0, QuemCostumaVir.vezes(mapOf("07:00" to 3), "sem hora"))
    }
}
