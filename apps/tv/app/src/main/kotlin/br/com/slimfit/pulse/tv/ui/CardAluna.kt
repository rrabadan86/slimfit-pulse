package br.com.slimfit.pulse.tv.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.slimfit.pulse.aula.EstadoCard
import br.com.slimfit.pulse.aula.Tendencia
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.tela.LayoutTv

/**
 * Tamanho do card na grade 3×3 da prancheta 1280×720 (base da escala):
 * largura (1280 − 44 − 2×12) / 3 ≈ 404; altura (720 − 32 − 50 − 30 − 2×12 − 2×12) / 3 ≈ 187.
 */
const val LARGURA_BASE_CARD = 404f
const val ALTURA_BASE_CARD = 187f

/**
 * Card de uma aluna (SPEC → Telas → Aula ao vivo): inteiro na cor da zona, com
 * "ZONA 4 · INTENSA" como texto principal, faixa superior com foto/iniciais, nome,
 * número, bateria e sinal, medidor 50–100% com a faixa da zona-alvo, batimentos com
 * tendência, calorias, minutos na zona-alvo e mini gráfico.
 * Z5 pulsa em vermelho; quem está na zona-alvo ganha borda branca piscando.
 */
@Composable
fun CardAluna(card: EstadoCard, zonaAlvo: Zona, modifier: Modifier = Modifier) {
    val zona = card.zona
    // Com batimento mas abaixo de 50% da FC máx (repouso) não há zona: cinza-escuro, não "sem sinal".
    val repouso = zona == null && card.bpm != null
    val base = zona?.let { Cores.zona(it) } ?: if (repouso) Cores.Repouso else Cores.SemSinal
    val corSuave by animateColorAsState(base, tween(400), label = "corZona")
    val anim = rememberInfiniteTransition(label = "card")
    val pulso by anim.animateFloat(
        0f, 1f, infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse), label = "pulsoZ5",
    )
    val pisca by anim.animateFloat(
        1f, 0.2f, infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse), label = "piscaAlvo",
    )
    val z5 = zona == Zona.Z5
    val fundo = if (z5) lerp(corSuave, Cores.Z5Pulso, pulso) else corSuave
    val forma = RoundedCornerShape(18.dp)

    EscalaPorEspaco(LARGURA_BASE_CARD, ALTURA_BASE_CARD, modifier) {
        Box(
            Modifier
                .fillMaxSize()
                .scale(if (z5) 1f + 0.012f * pulso else 1f)
                .clip(forma)
                .background(fundo)
                .then(if (card.naZonaAlvo) Modifier.border(4.dp, Color.White.copy(alpha = pisca), forma) else Modifier)
                .then(if (card.alerta) Modifier.border(6.dp, Cores.Alerta, forma) else Modifier),
        ) {
            Column(Modifier.fillMaxSize()) {
                FaixaSuperior(card, if (repouso) Cores.SemSinal else base)
                when {
                    zona != null -> CorpoAoVivo(card, zona, zonaAlvo)
                    repouso -> CorpoRepouso(card, zonaAlvo)
                    else -> CorpoSemSinal(card)
                }
            }
        }
    }
}

@Composable
private fun FaixaSuperior(card: EstadoCard, corZona: Color) {
    Row(
        Modifier.fillMaxWidth().height(46.dp).background(if (card.alerta) Color(0xFF7F1D1D) else Cores.FaixaCard)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AvatarTv(card.nome, card.fotoUrl, 32.dp, corZona)
        Text(
            card.primeiroNome, color = Cores.Texto, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        if (card.alerta) {
            Text(
                "ATENÇÃO >95%", color = Cores.Alerta, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
            )
        }
        Text("#${card.numeroPulseira}", color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        IconeBateria(card.bateriaPct)
        IconeSinal(card.sinal)
    }
}

@Composable
private fun CorpoAoVivo(card: EstadoCard, zona: Zona, zonaAlvo: Zona) {
    val tinta = Cores.Fundo
    Row(
        Modifier.fillMaxSize().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            LinhaZona(zona, tinta)
            val seta = when (card.tendencia) {
                Tendencia.SUBINDO -> "↑ subindo"
                Tendencia.DESCENDO -> "↓ descendo"
                Tendencia.ESTAVEL -> "→ estável"
            }
            Text("${card.bpm} bpm  $seta", color = tinta, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(
                "${LayoutTv.kcal(card.calorias)} · ${card.minutosAlvo} min na zona-alvo",
                color = tinta, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            MiniGrafico(card.historicoPct, tinta)
        }
        MedidorFc(card.pctFcMax, zonaAlvo)
    }
}

/** Pulseira mandando batimento, mas abaixo de 50% da FC máx (aquecendo ou parada). */
@Composable
private fun CorpoRepouso(card: EstadoCard, zonaAlvo: Zona) {
    Row(
        Modifier.fillMaxSize().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("REPOUSO", color = Cores.Texto, fontSize = 32.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("${card.bpm} bpm · abaixo de 50%", color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(
                "${LayoutTv.kcal(card.calorias)} · ${card.minutosAlvo} min na zona-alvo",
                color = Cores.TextoSuave, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            MiniGrafico(card.historicoPct, Cores.Texto)
        }
        MedidorFc(card.pctFcMax, zonaAlvo, corTinta = Cores.Texto)
    }
}

@Composable
private fun CorpoSemSinal(card: EstadoCard) {
    Row(
        Modifier.fillMaxSize().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("SEM SINAL", color = Cores.Fundo, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text("Aproxime-se da TV", color = Cores.Fundo, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                "${LayoutTv.kcal(card.calorias)} · ${card.minutosAlvo} min na zona-alvo",
                color = Cores.Fundo, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * "ZONA 4 · INTENSA", texto principal do card. Encolhe até caber na coluna
 * (necessário para "MUITO LEVE" e "MODERADA" na grade 3×3); só desenha depois de
 * achar o tamanho, para não piscar.
 */
@Composable
private fun LinhaZona(zona: Zona, cor: Color) {
    var fator by remember(zona) { mutableFloatStateOf(1f) }
    var pronto by remember(zona) { mutableStateOf(false) }
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontSize = (40 * fator).sp, fontWeight = FontWeight.Bold)) { append("ZONA ${zona.numero}") }
            withStyle(SpanStyle(fontSize = (17 * fator).sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)) {
                append(" · ${zona.rotulo}")
            }
        },
        color = cor,
        maxLines = 1,
        softWrap = false,
        lineHeight = 42.sp,
        modifier = Modifier.fillMaxWidth().drawWithContent { if (pronto) drawContent() },
        onTextLayout = { r ->
            if (r.didOverflowWidth && fator > 0.6f) fator *= 0.92f else pronto = true
        },
    )
}
