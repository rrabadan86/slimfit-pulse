package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Itens do menu lateral (D63); o desenho é um caminho SVG de 24×24. */
enum class ItemMenu(val rotulo: String, internal val desenho: String) {
    INICIO("Início", "M3 11 12 4l9 7v9h-6v-6H9v6H3z"),
    PULSEIRAS("Pulseiras", "M7 10a3 3 0 0 1 3-3h4a3 3 0 0 1 3 3v4a3 3 0 0 1-3 3h-4a3 3 0 0 1-3-3zM9 7V3h6v4M9 17v4h6v-4"),
    CONFIGURACOES("Configurações", "M4 7h9M17 7h3M4 17h3M11 17h9M13 7a2 2 0 1 0 4 0a2 2 0 1 0-4 0M7 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0"),
}

/** Sem login ou sala ainda não há Início; a TV espelho não ouve pulseiras (D64). */
fun itensDoMenu(pronta: Boolean, espelho: Boolean): List<ItemMenu> =
    ItemMenu.entries.filter { (pronta || it != ItemMenu.INICIO) && (!espelho || it != ItemMenu.PULSEIRAS) }

private val MENU_ABERTO = 220.dp
private val MENU_FECHADO = 76.dp

/**
 * Prancheta com o menu à esquerda. No Início ele fica aberto; nas outras telas mostra só os ícones e abre por cima do conteúdo
 * quando o controle remoto chega nele, sem empurrar a tela.
 * O conteúdo só é montado depois de medir a tela: pedidos de foco precisam estar dentro dele, senão chegam antes dos botões.
 */
@Composable
fun MolduraTv(
    atual: ItemMenu,
    aoAbrir: (ItemMenu) -> Unit,
    itens: List<ItemMenu> = ItemMenu.entries,
    sempreAberto: Boolean = false,
    /** Recebe o foco no item atual, para quando a tela não tem botão em que começar. */
    focoAtual: FocusRequester? = null,
    /** Para onde vai a seta para a direita no item atual; sem isto, o Android escolhe o mais perto. */
    aoLado: FocusRequester? = null,
    conteudo: @Composable () -> Unit,
) {
    var comFoco by remember { mutableStateOf(false) }
    val aberto = sempreAberto || comFoco
    PranchetaTv {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(start = if (sempreAberto) MENU_ABERTO else MENU_FECHADO)) { conteudo() }
            Row(Modifier.fillMaxHeight()) {
                Column(
                    Modifier.width(if (aberto) MENU_ABERTO else MENU_FECHADO).fillMaxHeight().background(Cores.Fundo)
                        .onFocusChanged { comFoco = it.hasFocus }.padding(horizontal = 12.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        if (aberto) "slimfit" else "slim", color = Cores.Rosa, fontSize = if (aberto) 26.sp else 20.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, modifier = Modifier.height(66.dp).padding(start = if (aberto) 12.dp else 5.dp),
                    )
                    itens.filter { it != ItemMenu.CONFIGURACOES }.forEach { BotaoMenu(it, it == atual, aberto, it == itens.first(), focoAtual, aoAbrir, aoLado) }
                    Spacer(Modifier.weight(1f))
                    if (ItemMenu.CONFIGURACOES in itens) BotaoMenu(ItemMenu.CONFIGURACOES, atual == ItemMenu.CONFIGURACOES, aberto, itens.size == 1, focoAtual, aoAbrir)
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(Cores.Repouso))
            }
        }
    }
}

@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun BotaoMenu(item: ItemMenu, atual: Boolean, aberto: Boolean, primeiro: Boolean, foco: FocusRequester?, aoAbrir: (ItemMenu) -> Unit, aoLado: FocusRequester? = null) {
    val interacao = remember { MutableInteractionSource() }
    var focado by remember { mutableStateOf(false) }
    val forma = RoundedCornerShape(14.dp)
    val cor = if (atual) Cores.Fundo else if (focado) Cores.Texto else Cores.TextoSuave
    Row(
        Modifier.fillMaxWidth().height(52.dp)
            .background(if (atual) Cores.Rosa else if (focado) Cores.Superficie else Cores.Fundo, forma)
            .border(BorderStroke(if (focado) 3.dp else 0.dp, if (focado) Color.White else Color.Transparent), forma)
            // As pontas do menu não deixam o controle escapar para cima ou para baixo.
            .focusProperties { if (primeiro) up = FocusRequester.Cancel; if (item == ItemMenu.CONFIGURACOES) down = FocusRequester.Cancel; if (atual && aoLado != null) right = aoLado }
            .then(if (atual && foco != null) Modifier.focusRequester(foco) else Modifier)
            .onFocusChanged { focado = it.isFocused }
            // Tocar no item em que já se está não faz nada.
            .clickable(interactionSource = interacao, indication = null) { if (!atual) aoAbrir(item) }
            .padding(start = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconeMenu(item.desenho, cor)
        if (aberto) Text(item.rotulo, color = cor, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun IconeMenu(desenho: String, cor: Color) {
    val caminho = remember(desenho) { PathParser().parsePathString(desenho).toPath() }
    Canvas(Modifier.size(24.dp)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            drawPath(caminho, cor, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
