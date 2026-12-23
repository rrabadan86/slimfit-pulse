package br.com.slimfit.pulse.tv.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.slimfit.pulse.aula.EstadoAula
import br.com.slimfit.pulse.aula.EstadoCard
import br.com.slimfit.pulse.aula.PassoFim
import br.com.slimfit.pulse.aula.ResumoFim
import br.com.slimfit.pulse.aula.resumoFim
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.tela.LayoutTv
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

internal fun corDoLugar(lugar: Int) = when (lugar) { 1 -> Cores.Rosa; 2 -> Cores.zona(Zona.Z1); else -> Cores.zona(Zona.Z4) }
private val numeros = NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-BR"))
private fun inteiro(v: Double) = numeros.format(v.roundToInt())

/**
 * Fim da aula (SPEC → TV → 3; D87): os totais que a turma fez junta → "Quem sobe hoje?" → 3º, 2º e 1º em tela cheia na cor do
 * lugar → pódio com o que as outras conseguiram e os botões da professora → resultado de cada aluna (D63), que fica na tela.
 * [passoFixo] mostra um passo parado (capturas de tela).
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
    val passo = roteiro[indice.coerceIn(0, roteiro.lastIndex)]
    LaunchedEffect(indice) {
        if (passoFixo == null && indice < roteiro.lastIndex) {
            delay(ResumoFim.duracaoMs(passo))
            indice += 1
        }
    }

    Box(Modifier.fillMaxSize().background(Cores.Fundo)) {
        key(indice) {
            when (passo) {
                PassoFim.Totais -> PassoTotais(resumo, estado.tipo.zonaAlvo)
                PassoFim.Suspense -> PassoSuspense(estado.cards.filter { it.segundosAtivos > 0 || it.pontos > 0.0 })
                is PassoFim.Revelar -> PassoRevelar(passo.lugar, resumo.podio[passo.lugar - 1])
                PassoFim.Final -> if (resumo.podio.isEmpty()) {
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically)) {
                        Titulo("Aula concluída", 96f)
                        Txt("Nenhuma pulseira mandou batimento nesta aula.", 30f, cor = Cores.TextoSuave)
                        BotoesFinal(rotuloFim, aoProxima, aoReabrir, aoRever = null)
                    }
                } else PassoPodioFinal(resumo) { BotoesFinal(rotuloFim, aoProxima, aoReabrir, aoRever = null, aoResultado = { indice = roteiro.lastIndex }) }
                PassoFim.Cards -> PainelResultado(titulo, "${contagemAlunas(estado.cards.size)}, ${resumo.duracaoMin} min, alvo na zona ${estado.tipo.zonaAlvo.numero}", linhas) {
                    BotoesFinal(rotuloFim, aoProxima, aoReabrir, aoRever = { indice = 0 })
                }
            }
        }
        if (passo != PassoFim.Final && passo != PassoFim.Cards && aoProxima != null) {
            val foco = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
            BotaoTv(
                "Pular", { indice = roteiro.indexOf(PassoFim.Final) }, Modifier.align(Alignment.TopEnd).padding(top = 28.dp, end = 32.dp).focusRequester(foco),
                estilo = if (passo is PassoFim.Revelar) Estilo.CONTORNO else Estilo.LINHA, altura = 48.dp,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BotoesFinal(rotuloFim: String, aoProxima: (() -> Unit)?, aoReabrir: (() -> Unit)?, aoRever: (() -> Unit)?, aoResultado: (() -> Unit)? = null) {
    if (aoProxima == null) return
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BotaoTv(rotuloFim, aoProxima, Modifier.focusRequester(foco), destaque = true)
        if (aoResultado != null) BotaoTv("Resultado", aoResultado)
        if (aoReabrir != null) BotaoTv("Retomar ou recomeçar", aoReabrir)
        if (aoRever != null) BotaoTv("Rever", aoRever)
    }
}

// ------------------------------------------------------------------ passos

@Composable
private fun PassoTotais(r: ResumoFim, alvo: Zona) {
    val umaSo = r.podio.size <= 1 && r.conquistas.isEmpty()
    Column(Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 52.dp)) {
        Txt(if (umaSo) "Aula concluída. Você fez:" else "Aula concluída. Juntas, vocês fizeram:", 44f, Modifier.entra(), peso = Pesado)
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
            Total(r.caloriasTurma, "calorias", Cores.Texto, 300)
            Total(r.minutosAlvoTurma, "minutos na zona ${alvo.numero}", Cores.zona(alvo), 1_500)
            Total(r.pontosTurma, if (r.bateuMeta) "pontos: meta batida!" else "pontos", Cores.Rosa, 2_700)
        }
    }
}

@Composable
private fun Total(valor: Int, rotulo: String, cor: Color, esperaMs: Int) {
    val conta = rememberEntrada(1_300, esperaMs, LinearEasing)
    // Só o número muda a cada quadro; por isso fica numa função à parte.
    Row(Modifier.fillMaxWidth().entra(esperaMs, de = 60.dp, duracaoMs = 600), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        Box(Modifier.width(660.dp).alignByBaseline(), contentAlignment = Alignment.CenterEnd) { NumeroSubindo(valor, cor) { conta.value } }
        Txt(rotulo, 40f, Modifier.alignByBaseline(), cor = cor)
    }
}

@Composable
private fun NumeroSubindo(valor: Int, cor: Color, parte: () -> Float) = Titulo(inteiro(valor * (1.0 - (1.0 - parte()).pow(3))), 184f, cor = cor)

@Composable
private fun PassoSuspense(cards: List<EstadoCard>) {
    val n = cards.size
    val (porLinha, tamanho) = LayoutTv.circulos(n, 1160f, 300f, 0f, 22f, 150f)
    val anda = rememberEntrada(3_600, curva = LinearEasing)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(72.dp, Alignment.CenterVertically)) {
        Titulo(if (n == 1) "Parabéns!" else "Quem sobe hoje?", 112f)
        Column(verticalArrangement = Arrangement.spacedBy(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            cards.chunked(porLinha).forEachIndexed { l, linha ->
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    linha.forEachIndexed { k, c ->
                        val i = l * porLinha + k
                        // Uma roleta que vai perdendo força.
                        fun acesa() = n == 1 || ((n * 3) * (1f - (1f - anda.value).pow(2.2f))).toInt().coerceAtMost(n * 3 - 1) % n == i
                        Box(Modifier.graphicsLayer { val a = acesa(); alpha = if (a) 1f else 0.38f; scaleX = if (a) 1.18f else 1f; scaleY = scaleX }) {
                            FotoComBorda(c.nome, c.fotoUrl, tamanho, 7f, Cores.Borda)
                            Box(Modifier.graphicsLayer { alpha = if (acesa()) 1f else 0f }) { FotoComBorda(c.nome, c.fotoUrl, tamanho, 7f, Cores.Rosa) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PassoRevelar(lugar: Int, c: EstadoCard) {
    val volta = rememberVolta(1_000f)
    Box(Modifier.fillMaxSize()) {
        CirculoAbrindo(corDoLugar(lugar))
        // Atrás da foto e do nome: papel nenhum cobre quem ganhou.
        if (lugar == 1) Confete(34, comPreto = true)
        NaCor(Cores.Fundo) {
            Titulo("$lugar", 800f, Modifier.align(Alignment.CenterStart).offset(x = if (lugar == 1) (-20).dp else 8.dp).vemDoLado((-700).dp, 250), entrelinha = 0.95f)
            Column(Modifier.offset(x = 600.dp, y = 60.dp).width(640.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(360.dp).estoura(600)) {
                    Box(Modifier.fillMaxSize().onda(volta, Color.White, ate = 1.6f))
                    FotoComBorda(c.nome, c.fotoUrl, 360f, 16f, Cores.Fundo, Modifier.batendo(volta))
                }
                Box(Modifier.padding(top = 30.dp).fillMaxWidth().entra(850, de = 60.dp), contentAlignment = Alignment.Center) { TituloQueCabe(c.primeiroNome, 112f, alinhar = TextAlign.Center) }
                Txt("${inteiro(c.pontos)} pts, ${c.minutosAlvo} min no alvo", 36f, Modifier.padding(top = 12.dp).entra(1_000, de = 60.dp))
            }
        }
    }
}

@Composable
private fun PassoPodioFinal(resumo: ResumoFim, botoes: @Composable () -> Unit) {
    val volta = rememberVolta(1_000f)
    val podio = resumo.podio
    Confete(20, largura = 0.58f)
    Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 48.dp), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
        Row(Modifier.width(720.dp).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.Bottom) {
            // Ordem do pódio: 2º, 1º, 3º. Cada um sobe do chão, o 1º por último.
            listOf(2, 1, 3).filter { it <= podio.size }.forEach { lugar ->
                val c = podio[lugar - 1]
                val cor = corDoLugar(lugar)
                val (foto, altura, espera) = when (lugar) { 1 -> Triple(190f, 330.dp, 400); 2 -> Triple(150f, 240.dp, 200); else -> Triple(140f, 180.dp, 0) }
                val sobe = rememberEntrada(800, espera)
                Column(Modifier.width(232.dp).graphicsLayer { translationY = (1f - sobe.value) * size.height * 1.05f }, horizontalAlignment = Alignment.CenterHorizontally) {
                    FotoComBorda(c.nome, c.fotoUrl, foto, 9f, cor, Modifier.batendo(volta))
                    Box(Modifier.padding(top = 12.dp), contentAlignment = Alignment.Center) { TituloQueCabe(c.primeiroNome, 38f, alinhar = TextAlign.Center, largo = false) }
                    Txt("${inteiro(c.pontos)} pts", 24f, Modifier.padding(top = 2.dp), cor = Cores.TextoSuave, peso = MeioNegrito)
                    Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(altura).background(cor, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)), contentAlignment = Alignment.TopCenter) {
                        Titulo("$lugar", 150f, Modifier.padding(top = 8.dp), cor = Cores.Fundo)
                    }
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(top = 52.dp, bottom = 44.dp)) {
            // Quem não subiu também conseguiu alguma coisa; com muita gente a lista fica mais junta.
            val lista = resumo.conquistas
            // Todas no pódio (até três alunas): no lugar da lista, o que elas fizeram juntas.
            Txt(if (lista.isNotEmpty()) "E hoje também teve" else if (podio.size == 1) "O seu treino de hoje" else "O treino de vocês", 36f, peso = Pesado)
            if (lista.isEmpty()) Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(resumo.caloriasTurma to "calorias", resumo.minutosAlvoTurma to "min no alvo", resumo.pontosTurma to "pontos").forEach { (n, rotulo) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Titulo(inteiro(n.toDouble()), 72f, Modifier.alignByBaseline())
                        Txt(rotulo, 26f, Modifier.alignByBaseline(), cor = Cores.TextoSuave)
                    }
                }
            }
            BoxWithConstraints(Modifier.weight(1f).padding(top = 20.dp)) {
            // Cada linha mede 76 em tamanho cheio (foto de 62 + 14 de respiro): encolhe só o que precisar para caber.
            val f = if (lista.isEmpty()) 1f else (maxHeight.value / (lista.size * 76f)).coerceAtMost(1f)
            val letra = if (lista.size <= 9) f.coerceAtLeast(0.7f) else f
            Column(verticalArrangement = Arrangement.spacedBy((14 * f).dp)) {
                lista.sortedBy { it.numeroPulseira }.forEachIndexed { i, c ->
                    Row(Modifier.entra(1_000 + i * 120), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        AvatarTv(c.nome, c.fotoUrl, (62 * f).dp)
                        Column {
                            Txt(c.primeiroNome, 25f * letra, peso = Pesado, entrelinha = 1.1f)
                            Txt(c.conquista.orEmpty(), 21f * letra, cor = Cores.TextoSuave, peso = FontWeight(500), entrelinha = 1.2f)
                        }
                    }
                }
            }
            }
            Spacer(Modifier.height(12.dp))
            botoes()
        }
    }
}
