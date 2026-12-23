package br.com.slimfit.pulse.tv.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlin.math.roundToInt

/**
 * Tamanho do card na grade 3×3 da prancheta 1280×720 (base da escala):
 * largura (1280 − 44 − 2×12) / 3 ≈ 404; altura (720 − 32 − 50 − 30 − 2×12 − 2×12) / 3 ≈ 187.
 */
const val LARGURA_BASE_CARD = 404f
const val ALTURA_BASE_CARD = 187f
/** Na grade de 4 colunas o card é mais estreito: base menor = letras maiores. */
const val LARGURA_BASE_COMPACTO = 340f

/**
 * Card de uma aluna (SPEC → Telas → Aula ao vivo): inteiro na cor da zona, com
 * "ZONA 4 · INTENSA" como texto principal, faixa superior com foto/iniciais, nome,
 * número, bateria e sinal, medidor 50–100% com a faixa da zona-alvo, batimentos com
 * tendência, calorias, minutos na zona-alvo e mini gráfico.
 * Z5 pulsa em vermelho; quem está na zona-alvo ganha borda branca piscando.
 */
@Composable
fun CardAluna(
    card: EstadoCard,
    zonaAlvo: Zona,
    modifier: Modifier = Modifier,
    /** 0 = frente (zona), 1 = lado da aluna, 2 = lado da pulseira (D38). */
    lado: Int = 0,
    /** Toque/OK no card: vira para o próximo lado. null = card fixo. */
    aoTocar: (() -> Unit)? = null,
    aoTrocarPulseira: (() -> Unit)? = null,
    aoTirarDaAula: (() -> Unit)? = null,
    /** Grade de 4 colunas (10+ alunas): letras maiores e zona em duas linhas (D44). */
    compacto: Boolean = false,
    /** Sem sinal: o que fazer. Na TV espelho não adianta chegar perto dela (D64). */
    dicaSemSinal: String = "Aproxime-se da TV",
) {
    // Vira em duas metades: gira até 90°, troca o conteúdo e termina o giro (D38).
    val giro = remember { Animatable(0f) }
    var visivel by remember { mutableIntStateOf(lado) }
    LaunchedEffect(lado) {
        if (lado == visivel) return@LaunchedEffect
        giro.animateTo(90f, tween(200, easing = LinearEasing))
        visivel = lado
        giro.snapTo(-90f)
        giro.animateTo(0f, tween(220))
    }
    val interacao = remember { MutableInteractionSource() }
    var focado by remember { mutableStateOf(false) }
    val toque = if (aoTocar != null) {
        Modifier.onFocusChanged { focado = it.isFocused }.clickable(interactionSource = interacao, indication = null, onClick = aoTocar)
    } else Modifier
    Box(
        modifier
            .graphicsLayer { rotationY = giro.value; cameraDistance = 14f * density }
            .then(toque)
            .then(if (focado) Modifier.border(3.dp, Color.White, RoundedCornerShape(18.dp)) else Modifier),
    ) {
        when (visivel) {
            1 -> VersoAluna(card, Modifier.fillMaxSize())
            2 -> VersoPulseira(card, aoTrocarPulseira, aoTirarDaAula, Modifier.fillMaxSize())
            else -> FrenteCard(card, zonaAlvo, compacto, dicaSemSinal, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun FrenteCard(card: EstadoCard, zonaAlvo: Zona, compacto: Boolean, dicaSemSinal: String, modifier: Modifier) {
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

    EscalaPorEspaco(if (compacto) LARGURA_BASE_COMPACTO else LARGURA_BASE_CARD, ALTURA_BASE_CARD, modifier) {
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
                FaixaSuperior(card, if (repouso) Cores.SemSinal else base, compacto = compacto)
                when {
                    zona != null -> CorpoAoVivo(card, zona, zonaAlvo, compacto)
                    repouso -> CorpoRepouso(card, zonaAlvo, compacto)
                    else -> CorpoSemSinal(card, dicaSemSinal)
                }
            }
        }
    }
}

@Composable
private fun FaixaSuperior(card: EstadoCard, corZona: Color, etiqueta: String? = null, corEtiqueta: Color = Cores.Rosa, compacto: Boolean = false) {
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
                if (compacto) "⚠ >95%" else "ATENÇÃO >95%", color = Cores.Alerta, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
            )
        }
        if (etiqueta != null) {
            Text(
                etiqueta, color = Cores.Fundo, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
                modifier = Modifier.background(corEtiqueta, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Text("#${card.numeroPulseira}", color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        IconeBateria(card.bateriaPct)
        IconeSinal(card.sinal)
    }
}

@Composable
private fun CorpoAoVivo(card: EstadoCard, zona: Zona, zonaAlvo: Zona, compacto: Boolean) {
    val tinta = Cores.Fundo
    Row(
        Modifier.fillMaxSize().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (compacto) {
                Text("ZONA ${zona.numero}", color = tinta, fontSize = 34.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(zona.rotulo, color = tinta, fontSize = 16.sp, lineHeight = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            } else {
                LinhaZona(zona, tinta)
            }
            val seta = when (card.tendencia) {
                Tendencia.SUBINDO -> "↑ subindo"
                Tendencia.DESCENDO -> "↓ descendo"
                Tendencia.ESTAVEL -> "→ estável"
            }
            Text("${card.bpm} bpm  ${if (compacto) seta.take(1) else seta}", color = tinta, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(
                linhaTotais(card),
                color = tinta, fontSize = if (compacto) 15.sp else 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            if (!compacto) MiniGrafico(card.historicoPct, tinta)
        }
        MedidorFc(card.pctFcMax, zonaAlvo, if (compacto) 104.dp else 112.dp)
    }
}

private fun linhaTotais(card: EstadoCard) = "${LayoutTv.kcal(card.calorias)} · ${card.minutosAlvo} min no alvo"

/** Pulseira mandando batimento, mas abaixo de 50% da FC máx (aquecendo ou parada). */
@Composable
private fun CorpoRepouso(card: EstadoCard, zonaAlvo: Zona, compacto: Boolean) {
    Row(
        Modifier.fillMaxSize().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("REPOUSO", color = Cores.Texto, fontSize = 32.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(if (compacto) "${card.bpm} bpm" else "${card.bpm} bpm · abaixo de 50%", color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(
                linhaTotais(card),
                color = Cores.TextoSuave, fontSize = if (compacto) 15.sp else 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            MiniGrafico(card.historicoPct, Cores.Texto)
        }
        MedidorFc(card.pctFcMax, zonaAlvo, if (compacto) 104.dp else 112.dp, corTinta = Cores.Texto)
    }
}

@Composable
private fun CorpoSemSinal(card: EstadoCard, dica: String) {
    Row(
        Modifier.fillMaxSize().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("SEM SINAL", color = Cores.Fundo, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text(dica, color = Cores.Fundo, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                linhaTotais(card),
                color = Cores.Fundo, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Verso 1 (D38): quem é a aluna e como ela está indo. Sem peso nem altura na TV. */
@Composable
private fun VersoAluna(card: EstadoCard, modifier: Modifier) {
    val f = card.ficha
    EscalaPorEspaco(LARGURA_BASE_CARD, ALTURA_BASE_CARD, modifier) {
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Cores.Superficie)) {
            FaixaSuperior(card, Cores.Rosa, "ALUNA", Cores.Rosa)
            Column(
                Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(72.dp).border(3.dp, Cores.Rosa, CircleShape), contentAlignment = Alignment.Center) {
                        AvatarTv(card.nome, card.fotoUrl, 64.dp)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(card.nome, color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val linha1 = listOfNotNull(f.idade?.let { "$it anos" }, if (f.fcMax > 0) "FC máx ${f.fcMax}" else null).joinToString(" · ")
                        if (linha1.isNotEmpty()) Text(linha1, color = Color(0xFFD4D4D8), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        f.aulasNoMes?.let { Text(if (it == 1) "1 aula no mês" else "$it aulas no mês", color = Color(0xFFD4D4D8), fontSize = 15.sp, maxLines = 1) }
                    }
                    Column(
                        Modifier.size(72.dp).background(Cores.Rosa, RoundedCornerShape(16.dp)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(f.posicao?.let { "${it}º" } ?: "—", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp)
                        Text("agora", color = Color.White, fontSize = 12.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("${card.pontos.roundToInt()} pts", color = Color.White, fontSize = 13.sp, lineHeight = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Dado("PICO", f.picoBpm?.let { "$it bpm" } ?: "—", Modifier.weight(1f))
                    Dado("MÉDIA", f.mediaBpm?.let { "$it bpm" } ?: "—", Modifier.weight(1f))
                    Dado("RECORDE", f.recordePontos?.let { "${it.roundToInt()} pts" } ?: "—", Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Dado(rotulo: String, valor: String, modifier: Modifier) {
    Column(modifier.background(Cores.Repouso, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text(rotulo, color = Cores.TextoSuave, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(valor, color = Cores.Texto, fontSize = 19.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

/** Verso 2 (D38): a pulseira, para a professora resolver problema de sinal na hora. */
@Composable
private fun VersoPulseira(card: EstadoCard, aoTrocar: (() -> Unit)?, aoTirar: (() -> Unit)?, modifier: Modifier) {
    val f = card.ficha
    EscalaPorEspaco(LARGURA_BASE_CARD, ALTURA_BASE_CARD, modifier) {
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Cores.Superficie)) {
            FaixaSuperior(card, Cores.Rosa, "PULSEIRA", Color(0xFF60A5FA))
            Column(
                Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Info("MODELO", f.modelo ?: "—", Modifier.weight(1f))
                        Info("Nº DE SÉRIE", f.serie ?: "—", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Info("BLUETOOTH (MAC)", f.endereco ?: "—", Modifier.weight(1f))
                        Info("FIRMWARE · BATERIA", "${f.firmware ?: "—"} · ${card.bateriaPct?.let { "$it%" } ?: "—"}", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Info("SINAL", textoSinal(f.rssiDbm, card.bpm != null), Modifier.weight(1f))
                        Info("ÚLTIMA LEITURA · QUEDAS", "${textoUltima(f.segundosSemLeitura)} · ${f.quedas}${if (f.segundosEstimados > 0) " (${f.segundosEstimados} s estimados)" else " nesta aula"}", Modifier.weight(1f))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (aoTrocar != null) BotaoVerso("Trocar pulseira", Cores.Texto, aoTrocar, Modifier.weight(1f))
                    if (aoTirar != null) BotaoVerso("Tirar da aula", Color(0xFFFCA5A5), aoTirar, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Info(rotulo: String, valor: String, modifier: Modifier) {
    Column(modifier) {
        Text(rotulo, color = Cores.TextoSuave, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(valor, color = Cores.Texto, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BotaoVerso(texto: String, cor: Color, aoClicar: () -> Unit, modifier: Modifier) {
    val interacao = remember { MutableInteractionSource() }
    var focado by remember { mutableStateOf(false) }
    val forma = RoundedCornerShape(10.dp)
    Box(
        modifier.height(30.dp).clip(forma).background(Cores.Repouso)
            .border(if (focado) 3.dp else 2.dp, if (focado) Color.White else Cores.Borda, forma)
            .onFocusChanged { focado = it.isFocused }.clickable(interactionSource = interacao, indication = null, onClick = aoClicar),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = cor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

/** "−62 dBm · bom". Sem RSSI (simulador/ANT+) mostra só se há batimento. */
internal fun textoSinal(rssi: Int?, comBpm: Boolean): String {
    if (rssi == null) return if (comBpm) "ok" else "sem sinal"
    val q = when {
        rssi >= -70 -> "bom"
        rssi >= -82 -> "médio"
        else -> "fraco"
    }
    return "−${-rssi} dBm · $q"
}

internal fun textoUltima(seg: Int?): String = when {
    seg == null -> "nunca"
    seg < 60 -> "há $seg s"
    else -> "há ${seg / 60} min"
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
