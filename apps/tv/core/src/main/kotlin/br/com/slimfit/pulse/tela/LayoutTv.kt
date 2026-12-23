package br.com.slimfit.pulse.tela

import kotlin.math.roundToInt

/** Regras de layout da tela da TV sem dependência de Compose (testáveis na JVM). */
object LayoutTv {
    /** Colunas da grade pela quantidade de alunas: até 3, lado a lado; 4 → 2×2, 5–9 → 3, 10+ → 4. */
    fun colunasDaGrade(n: Int): Int = when {
        n <= 1 -> 1
        n <= 3 -> n
        n == 4 -> 2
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

    /** Aviso de pulseira ligada sem aluna: números só até três; acima disso, a contagem (D48). */
    fun semAluna(numeros: List<Int>): String = when (numeros.size) {
        1 -> "Pulseira ${numeros[0]} ligada sem aluna"
        2, 3 -> "Pulseiras ${numeros.dropLast(1).joinToString(", ")} e ${numeros.last()} ligadas sem aluna"
        else -> "${numeros.size} pulseiras ligadas sem aluna"
    }

    /** "07:00" → "7h", "18:15" → "18h15". */
    fun horaFalada(hora: String): String {
        val (h, m) = hora.split(':').let { it[0].trimStart('0').ifEmpty { "0" } to it.getOrElse(1) { "00" } }
        return if (m == "00") "${h}h" else "${h}h$m"
    }

    /** Contagem até a aula: "8:40"; null quando já passou da hora ou falta mais de uma hora. */
    fun contagem(inicioMs: Long, agoraMs: Long): String? {
        val s = Math.floorDiv(inicioMs - agoraMs + 999L, 1000L)
        return if (s in 1..3600) "%d:%02d".format(s / 60, s % 60) else null
    }

    /**
     * Pulseiras na tela de chegada: as da turma e as que ligaram entram sempre; as livres completam as vagas.
     * Em ordem de número, para cada uma ficar no seu lugar.
     */
    fun lugares(daTurma: List<Int>, ligadas: List<Int>, livres: List<Int>, vagas: Int): List<Int> {
        val certas = (daTurma + ligadas).distinct()
        val sobram = (vagas - certas.size).coerceAtLeast(0)
        return (certas + livres.filter { it !in certas }.sorted().take(sobram)).sorted()
    }

    /** Círculos em grade: colunas e tamanho para [n] caberem em [largura]×[altura], com [texto] embaixo de cada um. */
    fun circulos(n: Int, largura: Float, altura: Float, texto: Float, espaco: Float, maximo: Float, minColunas: Int = 1): Pair<Int, Float> =
        (minColunas..12).map { c ->
            val linhas = (n + c - 1) / c
            c to minOf(largura / c - espaco, altura / linhas.coerceAtLeast(1) - texto - espaco, maximo)
        }.maxByOrNull { it.second }!!

    /**
     * Quantos cards em cada fila do resultado, de cima para baixo (D65). As filas de cima têm menos: não sobra buraco no fim,
     * e as primeiras colocadas ganham os cards maiores.
     */
    fun filasResultado(n: Int): List<Int> {
        if (n <= 0) return emptyList()
        val colunas = when {
            n <= 3 -> n
            n == 4 -> 2
            n <= 9 -> 3
            n <= 16 -> 4
            else -> 5
        }
        val filas = (n + colunas - 1) / colunas
        return List(filas) { i -> n / filas + if (i >= filas - n % filas) 1 else 0 }
    }

    /** "Começa em 11 min" na última hora antes da aula; null fora disso. */
    fun faltam(inicioMs: Long, agoraMs: Long): String? {
        val min = Math.floorDiv(inicioMs - agoraMs + 59_999L, 60_000L)
        return when {
            min > 60 -> null
            min > 0 -> "Começa em $min min"
            else -> "Hora de começar"
        }
    }

    /** Colunas da escolha de pulseira: poucas opções viram botões maiores. */
    fun colunasPulseiras(n: Int): Int = when {
        n <= 3 -> 3
        n <= 8 -> 4
        n <= 10 -> 5
        else -> 6
    }

    /** Altura de cada linha para ocupar o espaço [total], entre [minima] e [maxima]; acima disso a lista rola. */
    fun alturaLinha(total: Float, linhas: Int, espaco: Float, minima: Float, maxima: Float): Float {
        val n = linhas.coerceAtLeast(1)
        return ((total - espaco * (n - 1)) / n).coerceIn(minima, maxima)
    }

    fun kcal(v: Double): String = "${v.roundToInt()} kcal"
}
