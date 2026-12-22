package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.tela.LayoutTv
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val INICIO_GRAUS = 135f
private const val ARCO_GRAUS = 270f

/**
 * Medidor de 50% a 100% da FC máxima, com a faixa da zona-alvo marcada em branco.
 * Mesma geometria do mockup (arco de 270° começando embaixo à esquerda).
 */
@Composable
fun MedidorFc(pct: Double?, zonaAlvo: Zona, tamanho: Dp = 112.dp, corTinta: Color = Cores.Fundo) {
    val rotulo = pct?.let { "${it.roundToInt()}%" } ?: "—"
    Box(
        Modifier.size(tamanho).semantics { contentDescription = "$rotulo da frequência máxima" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(tamanho)) {
            val traco = size.minDimension * 0.1f
            val margem = size.minDimension * 0.1f
            val topo = Offset(margem, margem)
            val area = Size(size.width - 2 * margem, size.height - 2 * margem)
            fun arco(cor: Color, de: Float, ate: Float, ponta: StrokeCap) = drawArc(
                color = cor,
                startAngle = INICIO_GRAUS + ARCO_GRAUS * de,
                sweepAngle = ARCO_GRAUS * (ate - de),
                useCenter = false,
                topLeft = topo,
                size = area,
                style = Stroke(width = traco, cap = ponta),
            )
            arco(corTinta.copy(alpha = 0.18f), 0f, 1f, StrokeCap.Round)
            arco(Color.White.copy(alpha = 0.75f), LayoutTv.fracaoMedidor(zonaAlvo.minPct), LayoutTv.fracaoMedidor(zonaAlvo.maxPct), StrokeCap.Butt)
            if (pct != null) {
                val f = LayoutTv.fracaoMedidor(pct)
                if (f > 0f) arco(corTinta, 0f, f, StrokeCap.Round)
                val ang = Math.toRadians((INICIO_GRAUS + ARCO_GRAUS * f).toDouble())
                val raio = area.width / 2
                val centro = Offset(size.width / 2 + raio * cos(ang).toFloat(), size.height / 2 + raio * sin(ang).toFloat())
                drawCircle(Color.White, radius = traco * 0.67f, center = centro)
                drawCircle(corTinta, radius = traco * 0.67f, center = centro, style = Stroke(width = traco * 0.25f))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(rotulo, color = corTinta, fontSize = (tamanho.value * 0.23f).sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
            Text("FC MÁX", color = corTinta, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}
