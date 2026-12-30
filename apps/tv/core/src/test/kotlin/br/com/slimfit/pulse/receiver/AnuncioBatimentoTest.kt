package br.com.slimfit.pulse.receiver

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AnuncioBatimentoTest {
    private fun b(vararg v: Int) = v.map { it.toByte() }.toByteArray()
    private fun anuncio(vararg fabricante: Int) =
        b(2, 1, 6, 3, 3, 13, 24, 13, 9) + "COOSPO HW807".toByteArray() + b(fabricante.size + 1, 0xFF, *fabricante) + ByteArray(8)
    private fun ler(vararg fabricante: Int, nome: String? = "COOSPO HW807") = AnuncioBatimento.ler(nome, anuncio(*fabricante))

    @Test
    fun `os anuncios fotografados na sala`() {
        assertEquals(MedidaAnuncio(78, 33), ler(0, 0, 58, 0, 33, 78), "43")
        assertEquals(MedidaAnuncio(84, 65), ler(0, 0, 0, 0, 65, 84), "40")
        assertEquals(MedidaAnuncio(83, 50), ler(0, 0, 18, 0, 50, 83), "46")
        assertEquals(MedidaAnuncio(88, 59), ler(0, 0, 18, 0, 59, 88))
        assertEquals(MedidaAnuncio(89, 59), ler(0, 0, 18, 0, 59, 89))
        assertEquals(MedidaAnuncio(185, 100), ler(0, 0, 18, 0, 100, 185), "acima de 127 não vira negativo")
    }

    @Test
    fun `fora do braco continua lida, sem batimento`() = listOf(0, 12, 255).forEach { assertEquals(MedidaAnuncio(null, 59), ler(0, 0, 18, 1, 59, it)) }

    @Test
    fun `qualquer coisa diferente vai pela conexao`() {
        assertNull(ler(0, 0, 18, 0, 59))
        assertNull(ler(0, 0, 18, 0, 59, 88, nome = "COOSPO HW9"), "modelo ainda não medido")
        assertNull(ler(72, 19, 18, 0, 59, 88), "outro fabricante")
        assertNull(ler(0, 0, 18, 0, 130, 88), "bateria impossível")
        assertNull(ler(0, 0, 18, 0, 59, 88, nome = "Relógio"))
        assertNull(ler(0, 0, 18, 0, 59, 88, nome = null))
        assertNull(AnuncioBatimento.ler("COOSPO HW807", null))
    }
}
