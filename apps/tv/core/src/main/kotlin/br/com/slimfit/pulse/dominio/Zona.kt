package br.com.slimfit.pulse.dominio

/**
 * Zonas de frequência cardíaca (SPEC → "Zonas, pontos e calorias").
 * Mesmos limites e cores de `packages/shared/src/zonas.ts`.
 * Limite inferior inclusivo: 60% exato já é Z2.
 */
enum class Zona(
    val numero: Int,
    val nome: String,
    val rotulo: String,
    val minPct: Double,
    val maxPct: Double,
    /** Cor do card em ARGB. */
    val corArgb: Long,
) {
    Z1(1, "Muito leve", "MUITO LEVE", 50.0, 60.0, 0xFFCBD5E1),
    Z2(2, "Leve", "LEVE", 60.0, 70.0, 0xFF60A5FA),
    Z3(3, "Moderada", "MODERADA", 70.0, 80.0, 0xFF4ADE80),
    Z4(4, "Intensa", "INTENSA", 80.0, 90.0, 0xFFFB923C),
    Z5(5, "Máxima", "MÁXIMA", 90.0, 100.0, 0xFFDC2626);

    /** Texto principal do card: "ZONA 4 · INTENSA". */
    val texto: String get() = "ZONA $numero · $rotulo"

    /** "80–90%". */
    val faixa: String get() = "${minPct.toInt()}–${maxPct.toInt()}%"

    companion object {
        /** Abaixo de 50% da FC máx não há zona. Acima de 100% continua Z5. */
        fun porPercentual(pct: Double): Zona? {
            if (pct.isNaN() || pct < Z1.minPct) return null
            return entries.last { pct >= it.minPct }
        }

        fun porNumero(n: Int): Zona = entries.first { it.numero == n }
    }
}
