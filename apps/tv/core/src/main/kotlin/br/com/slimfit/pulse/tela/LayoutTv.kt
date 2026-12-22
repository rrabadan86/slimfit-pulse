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

    /**
     * Nome curto de cada aluna da turma: só o primeiro; quando repete, com a inicial do
     * próximo nome ("Ana P.", "Ana C.") e, se ainda empatar, com o último ("Ana Souza").
     */
    fun nomesCurtos(nomes: List<String>): List<String> {
        val partes = nomes.map { n -> n.trim().split(Regex("\\s+")).filter { it.lowercase() !in PARTICULAS } }
        fun repetidos(l: List<String>) = l.groupingBy { it.lowercase() }.eachCount().filterValues { it > 1 }.keys
        val primeiro = partes.map { it.firstOrNull().orEmpty() }
        val rep1 = repetidos(primeiro)
        val comInicial = partes.mapIndexed { i, p -> if (primeiro[i].lowercase() in rep1 && p.size > 1) "${p[0]} ${p[1].take(1).uppercase()}." else primeiro[i] }
        val rep2 = repetidos(comInicial)
        return partes.mapIndexed { i, p -> if (comInicial[i].lowercase() in rep2 && p.size > 1) "${p[0]} ${p.last()}" else comInicial[i] }
    }

    private val PARTICULAS = setOf("de", "da", "do", "das", "dos", "e")

    /** Pulseiras em faixas, para caber: 41, 42, 43, 47 → "41–43 · 47". */
    fun faixas(numeros: List<Int>): String {
        val grupos = mutableListOf<MutableList<Int>>()
        for (n in numeros.sorted()) if (grupos.lastOrNull()?.last() == n - 1) grupos.last() += n else grupos += mutableListOf(n)
        return grupos.joinToString(" · ") { g -> if (g.size > 2) "${g.first()}–${g.last()}" else g.joinToString(" · ") }
    }

    fun kcal(v: Double): String = "${v.roundToInt()} kcal"
}
