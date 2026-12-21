package br.com.slimfit.pulse.receiver

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Tecnologia de recepção, escolhida em Configurações da TV (SPEC → Hardware e receptor). */
enum class TipoReceptor { BLE, ANT_RADIO_SERVICE, ANT_USB, SIMULADO }

/**
 * Identificador interno da pulseira, como o receptor o enxerga. A gestão associa
 * cada um a um número (40–52) no cadastro por detecção.
 */
sealed interface IdSensor {
    /** Chave estável para guardar no banco (`pulseiras.ant_id` / `pulseiras.ble_id`). */
    val chave: String

    /** ANT+: número de dispositivo (16 bits) + extensão do transmission type (4 bits) = 20 bits. */
    data class Ant(val numeroDispositivo: Int) : IdSensor {
        override val chave get() = "ant:$numeroDispositivo"
    }

    /** BLE: endereço MAC (ou identificador estável) do periférico. */
    data class Ble(val endereco: String) : IdSensor {
        override val chave get() = "ble:${endereco.uppercase()}"
    }

    data class Simulado(val id: Int) : IdSensor {
        override val chave get() = "sim:$id"
    }
}

/** Uma leitura vinda de uma pulseira. */
data class LeituraPulseira(
    val sensor: IdSensor,
    val bpm: Int,
    /** Hora em que o receptor recebeu a leitura (epoch ms, relógio da TV). */
    val timestampMs: Long,
    /** Bateria em %, quando a pulseira informa (BLE 0x180F / ANT+ página 7). */
    val bateriaPct: Int? = null,
    /** Intensidade do sinal, quando o receptor informa. */
    val rssiDbm: Int? = null,
    /** Nome do receptor que ouviu (para diagnóstico de pontos de coleta). */
    val receptor: String = "",
    /** Número de série e firmware (BLE Device Information 0x180A), quando a pulseira informa. */
    val serie: String? = null,
    val firmware: String? = null,
)

sealed interface EstadoReceptor {
    data object Parado : EstadoReceptor
    data object Procurando : EstadoReceptor
    data class Ativo(val sensoresOuvidos: Int) : EstadoReceptor
    /** Hardware ausente ou permissão negada; a mensagem vai para a tela de Configurações. */
    data class Indisponivel(val motivo: String) : EstadoReceptor
    data class Erro(val mensagem: String) : EstadoReceptor
}

/**
 * Receptor plugável de frequência cardíaca. Implementações planejadas:
 *
 * | Classe                    | Tecnologia                                  | Situação     |
 * |---------------------------|---------------------------------------------|--------------|
 * | [SimulatedReceiver]       | simulador (9 alunas)                        | implementado |
 * | [BleHeartRateReceiver]    | Bluetooth LE, Heart Rate Service 0x180D     | stub         |
 * | [AntRadioServiceReceiver] | ANT+ pelo app ANT Radio Service (Garmin)    | stub         |
 * | [AntUsbReceiver]          | ANT+ direto pelo USB (1 ou 2 pendrives)     | stub         |
 *
 * Contrato:
 * - [leituras] é um Flow frio: coletar liga a recepção; cancelar a coleta desliga.
 * - Emite cada leitura recebida, sem filtrar picos (a limpeza é feita em
 *   `FiltroBatimentos`, igual para todos os receptores).
 * - Não lança exceção por pulseira fora de alcance; só por falha do próprio receptor.
 * - [estado] reflete o último estado conhecido, para a tela de Configurações → teste de sinal.
 */
interface HeartRateReceiver {
    val tipo: TipoReceptor
    val nome: String
    val estado: StateFlow<EstadoReceptor>
    fun leituras(): Flow<LeituraPulseira>
}
