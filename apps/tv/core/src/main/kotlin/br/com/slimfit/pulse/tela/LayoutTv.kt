package br.com.slimfit.pulse.tela

import kotlin.math.roundToInt

/** Regras de layout da tela da TV sem dependência de Compose (testáveis na JVM). */
object LayoutTv {
    /** Colunas da grade pela quantidade de alunas: 1 → 1, 2–4 → 2, 5–9 → 3, 10+ → 4. */
    fun colunasDaGrade(n: Int): Int = when {
        n <= 1 -> 1
        n <= 4 -> 2
        n <= 9 -> 3
        else -> 4
    }

    /** Posição (0–1) no medidor de 50% a 100% da FC máxima. */
    fun fracaoMedidor(pct: Double): Float = ((pct - 50.0) / 50.0).coerceIn(0.0, 1.0).toFloat()

    /** Cronômetro crescente: "07:05" ou "1:02:09". */
    fun cronometro(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    fun kcal(v: Double): String = "${v.roundToInt()} kcal"
}
