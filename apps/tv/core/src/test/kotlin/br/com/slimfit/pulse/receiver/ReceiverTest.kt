package br.com.slimfit.pulse.receiver

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class ProtocolosTest {
    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    @Test
    fun `BLE FC em uint8 sem campos extras`() {
        val m = Protocolos.decodificarHeartRateMeasurement(bytes(0x00, 72))
        assertEquals(72, m.bpm)
        assertNull(m.contatoComPele)
        assertNull(m.energiaKj)
        assertEquals(emptyList(), m.rrMs)
    }

    @Test
    fun `BLE FC uint16, contato, energia e RR`() {
        // flags: uint16 | contato detectado (0b11<<1) | energia | RR
        val m = Protocolos.decodificarHeartRateMeasurement(bytes(0x1F, 0x2C, 0x01, 0x10, 0x00, 0x00, 0x04))
        assertEquals(300, m.bpm)
        assertEquals(true, m.contatoComPele)
        assertEquals(16, m.energiaKj)
        assertEquals(listOf(1000.0), m.rrMs)
    }

    @Test
    fun `BLE sem contato e pacote curto`() {
        assertEquals(false, Protocolos.decodificarHeartRateMeasurement(bytes(0x04, 60)).contatoComPele)
        assertFailsWith<IllegalArgumentException> { Protocolos.decodificarHeartRateMeasurement(bytes(0x01, 60)) }
    }

    @Test
    fun `ANT+ HRM pagina 4 e pagina 7 com bateria`() {
        val p4 = Protocolos.decodificarAntHrm(bytes(0x84, 0, 0, 0, 0x10, 0x20, 33, 151))
        assertEquals(4, p4.pagina)
        assertEquals(151, p4.bpm)
        assertEquals(33, p4.contagemBatimentos)
        assertNull(p4.bateriaPct)
        val p7 = Protocolos.decodificarAntHrm(bytes(0x07, 76, 0, 0, 0, 0, 34, 150))
        assertEquals(76, p7.bateriaPct)
        assertNull(Protocolos.decodificarAntHrm(bytes(0x07, 0xFF, 0, 0, 0, 0, 34, 150)).bateriaPct)
    }
}

class ColetaMultiplaTest {
    private class Fixo(override val nome: String, private val itens: List<LeituraPulseira>) : HeartRateReceiver {
        override val tipo = TipoReceptor.ANT_USB
        override val estado: StateFlow<EstadoReceptor> = MutableStateFlow(EstadoReceptor.Ativo(1))
        override fun leituras(): Flow<LeituraPulseira> = itens.asFlow()
    }

    @Test
    fun `junta pontos de coleta e usa a leitura mais recente por pulseira`() = runTest {
        val a = IdSensor.Ant(1001)
        val b = IdSensor.Ant(1002)
        val r1 = Fixo("usb0", listOf(LeituraPulseira(a, 120, 1000), LeituraPulseira(a, 122, 2000), LeituraPulseira(b, 90, 1000)))
        val r2 = Fixo("usb1", listOf(LeituraPulseira(a, 120, 1000), LeituraPulseira(b, 91, 1500)))
        val saida = mesclarReceptores(listOf(r1, r2)).toList()
        val deA = saida.filter { it.sensor == a }.map { it.timestampMs }
        assertEquals(deA, deA.distinct().sorted(), "sem duplicadas nem regressão no tempo")
        assertEquals(1500L, saida.last { it.sensor == b }.timestampMs)
    }
}

class StubsTest {
    @Test
    fun `stubs se declaram indisponiveis e falham ao coletar`() = runTest {
        for (r in listOf(BleHeartRateReceiver(), AntRadioServiceReceiver(), AntUsbReceiver())) {
            assertIs<EstadoReceptor.Indisponivel>(r.estado.value)
            assertFailsWith<NotImplementedError> { r.leituras().toList() }
        }
    }

    @Test
    fun `chaves de sensor estaveis`() {
        assertEquals("ant:12345", IdSensor.Ant(12345).chave)
        assertEquals("ble:AA:BB:CC:00:11:22", IdSensor.Ble("aa:bb:cc:00:11:22").chave)
    }
}
