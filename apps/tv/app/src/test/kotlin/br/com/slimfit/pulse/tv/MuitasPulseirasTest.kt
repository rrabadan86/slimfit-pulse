package br.com.slimfit.pulse.tv

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanRecord
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import br.com.slimfit.pulse.receiver.BleHeartRateReceiver
import br.com.slimfit.pulse.receiver.ConexoesBle
import br.com.slimfit.pulse.receiver.LeituraPulseira
import br.com.slimfit.pulse.tv.receiver.android.AndroidBleHeartRateReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.UUID

/** O receptor de verdade com um rádio de mentira: 10 pulseiras ligadas ao mesmo tempo, como na sala (D92). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MuitasPulseirasTest {
    private inner class Pulseira(val numero: Int, var pelaMetade: Int = 0, var muda: Int = 0, var noAnuncio: Int? = null) {
        private val terceiro = listOf<Byte>(0, 18, 58)[numero % 3]
        val anuncio get() = noAnuncio?.let { anuncio(-1, 0, 0, terceiro, 0, 59, it.toByte()) } ?: ANUNCIO
        val device: BluetoothDevice = adaptador.getRemoteDevice("C4:8A:1F:00:00:%02X".format(numero)).also { shadowOf(it).setName(if (noAnuncio != null) "COOSPO HW807" else "HW9") }
        val respondidas = mutableSetOf<BluetoothGatt>()
        var gatt: BluetoothGatt? = null
        val conectada get() = gatt?.let { !shadowOf(it).isClosed } == true
        val abertas get() = shadowOf(device).bluetoothGatts.filter { it !in respondidas && !shadowOf(it).isClosed }

        fun responder() = abertas.forEach { g ->
            respondidas += g
            if (muda > 0) { muda--; return@forEach }
            gatt = g
            val servico = if (pelaMetade > 0) { pelaMetade--; BluetoothGattService(BATERIA, 0) }
            else BluetoothGattService(BATIMENTO, 0).also { it.addCharacteristic(BluetoothGattCharacteristic(MEDIDA, 16, 1)) }
            shadowOf(g).addDiscoverableService(servico)
            shadowOf(g).gattCallback.onConnectionStateChange(g, BluetoothGatt.GATT_SUCCESS, BluetoothProfile.STATE_CONNECTED)
        }

        fun baterCoracao() {
            val g = gatt?.takeIf { conectada } ?: return
            val c = g.getService(BATIMENTO)?.getCharacteristic(MEDIDA) ?: return
            shadowOf(g).gattCallback.onCharacteristicChanged(g, c, byteArrayOf(0x06, 90))
        }
    }

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val adaptador: BluetoothAdapter = (app.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private val escopo = CoroutineScope(Dispatchers.Main)
    private lateinit var ble: AndroidBleHeartRateReceiver
    private var busca: Job? = null
    private var maisJuntas = 0
    private val leituras = mutableListOf<LeituraPulseira>()

    @Before
    fun preparar() {
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, true)
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        shadowOf(adaptador).setEnabled(true)
        ble = AndroidBleHeartRateReceiver(app, relogio = { SystemClock.elapsedRealtime() + 1_000_000 })
    }

    @After
    fun fechar() = escopo.cancel()

    private fun ligar(pulseiras: List<Pulseira>, segundos: Int) {
        if (busca == null) busca = escopo.launch { ble.leituras().collect { leituras += it } }
        repeat(segundos * 2) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
            maisJuntas = maxOf(maisJuntas, pulseiras.sumOf { it.abertas.size })
            pulseiras.forEach { it.responder(); it.baterCoracao() }
            val ouvintes = shadowOf(adaptador.bluetoothLeScanner).scanCallbacks.toList()
            pulseiras.filter { !it.conectada }.forEach { p -> ouvintes.forEach { it.onScanResult(1, ScanResult(p.device, p.anuncio, -60, 0)) } }
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
    }

    private fun comBatimento() = ble.dispositivos.value.filter { it.conectado && it.bpm == 90 }.map { it.sensor.chave.takeLast(2).toInt(16) }.sorted()

    @Test
    fun `dez ligadas juntas, tres respondem pela metade na primeira vez - todas mandam batimento`() {
        val todas = (40..49).map { Pulseira(it, pelaMetade = if (it in listOf(41, 42, 44)) 1 else 0) }
        ble.prioridade = { ConexoesBle.CADASTRADO }
        ligar(todas, 40)
        assertEquals((40..49).toList(), comBatimento())
        assertEquals("uma conexão por vez", 1, maisJuntas)
    }

    @Test
    fun `uma que nunca responde nao segura as outras`() {
        val todas = listOf(Pulseira(40, muda = 99)) + (41..44).map { Pulseira(it) }
        ble.prioridade = { if (it.endsWith("28")) ConexoesBle.NA_AULA else ConexoesBle.CADASTRADO }
        ligar(todas, 60)
        assertEquals((41..44).toList(), comBatimento())
        val muda = ble.dispositivos.value.single { it.sensor.chave.endsWith("28") }
        assertTrue("aparece como ligada, com o motivo: $muda", !muda.conectado && muda.falhas > 0)
    }

    @Test
    fun `desconhecida sem batimentos sai da lista, e volta quando ganha numero`() {
        val p = Pulseira(60, pelaMetade = 3)
        ligar(listOf(p), 25)
        assertEquals(emptyList<Int>(), ble.dispositivos.value.map { it.sensor.chave })
        ble.prioridade = { ConexoesBle.CADASTRADO }
        ligar(listOf(p), 25)
        assertEquals(listOf(60), comBatimento())
    }

    @Test
    fun `doze HW807 sao lidas pelo anuncio, sem nenhuma conexao, e a HW9 conecta`() {
        val hw807 = (40..51).map { Pulseira(it, noAnuncio = 90 + it) }
        ble.prioridade = { ConexoesBle.CADASTRADO }
        ligar(hw807 + Pulseira(52), 10)
        val vistas = ble.dispositivos.value.associateBy { it.sensor.chave.takeLast(2).toInt(16) }
        (40..51).forEach { n -> vistas.getValue(n).run { assertTrue(conectado && semConexao); assertEquals(90 + n, bpm); assertEquals(59, bateriaPct) } }
        assertTrue(vistas.getValue(52).run { conectado && !semConexao && bpm == 90 })
        assertEquals("nenhuma conexão", 0, hw807.sumOf { shadowOf(it.device).bluetoothGatts.size })
        // Batimento de mais de 127, um por segundo, chega à aula.
        val da51 = leituras.filter { it.sensor.chave.endsWith("33") }
        assertTrue("${da51.size} em 10 s", da51.size in 8..11 && da51.all { it.bpm == 141 })
    }

    @Test
    fun `HW807 que comeca sem o batimento no anuncio nao gasta conexao`() {
        val p = Pulseira(46)
        shadowOf(p.device).setName("COOSPO HW807")
        ble.prioridade = { ConexoesBle.CADASTRADO }
        ligar(listOf(p), 2)
        p.noAnuncio = 83
        ligar(listOf(p), 5)
        assertEquals(83, ble.dispositivos.value.single().bpm)
        assertEquals(0, shadowOf(p.device).bluetoothGatts.size)
    }

    @Test
    fun `no meio de uma tentativa de conexao que nao responde, o anuncio assume`() {
        val p = Pulseira(43, muda = 99)
        shadowOf(p.device).setName("COOSPO HW807")
        ble.prioridade = { ConexoesBle.CADASTRADO }
        ligar(listOf(p), 6)
        assertEquals("tentando", 1, p.device.let { shadowOf(it).bluetoothGatts.count { g -> !shadowOf(g).isClosed } })
        p.noAnuncio = 78
        ligar(listOf(p), 2)
        assertTrue(ble.dispositivos.value.single().run { conectado && semConexao && bpm == 78 })
        assertEquals("tentativa fechada", 0, shadowOf(p.device).bluetoothGatts.count { !shadowOf(it).isClosed })
    }

    @Test
    fun `lida pelo anuncio que se cala vira desligada, e sem medir mostra sem contato`() {
        val p = Pulseira(44, noAnuncio = 88)
        ble.prioridade = { ConexoesBle.CADASTRADO }
        ligar(listOf(p), 5)
        p.noAnuncio = 0
        ligar(listOf(p), 3)
        assertTrue(ble.dispositivos.value.single().run { conectado && semContato && bpm == null })
        ligar(emptyList(), 12)
        assertTrue(ble.dispositivos.value.single().run { !conectado && bpm == null })
        ligar(emptyList(), 25)
        assertEquals(emptyList<Any>(), ble.dispositivos.value)
    }

    @Test
    fun `teste sem conectar solta a pulseira, le o que ela transmite e depois reconecta`() {
        val todas = listOf(Pulseira(43), Pulseira(44))
        ble.prioridade = { ConexoesBle.CADASTRADO }
        ligar(todas, 10)
        assertEquals(listOf(43, 44), comBatimento())
        ble.testarSemConectar(todas[1].device.address)
        ligar(todas, 20)
        assertEquals("só ela fica solta", listOf(43), comBatimento())
        val r = ble.teste.value!!
        assertEquals(90, r.referencia)
        assertEquals(listOf("campo FF, posição 3"), r.palpites)
        ble.testarSemConectar(null)
        ligar(todas, 10)
        assertEquals(listOf(43, 44), comBatimento())
        assertEquals(null, ble.teste.value)
    }

    private companion object {
        fun anuncio(vararg campo: Byte) =
            ScanRecord::class.java.getMethod("parseFromBytes", ByteArray::class.java).invoke(null, byteArrayOf(campo.size.toByte(), *campo)) as ScanRecord
        val ANUNCIO = anuncio(-1, 72, 19, 91)

        val BATIMENTO: UUID = UUID.fromString(BleHeartRateReceiver.UUID_HEART_RATE_SERVICE)
        val MEDIDA: UUID = UUID.fromString(BleHeartRateReceiver.UUID_HEART_RATE_MEASUREMENT)
        val BATERIA: UUID = UUID.fromString(BleHeartRateReceiver.UUID_BATTERY_SERVICE)
    }
}
