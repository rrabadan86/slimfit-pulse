package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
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
            val colunas = LayoutTv.colunasResultado(ordem.size)
            Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ordem.chunked(colunas).forEach { fila ->
                    Row(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 290.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        fila.forEach { (posicao, l) ->
                            EscalaPorEspaco(398f, 190f, Modifier.weight(1f).fillMaxHeight(), minimo = 0.5f) { CardResultado(posicao, l, porKcal, maior) }
                        }
                        repeat(colunas - fila.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardResultado(posicao: Int, l: LinhaResultadoUi, porKcal: Boolean, maior: Int) {
    val lugar = if ((if (porKcal) l.kcal else l.pontos) > 0) when (posicao) { 1 -> Ouro; 2 -> Prata; 3 -> Bronze; else -> null } else null
    val forma = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxSize().background(Cores.Superficie, forma)
            .border(BorderStroke(if (lugar != null) 3.dp else 1.dp, lugar ?: Cores.Borda), forma).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(114.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("${posicao}º", color = lugar ?: Cores.Texto, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            AvatarTv(l.nome, l.fotoUrl, 74.dp)
            Text(nomeDoCard(l.nome), color = Cores.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                val kcal = "${l.kcal.roundToInt()}" to "kcal"
                val pontos = "${l.pontos.roundToInt()}" to "pts"
                val (principal, outro) = if (porKcal) kcal to pontos else pontos to kcal
                Text(principal.first, color = Cores.Texto, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                Text(" ${principal.second}", color = Cores.TextoSuave, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(bottom = 4.dp))
                Text("${outro.first} ${outro.second}", color = Cores.TextoSuave, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(bottom = 3.dp))
            }
            Zona.entries.reversed().forEach { z ->
                val s = l.segundosPorZona[z] ?: 0
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Z${z.numero}", color = Cores.TextoSuave, fontSize = 14.sp, modifier = Modifier.width(20.dp))
                    Box(Modifier.weight(1f).height(9.dp).background(Cores.Repouso, RoundedCornerShape(5.dp))) {
                        if (s > 0) Box(Modifier.fillMaxWidth((s / maior.toFloat()).coerceIn(0.03f, 1f)).fillMaxHeight().background(Cores.zona(z), RoundedCornerShape(5.dp)))
                    }
                    Text("${s / 60}'", color = Cores.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(30.dp))
                }
            }
        }
    }
}

/** "Juliana da Silva Prado" → "Juliana P.": cabe embaixo da foto. */
private fun nomeDoCard(nome: String): String {
    val p = nome.trim().split(Regex("\\s+"))
    return if (p.size > 1) "${p.first()} ${p.last().take(1).uppercase()}." else p.first()
}
