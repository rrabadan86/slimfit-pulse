package br.com.slimfit.pulse.tv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.slimfit.pulse.aula.EstadoAula
import br.com.slimfit.pulse.aula.EstadoCard
import br.com.slimfit.pulse.aula.PassoFim
import br.com.slimfit.pulse.aula.ResumoFim
import br.com.slimfit.pulse.aula.resumoFim
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

private val Laranja = Color(0xFFFB923C)
private val Prata = Color(0xFFCBD5E1)
private val Verde = Color(0xFF4ADE80)
private val Azul = Color(0xFF60A5FA)
private val CorConfete = listOf(Cores.Rosa, Laranja, Verde, Azul, Color(0xFFFACC15), Color.White)

private fun corDoLugar(lugar: Int) = when (lugar) { 1 -> Cores.Rosa; 2 -> Prata; else -> Laranja }
private val numeros = NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-BR"))
private fun inteiro(v: Double) = numeros.format(v.roundToInt())

/**
 * Fim da aula (SPEC → TV → 3, mockup TV-Podio): "Aula finalizada!" com os totais da turma →
 * "E o pódio de hoje é…" → 3º, 2º e 1º em tela cheia na cor do lugar, com confete a partir
 * do 1º → pódio, com os botões da professora → cards com o resultado de cada aluna (D63), que ficam na tela.
 * [passoFixo] mostra um passo parado e sem animação (capturas de tela).
 */
@Composable
fun ApresentacaoFimAula(
    estado: EstadoAula,
    titulo: String,
    rotuloFim: String,
    /** null na TV espelho (D64): a apresentação anda sozinha, sem botões. */
    aoProxima: (() -> Unit)?,
    aoReabrir: (() -> Unit)? = null,
    passoFixo: Int? = null,
) {
    val resumo = remember(estado.fase) { estado.resumoFim() }
    val roteiro = resumo.roteiro
    val linhas = remember(estado.fase) {
        estado.cards.map { LinhaResultadoUi(it.nome, it.fotoUrl, it.numeroPulseira, it.pontos, it.calorias, it.segundosPorZona) }
    }
    var indice by remember { mutableIntStateOf(passoFixo ?: 0) }
    val animar = passoFixo == null
    val passo = roteiro[indice.coerceIn(0, roteiro.lastIndex)]
    LaunchedEffect(indice) {
        if (animar && indice < roteiro.lastIndex) {
            delay(if (passo == PassoFim.Final) ResumoFim.PODIO_MS else ResumoFim.PASSO_MS)
            indice += 1
        }
    }
    val confete = passo == PassoFim.Final && resumo.podio.isNotEmpty() || passo == PassoFim.Revelar(1)

    Box(Modifier.fillMaxSize().background(Cores.Fundo)) {
        key(indice) {
            when (passo) {
                PassoFim.Totais -> PassoTotais(resumo, animar)
                PassoFim.Suspense -> PassoSuspense(animar)
                is PassoFim.Revelar -> PassoRevelar(passo.lugar, resumo.podio[passo.lugar - 1], animar)
                PassoFim.Final -> if (resumo.podio.isEmpty()) PassoTotais(resumo, animar = false, aviso = "Nenhuma pulseira mandou batimento nesta aula.")
                else PassoPodioFinal(titulo, resumo.podio, animar) {
                    BotoesFinal(rotuloFim, aoProxima, aoReabrir, aoRever = null, aoResultado = { indice = roteiro.lastIndex })
                }
                PassoFim.Cards -> PainelResultado(titulo, "${contagemAlunas(estado.cards.size)} · ${resumo.duracaoMin} min · zona-alvo Z${estado.tipo.zonaAlvo.numero}", linhas) {
                    BotoesFinal(rotuloFim, aoProxima, aoReabrir, aoRever = { indice = 0 })
                }
            }
        }
        if (confete) Confete(animar)
        Row(
            Modifier.align(Alignment.TopEnd).padding(top = 20.dp, end = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (passo == PassoFim.Final) {
                if (resumo.podio.isEmpty()) BotoesFinal(rotuloFim, aoProxima, aoReabrir, aoRever = null)
            } else if (passo != PassoFim.Cards && aoProxima != null) {
                val foco = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
                BotaoTv("Pular", { indice = roteiro.indexOf(PassoFim.Final) }, Modifier.focusRequester(foco))
            }
        }
    }
}

@Composable
private fun BotoesFinal(rotuloFim: String, aoProxima: (() -> Unit)?, aoReabrir: (() -> Unit)?, aoRever: (() -> Unit)?, aoResultado: (() -> Unit)? = null) {
    if (aoProxima == null) return
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BotaoTv(rotuloFim, aoProxima, Modifier.focusRequester(foco), destaque = true)
        if (aoResultado != null) BotaoTv("Ver resultado", aoResultado)
        if (aoReabrir != null) BotaoTv("↻ Retomar ou recomeçar", aoReabrir)
        if (aoRever != null) BotaoTv("Rever", aoRever)
    }
}

// ------------------------------------------------------------------ passos

@Composable
private fun PassoTotais(r: ResumoFim, animar: Boolean, aviso: String? = null) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically)) {
        Text("slimfit", color = Cores.Rosa, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Aula finalizada!", color = Cores.Texto, fontSize = 96.sp, fontWeight = FontWeight.Bold, modifier = Modifier.pop(animar))
        Row(Modifier.subir(animar), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Total(inteiro(r.caloriasTurma.toDouble()), "kcal da turma", Laranja)
            Total("${r.mediaAlvoMin} min", "média na zona-alvo", Verde)
            Total("${r.duracaoMin} min", "de aula", Azul)
        }
        if (aviso != null) Text(aviso, color = Cores.TextoSuave, fontSize = 20.sp)
    }
}

@Composable
private fun Total(valor: String, rotulo: String, cor: Color) {
    Column(
        Modifier.background(Cores.Superficie, RoundedCornerShape(20.dp)).padding(horizontal = 34.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(valor, color = cor, fontSize = 52.sp, fontWeight = FontWeight.ExtraBold)
        Text(rotulo, color = Color(0xFFD4D4D8), fontSize = 18.sp)
    }
}

@Composable
private fun PassoSuspense(animar: Boolean) {
    val escala = if (animar) {
        val t = rememberInfiniteTransition(label = "batida")
        t.animateFloat(1f, 1.06f, infiniteRepeatable(tween(450, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "escala").value
    } else 1f
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            "E o pódio de hoje é…", color = Cores.Texto, fontSize = 88.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            lineHeight = 96.sp, modifier = Modifier.graphicsLayer { scaleX = escala; scaleY = escala },
        )
    }
}

@Composable
private fun PassoRevelar(lugar: Int, c: EstadoCard, animar: Boolean) {
    Column(
        Modifier.fillMaxSize().background(corDoLugar(lugar)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
    ) {
        Text("${lugar}º lugar", color = Cores.Fundo, fontSize = 72.sp, fontWeight = FontWeight.Bold, modifier = Modifier.subir(animar))
        Box(Modifier.pop(animar).size(260.dp).border(10.dp, Color.White, CircleShape).padding(10.dp)) {
            AvatarTv(c.nome, c.fotoUrl, 240.dp, cor = Cores.Fundo, corTexto = Color.White)
        }
        Text(c.primeiroNome, color = Cores.Fundo, fontSize = 56.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.subir(animar))
        Text("${inteiro(c.pontos)} pts · ${inteiro(c.calorias)} kcal", color = Cores.Fundo, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.subir(animar))
    }
}

@Composable
private fun PassoPodioFinal(titulo: String, podio: List<EstadoCard>, animar: Boolean, botoes: @Composable () -> Unit) {
    // Ordem do pódio: 2º, 1º, 3º.
    val colunas = listOf(2, 1, 3).filter { it <= podio.size }
    Column(Modifier.fillMaxSize().padding(start = 40.dp, end = 24.dp, top = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Pódio · $titulo", color = Cores.Texto, fontSize = 44.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            botoes()
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.Bottom) {
            colunas.forEach { lugar ->
                val c = podio[lugar - 1]
                val cor = corDoLugar(lugar)
                val (avatar, altura) = when (lugar) { 1 -> 140.dp to 210.dp; 2 -> 110.dp to 150.dp; else -> 110.dp to 110.dp }
                Column(Modifier.width(300.dp).subir(animar), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(avatar).border(6.dp, cor, CircleShape).padding(6.dp)) {
                        AvatarTv(c.nome, c.fotoUrl, avatar - 12.dp, cor = Color(0xFF27272A), corTexto = Cores.Texto)
                    }
                    Text(c.primeiroNome, color = Cores.Texto, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    Text("${inteiro(c.pontos)} pts · ${inteiro(c.calorias)} kcal", color = Color(0xFFD4D4D8), fontSize = 16.sp)
                    Box(
                        Modifier.fillMaxWidth().height(altura).background(cor, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Text("${lugar}º", color = Cores.Fundo, fontSize = 64.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

// --------------------------------------------------------------- animações

/** Entra crescendo (0,4 → 1,08 → 1) em 0,7 s, como o `pop` do mockup. */
@Composable
private fun Modifier.pop(animar: Boolean): Modifier {
    val p = remember { Animatable(if (animar) 0f else 1f) }
    LaunchedEffect(Unit) { if (animar) p.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    return graphicsLayer {
        val v = p.value
        val s = if (v < 0.7f) 0.4f + 0.68f * (v / 0.7f) else 1.08f - 0.08f * ((v - 0.7f) / 0.3f)
        scaleX = s; scaleY = s
        alpha = (v / 0.7f).coerceAtMost(1f)
    }
}

/** Sobe 60 dp aparecendo, em 0,8 s (o `rise` do mockup). */
@Composable
private fun Modifier.subir(animar: Boolean): Modifier {
    val p = remember { Animatable(if (animar) 0f else 1f) }
    LaunchedEffect(Unit) { if (animar) p.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    return graphicsLayer {
        translationY = (1f - p.value) * 60.dp.toPx()
        alpha = p.value
    }
}

/** 24 papéis caindo e girando em 3,2 s, em loop (o confete do mockup). */
@Composable
private fun Confete(animar: Boolean) {
    val t = if (animar) {
        rememberInfiniteTransition(label = "confete")
            .animateFloat(0f, 1f, infiniteRepeatable(tween(3_200, easing = LinearEasing)), label = "queda").value
    } else 0.35f
    Canvas(Modifier.fillMaxSize()) {
        val papel = Size(12.dp.toPx(), 18.dp.toPx())
        val raio = CornerRadius(3.dp.toPx())
        val percurso = size.height + 80.dp.toPx()
        repeat(24) { i ->
            val fase = (t + ((i * 0.37f) % 3f) / 3.2f) % 1f
            val x = ((i * 53) % 100) / 100f * size.width
            val y = -40.dp.toPx() + fase * percurso
            rotate(fase * 540f, pivot = Offset(x + papel.width / 2, y + papel.height / 2)) {
                drawRoundRect(CorConfete[i % CorConfete.size], topLeft = Offset(x, y), size = papel, cornerRadius = raio)
            }
        }
    }
}
