package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import br.com.slimfit.pulse.aula.PONTOS_HISTORICO

/** 6 pontos = 30 s de aula. */
private const val MIN_PONTOS_GRAFICO = 6

/** Bateria na cor do texto em volta; a carga é a barra de dentro. */
@Composable
fun IconeBateria(pct: Int?, cor: Color = LocalContentColor.current, modifier: Modifier = Modifier.size(28.dp, 16.dp)) {
    val nivel = (pct ?: 100).coerceIn(0, 100)
    Canvas(modifier.semantics { contentDescription = "Bateria ${pct?.let { "$it%" } ?: "desconhecida"}" }) {
        val u = size.width / 28f
        drawRoundRect(cor, Offset(1.5f * u, 1.5f * u), Size(21 * u, 13 * u), CornerRadius(3 * u), style = Stroke(2.5f * u))
        drawRect(cor, Offset(24.5f * u, 5 * u), Size(3 * u, 6 * u))
        drawRect(cor, Offset(5 * u, 5 * u), Size(maxOf(3f, 14f * nivel / 100f) * u, 6 * u))
    }
}

/** Sinal em três barras (18×14). Vermelho quando fraco ou ausente. */
@Composable
fun IconeSinal(nivel: Int) {
    val problema = nivel <= 1
    Canvas(Modifier.size(18.dp, 14.dp).semantics { contentDescription = "Sinal $nivel de 3" }) {
        val u = size.width / 18f
        val alturas = listOf(5f, 9f, 13f)
        alturas.forEachIndexed { i, h ->
            val ligada = nivel > i
            val cor = when {
                problema && i == 0 -> Cores.Problema
                ligada -> Cores.Texto
                else -> Cores.Borda
            }
            drawRoundRect(cor, Offset((1 + 6 * i) * u, (14 - h) * u), Size(4 * u, h * u), CornerRadius(1 * u))
        }
    }
}

/**
 * Mini gráfico dos últimos minutos (% da FC máx; nulos = sem sinal, interrompem a linha).
 * Só aparece a partir de [MIN_PONTOS_GRAFICO] pontos com sinal, para não virar um tracinho no início.
 */
@Composable
fun MiniGrafico(pontos: List<Double?>, cor: Color, modifier: Modifier = Modifier.size(150.dp, 22.dp)) {
    Canvas(modifier) {
        if (pontos.count { it != null } < MIN_PONTOS_GRAFICO) return@Canvas
        val passo = size.width / (PONTOS_HISTORICO - 1)
        val desloc = (PONTOS_HISTORICO - pontos.size) * passo
        fun y(p: Double) = size.height * (1f - ((p - 50.0) / 50.0).coerceIn(0.0, 1.0).toFloat())
        var caminho: Path? = null
        pontos.forEachIndexed { i, p ->
            if (p == null) {
                caminho?.let { drawPath(it, cor, style = Stroke(2.5f * density, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                caminho = null
            } else {
                val x = desloc + i * passo
                caminho = (caminho ?: Path().apply { moveTo(x, y(p)) }).apply { lineTo(x, y(p)) }
            }
        }
        caminho?.let { drawPath(it, cor, style = Stroke(2.5f * density, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}
