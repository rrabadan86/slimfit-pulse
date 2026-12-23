package br.com.slimfit.pulse.tv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.slimfit.pulse.dominio.Zona

/*
 * Tudo aqui muda só posição, escala, opacidade ou desenho, e o valor é lido dentro do desenho: a tela não é remontada a cada
 * quadro. É o que deixa nove corações batendo ao mesmo tempo leves o bastante para o Chromecast (D87).
 */

/** Chega rápido e pousa devagar. */
val Pousa: Easing = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f)
val Abre: Easing = CubicBezierEasing(0.3f, 0.7f, 0.2f, 1f)

/** 0 → 1 uma vez, depois de [esperaMs]. */
@Composable
fun rememberEntrada(duracaoMs: Int, esperaMs: Int = 0, curva: Easing = Pousa): State<Float> {
    val animar = LocalAnimar.current
    val p = remember { Animatable(if (animar) 0f else 1f) }
    LaunchedEffect(Unit) { if (animar) p.animateTo(1f, tween(duracaoMs, esperaMs, curva)) }
    return p.asState()
}

/** 0 → 1 sem parar, uma volta a cada [periodoMs]. O período pode mudar no meio sem dar salto. */
@Composable
fun rememberVolta(periodoMs: Float, parado: Float = 0f): FloatState {
    val animar = LocalAnimar.current
    val periodo by rememberUpdatedState(periodoMs)
    val fase = remember { mutableFloatStateOf(parado) }
    if (animar) LaunchedEffect(Unit) {
        var antes = 0L
        while (true) withFrameNanos { t ->
            if (antes != 0L) fase.floatValue = (fase.floatValue + (t - antes) / 1_000_000f / periodo) % 1f
            antes = t
        }
    }
    return fase
}

/** Fase do coração: uma volta por batimento. */
@Composable
fun rememberBatida(bpm: Int): FloatState = rememberVolta(60_000f / bpm.coerceIn(30, 230))

private fun escalaDaBatida(f: Float): Float = when {
    f < 0.12f -> 1f + 0.07f * (f / 0.12f)
    f < 0.30f -> 1.07f - 0.07f * ((f - 0.12f) / 0.18f)
    else -> 1f
}

fun Modifier.batendo(fase: FloatState) = graphicsLayer { val s = escalaDaBatida(fase.floatValue); scaleX = s; scaleY = s }

/** Onda que nasce atrás da foto a cada batimento e some. [traco] null = cheia. */
fun Modifier.onda(fase: FloatState, cor: Color, ate: Float = 1.7f, traco: Dp? = null) = drawBehind {
    val f = 1f - (1f - fase.floatValue) * (1f - fase.floatValue)
    drawCircle(cor, radius = size.minDimension / 2 * (0.7f + (ate - 0.7f) * f), alpha = 0.55f * (1f - f), style = traco?.let { Stroke(it.toPx()) } ?: androidx.compose.ui.graphics.drawscope.Fill)
}

/** Sobe um pouco enquanto aparece. */
@Composable
fun Modifier.entra(esperaMs: Int = 0, de: Dp = 40.dp, duracaoMs: Int = 500): Modifier {
    val p = rememberEntrada(duracaoMs, esperaMs)
    return graphicsLayer { translationY = (1f - p.value) * de.toPx(); alpha = p.value }
}

/** Vem de fora da tela pelo lado (negativo = esquerda). */
@Composable
fun Modifier.vemDoLado(de: Dp, esperaMs: Int = 0, duracaoMs: Int = 600): Modifier {
    val p = rememberEntrada(duracaoMs, esperaMs)
    return graphicsLayer { translationX = (1f - p.value) * de.toPx() }
}

/** Cresce do nada, passa um pouco e volta. */
@Composable
fun Modifier.estoura(esperaMs: Int = 0, duracaoMs: Int = 650): Modifier {
    val p = rememberEntrada(duracaoMs, esperaMs, LinearEasing)
    return graphicsLayer {
        val v = p.value
        val s = if (v < 0.65f) 1.12f * Pousa.transform(v / 0.65f) else 1.12f - 0.12f * ((v - 0.65f) / 0.35f)
        scaleX = s; scaleY = s
    }
}

/** Círculo de cor que toma a tela inteira a partir do meio. */
@Composable
fun CirculoAbrindo(cor: Color, esperaMs: Int = 0, duracaoMs: Int = 700) {
    val p = rememberEntrada(duracaoMs, esperaMs, Abre)
    Canvas(Modifier.fillMaxSize()) { if (p.value > 0f) drawCircle(cor, radius = 800.dp.toPx() * p.value) }
}

private val CoresConfete = listOf(Cores.Rosa, Color.White, Cores.zona(Zona.Z4), Cores.zona(Zona.Z3), Cores.zona(Zona.Z2), Cores.Fundo)

/** Papéis caindo e girando. [largura] = parte da tela que recebe confete. */
@Composable
fun Confete(quantos: Int, largura: Float = 1f, comPreto: Boolean = false) {
    val t = rememberVolta(10_000f, parado = 0.35f)
    val cores = if (comPreto) CoresConfete else CoresConfete.dropLast(1)
    Canvas(Modifier.fillMaxSize()) {
        val papel = Size(16.dp.toPx(), 26.dp.toPx())
        val raio = CornerRadius(4.dp.toPx())
        repeat(quantos) { i ->
            // Voltas inteiras por ciclo: o papel não salta quando o ciclo recomeça.
            val fase = (t.floatValue * (2 + i % 2) + i * 0.37f) % 1f
            val x = ((i * 37) % 100) / 100f * size.width * largura
            val y = -40.dp.toPx() + fase * (size.height + 80.dp.toPx())
            rotate(fase * 540f + i * 47f, pivot = Offset(x + papel.width / 2, y + papel.height / 2)) {
                drawRoundRect(cores[i % cores.size], topLeft = Offset(x, y), size = papel, cornerRadius = raio)
            }
        }
    }
}
