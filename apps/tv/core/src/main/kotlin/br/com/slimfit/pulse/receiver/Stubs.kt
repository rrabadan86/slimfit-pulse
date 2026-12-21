package br.com.slimfit.pulse.receiver

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow

/*
 * Stubs documentados dos receptores reais. As implementações dependem de APIs
 * Android (Bluetooth, USB host, binding de serviço) e por isso ficam no módulo :app,
 * com este mesmo contrato. O BLE já está implementado em
 * `apps/tv/app/.../receiver/android/AndroidBleHeartRateReceiver.kt`; este stub fica
 * só para a JVM (pré-visualização e testes). Os de ANT+ continuam indisponíveis e
 * `leituras()` falha com NotImplementedError.
 */

private fun naoImplementado(nome: String): Flow<LeituraPulseira> = flow {
    throw NotImplementedError("$nome ainda não implementado — use o SimulatedReceiver")
}

/**
 * Bluetooth LE, perfil padrão Heart Rate (serviço 0x180D) — como a TV box recebe hoje.
 *
 * Implementação real: `AndroidBleHeartRateReceiver` no módulo :app. Roteiro seguido:
 * 1. Permissões: BLUETOOTH_SCAN + BLUETOOTH_CONNECT (Android 12+) ou ACCESS_FINE_LOCATION (≤ 11).
 * 2. `BluetoothLeScanner.startScan` sem filtro de hardware; aceita quem anuncia 0x180D ou tem
 *    nome conhecido ([DescobertaBle.pareceMonitorCardiaco]) — algumas pulseiras não anunciam o UUID.
 * 3. Para cada pulseira (no futuro, só as cadastradas em `pulseiras.ble_id`), `connectGatt`,
 *    habilitar notificações em 0x2A37 (descritor CCCD 0x2902) e ler a bateria em 0x180F/0x2A19.
 * 4. Cada notificação → [Protocolos.decodificarHeartRateMeasurement] → [LeituraPulseira]
 *    com `rssiDbm` de `readRemoteRssi`.
 * 5. Reconectar quando a pulseira volta a anunciar. Limite prático: ~7–9 conexões GATT
 *    simultâneas por chip — testar na TV box Intelbras (fase 1 da SPEC).
 */
class BleHeartRateReceiver : HeartRateReceiver {
    private val _estado = MutableStateFlow<EstadoReceptor>(EstadoReceptor.Indisponivel("BLE ainda não implementado"))
    override val tipo = TipoReceptor.BLE
    override val nome = "Bluetooth (0x180D)"
    override val estado: StateFlow<EstadoReceptor> = _estado.asStateFlow()
    override fun leituras() = naoImplementado(nome)

    companion object {
        const val UUID_HEART_RATE_SERVICE = "0000180d-0000-1000-8000-00805f9b34fb"
        const val UUID_HEART_RATE_MEASUREMENT = "00002a37-0000-1000-8000-00805f9b34fb"
        const val UUID_BATTERY_SERVICE = "0000180f-0000-1000-8000-00805f9b34fb"
        const val UUID_BATTERY_LEVEL = "00002a19-0000-1000-8000-00805f9b34fb"
        const val UUID_DEVICE_INFO_SERVICE = "0000180a-0000-1000-8000-00805f9b34fb"
        const val UUID_SERIAL_NUMBER = "00002a25-0000-1000-8000-00805f9b34fb"
        const val UUID_FIRMWARE_REVISION = "00002a26-0000-1000-8000-00805f9b34fb"
        const val UUID_CCCD = "00002902-0000-1000-8000-00805f9b34fb"
    }
}

/**
 * ANT+ pelo ANT Radio Service (app "ANT Radio Service" + "ANT USB Service" da Garmin
 * instalados na TV box, com o pendrive Coospo RC401).
 *
 * Plano:
 * 1. Usar o ANT+ Plugin Lib (`com.dsi.ant.plugins.antplus`) — `AntPlusHeartRatePcc.requestAccess`
 *    em modo de busca múltipla (`MultiDeviceSearch`) para ouvir todas as pulseiras.
 * 2. Assinar `subscribeHeartRateDataEvent` (FC calculada) e `subscribeBatteryStatusEvent`.
 * 3. `IdSensor.Ant(antDeviceNumber)` identifica a pulseira.
 * Limitação: o serviço usa **um** pendrive; para dois pendrives use [AntUsbReceiver].
 * A biblioteca é distribuída pela thisisant.com e não vai no repositório.
 */
class AntRadioServiceReceiver : HeartRateReceiver {
    private val _estado = MutableStateFlow<EstadoReceptor>(EstadoReceptor.Indisponivel("ANT Radio Service ainda não implementado"))
    override val tipo = TipoReceptor.ANT_RADIO_SERVICE
    override val nome = "ANT+ (ANT Radio Service)"
    override val estado: StateFlow<EstadoReceptor> = _estado.asStateFlow()
    override fun leituras() = naoImplementado(nome)
}

/**
 * ANT+ direto pelo USB host, sem app da Garmin — necessário para dois pendrives em
 * extensores (cada um vira uma instância; junte com [mesclarReceptores]).
 *
 * Plano:
 * 1. `UsbManager`: encontrar sticks Dynastream (VID 0x0FCF; PID 0x1008 ANTUSB2, 0x1009 ANTUSB-m)
 *    e pedir permissão (intent-filter USB_DEVICE_ATTACHED para abrir sem diálogo).
 * 2. Protocolo serial ANT (sync 0xA4, tamanho, id, dados, checksum XOR): reset (0x4A),
 *    set network key (0x46) com a chave de rede ANT+, assign channel (0x42) em modo
 *    "receive only", channel id (0x51) com device number 0 + device type 120 (HRM)
 *    para escutar qualquer pulseira, período 8070, frequência RF 57 (2457 MHz),
 *    habilitar extended messages (0x66) para receber o device number em cada pacote,
 *    abrir em modo "scan contínuo" (0x5B).
 * 3. Cada broadcast (0x4E) → [Protocolos.decodificarAntHrm] + device number estendido.
 * A chave de rede ANT+ é licenciada pela Garmin: vem da configuração da TV, nunca do repositório.
 */
class AntUsbReceiver(private val idPendrive: String = "usb0") : HeartRateReceiver {
    private val _estado = MutableStateFlow<EstadoReceptor>(EstadoReceptor.Indisponivel("ANT+ USB ainda não implementado"))
    override val tipo = TipoReceptor.ANT_USB
    override val nome = "ANT+ USB ($idPendrive)"
    override val estado: StateFlow<EstadoReceptor> = _estado.asStateFlow()
    override fun leituras() = naoImplementado(nome)

    companion object {
        const val VID_DYNASTREAM = 0x0FCF
        const val PID_ANTUSB2 = 0x1008
        const val PID_ANTUSB_M = 0x1009
        const val TIPO_DISPOSITIVO_HRM = 120
        const val PERIODO_CANAL_HRM = 8070
        const val FREQUENCIA_RF_ANTPLUS = 57
    }
}
