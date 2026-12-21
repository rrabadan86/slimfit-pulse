package br.com.slimfit.pulse.dominio

import kotlin.math.max
import kotlin.math.roundToInt

enum class Sexo { F, M }

data class PerfilFisiologico(
    val idade: Int,
    val pesoKg: Double,
    val sexo: Sexo,
    /** FC máxima efetiva (manual da gestão ou Tanaka). */
    val fcMax: Int,
)

data class TipoAula(
    val nome: String,
    val zonaAlvo: Zona,
    /** Pontos por minuto em cada zona. Zonas ausentes valem 0. */
    val pontosPorMinuto: Map<Zona, Double>,
)

/** Fórmulas espelhadas de `packages/shared` (ver docs/DECISOES.md D3, D6). */
object Fisiologia {
    /** Tanaka: 208 − 0,7 × idade. */
    fun fcMaxTanaka(idade: Int): Int {
        require(idade in 1..119) { "idade inválida: $idade" }
        return (208 - 0.7 * idade).roundToInt()
    }

    fun percentual(bpm: Int, fcMax: Int): Double {
        require(fcMax > 0) { "fcMax deve ser positiva" }
        return bpm * 100.0 / fcMax
    }

    /** Keytel et al. (2005), sem VO2máx. kcal/min, nunca negativo. */
    fun kcalPorMinutoKeytel(bpm: Int, perfil: PerfilFisiologico): Double {
        val (idade, peso, sexo) = Triple(perfil.idade, perfil.pesoKg, perfil.sexo)
        val kj = when (sexo) {
            Sexo.M -> -55.0969 + 0.6309 * bpm + 0.1988 * peso + 0.2017 * idade
            Sexo.F -> -20.4022 + 0.4472 * bpm - 0.1263 * peso + 0.074 * idade
        }
        return max(0.0, kj / 4.184)
    }
}
