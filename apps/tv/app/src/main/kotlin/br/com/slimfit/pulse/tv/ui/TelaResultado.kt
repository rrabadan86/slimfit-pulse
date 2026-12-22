package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private val Ouro = Color(0xFFFACC15)
private val Prata = Color(0xFFCBD5E1)
private val Bronze = Color(0xFFFB923C)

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
            if (aoReabrir != null) BotaoTv("↻ Retomar ou recomeçar", aoReabrir)
            BotaoTv("← Voltar", aoVoltar, Modifier.focusRequester(foco))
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
    Column(Modifier.fillMaxSize().background(Cores.Fundo).padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(titulo, color = Cores.Texto, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detalhe.isNotEmpty()) Text(detalhe, color = Cores.TextoSuave, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!linhas.isNullOrEmpty()) {
                BotaoTv("Pontos", { porKcal = false }, destaque = !porKcal)
                BotaoTv("Calorias", { porKcal = true }, destaque = porKcal)
                Spacer(Modifier.width(14.dp))
            }
            botoes()
        }
        if (aviso != null) Box(Modifier.fillMaxWidth().background(Cores.Alerta, RoundedCornerShape(10.dp)).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(aviso, color = Cores.Fundo, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        if (linhas.isNullOrEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(if (linhas == null) "Carregando…" else "Nenhuma aluna fez esta aula.", color = Cores.TextoSuave, fontSize = 20.sp)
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
    BoxWithConstraints(modifier) {
        val forma = maxHeight / maxWidth
        when {
            forma > 0.95f -> EscalaPorEspaco(398f, 590f, minimo = 0.5f) { CardEmPe(posicao, l, porKcal, maior) }
            forma > 0.57f -> EscalaPorEspaco(398f, 262f, minimo = 0.5f) { CardComCabecalho(posicao, l, porKcal, maior) }
            else -> EscalaPorEspaco(398f, 190f, minimo = 0.5f, maximo = 3.2f) { CardDeitado(posicao, l, porKcal, maior) }
        }
    }
}

private fun corDaPosicao(posicao: Int, l: LinhaResultadoUi, porKcal: Boolean): Color? =
    if ((if (porKcal) l.kcal else l.pontos) > 0) when (posicao) { 1 -> Ouro; 2 -> Prata; 3 -> Bronze; else -> null } else null

private fun Modifier.molduraCard(lugar: Color?): Modifier {
    val forma = RoundedCornerShape(16.dp)
    return fillMaxSize().background(Cores.Superficie, forma).border(BorderStroke(if (lugar != null) 3.dp else 1.dp, lugar ?: Cores.Borda), forma)
}

@Composable
private fun CardDeitado(posicao: Int, l: LinhaResultadoUi, porKcal: Boolean, maior: Int) {
    val lugar = corDaPosicao(posicao, l, porKcal)
    Row(
        Modifier.molduraCard(lugar).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(114.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("${posicao}º", color = lugar ?: Cores.Texto, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            AvatarTv(l.nome, l.fotoUrl, 74.dp)
            Text(nomeDoCard(l.nome), color = Cores.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Numeros(l, porKcal, 1f)
            BarrasDasZonas(l, maior, 1f)
        }
    }
}

/** Duas ou três alunas (D65): foto grande em cima, barras embaixo, na altura toda da tela. */
@Composable
private fun CardEmPe(posicao: Int, l: LinhaResultadoUi, porKcal: Boolean, maior: Int) {
    val lugar = corDaPosicao(posicao, l, porKcal)
    Column(
        Modifier.molduraCard(lugar).padding(horizontal = 26.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("${posicao}º", color = lugar ?: Cores.Texto, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
        AvatarTv(l.nome, l.fotoUrl, 170.dp)
        Text(nomeDoCard(l.nome), color = Cores.Texto, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Numeros(l, porKcal, 1.6f)
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) { BarrasDasZonas(l, maior, 1.45f) }
    }
}

@Composable
private fun CardComCabecalho(posicao: Int, l: LinhaResultadoUi, porKcal: Boolean, maior: Int) {
    val lugar = corDaPosicao(posicao, l, porKcal)
    Column(Modifier.molduraCard(lugar).padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.SpaceEvenly) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            AvatarTv(l.nome, l.fotoUrl, 84.dp)
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(nomeDoCard(l.nome), color = Cores.Texto, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("${posicao}º", color = lugar ?: Cores.Texto, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                }
                Numeros(l, porKcal, 1.15f)
            }
        }
        BarrasDasZonas(l, maior, 1.15f)
    }
}

@Composable
private fun Numeros(l: LinhaResultadoUi, porKcal: Boolean, f: Float) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        val kcal = "${l.kcal.roundToInt()}" to "kcal"
        val pontos = "${l.pontos.roundToInt()}" to "pts"
        val (principal, outro) = if (porKcal) kcal to pontos else pontos to kcal
        Text(principal.first, color = Cores.Texto, fontSize = (28 * f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(" ${principal.second}", color = Cores.TextoSuave, fontSize = (15 * f).sp, modifier = Modifier.weight(1f).padding(bottom = (4 * f).dp))
        Text("${outro.first} ${outro.second}", color = Cores.TextoSuave, fontSize = (17 * f).sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(bottom = (3 * f).dp))
    }
}

@Composable
private fun BarrasDasZonas(l: LinhaResultadoUi, maior: Int, f: Float) = Zona.entries.reversed().forEach { z ->
    val s = l.segundosPorZona[z] ?: 0
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Z${z.numero}", color = Cores.TextoSuave, fontSize = (14 * f).sp, modifier = Modifier.width((20 * f).dp))
        Box(Modifier.weight(1f).height((9 * f).dp).background(Cores.Repouso, RoundedCornerShape((5 * f).dp))) {
            if (s > 0) Box(Modifier.fillMaxWidth((s / maior.toFloat()).coerceIn(0.03f, 1f)).fillMaxHeight().background(Cores.zona(z), RoundedCornerShape((5 * f).dp)))
        }
        Text("${s / 60}'", color = Cores.Texto, fontSize = (15 * f).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width((30 * f).dp))
    }
}

/** "Juliana da Silva Prado" → "Juliana P.": cabe embaixo da foto. */
private fun nomeDoCard(nome: String): String {
    val p = nome.trim().split(Regex("\\s+"))
    return if (p.size > 1) "${p.first()} ${p.last().take(1).uppercase()}." else p.first()
}
