package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.nuvem.posicionar
import br.com.slimfit.pulse.tela.LayoutTv
import kotlin.math.roundToInt

data class LinhaResultadoUi(
    val nome: String,
    val fotoUrl: String?,
    val pulseira: Int,
    val pontos: Double,
    val kcal: Double,
    val segundosPorZona: Map<Zona, Int>,
)

fun contagemAlunas(n: Int) = "$n ${if (n == 1) "aluna" else "alunas"}"

/** Resultado de uma aula já realizada hoje (D41), um card por aluna (D63). */
@Composable
fun TelaResultadoAula(
    titulo: String,
    detalhe: String,
    linhas: List<LinhaResultadoUi>?,
    aviso: String?,
    aoReabrir: (() -> Unit)?,
    aoVoltar: () -> Unit,
) {
    val foco = remember { FocusRequester() }
    PranchetaTv {
        LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
        PainelResultado(titulo, detalhe, linhas, aviso) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (aoReabrir != null) BotaoTv("Retomar ou recomeçar", aoReabrir, altura = 52.dp)
                BotaoTv("Voltar", aoVoltar, Modifier.focusRequester(foco), altura = 52.dp)
            }
        }
    }
}

/**
 * Cards com foto, calorias, pontos e minutos em cada zona. Pontos é a posição oficial, a mesma do app da aluna;
 * Calorias só muda a ordem aqui na TV.
 */
@Composable
fun PainelResultado(titulo: String, detalhe: String, linhas: List<LinhaResultadoUi>?, aviso: String? = null, botoes: @Composable () -> Unit) {
    var porKcal by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Cores.Fundo).padding(start = 36.dp, end = 36.dp, top = 26.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                TituloQueCabe(titulo.replace(" · ", ", "), 32f, largo = false)
                if (detalhe.isNotEmpty()) TituloQueCabe(detalhe, 19f, largo = false, peso = MeioNegrito, cor = Cores.TextoSuave, minimo = 0.7f)
            }
            if (!linhas.isNullOrEmpty()) {
                BotaoTv("Pontos", { porKcal = false }, estilo = if (!porKcal) Estilo.MARCADO else Estilo.LINHA, altura = 52.dp)
                BotaoTv("Calorias", { porKcal = true }, Modifier.padding(end = 16.dp), estilo = if (porKcal) Estilo.MARCADO else Estilo.LINHA, altura = 52.dp)
            }
            botoes()
        }
        if (aviso != null) Recado(aviso)
        if (linhas.isNullOrEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Txt(if (linhas == null) "Carregando…" else "Nenhuma aluna fez esta aula.", 30f, cor = Cores.TextoSuave)
            }
        } else {
            val ordem = remember(linhas, porKcal) {
                if (porKcal) posicionar(linhas, { it.kcal }, { it.pontos }, { it.nome }) else posicionar(linhas, { it.pontos }, { it.kcal }, { it.nome })
            }
            // Mesma escala nas barras de todas: dá para comparar uma aluna com a outra.
            val maior = remember(linhas) { linhas.maxOf { l -> l.segundosPorZona.values.maxOrNull() ?: 0 }.coerceAtLeast(60) }
            Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                var inicio = 0
                LayoutTv.filasResultado(ordem.size).forEach { quantos ->
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ordem.subList(inicio, inicio + quantos).forEach { (posicao, l) -> CardResultado(posicao, l, porKcal, maior, Modifier.weight(1f).fillMaxHeight()) }
                    }
                    inicio += quantos
                }
            }
        }
    }
}

/** Escolhe o desenho pela forma do espaço (D65): em pé, com cabeçalho em cima, ou deitado. */
@Composable
private fun CardResultado(posicao: Int, l: LinhaResultadoUi, porKcal: Boolean, maior: Int, modifier: Modifier) {
    val cor = if ((if (porKcal) l.kcal else l.pontos) > 0 && posicao <= 3) corDoLugar(posicao) else null
    BoxWithConstraints(modifier.background(Cores.Superficie, RoundedCornerShape(28.dp))) {
        val forma = maxHeight / maxWidth
        when {
            forma > 0.95f -> EscalaPorEspaco(394f, 590f, minimo = 0.5f) {
                Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                    FotoComLugar(l, posicao, cor, 200f)
                    TituloQueCabe(nomeDoCard(l.nome), 38f, largo = false, alinhar = TextAlign.Center)
                    Numeros(l, porKcal, 1.6f)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { BarrasDasZonas(l, maior, 1.45f) }
                }
            }
            forma > 0.57f -> EscalaPorEspaco(394f, 262f, minimo = 0.5f) {
                Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 14.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        FotoComLugar(l, posicao, cor, 98f)
                        Column(Modifier.weight(1f)) {
                            TituloQueCabe(nomeDoCard(l.nome), 25f, largo = false)
                            Numeros(l, porKcal, 1.15f)
                        }
                    }
                    Column { BarrasDasZonas(l, maior, 1.1f) }
                }
            }
            else -> EscalaPorEspaco(394f, 190f, minimo = 0.5f, maximo = 3.2f) {
                Row(Modifier.fillMaxSize().padding(start = 18.dp, end = 20.dp, top = 12.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(116.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FotoComLugar(l, posicao, cor, 108f)
                        TituloQueCabe(nomeDoCard(l.nome), 20f, largo = false, alinhar = TextAlign.Center)
                    }
                    Column(Modifier.weight(1f)) {
                        Numeros(l, porKcal, 1f)
                        BarrasDasZonas(l, maior, 1f)
                    }
                }
            }
        }
    }
}

/** A foto com a posição num canto; as três primeiras têm a cor do lugar no pódio. */
@Composable
private fun FotoComLugar(l: LinhaResultadoUi, posicao: Int, cor: Color?, tamanho: Float) = Box {
    FotoComBorda(l.nome, l.fotoUrl, tamanho, if (cor != null) tamanho * 0.06f else 0f, cor ?: Color.Transparent)
    val selo = tamanho * 0.36f
    Box(Modifier.align(Alignment.TopEnd).width(selo.dp).height(selo.dp).background(cor ?: Cores.Trilho, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
        Txt("${posicao}º", selo * 0.5f, cor = if (cor != null) Cores.Fundo else Cores.Texto, peso = Pesado)
    }
}

@Composable
private fun Numeros(l: LinhaResultadoUi, porKcal: Boolean, f: Float) {
    Row(Modifier.fillMaxWidth()) {
        val kcal = "${l.kcal.roundToInt()}" to "kcal"
        val pontos = "${l.pontos.roundToInt()}" to "pts"
        val (principal, outro) = if (porKcal) kcal to pontos else pontos to kcal
        Titulo(principal.first, 36 * f, Modifier.alignByBaseline(), entrelinha = 1.1f, fonte = LocalFontes.current.numero)
        Txt(principal.second, 17 * f, Modifier.alignByBaseline().padding(start = 6.dp).weight(1f))
        Txt("${outro.first} ${outro.second}", 18 * f, Modifier.alignByBaseline(), cor = Cores.TextoSuave, peso = MeioNegrito)
    }
}

@Composable
private fun BarrasDasZonas(l: LinhaResultadoUi, maior: Int, f: Float) = Zona.entries.reversed().forEach { z ->
    val s = l.segundosPorZona[z] ?: 0
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Txt("Z${z.numero}", 14 * f, Modifier.width((22 * f).dp), cor = Cores.TextoSuave)
        Box(Modifier.weight(1f).height((10 * f).dp).background(Cores.TrilhoMeta, RoundedCornerShape((5 * f).dp))) {
            if (s > 0) Box(Modifier.fillMaxWidth((s / maior.toFloat()).coerceIn(0.03f, 1f)).fillMaxHeight().background(Cores.zona(z), RoundedCornerShape((5 * f).dp)))
        }
        Txt("${s / 60} min", 15 * f, Modifier.width((54 * f).dp), alinhar = TextAlign.End)
    }
}

/** "Juliana da Silva Prado" → "Juliana P.": cabe embaixo da foto. */
private fun nomeDoCard(nome: String): String {
    val p = nome.trim().split(Regex("\\s+"))
    return if (p.size > 1) "${p.first()} ${p.last().take(1).uppercase()}." else p.first()
}
