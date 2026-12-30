package br.com.slimfit.pulse.tv.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.slimfit.pulse.aula.EstadoCard
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.tela.LayoutTv
import kotlin.math.abs
import kotlin.math.roundToInt

/** Tamanho do card na grade 3×3 (base da escala): (1280 − 48 − 24) / 3 × 192. */
const val LARGURA_BASE_CARD = 402f
const val ALTURA_BASE_CARD = 192f
/** Na grade de 4 colunas o card é mais estreito. */
const val LARGURA_BASE_COMPACTO = 299f

private val RAIO_CARD = 28.dp
/** O card dela apaga quando sai do alvo e acende quando entra; a frase diz o que fazer. */
private enum class Forma { DEITADO, ALTO, EM_PE, COMPACTO, QUADRADO }

/**
 * Card de uma aluna (SPEC → Telas → Aula ao vivo; D87): os batimentos são o maior número, em volta da foto o arco de 50% a 100% da
 * FC máxima com a zona-alvo marcada, e uma frase diz o que fazer. No alvo, o card inteiro acende na cor da zona.
 * Calorias, minutos e o gráfico ficam no verso.
 */
@Composable
fun CardAluna(
    card: EstadoCard,
    zonaAlvo: Zona,
    modifier: Modifier = Modifier,
    /** 0 = frente, 1 = lado da aluna, 2 = lado da pulseira (D38). */
    lado: Int = 0,
    /** Toque/OK no card: vira para o próximo lado. null = card fixo. */
    aoTocar: (() -> Unit)? = null,
    aoTrocarPulseira: (() -> Unit)? = null,
    aoTirarDaAula: (() -> Unit)? = null,
    /** Grade de 4 colunas (10+ alunas). */
    compacto: Boolean = false,
    /** Sem sinal: o que fazer. Na TV espelho não adianta chegar perto dela (D64). */
    dicaSemSinal: String = "Aproxime-se da TV",
    /** Na reta final as posições somem: quem ganhou fica para o pódio. */
    comLugar: Boolean = true,
    focoVisivel: Boolean = true,
) {
    // Vira em duas metades: gira até 90°, troca o conteúdo e termina o giro (D38).
    val giro = remember { Animatable(0f) }
    val animar = LocalAnimar.current
    var visivel by remember { mutableIntStateOf(lado) }
    LaunchedEffect(lado) {
        if (lado == visivel) return@LaunchedEffect
        if (animar) giro.animateTo(90f, tween(200, easing = LinearEasing))
        visivel = lado
        if (animar) giro.snapTo(-90f)
        giro.animateTo(0f, tween(220))
    }
    val interacao = remember { MutableInteractionSource() }
    var focado by remember { mutableStateOf(false) }
    Box(
        modifier
            .graphicsLayer { rotationY = giro.value; cameraDistance = 14f * density }
            .then(if (aoTocar != null) Modifier.onFocusChanged { focado = it.isFocused }.contornoFoco(focado && focoVisivel, RAIO_CARD, folga = 1.dp).clickable(interactionSource = interacao, indication = null, enabled = LocalComControle.current, onClick = aoTocar) else Modifier)
            .clip(RoundedCornerShape(RAIO_CARD)).background(Cores.Superficie),
    ) {
        when (visivel) {
            1 -> EscalaPorEspaco(LARGURA_BASE_CARD, ALTURA_BASE_CARD, minimo = 0.5f) { VersoAluna(card) }
            2 -> EscalaPorEspaco(LARGURA_BASE_CARD, ALTURA_BASE_CARD, minimo = 0.5f) { VersoPulseira(card, aoTrocarPulseira, aoTirarDaAula) }
            else -> FrenteCard(card, zonaAlvo, compacto, dicaSemSinal, comLugar)
        }
        ContornoLimite(card, sobreCor = visivel == 0 && card.bpm != null && card.aceso(zonaAlvo))
    }
}

/** O aviso de limite vale também com o card virado: amarelo parado chegando perto, branco pulsando depois de passar (D83, D90). */
@Composable
private fun BoxScope.ContornoLimite(card: EstadoCard, sobreCor: Boolean) {
    if (!card.acimaDoLimite && !card.pertoDoLimite) return
    val volta = if (card.acimaDoLimite) rememberVolta(1_000f) else null
    Box(Modifier.matchParentSize().drawBehind {
        val t = (if (volta != null) 9.dp else 7.dp).toPx()
        // Amarelo direto sobre o laranja some: um filete preto separa os dois.
        if (volta == null && sobreCor) drawRoundRect(Cores.Fundo, Offset(t, t), Size(size.width - 2 * t, size.height - 2 * t), CornerRadius(RAIO_CARD.toPx() - t), Stroke(t))
        drawRoundRect(
            if (volta != null) Color.White else Cores.Alerta, Offset(t / 2, t / 2), Size(size.width - t, size.height - t), CornerRadius(RAIO_CARD.toPx() - t / 2), Stroke(t),
            alpha = if (volta != null) 0.25f + 0.75f * abs(1f - 2f * volta.floatValue) else 1f,
        )
    })
}

@Composable
private fun FrenteCard(card: EstadoCard, zonaAlvo: Zona, compacto: Boolean, dica: String, comLugar: Boolean) {
    val comSinal = card.bpm != null
    val aceso = comSinal && card.aceso(zonaAlvo)
    val animar = LocalAnimar.current
    val cor = if (card.acimaDoLimite) Cores.Limite else card.zona?.let { Cores.zona(it) } ?: Cores.Texto
    val luz by animateFloatAsState(if (aceso) 1f else 0f, if (animar) tween(800, easing = Abre) else snap(), label = "luz")
    // Apagando, o círculo encolhe ainda na cor em que estava.
    val corLuz by animateColorAsState(if (aceso || luz == 0f) cor else Cores.zona(zonaAlvo), if (animar && luz > 0.05f && !card.acimaDoLimite) tween(500) else snap(), label = "corLuz")
    val tinta by animateColorAsState(if (aceso) Cores.Fundo else Cores.Texto, if (animar) tween(300) else snap(), label = "tinta")
    // Apagando, o número muda junto com o fundo: verde sobre laranja não se lê.
    val corNumero by animateColorAsState(if (aceso) Cores.Fundo else cor, if (animar) tween(300) else snap(), label = "corNumero")
    val batida = if (comSinal) rememberBatida(card.bpm!!) else null

    BoxWithConstraints {
        val forma = when {
            // Pequeno porque outra cresceu: cada formato aproveita o espaço que sobrou, para o bpm continuar grande.
            compacto && maxHeight / maxWidth in 0.7f..1.2f -> Forma.QUADRADO
            compacto && maxHeight / maxWidth < 0.7f -> Forma.COMPACTO
            maxHeight / maxWidth > 0.85f -> Forma.EM_PE
            maxHeight / maxWidth > 0.6f -> Forma.ALTO
            else -> Forma.DEITADO
        }
        val (l, a) = when (forma) {
            Forma.COMPACTO -> LARGURA_BASE_COMPACTO to ALTURA_BASE_CARD
            Forma.QUADRADO -> 270f to 204f
            Forma.EM_PE -> 402f to 560f
            Forma.ALTO -> 402f to 294f
            Forma.DEITADO -> LARGURA_BASE_CARD to ALTURA_BASE_CARD
        }
        EscalaPorEspaco(l, a, minimo = 0.6f, maximo = 3.2f) {
            NaCor(tinta) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val w = maxWidth
                    val h = maxHeight
                    val anel = when (forma) {
                        Forma.COMPACTO -> 116.dp
                        Forma.QUADRADO -> 98.dp
                        Forma.EM_PE -> 288.dp
                        Forma.ALTO -> if (h / w > 0.68f) 160.dp else 196.dp
                        Forma.DEITADO -> 141.dp
                    }
                    val margem = if (forma == Forma.COMPACTO || forma == Forma.QUADRADO) 16.dp else 24.dp
                    // Canto de cima do anel.
                    val x = if (forma == Forma.EM_PE) (w - anel) / 2 else w - anel - margem + 4.dp
                    val y = if (forma == Forma.EM_PE) 76.dp else if (forma == Forma.COMPACTO) 14.dp else if (forma == Forma.QUADRADO) (h - anel) / 2 + 4.dp else (h - anel) / 2 - 1.dp
                    Box(Modifier.fillMaxSize().drawBehind {
                        // O círculo nasce atrás da foto e toma o card inteiro.
                        if (luz > 0f) drawCircle(corLuz, radius = maxOf(size.width, size.height) * 1.25f * luz, center = Offset((x + anel / 2).toPx(), (y + anel * 0.47f).toPx()))
                    })
                    AnelDaAluna(card, zonaAlvo, aceso, cor, batida, anel, comLugar, Modifier.offset(x, y))
                    // Ao mudar de tamanho, os textos medem de novo o que cabe.
                    key(w, h) { TextosDaFrente(card, forma, corNumero, dica, x, margem) }
                }
            }
        }
    }
}

@Composable
private fun TextosDaFrente(card: EstadoCard, forma: Forma, corNumero: Color, dica: String, xAnel: Dp, margem: Dp) {
    val comSinal = card.bpm != null
    val pontos = if (comSinal) "${card.pontos.roundToInt()} pts" else "pulseira ${card.numeroPulseira}"
    val frase = if (comSinal) card.frase else if (card.semSensor) "Vincule em Pulseiras" else dica
    val numero = @Composable { tam: Float, unidadeEmbaixo: Boolean ->
        if (!comSinal) TituloQueCabe(if (card.semSensor) "Sem sensor" else "Sem sinal", tam * 0.55f, largo = false)
        else if (unidadeEmbaixo) Column {
            Titulo("${card.bpm}", tam, cor = corNumero, fonte = LocalFontes.current.numero)
            Txt("bpm", tam * 0.25f, Modifier.padding(start = 3.dp), cor = corNumero)
        } else Row {
            Titulo("${card.bpm}", tam, Modifier.alignByBaseline(), cor = corNumero, fonte = LocalFontes.current.numero)
            Txt("bpm", tam * 0.25f, Modifier.alignByBaseline().padding(start = 6.dp), cor = corNumero)
        }
    }
    val fraco = card.bateriaBaixa && comSinal
    Box(Modifier.fillMaxSize()) {
        when (forma) {
            Forma.DEITADO, Forma.ALTO -> {
                val coluna = xAnel - margem - 4.dp
                Row(Modifier.offset(margem, if (forma == Forma.ALTO) 24.dp else 17.dp).width(coluna), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f, fill = false).alignByBaseline()) { TituloQueCabe(card.primeiroNome, 28f, largo = false, minimo = 0.6f) }
                    Txt(pontos, 20f, Modifier.alignByBaseline(), peso = MeioNegrito)
                    if (fraco) IconeBateria(card.bateriaPct, modifier = Modifier.align(Alignment.CenterVertically).size(28.dp, 16.dp))
                }
                Box(Modifier.offset(margem - 3.dp, if (forma == Forma.ALTO) 82.dp else 58.dp).width(coluna)) { numero(if (forma == Forma.ALTO) minOf(96f, coluna.value / 2.05f) else 80f, forma == Forma.ALTO) }
                Box(Modifier.align(Alignment.BottomStart).padding(start = margem, bottom = if (forma == Forma.ALTO) 22.dp else 14.dp).width(coluna + 6.dp)) { TituloQueCabe(frase, if (forma == Forma.ALTO) 27f else 24f, largo = false, peso = Negrito, minimo = 0.7f) }
            }
            Forma.COMPACTO -> {
                Box(Modifier.offset(margem, 13.dp).width(xAnel - margem - 2.dp)) { TituloQueCabe(card.primeiroNome, 24f, largo = false, minimo = 0.7f) }
                Box(Modifier.offset(margem - 2.dp, 52.dp).width(xAnel - margem)) { numero(58f, true) }
                Row(Modifier.align(Alignment.BottomStart).padding(start = margem, end = margem, bottom = 12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { TituloQueCabe(frase, 20f, largo = false, peso = Negrito, minimo = 0.7f) }
                    if (fraco) IconeBateria(card.bateriaPct, modifier = Modifier.size(24.dp, 14.dp))
                    Txt(pontos, 17f, peso = MeioNegrito)
                }
            }
            Forma.QUADRADO -> {
                Row(Modifier.padding(start = margem, top = 11.dp, end = margem).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).alignByBaseline()) { TituloQueCabe(card.primeiroNome, 25f, largo = false, minimo = 0.7f) }
                    if (fraco) IconeBateria(card.bateriaPct, modifier = Modifier.align(Alignment.CenterVertically).size(24.dp, 14.dp))
                    Txt(pontos, 17f, Modifier.alignByBaseline(), peso = MeioNegrito)
                }
                Box(Modifier.align(Alignment.CenterStart).offset(margem - 2.dp, 5.dp).width(xAnel - margem)) { numero(68f, true) }
                Box(Modifier.align(Alignment.BottomStart).padding(start = margem, end = margem, bottom = 11.dp)) { TituloQueCabe(frase, 22f, largo = false, peso = Negrito, minimo = 0.7f) }
            }
            Forma.EM_PE -> {
                Row(Modifier.padding(start = margem, top = 24.dp, end = margem).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f).alignByBaseline()) { TituloQueCabe(card.primeiroNome, 36f, largo = false, minimo = 0.6f) }
                    if (fraco) IconeBateria(card.bateriaPct, modifier = Modifier.align(Alignment.CenterVertically).size(34.dp, 19.dp))
                    Txt(pontos, 26f, Modifier.alignByBaseline(), peso = MeioNegrito)
                }
                Column(Modifier.align(Alignment.BottomCenter).padding(start = margem, end = margem, bottom = 24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    numero(112f, false)
                    TituloQueCabe(frase, 32f, Modifier.padding(top = 4.dp), largo = false, peso = Negrito, minimo = 0.7f)
                }
            }
        }
    }
}

/** Arco de 270° com a zona-alvo marcada, a foto batendo no meio e, embaixo, a % da FC máxima. */
@Composable
private fun AnelDaAluna(card: EstadoCard, alvo: Zona, aceso: Boolean, cor: Color, batida: FloatState?, tamanho: Dp, comLugar: Boolean, modifier: Modifier) {
    val animar = LocalAnimar.current
    val fracao by animateFloatAsState(card.pctFcMax?.let(LayoutTv::fracaoMedidor) ?: 0f, if (animar) tween(800) else snap(), label = "arco")
    val foto = tamanho * (106f / 160f)
    Box(modifier.size(tamanho)) {
        if (aceso && batida != null) Box(Modifier.align(Alignment.Center).size(tamanho * 0.92f).onda(batida, Color.White))
        Canvas(Modifier.fillMaxSize()) {
            val traco = size.width * 13f / 160f
            val raio = size.width * 70f / 160f
            fun arco(c: Color, de: Float, ate: Float, ponta: StrokeCap) = drawArc(
                c, 135f + 270f * de, 270f * (ate - de), useCenter = false, topLeft = Offset(size.width / 2 - raio, size.height / 2 - raio), size = Size(raio * 2, raio * 2), style = Stroke(traco, cap = ponta),
            )
            arco(if (aceso) Cores.Fundo.copy(alpha = 0.2f) else Cores.Trilho, 0f, 1f, StrokeCap.Round)
            arco(if (aceso) Color.White else Cores.Apagado, LayoutTv.fracaoMedidor(alvo.minPct), LayoutTv.fracaoMedidor(alvo.maxPct), StrokeCap.Butt)
            if (fracao > 0f) arco(if (aceso) Cores.Fundo else cor, 0f, fracao, StrokeCap.Round)
        }
        Box(Modifier.offset(tamanho * (27f / 160f), tamanho * (22f / 160f)).then(if (batida != null) Modifier.batendo(batida) else Modifier)) { AvatarTv(card.nome, card.fotoUrl, foto) }
        val lugar = card.ficha.posicao?.takeIf { comLugar && it <= 3 }
        if (lugar != null) Box(Modifier.align(Alignment.TopEnd).size(tamanho * (44f / 160f)).background(Cores.Fundo, CircleShape), contentAlignment = Alignment.Center) {
            Txt("${lugar}º", tamanho.value * 21f / 160f, cor = Color.White, peso = Pesado)
        }
        card.pctFcMax?.let { Txt("${it.roundToInt()}%", tamanho.value * 28f / 160f, Modifier.align(Alignment.BottomCenter).offset(y = tamanho * 0.04f), peso = Pesado, entrelinha = 1f) }
    }
}

/** Verso 1 (D38): quem é a aluna e como ela está indo. Sem peso, altura nem limite de batimentos. */
@Composable
private fun VersoAluna(card: EstadoCard) {
    val f = card.ficha
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 15.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { TituloQueCabe(card.nome, 26f, largo = false, minimo = 0.7f) }
                f.posicao?.let { Txt("${it}º lugar", 19f, cor = Cores.Rosa) }
            }
            Txt(
                listOfNotNull(f.idade?.let { "$it anos" }, if (f.fcMax > 0) "FC máx ${f.fcMax}" else null, f.aulasNoMes?.let { if (it == 1) "1 aula no mês" else "$it aulas no mês" }).joinToString(", "),
                17f, cor = Cores.TextoSuave, peso = FonteNormal,
            )
        }
        Row {
            Dado("calorias", "${card.calorias.roundToInt()}", Modifier.weight(1f))
            Dado("min no alvo", "${card.minutosAlvo}", Modifier.weight(1f))
            Dado("recorde", f.recordePontos?.let { "${it.roundToInt()} pts" } ?: "nenhum", Modifier.weight(1f))
        }
        Row {
            Dado("bpm no pico", f.picoBpm?.toString() ?: "–", Modifier.weight(1f))
            Dado("bpm em média", f.mediaBpm?.toString() ?: "–", Modifier.weight(1f))
            MiniGrafico(card.historicoPct, Cores.Rosa, Modifier.weight(1f).height(44.dp).align(Alignment.CenterVertically))
        }
    }
}

private val FonteNormal = androidx.compose.ui.text.font.FontWeight(500)

@Composable
private fun Dado(rotulo: String, valor: String, modifier: Modifier) = Column(modifier) {
    Txt(valor, 25f, peso = Pesado, entrelinha = 1.05f)
    Txt(rotulo, 15f, cor = Cores.TextoSuave, peso = FonteNormal, entrelinha = 1.1f)
}

/** Verso 2 (D38): a pulseira, para a professora resolver problema de sinal na hora. */
@Composable
private fun VersoPulseira(card: EstadoCard, aoTrocar: (() -> Unit)?, aoTirar: (() -> Unit)?) {
    val f = card.ficha
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Titulo("${card.numeroPulseira}", 60f)
            Column(Modifier.weight(1f)) {
                Txt(card.primeiroNome + (f.modelo?.let { ", $it" } ?: ""), 18f)
                Txt("Sinal ${textoSinal(f.rssiDbm, card.bpm != null)}", 16f, cor = Cores.TextoSuave, peso = FonteNormal)
                Txt("Bateria ${card.bateriaPct?.let { "$it%" } ?: "desconhecida"}, última leitura ${textoUltima(f.segundosSemLeitura)}", 16f, cor = Cores.TextoSuave, peso = FonteNormal)
            }
        }
        Column {
            Txt("Caiu ${if (f.quedas == 1) "1 vez" else "${f.quedas} vezes"} nesta aula" + if (f.segundosEstimados > 0) ", ${f.segundosEstimados} s estimados" else "", 15f, cor = Cores.TextoSuave, peso = FonteNormal)
            Txt(listOfNotNull(f.endereco, f.serie?.let { "série $it" }, f.firmware?.let { "versão $it" }).joinToString(", "), 13f, cor = Cores.TextoSuave, peso = FonteNormal)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (aoTrocar != null) BotaoTv("Trocar pulseira", aoTrocar, altura = 40.dp, letra = 17f)
            if (aoTirar != null) BotaoTv("Tirar da aula", aoTirar, altura = 40.dp, letra = 17f)
        }
    }
}

/** "bom, −62 dBm". Sem RSSI (simulador/ANT+) mostra só se há batimento. */
internal fun textoSinal(rssi: Int?, comBpm: Boolean): String {
    if (rssi == null) return if (comBpm) "bom" else "sem sinal"
    val q = when {
        rssi >= -70 -> "bom"
        rssi >= -82 -> "médio"
        else -> "fraco"
    }
    return "$q, −${-rssi} dBm"
}

internal fun textoUltima(seg: Int?): String = when {
    seg == null -> "nunca"
    seg < 60 -> "há $seg s"
    else -> "há ${seg / 60} min"
}
