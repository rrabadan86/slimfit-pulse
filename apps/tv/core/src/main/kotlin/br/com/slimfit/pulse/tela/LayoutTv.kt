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

    /** Pedaço da área dos cards, de 0 a 1. */
    data class Lugar(val x: Float, val y: Float, val largura: Float, val altura: Float) {
        val meioX get() = x + largura / 2
        val meioY get() = y + altura / 2
    }

    /** Grade de [colunas]×[linhas] em que cada card grande ocupa [largura]×[altura] casas e os outros, uma. */
    private data class Grade(val colunas: Int, val linhas: Int, val largura: Int, val altura: Int)

    private fun gradeCom(n: Int, grandes: Int): Grade? = when (grandes) {
        1 -> when (n) {
            2 -> Grade(3, 1, 2, 1)
            3 -> Grade(3, 2, 2, 2)
            4 -> Grade(3, 3, 2, 3)
            5 -> Grade(4, 2, 2, 2)
            6 -> Grade(3, 3, 2, 2)
            7 -> Grade(4, 3, 2, 3)
            8, 9 -> Grade(4, 3, 2, 2)
            10 -> Grade(5, 3, 3, 2)
            11, 12 -> Grade(5, 3, 2, 2)
            else -> null
        }
        2 -> when (n) {
            3 -> Grade(5, 1, 2, 1)
            4 -> Grade(5, 2, 2, 2)
            5 -> Grade(5, 3, 2, 3)
            6 -> Grade(4, 3, 2, 2)
            8, 9 -> Grade(5, 3, 2, 2)
            10 -> Grade(4, 4, 2, 2)
            else -> null
        }
        else -> null
    }

    /**
     * Onde fica cada um dos [n] cards, na ordem deles (D90). Quem está em [grandes] passou do limite de bpm: cresce perto de onde
     * estava, e as outras vão para a vaga mais próxima. Com muitas ao mesmo tempo não sobra tela para crescer: fica a grade normal.
     */
    fun lugares(n: Int, grandes: Set<Int> = emptySet()): List<Lugar> {
        val colunas = colunasDaGrade(n)
        val linhas = (n + colunas - 1) / colunas
        val normal = List(n) { Lugar((it % colunas) / colunas.toFloat(), (it / colunas) / linhas.toFloat(), 1f / colunas, 1f / linhas) }
        val g = grandes.filter { it in 0 until n }.sorted()
        if (g.isEmpty() || g.size == n) return normal
        val outras = (0 until n) - g.toSet()
        fun custo(i: Int, l: Lugar): Float { val dx = (normal[i].meioX - l.meioX) * 2; val dy = normal[i].meioY - l.meioY; return dx * dx + dy * dy }

        val grade = gradeCom(n, g.size)
        val vagasGrandes: List<Lugar>
        val vagas: List<Lugar>
        if (grade != null) {
            fun bloco(c: Int, l: Int, larg: Int, alt: Int) = Lugar(c / grade.colunas.toFloat(), l / grade.linhas.toFloat(), larg / grade.colunas.toFloat(), alt / grade.linhas.toFloat())
            val cantos = (0..grade.linhas - grade.altura).flatMap { l -> (0..grade.colunas - grade.largura).map { c -> c to l } }
            fun lugar(p: Pair<Int, Int>) = bloco(p.first, p.second, grade.largura, grade.altura)
            fun livre(a: Pair<Int, Int>, b: Pair<Int, Int>) = kotlin.math.abs(a.first - b.first) >= grade.largura || kotlin.math.abs(a.second - b.second) >= grade.altura
            val escolhidos = if (g.size == 1) listOf(cantos.minBy { custo(g[0], lugar(it)) })
            else cantos.flatMap { a -> cantos.filter { livre(a, it) }.map { listOf(a, it) } }.minBy { (a, b) -> custo(g[0], lugar(a)) + custo(g[1], lugar(b)) }
            vagasGrandes = escolhidos.map(::lugar)
            vagas = (0 until grade.linhas).flatMap { l -> (0 until grade.colunas).map { it to l } }
                .filter { (c, l) -> escolhidos.none { (bc, bl) -> c in bc until bc + grade.largura && l in bl until bl + grade.altura } }
                .map { (c, l) -> bloco(c, l, 1, 1) }
        } else {
            // Sem um encaixe bom: as grandes numa fila em cima, as outras embaixo.
            if (g.size > 3 || g.size == 3 && n < 6) return normal
            val filas = if (outras.size <= 5) 1 else if (outras.size <= 10) 2 else 3
            val porFila = (outras.size + filas - 1) / filas
            val altura = 2f / (2 + filas)
            vagasGrandes = g.indices.map { Lugar(it / g.size.toFloat(), 0f, 1f / g.size, altura) }
            vagas = List(filas * porFila) { Lugar((it % porFila) / porFila.toFloat(), altura + (it / porFila) / (2f + filas), 1f / porFila, 1f / (2 + filas)) }
        }
        // Começa na ordem de leitura e troca de vaga enquanto alguém andar menos.
        val vagaDe = IntArray(vagas.size) { it }
        fun soma(k: Int, vaga: Int) = if (k < outras.size) custo(outras[k], vagas[vaga]) else 0f
        var mudou = true
        var voltas = 0
        while (mudou && voltas++ < 20) {
            mudou = false
            for (a in vagaDe.indices) for (b in a + 1 until vagaDe.size) {
                if (soma(a, vagaDe[b]) + soma(b, vagaDe[a]) < soma(a, vagaDe[a]) + soma(b, vagaDe[b]) - 1e-4f) { val t = vagaDe[a]; vagaDe[a] = vagaDe[b]; vagaDe[b] = t; mudou = true }
            }
        }
        return List(n) { i -> val k = g.indexOf(i); if (k >= 0) vagasGrandes[k] else vagas[vagaDe[outras.indexOf(i)]] }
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
     * Pulseiras na tela de chegada: as da turma e as que ligaram entram sempre. Enquanto há vaga, todas as livres aparecem, mesmo que
     * sejam mais que as vagas: a professora escolhe qualquer uma (D91). Turma cheia, nenhuma.
     * Em ordem de número, para cada uma ficar no seu lugar.
     */
    fun lugares(daTurma: List<Int>, ligadas: List<Int>, livres: List<Int>, vagas: Int): List<Int> {
        return (daTurma + ligadas + if (daTurma.size < vagas) livres else emptyList()).distinct().sorted()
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

    /** Altura de cada linha para ocupar o espaço [total], entre [minima] e [maxima]; acima disso a lista rola. */
    fun alturaLinha(total: Float, linhas: Int, espaco: Float, minima: Float, maxima: Float): Float {
        val n = linhas.coerceAtLeast(1)
        return ((total - espaco * (n - 1)) / n).coerceIn(minima, maxima)
    }

    fun kcal(v: Double): String = "${v.roundToInt()} kcal"
}
