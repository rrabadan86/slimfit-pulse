package br.com.slimfit.pulse.tv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import br.com.slimfit.pulse.aula.Desafio
import br.com.slimfit.pulse.aula.EstadoAula
import br.com.slimfit.pulse.aula.FaseAula
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.tela.LayoutTv
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Depois disso sem ninguém tocar no controle, o contorno branco some: na aula quem manda na tela são as alunas. */
private const val FOCO_VISIVEL_MS = 8_000L

private val TeclasDoControle = setOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight, Key.DirectionCenter, Key.Enter, Key.NumPadEnter)

/**
 * Tela "Aula ao vivo" da TV (SPEC → Telas → TV da sala → 2; D87), na prancheta 1280×720: contagem de largada, os cards, a meta da
 * turma, "Todas no alvo" e a reta final.
 *
 * @param titulo ex.: "SlimFit · 09:30"
 */
@Composable
fun TelaAulaAoVivo(
    estado: EstadoAula,
    titulo: String,
    aoIniciar: () -> Unit,
    aoFinalizar: () -> Unit,
    aoNovaTurma: () -> Unit,
    /** Aula real: botão para a professora colocar uma aluna atrasada. */
    aoAdicionar: (() -> Unit)? = null,
    rotuloFim: String = "Nova aula",
    /** Faixa discreta, ex.: "Sem internet, 240 batimentos guardados na TV". */
    aviso: String? = null,
    dicaSemAluna: String = "vincule pelo app",
    /** Aula real finalizada ainda no horário: retomar ou recomeçar (D30). */
    aoReabrir: (() -> Unit)? = null,
    /** Verso do card (D38), aula real: troca a pulseira da aluna da pulseira nº. */
    aoTrocarPulseira: ((Int) -> Unit)? = null,
    aoTirarDaAula: ((Int) -> Unit)? = null,
    /** TV espelho (D64): a mesma aula, sem nenhum botão. */
    somenteVer: Boolean = false,
    /** Principal: avisa qual card está virado (nº, lado), para a espelho virar junto (D69). */
    aoVirar: (Pair<Int, Int>?) -> Unit = {},
    /** Espelho: o card virado na principal. */
    viradoNaPrincipal: Pair<Int, Int>? = null,
) {
    var confirmando by remember { mutableStateOf(false) }
    // "Finalizar aula?" automático 10 min após o previsto; "Continuar" adia até a próxima aula.
    var adiouPergunta by rememberSaveable(estado.fase) { mutableStateOf(false) }
    val perguntar = confirmando || (estado.perguntarFinalizar && !adiouPergunta)
    var teclas by remember { mutableIntStateOf(0) }
    var focoVisivel by remember { mutableStateOf(true) }
    LaunchedEffect(teclas) { delay(FOCO_VISIVEL_MS); focoVisivel = false }
    val largada = rememberLargada(estado)
    // Com algo por cima, o controle é só dele; quando sai, volta para o botão do topo.
    val coberta = perguntar && estado.fase == FaseAula.AO_VIVO || largada != null || estado.fase == FaseAula.FINALIZADA

    PranchetaTv {
        CompositionLocalProvider(LocalComControle provides !coberta) {
            Column(
                Modifier.fillMaxSize().padding(bottom = 24.dp).onPreviewKeyEvent {
                    if (estado.fase != FaseAula.AO_VIVO || somenteVer || it.key !in TeclasDoControle) return@onPreviewKeyEvent false
                    if (it.type == KeyEventType.KeyDown) teclas++
                    // Com o contorno escondido, a primeira tecla só mostra onde ele está: um OK às cegas não vira card nem abre nada.
                    (!focoVisivel).also { _ -> if (it.type == KeyEventType.KeyUp) focoVisivel = true }
                },
            ) {
                Cabecalho(estado, titulo, aoIniciar, { confirmando = true }, focoInicial = !coberta, aoAdicionar, somenteVer, focoVisivel)
                val faixa = when {
                    somenteVer -> aviso
                    estado.pulseirasSemAluna.isNotEmpty() -> "${LayoutTv.semAluna(estado.pulseirasSemAluna)}: $dicaSemAluna"
                    else -> aviso
                }
                if (faixa != null) Box(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 10.dp).height(38.dp).background(Cores.Alerta, RoundedCornerShape(19.dp)), contentAlignment = Alignment.Center) {
                    Txt(faixa, 19f, Modifier.padding(horizontal = 20.dp), cor = Cores.Fundo)
                }
                else if (estado.restanteMs != null) Spacer(Modifier.height(14.dp))
                GradeCards(
                    estado, Modifier.weight(1f).padding(horizontal = 24.dp), aoTrocarPulseira, aoTirarDaAula, somenteVer,
                    if (!somenteVer) "Chegue perto da TV" else if (aviso != null) "Aguardando a principal" else "Perto da TV principal", aoVirar, viradoNaPrincipal, focoVisivel,
                )
            }
        }
        if (estado.todasNoAlvo && largada == null && !perguntar) TodasNoAlvo(estado)
        if (largada != null) Largada(largada, estado.tipo.zonaAlvo)
        if (perguntar && estado.fase == FaseAula.AO_VIVO) {
            ConfirmarFinalizar(
                passouDoHorario = estado.perguntarFinalizar,
                aoConfirmar = { confirmando = false; aoFinalizar() },
                // Só adia o lembrete se era ele: cancelar um "Finalizar" tocado antes não o desliga (D48).
                aoContinuar = { confirmando = false; if (estado.perguntarFinalizar) adiouPergunta = true },
            )
        }
        if (estado.fase == FaseAula.FINALIZADA) ApresentacaoFimAula(estado, titulo, rotuloFim, aoNovaTurma.takeIf { !somenteVer }, aoReabrir)
    }
}

// ---------------------------------------------------------------- cabeçalho

@Composable
private fun Cabecalho(
    estado: EstadoAula,
    titulo: String,
    aoIniciar: () -> Unit,
    aoFinalizar: () -> Unit,
    focoInicial: Boolean,
    aoAdicionar: (() -> Unit)?,
    somenteVer: Boolean,
    focoVisivel: Boolean,
) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(estado.fase, focoInicial) { if (focoInicial && estado.fase != FaseAula.FINALIZADA) runCatching { foco.requestFocus() } }
    val resta = estado.restanteMs
    val meta = estado.metaTurma
    val pontos = if (meta != null) "${estado.pontosTurma} de $meta pts" else "${estado.pontosTurma} pts"
    Box(Modifier.fillMaxWidth().height(92.dp)) {
        if (resta != null) FundoRetaFinal(resta)
        Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            if (resta != null) {
                Titulo(LayoutTv.cronometro(resta).removePrefix("0"), 66f, cor = Cores.Fundo)
                Txt("Reta final", 42f, Modifier.weight(1f).padding(start = 12.dp), cor = Cores.Fundo, peso = Pesado)
            } else {
                Column(Modifier.width(216.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f, fill = false).alignByBaseline()) { TituloQueCabe(titulo.substringBefore(" · "), 28f, largo = false, minimo = 0.6f) }
                        Txt("zona ${estado.tipo.zonaAlvo.numero}", 28f, Modifier.alignByBaseline(), cor = Cores.zona(estado.tipo.zonaAlvo), peso = MeioNegrito)
                    }
                }
                Column(Modifier.weight(1f)) {
                    if (estado.cards.isNotEmpty() && estado.fase == FaseAula.AO_VIVO) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Txt(if (meta != null && estado.pontosTurma >= meta) "Meta da turma batida!" else if (meta != null) "Meta da turma" else "Pontos da turma", 20f, peso = MeioNegrito)
                            Txt(pontos, 20f, peso = MeioNegrito)
                        }
                        if (meta != null) {
                            val feito by animateFloatAsState((estado.pontosTurma / meta.toFloat()).coerceIn(0f, 1f), if (LocalAnimar.current) tween(800) else snap(), label = "meta")
                            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(Cores.TrilhoMeta)) {
                                Box(Modifier.fillMaxSize().graphicsLayer { translationX = -size.width * (1f - feito) }.background(Cores.Rosa, RoundedCornerShape(6.dp)))
                            }
                        }
                    }
                }
            }
            if (!somenteVer && estado.fase != FaseAula.FINALIZADA) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (aoAdicionar != null) BotaoCabecalho("+ Aluna", aoAdicionar, focoVisivel, resta != null)
                if (estado.fase == FaseAula.AGUARDANDO) BotaoTv("Iniciar aula", aoIniciar, Modifier.focusRequester(foco), destaque = true)
                else BotaoCabecalho("Finalizar", aoFinalizar, focoVisivel, resta != null, Modifier.focusRequester(foco))
            }
            Box(Modifier.width(212.dp), contentAlignment = Alignment.CenterEnd) {
                if (resta != null && (meta != null || estado.cards.isNotEmpty())) Column(horizontalAlignment = Alignment.End) {
                    Txt(if (meta != null && estado.pontosTurma >= meta) "Meta batida!" else if (meta != null) "Meta da turma" else "Pontos da turma", 21f, cor = Color.White)
                    Txt(pontos, 24f, cor = Color.White, peso = Pesado)
                } else Titulo(LayoutTv.cronometro(estado.decorridoMs), if (estado.decorridoMs >= 3_600_000) 46f else 58f)
            }
        }
    }
}

/** Botões da professora: discretos, para não disputar com os cards. */
@Composable
private fun BotaoCabecalho(texto: String, aoClicar: () -> Unit, focoVisivel: Boolean, retaFinal: Boolean, modifier: Modifier = Modifier) =
    Tocavel(aoClicar, modifier.height(48.dp), 24.dp, corFoco = if (focoVisivel) Color.White else Color.Transparent) {
        Box(Modifier.matchParentSize().background(if (retaFinal) Cores.Fundo else Color.Transparent, RoundedCornerShape(24.dp)).border(2.dp, if (retaFinal) Cores.Fundo else Cores.Trilho, RoundedCornerShape(24.dp)))
        Txt(texto, 18f, Modifier.align(Alignment.Center).padding(horizontal = 18.dp), cor = Cores.TextoSuave)
    }

/** A faixa rosa encolhe com o tempo que falta. */
@Composable
private fun FundoRetaFinal(restanteMs: Long) {
    val parte by animateFloatAsState((restanteMs / Desafio.RETA_FINAL_MS.toFloat()).coerceIn(0f, 1f), if (LocalAnimar.current) tween(1_000, easing = LinearEasing) else snap(), label = "resta")
    Box(Modifier.fillMaxSize().background(Cores.RosaEscuro)) {
        Box(Modifier.fillMaxSize().graphicsLayer { transformOrigin = TransformOrigin(0f, 0.5f); scaleX = parte }.background(Cores.Rosa))
        // O tempo e o nome são lidos sobre o rosa até o fim.
        Box(Modifier.width(456.dp).fillMaxHeight().background(Cores.Rosa))
    }
}

// -------------------------------------------------------------------- cards

/** Cada aluna fica sempre na mesma posição, por ordem de pulseira (o motor já ordena). */
@Composable
private fun GradeCards(
    estado: EstadoAula,
    modifier: Modifier,
    aoTrocarPulseira: ((Int) -> Unit)?,
    aoTirarDaAula: ((Int) -> Unit)?,
    somenteVer: Boolean,
    dicaSemSinal: String,
    aoVirar: (Pair<Int, Int>?) -> Unit,
    viradoNaPrincipal: Pair<Int, Int>?,
    focoVisivel: Boolean,
) {
    val cards = estado.cards
    // Um card virado por vez: (nº da pulseira, lado 1 ou 2). Volta para a frente sozinho em 15 s (D38).
    var viradoAqui by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val virado = if (somenteVer) viradoNaPrincipal else viradoAqui
    val avisar by rememberUpdatedState(aoVirar)
    DisposableEffect(Unit) { onDispose { avisar(null) } }
    LaunchedEffect(viradoAqui) {
        avisar(viradoAqui)
        if (viradoAqui != null) { delay(SEGUNDOS_VERSO * 1000L); viradoAqui = null }
    }
    if (cards.isEmpty()) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Txt("Nenhuma aluna na aula ainda", 32f, cor = Cores.TextoSuave)
        }
        return
    }
    // Quem passou do limite dela cresce; as outras cedem espaço e continuam com as cores (D90).
    val grandes = cards.indices.filterTo(mutableSetOf()) { cards[it].acimaDoLimite }
    val lugares = remember(cards.size, grandes) { LayoutTv.lugares(cards.size, grandes) }
    CardsNosLugares(cards.map { it.numeroPulseira }, lugares, modifier.fillMaxWidth()) { i ->
        val card = cards[i]
        val n = card.numeroPulseira
        val lado = virado?.takeIf { it.first == n }?.second ?: 0
        CardAluna(
            card, estado.tipo.zonaAlvo, Modifier.fillMaxSize(),
            lado = lado,
            compacto = lugares[i].largura < 0.26f,
            dicaSemSinal = dicaSemSinal,
            aoTocar = if (somenteVer) null else ({ viradoAqui = proximoLado(lado).takeIf { it != 0 }?.let { n to it } }),
            aoTrocarPulseira = aoTrocarPulseira?.let { f -> { viradoAqui = null; f(n) } },
            aoTirarDaAula = aoTirarDaAula?.let { f -> { viradoAqui = null; f(n) } },
            comLugar = estado.restanteMs == null,
            focoVisivel = focoVisivel,
        )
    }
}

/** De onde cada card saiu e quanto já andou. */
private class Mudanca(val de: Map<Int, LayoutTv.Lugar>, val chaves: List<Int>, val ate: List<LayoutTv.Lugar>, val p: Animatable<Float, AnimationVector1D>) {
    fun agora(i: Int): LayoutTv.Lugar {
        val b = ate[i]
        val a = de[chaves[i]] ?: return b
        val f = p.value
        fun m(x: Float, y: Float) = x + (y - x) * f
        return LayoutTv.Lugar(m(a.x, b.x), m(a.y, b.y), m(a.largura, b.largura), m(a.altura, b.altura))
    }
}

/**
 * Cards com medidas livres. Na mudança cada um é montado uma vez só, já no tamanho novo, e desliza e estica até lá: remontar os nove a
 * cada quadro travaria o Chromecast.
 */
@Composable
private fun CardsNosLugares(chaves: List<Int>, lugares: List<LayoutTv.Lugar>, modifier: Modifier, card: @Composable (Int) -> Unit) {
    val animar = LocalAnimar.current
    val guardada = remember { arrayOfNulls<Mudanca>(1) }
    val mudanca = remember(chaves, lugares) {
        val antes = guardada[0]
        val de = if (antes == null || !animar) emptyMap() else antes.chaves.indices.associate { antes.chaves[it] to antes.agora(it) }
        Mudanca(de, chaves, lugares, Animatable(if (de.isEmpty()) 1f else 0f)).also { guardada[0] = it }
    }
    LaunchedEffect(mudanca) { if (mudanca.p.value < 1f) mudanca.p.animateTo(1f, tween(600, easing = Abre)) }
    Layout(modifier = modifier, content = {
        for (i in chaves.indices) key(chaves[i]) {
            Box(Modifier.graphicsLayer {
                val para = mudanca.ate.getOrNull(i) ?: return@graphicsLayer
                if (mudanca.p.value >= 1f) return@graphicsLayer
                val a = mudanca.agora(i)
                val vao = VAO_CARDS.toPx()
                // A área inteira, com um vão a mais em cada direção, a partir do tamanho deste card.
                val w = (size.width + vao) / para.largura
                val h = (size.height + vao) / para.altura
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = (a.x - para.x) * w
                translationY = (a.y - para.y) * h
                scaleX = (a.largura * w - vao) / size.width
                scaleY = (a.altura * h - vao) / size.height
            }) { card(i) }
        }
    }) { medidos, limites ->
        val vao = VAO_CARDS.toPx()
        val w = limites.maxWidth + vao
        val h = limites.maxHeight + vao
        val prontos = medidos.mapIndexed { i, m -> m.measure(Constraints.fixed((lugares[i].largura * w - vao).roundToInt(), (lugares[i].altura * h - vao).roundToInt())) }
        // Quem é maior passa por cima das outras no caminho.
        layout(limites.maxWidth, limites.maxHeight) { prontos.forEachIndexed { i, p -> p.place((lugares[i].x * w).roundToInt(), (lugares[i].y * h).roundToInt(), lugares[i].largura) } }
    }
}

private val VAO_CARDS = 12.dp

/** Frente → aluna → pulseira → frente. */
internal fun proximoLado(lado: Int): Int = (lado + 1) % 3

/** Tempo que o card fica virado antes de voltar sozinho para a frente. */
const val SEGUNDOS_VERSO = 15

// ---------------------------------------------------------- largada e todas

/** 3, 2, 1 e "Vai!", um segundo cada. Só quando a aula acabou de começar: quem volta para ela no meio não vê de novo. */
@Composable
private fun rememberLargada(estado: EstadoAula): Int? {
    val animar = LocalAnimar.current
    val comecou = estado.fase == FaseAula.AO_VIVO
    var passo by remember(comecou) { mutableStateOf(if (comecou && animar && estado.decorridoMs < 2_500) 0 else null) }
    LaunchedEffect(comecou) { while (passo != null) { delay(1_000); passo = passo?.plus(1)?.takeIf { it < 4 } } }
    return passo
}

@Composable
internal fun Largada(passo: Int, alvo: Zona) {
    val (fundo, tinta) = when (passo) { 0 -> Cores.Fundo to Cores.Rosa; 1 -> Cores.Rosa to Cores.Fundo; 2 -> Cores.Fundo to Color.White; else -> Cores.zona(alvo) to Cores.Fundo }
    key(passo) {
        val p = rememberEntrada(1_000, curva = LinearEasing)
        Box(Modifier.fillMaxSize().background(fundo), contentAlignment = Alignment.Center) {
            Box(Modifier.size(500.dp).drawBehind {
                val f = Pousa.transform(p.value)
                drawCircle(tinta, radius = size.width / 2 * (0.7f + f), alpha = 0.55f * (1f - f), style = androidx.compose.ui.graphics.drawscope.Stroke(14.dp.toPx()))
            })
            Column(
                Modifier.graphicsLayer { val v = (p.value / 0.18f).coerceAtMost(1f); val s = 1.7f - 0.7f * Pousa.transform(v); scaleX = s; scaleY = s; alpha = v },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                NaCor(tinta) {
                    if (passo < 3) Titulo("${3 - passo}", 720f, entrelinha = 0.95f)
                    else {
                        Titulo("Vai!", 300f)
                        Txt("Acenda o seu card na zona ${alvo.numero}", 48f)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TodasNoAlvo(estado: EstadoAula) {
    val cor = Cores.zona(estado.tipo.zonaAlvo)
    Box(Modifier.fillMaxSize()) {
        CirculoAbrindo(cor)
        NaCor(Cores.Fundo) {
            Column(Modifier.fillMaxWidth().offset(y = 92.dp).entra(450, de = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Titulo("Todas no alvo", 138f)
                Txt("Segurem juntas!", 42f, Modifier.padding(top = 20.dp))
            }
        }
        val n = estado.cards.size
        val (porLinha, tamanho) = LayoutTv.circulos(n, 1184f, 280f, 0f, 14f, 170f)
        val volta = rememberVolta(500f)
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp).height(290.dp).entra(650, de = 60.dp), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            estado.cards.chunked(porLinha).forEach { linha ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    linha.forEach { c -> FotoComBorda(c.nome, c.fotoUrl, tamanho, 7f, Cores.Fundo, Modifier.batendo(volta)) }
                }
            }
        }
    }
}

/** Foto redonda com uma borda grossa de cor. */
@Composable
fun FotoComBorda(nome: String, fotoUrl: String?, tamanho: Float, borda: Float, cor: Color, modifier: Modifier = Modifier) =
    Box(modifier.size(tamanho.dp).background(cor, CircleShape), contentAlignment = Alignment.Center) { AvatarTv(nome, fotoUrl, (tamanho - 2 * borda).dp) }

// ------------------------------------------------------------------- avisos

@Composable
private fun ConfirmarFinalizar(passouDoHorario: Boolean, aoConfirmar: () -> Unit, aoContinuar: () -> Unit) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Cores.Fundo.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Titulo("Finalizar a aula?", 88f)
            Txt(if (passouDoHorario) "Já passou 10 minutos do horário previsto." else "Depois vêm os totais da turma e o pódio.", 28f, cor = Cores.TextoSuave, alinhar = TextAlign.Center)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                // O foco começa em Continuar: dois OK seguidos no controle não encerram a aula (D48).
                BotaoTv("Continuar aula", aoContinuar, Modifier.focusRequester(foco), destaque = true, altura = 66.dp)
                BotaoTv("Finalizar aula", aoConfirmar, altura = 66.dp)
            }
        }
    }
}
