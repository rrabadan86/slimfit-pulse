package br.com.slimfit.pulse.receiver

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.merge

/**
 * Vários pontos de coleta (SPEC → "Vários pontos de coleta"): com ANT+, todos os
 * receptores escutam todas as pulseiras. Junta as leituras pelo ID da pulseira e
 * descarta as que chegam mais velhas do que a última já repassada daquela pulseira.
 */
fun mesclarReceptores(receptores: List<HeartRateReceiver>): Flow<LeituraPulseira> {
    require(receptores.isNotEmpty()) { "informe ao menos um receptor" }
    val ultimaPorSensor = HashMap<IdSensor, Long>()
    return merge(*receptores.map { it.leituras() }.toTypedArray()).filter { l ->
        synchronized(ultimaPorSensor) {
            val anterior = ultimaPorSensor[l.sensor]
            if (anterior != null && l.timestampMs <= anterior) {
                false
            } else {
                ultimaPorSensor[l.sensor] = l.timestampMs
                true
            }
        }
    }
}
