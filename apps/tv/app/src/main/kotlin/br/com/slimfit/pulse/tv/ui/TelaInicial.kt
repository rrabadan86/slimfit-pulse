package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.slimfit.pulse.tela.LayoutTv

/**
 * Início (SPEC → TV da sala → 1; D63): menu à esquerda, relógio, a aula da vez com um único botão que importa, Iniciar aula,
 * e embaixo as aulas de hoje.
 */
@Composable
fun TelaPreAula(
    ui: PreAulaUi,
    aoIniciar: () -> Unit,
    aoAdicionar: () -> Unit,
    aoAbrirMenu: (ItemMenu) -> Unit,
    /** Tocar no card: trocar a pulseira ou tirar a aluna da aula. */
    aoTocarAluna: ((AlunaPreAula) -> Unit)? = null,
    /** Versão nova já baixada, ex.: "0.4.1" (D29). */
    atualizacao: String? = null,
    aoAtualizar: () -> Unit = {},
    /** Tocar numa aula feita hoje: resultado da turma (D41) e, no horário, retomar ou recomeçar (D30). */
    aoTocarAulaDia: ((AulaDoDia) -> Unit)? = null,
    /** Criar aula avulsa (D39). */
    aoAulaAvulsa: () -> Unit = {},
) {
    val foco = remember { FocusRequester() }
    val focoMenu = remember { FocusRequester() }
    // O caminho do controle é dito aqui: pela distância, o Android pulava do botão de baixo para o menu e nunca chegava em Aula avulsa.
    val focoTopo = remember { FocusRequester() }
    val topo = focoTopo.takeIf { ui.podeAvulsa || atualizacao != null }
    val principal = foco.takeIf { ui.titulo != null && (ui.podeIniciar || ui.podeAdicionar) }
    val focoDia = remember { FocusRequester() }
    val abaixo = if (principal == null) focoDia.takeIf { ui.dia.isNotEmpty() } else principal.takeIf { ui.alunas.isEmpty() }
    val desce = if (abaixo != null) Modifier.focusProperties { down = abaixo } else Modifier
    val voltaParaMenu = Modifier.focusProperties { left = focoMenu }
    MolduraTv(ItemMenu.INICIO, aoAbrirMenu, itensDoMenu(pronta = true, ui.espelho), sempreAberto = true, focoAtual = focoMenu, aoLado = principal ?: topo) {
        LaunchedEffect(Unit) { if (!ui.podeIniciar) runCatching { focoMenu.requestFocus() } }
        LaunchedEffect(ui.podeIniciar, ui.titulo) { if (ui.podeIniciar) runCatching { foco.requestFocus() } }
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().height(50.dp)) {
                Text(ui.data, color = Cores.TextoSuave, fontSize = 17.sp, modifier = Modifier.align(Alignment.CenterStart))
                Text(ui.hora, color = Cores.Texto, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.align(Alignment.Center))
                Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (atualizacao != null) BotaoTv("⬆  Atualizar para $atualizacao", aoAtualizar, desce.then(voltaParaMenu).then(if (ui.podeAvulsa) Modifier else Modifier.focusRequester(focoTopo)), destaque = true)
                    if (ui.podeAvulsa) BotaoTv("+ Aula avulsa", aoAulaAvulsa, desce.then(if (atualizacao == null) voltaParaMenu else Modifier).focusRequester(focoTopo))
                    // Com os dois botões à vista não sobra lugar ao lado do relógio.
                    if (!ui.online || atualizacao == null) Text(
                        when {
                            ui.online -> if (ui.espelho) "● TV espelho" else "● online"
                            ui.aEnviar > 0 -> "● sem internet · ${ui.aEnviar} a enviar"
                            else -> "● sem internet"
                        },
                        color = if (ui.online) Cores.TextoSuave else Cores.Alerta, fontSize = 15.sp,
                    )
                }
            }
            if (ui.semAluna.isNotEmpty()) FaixaMensagem("⚠  ${LayoutTv.semAluna(ui.semAluna)} — use Adicionar aluna")
            else ui.alerta?.let { FaixaMensagem(it) }
            AulaDaVezPainel(ui, foco, topo, aoIniciar, aoAdicionar, aoTocarAluna, Modifier.weight(1f))
            if (ui.dia.isNotEmpty()) FaixaDoDia(ui.dia, aoTocarAulaDia, topo.takeIf { principal == null }, focoDia)
        }
    }
}

@Composable
private fun AulaDaVezPainel(
    ui: PreAulaUi,
    foco: FocusRequester,
    topo: FocusRequester?,
    aoIniciar: () -> Unit,
    aoAdicionar: () -> Unit,
    aoTocarAluna: ((AlunaPreAula) -> Unit)?,
    modifier: Modifier,
) {
    val sobe = if (topo != null) Modifier.focusProperties { up = topo } else Modifier
    val sobeDosBotoes = if (ui.alunas.isEmpty()) sobe else Modifier
    Column(
        modifier.fillMaxWidth().background(Cores.Superficie, RoundedCornerShape(18.dp))
            .border(BorderStroke(2.dp, Cores.Rosa), RoundedCornerShape(18.dp)).padding(horizontal = 26.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("AULA DA VEZ", color = Cores.Rosa, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Text(ui.titulo ?: "Nenhuma aula agora", color = Cores.Texto, fontSize = 38.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(ui.situacao, color = Cores.TextoSuave, fontSize = 17.sp, maxLines = 1)
            }
            ui.zonaAlvo?.let { z ->
                Box(Modifier.background(Cores.zona(z), RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 7.dp)) {
                    Text("ZONA-ALVO Z${z.numero} · ${z.rotulo}", color = Cores.Fundo, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        if (ui.alunas.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    when {
                        ui.espelho && ui.titulo != null -> "Nenhuma aluna ainda. A aula aparece aqui quando começar na TV principal."
                        ui.titulo != null -> "Nenhuma aluna ainda. Elas entram pelo app, pela gestão ou pelo botão Adicionar aluna."
                        ui.podeAvulsa -> "Quando houver aula, ela aparece aqui sozinha. Para um evento fora do horário, use Aula avulsa."
                        else -> "Quando houver aula, ela aparece aqui sozinha."
                    },
                    color = Cores.TextoSuave, fontSize = 17.sp, textAlign = TextAlign.Center,
                )
            }
        } else {
            val curtos = LayoutTv.nomesCurtos(ui.alunas.map { it.nome })
            val colunas = LayoutTv.colunasPreAula(ui.alunas.size)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val altura = LayoutTv.alturaLinha(maxHeight.value - 2f, linhasDaGrade(ui.alunas.size, colunas), 10f, 62f, 84f)
                LazyVerticalGrid(GridCells.Fixed(colunas), Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(ui.alunas, key = { _, a -> a.numero }) { i, a -> CartaoAlunaPre(a, curtos[i], altura, aoTocarAluna?.let { f -> { f(a) } }, if (i < colunas) sobe else Modifier) }
                }
            }
        }
        if (ui.titulo != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("${ui.alunas.size} de ${ui.vagas} alunas", color = Cores.TextoSuave, fontSize = 15.sp)
                Text(
                    if (ui.pulseirasLivres.isEmpty()) "Nenhuma pulseira livre" else "Pulseiras livres ${LayoutTv.faixas(ui.pulseirasLivres)}",
                    color = Cores.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            if (ui.podeAdicionar) BotaoTv("+ Adicionar aluna", aoAdicionar, sobeDosBotoes.height(50.dp).then(if (ui.podeIniciar) Modifier else Modifier.focusRequester(foco)))
            if (ui.podeIniciar) {
                BotaoTv("▶  Iniciar aula", aoIniciar, sobeDosBotoes.width(180.dp).height(50.dp).focusRequester(foco), destaque = true)
            } else if (!ui.espelho) {
                Box(Modifier.width(180.dp).height(50.dp).background(Cores.Repouso, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Text("Iniciar aula", color = Cores.SemSinal, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Quatro aulas à vista, com a da vez em terceiro; as outras do dia aparecem andando com o controle. */
@Composable
private fun FaixaDoDia(aulas: List<AulaDoDia>, aoTocar: ((AulaDoDia) -> Unit)?, topo: FocusRequester?, foco: FocusRequester) {
    val inicial = aulas.indexOfFirst { it.daVez }.let { v -> if (v >= 0) v else aulas.indexOfFirst { !it.passada }.let { if (it >= 0) it else aulas.size } }
    val rolagem = rememberLazyListState((inicial - 2).coerceIn(0, (aulas.size - 4).coerceAtLeast(0)))
    // A aula da vez mudou: a faixa acompanha.
    LaunchedEffect(inicial) { rolagem.scrollToItem((inicial - 2).coerceIn(0, (aulas.size - 4).coerceAtLeast(0))) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Aulas de hoje", color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val largura = (maxWidth - 36.dp) / 4
            LazyRow(Modifier.focusRequester(foco), state = rolagem, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(aulas, key = { it.id.ifEmpty { it.hora } }) { a ->
                    CartaoAulaDia(a, largura, if (a.passada && a.feita && a.id.isNotEmpty() && aoTocar != null) ({ aoTocar(a) }) else null, if (topo != null) Modifier.focusProperties { up = topo } else Modifier)
                }
            }
        }
    }
}

@Composable
private fun CartaoAulaDia(a: AulaDoDia, largura: Dp, aoClicar: (() -> Unit)?, modifier: Modifier = Modifier) {
    val interacao = remember { MutableInteractionSource() }
    var focado by remember { mutableStateOf(false) }
    val forma = RoundedCornerShape(14.dp)
    val naoHouve = a.passada && !a.feita
    val alunas = contagemAlunas(a.alunas)
    val (texto, cor) = when {
        a.agora -> "agora · $alunas" to Cores.Rosa
        naoHouve -> "não aconteceu" to Cores.TextoSuave
        a.passada && a.reabrivel -> "feita · $alunas · dá para retomar" to Cores.Ok
        a.passada -> listOf("feita", alunas, a.detalhe).filter { it.isNotEmpty() }.joinToString(" · ") to Cores.Ok
        else -> "$alunas · ${a.detalhe}" to Cores.Alerta
    }
    Column(
        modifier.width(largura).height(76.dp).background(if (focado) Cores.Repouso else Cores.Superficie, forma)
            .border(BorderStroke(if (focado) 3.dp else if (a.daVez) 2.dp else 1.dp, if (focado) Color.White else if (a.daVez) Cores.Rosa else Cores.Borda), forma)
            .onFocusChanged { focado = it.isFocused }
            // As que não abrem nada também recebem o foco: é assim que o controle rola a faixa.
            .then(if (aoClicar != null) Modifier.clickable(interactionSource = interacao, indication = null, onClick = aoClicar) else Modifier.focusable())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(a.hora, color = if (naoHouve) Cores.TextoSuave else Cores.Texto, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
            Text(a.tipo, color = Cores.TextoSuave, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 3.dp))
        }
        Text(texto, color = cor, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
