package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.slimfit.pulse.tela.LayoutTv

/**
 * Antes da aula (SPEC → TV da sala → 1; D88). Fora do horário, o dia: relógio e a fila de aulas. Quando a vinculação abre, a
 * chegada: a contagem e um lugar para cada pulseira.
 */
@Composable
fun TelaPreAula(
    ui: PreAulaUi,
    aoIniciar: () -> Unit,
    aoAdicionar: () -> Unit,
    aoAbrirMenu: (ItemMenu) -> Unit,
    /** Tocar numa aluna da turma: trocar a pulseira ou tirar da aula. */
    aoTocarAluna: ((AlunaPreAula) -> Unit)? = null,
    /** Tocar numa pulseira ligada: dizer de quem é. */
    aoTocarLigada: ((PulseiraLigada) -> Unit)? = null,
    /** Tocar num lugar livre: escolher quem vai usar aquele número. */
    aoTocarLivre: ((Int) -> Unit)? = null,
    /** Versão nova já baixada, ex.: "0.4.1" (D29). */
    atualizacao: String? = null,
    aoAtualizar: () -> Unit = {},
    /** Tocar numa aula feita hoje: resultado da turma (D41) e, no horário, retomar ou recomeçar (D30). */
    aoTocarAulaDia: ((AulaDoDia) -> Unit)? = null,
    /** Criar aula avulsa (D39). */
    aoAulaAvulsa: () -> Unit = {},
    /** Quem está na TV escolheu ver o dia (true) ou a chegada (false); null = a TV decide pela hora. */
    verDia: Boolean? = null,
    aoVerDia: (Boolean) -> Unit = {},
) = PranchetaTv {
    if (ui.nome == null || verDia ?: !ui.aberta) Dia(ui, aoAbrirMenu, atualizacao, aoAtualizar, aoTocarAulaDia, aoAulaAvulsa) { aoVerDia(false) }
    else Chegada(ui, aoIniciar, aoAdicionar, aoTocarAluna, aoTocarLigada, aoTocarLivre) { aoVerDia(true) }
}

// --------------------------------------------------------------------- o dia

@Composable
private fun Dia(
    ui: PreAulaUi, aoAbrirMenu: (ItemMenu) -> Unit, atualizacao: String?, aoAtualizar: () -> Unit,
    aoTocarAulaDia: ((AulaDoDia) -> Unit)?, aoAulaAvulsa: () -> Unit, aoAbrirChegada: () -> Unit,
) {
    val focoTopo = remember { FocusRequester() }
    val focoVez = remember { FocusRequester() }
    val focoFila = remember { FocusRequester() }
    val inicial = ui.dia.indexOfFirst { it.daVez }.let { v -> if (v >= 0) v else ui.dia.indexOfFirst { !it.passada }.let { if (it >= 0) it else ui.dia.lastIndex } }
    val primeira = (inicial - 2).coerceIn(0, (ui.dia.size - 6).coerceAtLeast(0))
    val rolagem = rememberLazyListState(primeira)
    // A aula da vez mudou: a fila acompanha.
    LaunchedEffect(inicial) { if (ui.dia.isNotEmpty()) rolagem.scrollToItem(primeira) }
    // Caminho do controle dito aqui: pela distância, o Android pulava botões (relato no Chromecast, D80).
    fun fila() = if (inicial >= 0 && rolagem.layoutInfo.visibleItemsInfo.any { it.index == inicial }) focoVez else focoFila
    val desce = if (ui.dia.isEmpty()) Modifier else Modifier.focusProperties { down = fila() }
    var focou by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 36.dp, bottom = 34.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Txt("slimfit", 36f, Modifier.weight(1f), cor = Cores.Rosa, peso = Pesado)
            if (atualizacao != null) BotaoTv("Atualizar para $atualizacao", aoAtualizar, desce.focusRequester(focoTopo), destaque = true, altura = 52.dp)
            if (ui.podeAvulsa) BotaoTv("Aula avulsa", aoAulaAvulsa, desce.then(if (atualizacao == null) Modifier.focusRequester(focoTopo) else Modifier), altura = 52.dp)
            if (!ui.espelho) BotaoTv("Pulseiras", { aoAbrirMenu(ItemMenu.PULSEIRAS) }, desce.then(if (atualizacao == null && !ui.podeAvulsa) Modifier.focusRequester(focoTopo) else Modifier), altura = 52.dp)
            BotaoTv("Configurações", { aoAbrirMenu(ItemMenu.CONFIGURACOES) }, desce.then(if (atualizacao == null && !ui.podeAvulsa && ui.espelho) Modifier.focusRequester(focoTopo) else Modifier), altura = 52.dp)
        }
        if (ui.alerta != null) Recado(ui.alerta, Modifier.padding(top = 18.dp))
        LaunchedEffect(Unit) { if (ui.dia.isEmpty() && !focou) focou = runCatching { focoTopo.requestFocus() }.isSuccess }
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(680.dp)) {
                Titulo(ui.hora, if (ui.alerta != null) 158f else 192f, Modifier.offset(x = (-8).dp), entrelinha = 0.95f)
                val estado = when {
                    !ui.online && ui.aEnviar > 0 -> "\nSem internet, ${ui.aEnviar} batimentos a enviar"
                    !ui.online -> "\nSem internet"
                    ui.espelho -> ", TV espelho"
                    else -> ""
                }
                Txt(ui.data + estado, 26f, Modifier.padding(top = 10.dp), cor = if (ui.online) Cores.TextoSuave else Cores.Alerta, peso = MeioNegrito, linhas = 2)
            }
            Column(Modifier.weight(1f)) {
                Txt(ui.chamada, 46f, peso = Pesado, linhas = 3, entrelinha = 1.08f)
                if (ui.nome != null) Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    ui.alunas.take(5).forEachIndexed { i, a -> key(a.usuarioId, a.numero) { Box(Modifier.offset(x = (-14 * i).dp)) { FotoComBorda(a.nome, a.fotoUrl, 72f, 4f, Cores.Fundo) } } }
                    val n = ui.alunas.size
                    Txt(if (n == 0) "Ninguém entrou ainda" else if (n == 1) "1 já entrou" else "$n já entraram", 24f, Modifier.offset(x = if (n > 0) (16 - 14 * (minOf(n, 5) - 1)).dp else 0.dp), cor = Cores.TextoSuave, peso = MeioNegrito)
                }
            }
        }
        if (ui.dia.isEmpty()) {
            if (!ui.carregando) Txt("Quando houver aula na grade, ela aparece aqui.", 26f, Modifier.padding(bottom = 60.dp), cor = Cores.TextoSuave, peso = MeioNegrito)
        } else BoxWithConstraints(Modifier.fillMaxWidth().height(268.dp)) {
            val largura = (maxWidth - 60.dp) / 6
            LazyRow(Modifier.offset(x = (-10).dp).wrapContentWidth(Alignment.Start, unbounded = true).width(maxWidth + 20.dp).focusRequester(focoFila), state = rolagem, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(ui.dia, key = { it.id.ifEmpty { it.hora } }) { a ->
                    val i = ui.dia.indexOf(a)
                    val foco = if (i == inicial) {
                        LaunchedEffect(Unit) { if (!focou) focou = runCatching { focoVez.requestFocus() }.isSuccess }
                        Modifier.focusRequester(focoVez)
                    } else Modifier
                    CartaoAula(a, foco.focusProperties { up = focoTopo }.width(largura).entra((i - primeira).coerceIn(0, 6) * 60)) {
                        when {
                            a.passada && a.feita && a.id.isNotEmpty() -> aoTocarAulaDia?.invoke(a)
                            a.daVez -> aoAbrirChegada()
                        }
                    }
                }
            }
        }
    }
}

/** Cada bolinha é uma vaga, e as cheias são alunas: de longe se vê qual turma está enchendo. */
@Composable
private fun CartaoAula(a: AulaDoDia, modifier: Modifier, aoClicar: () -> Unit) {
    val naoHouve = a.passada && !a.feita
    val tinta = if (a.daVez) Cores.Fundo else if (naoHouve) Cores.Apagado else Cores.Texto
    val cheia = if (a.daVez) Cores.Fundo else if (a.passada) Cores.Texto else Cores.Rosa
    val borda = if (a.daVez) Cores.Fundo else if (a.passada) Cores.Borda else Color(0xFF8F4168)
    val vagas = a.vagas - a.alunas
    Tocavel(aoClicar, modifier.fillMaxHeight()) {
        NaCor(tinta) {
            Column(Modifier.fillMaxSize().background(if (a.daVez) Cores.Rosa else Cores.Superficie, RoundedCornerShape(28.dp)).padding(start = 22.dp, end = 14.dp, top = 16.dp, bottom = 16.dp)) {
                Box(Modifier.height(56.dp), contentAlignment = Alignment.CenterStart) { TituloQueCabe(LayoutTv.horaFalada(a.hora), 50f) }
                Txt(a.tipo, 20f, peso = MeioNegrito, linhas = 1)
                Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val total = maxOf(a.vagas, a.alunas).coerceAtMost(15)
                    (0 until total).chunked(5).forEach { linha ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            linha.forEach { k -> Box(Modifier.size(20.dp).background(if (k < a.alunas) cheia else Color.Transparent, CircleShape).border(3.dp, if (k < a.alunas) cheia else borda, CircleShape)) }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Txt(
                    when {
                        naoHouve -> "não aconteceu"
                        a.passada && a.reabrivel -> "feita, dá para retomar"
                        a.passada -> listOf(a.detalhe, "ver resultado").filter { it.isNotEmpty() }.joinToString(", ")
                        a.agora -> "agora"
                        vagas <= 0 -> "turma cheia"
                        vagas == 1 -> "uma vaga"
                        else -> a.detalhe
                    },
                    20f, linhas = 2, entrelinha = 1.2f,
                )
            }
        }
    }
}

// ------------------------------------------------------------------- chegada

private class Lugar(val numero: Int, val aluna: AlunaPreAula?, val ligada: PulseiraLigada?, val semId: Boolean)

@Composable
private fun Chegada(
    ui: PreAulaUi, aoIniciar: () -> Unit, aoAdicionar: () -> Unit, aoTocarAluna: ((AlunaPreAula) -> Unit)?,
    aoTocarLigada: ((PulseiraLigada) -> Unit)?, aoTocarLivre: ((Int) -> Unit)?, aoVerDia: () -> Unit,
) {
    val focoBotao = remember { FocusRequester() }
    val focoLugar = remember { FocusRequester() }
    val numeros = LayoutTv.lugares(ui.alunas.map { it.numero }, ui.ligadas.map { it.numero }, ui.pulseirasLivres, ui.vagas)
    val lugares = numeros.map { n -> Lugar(n, ui.alunas.firstOrNull { it.numero == n }, ui.ligadas.firstOrNull { it.numero == n }, n in ui.livresSemId) }
    val chama = ui.ligadas.minByOrNull { it.numero }?.takeIf { ui.podeAdicionar && aoTocarLigada != null }
    var noPrincipal by remember { mutableStateOf(false) }
    var noLugar by remember { mutableStateOf(false) }
    var nosBotoes by remember { mutableStateOf(false) }
    LaunchedEffect(ui.podeIniciar) { if (!noLugar) runCatching { focoBotao.requestFocus() } }
    // Ligou uma pulseira e ninguém está mexendo no controle: o foco vai para ela. Resolveu a última, volta para Iniciar aula.
    // Quem está em outro botão ou em outro lugar da turma não perde o foco no meio do caminho.
    var chamava by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(chama?.numero) {
        if (chama != null) { if (chamava == null || noPrincipal || chamava == true && !nosBotoes) runCatching { focoLugar.requestFocus() } }
        else if (chamava == true && !nosBotoes) runCatching { focoBotao.requestFocus() }
        chamava = chama != null
    }
    val principal = Modifier.focusRequester(focoBotao).onFocusChanged { noPrincipal = it.isFocused }
    val doBotao = if (lugares.isEmpty()) Modifier else Modifier.focusProperties { up = focoLugar }

    NaCor(Cores.Fundo) {
        Row(Modifier.fillMaxSize().background(Cores.Rosa).padding(horizontal = 48.dp, vertical = 36.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Txt(if (ui.espelho) "slimfit, TV espelho" else "slimfit", 36f, peso = Pesado)
                if (ui.alerta != null) Recado(ui.alerta, Modifier.padding(top = 14.dp))
                Spacer(Modifier.weight(0.5f))
                Txt(ui.linha, 32f, peso = MeioNegrito, linhas = 2)
                TituloQueCabe(ui.grande, if (ui.alerta != null) 160f else 200f, Modifier.padding(top = 6.dp).offset(x = (-8).dp))
                if (chama != null) key(chama.numero) {
                    Column(Modifier.padding(top = 14.dp).entra()) {
                        Txt(chama.dona?.let { "${primeiroNome(it.nome)} chegou" } ?: "A pulseira ${chama.numero} ligou", 46f, peso = Pesado)
                        Txt(if (chama.dona != null) "Aperte OK para colocar na aula." else "Aperte OK para dizer de quem é.", 26f, Modifier.padding(top = 4.dp), peso = MeioNegrito)
                    }
                } else if (ui.desafioMin != null && ui.zonaAlvo != null) Column(Modifier.padding(top = 14.dp)) {
                    Txt("Desafio de hoje", 26f, peso = MeioNegrito)
                    Txt("${ui.desafioMin} minutos na zona ${ui.zonaAlvo.numero}", 44f, Modifier.padding(top = 2.dp), peso = Pesado)
                }
                Spacer(Modifier.weight(1f))
                Row(Modifier.onFocusChanged { nosBotoes = it.hasFocus }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (ui.podeIniciar) BotaoTv(ui.rotuloIniciar, aoIniciar, doBotao.then(principal), estilo = Estilo.PRETO, altura = 60.dp, letra = 19f, margem = 20.dp)
                    if (ui.podeAdicionar) BotaoTv("Adicionar aluna", aoAdicionar, doBotao.then(if (!ui.podeIniciar) principal else Modifier), estilo = Estilo.CONTORNO, altura = 60.dp, letra = 19f, margem = 20.dp)
                    BotaoTv(
                        "Aulas de hoje", aoVerDia,
                        doBotao.then(if (!ui.podeIniciar && !ui.podeAdicionar) principal else Modifier).focusProperties { if (lugares.isNotEmpty()) right = focoLugar },
                        estilo = Estilo.CONTORNO, altura = 60.dp, letra = 19f, margem = 20.dp,
                    )
                }
            }
            val (colunas, tamanho) = LayoutTv.circulos(lugares.size, 600f, 648f, 62f, 14f, 144f, minColunas = 3)
            val curtos = LayoutTv.nomesCurtos(ui.alunas.map { it.nome })
            Column(Modifier.width(600.dp).fillMaxHeight().onFocusChanged { noLugar = it.hasFocus }, verticalArrangement = Arrangement.SpaceEvenly) {
                lugares.chunked(colunas).forEachIndexed { l, linha ->
                    Row(Modifier.fillMaxWidth()) {
                        linha.forEachIndexed { k, lugar ->
                            key(lugar.numero) {
                                val alvo = if (chama != null) lugar.numero == chama.numero else l == 0 && k == 0
                                val nome = lugar.aluna?.let { a -> curtos[ui.alunas.indexOf(a)] }
                                LugarNaTurma(
                                    lugar, nome, tamanho, ui.espelho,
                                    (if (alvo) Modifier.focusRequester(focoLugar) else Modifier).focusProperties { if (k == 0) left = focoBotao },
                                    Modifier.weight(1f),
                                ) {
                                    if (lugar.aluna != null) aoTocarAluna?.invoke(lugar.aluna)
                                    else if (ui.podeAdicionar) { if (lugar.ligada != null) aoTocarLigada?.invoke(lugar.ligada) else aoTocarLivre?.invoke(lugar.numero) }
                                }
                            }
                        }
                        repeat(colunas - linha.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** Círculo de um lugar: a foto batendo, a foto parada e tracejada sem sinal, a pulseira que ligou ou o número livre. */
@Composable
private fun LugarNaTurma(lugar: Lugar, nome: String?, tamanho: Float, espelho: Boolean, foco: Modifier, modifier: Modifier, aoClicar: () -> Unit) {
    val a = lugar.aluna
    val dona = lugar.ligada?.dona
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        val m = foco.size(tamanho.dp)
        if (espelho) Box(m) { DesenhoDoLugar(lugar, tamanho) } else Tocavel(aoClicar, m, (tamanho / 2).dp) { DesenhoDoLugar(lugar, tamanho) }
        val f = (tamanho / 144f).coerceIn(0.85f, 1f)
        Box(Modifier.padding(top = 10.dp, start = 2.dp, end = 2.dp).height((27 * f).dp), contentAlignment = Alignment.Center) {
            TituloQueCabe(nome ?: dona?.let { primeiroNome(it.nome) } ?: if (lugar.ligada != null) "De quem é?" else "Livre", 24f * f, alinhar = TextAlign.Center, largo = false)
        }
        Txt(
            when {
                a == null -> if (dona != null) "sensor dela" else if (lugar.semId) "sem sensor" else ""
                a.semId -> "${a.numero}, sem sensor"
                a.comSinal == false -> "${a.numero}, sem sinal"
                else -> "${a.numero}"
            },
            19f * f, peso = MeioNegrito, entrelinha = 1.15f,
        )
    }
}

@Composable
private fun DesenhoDoLugar(lugar: Lugar, tamanho: Float) {
    val a = lugar.aluna
    val dona = lugar.ligada?.dona
    when {
        a != null && a.comSinal != false -> key(a.usuarioId) {
            Box(Modifier.fillMaxSize().estoura()) {
                if (a.comSinal == true) {
                    val volta = rememberBatida(a.bpm ?: 75)
                    Box(Modifier.fillMaxSize().onda(volta, Cores.Fundo, ate = 1.35f, traco = 4.dp))
                    FotoComBorda(a.nome, a.fotoUrl, tamanho, tamanho / 18f, Cores.Fundo, Modifier.batendo(volta))
                } else FotoComBorda(a.nome, a.fotoUrl, tamanho, tamanho / 18f, Cores.Fundo)
            }
        }
        a != null -> Box(Modifier.fillMaxSize().background(Cores.Texto, CircleShape).tracejado(tamanho.dp, 6.dp, Cores.Fundo), contentAlignment = Alignment.Center) {
            AvatarTv(a.nome, a.fotoUrl, (tamanho - 20).dp)
        }
        lugar.ligada != null -> {
            val volta = rememberBatida(lugar.ligada.bpm ?: 75)
            Box(Modifier.fillMaxSize().onda(volta, Cores.Fundo, ate = 1.35f))
            if (dona != null) FotoComBorda(dona.nome, dona.fotoUrl, tamanho, tamanho / 12f, Color.White, Modifier.batendo(volta))
            else Box(Modifier.fillMaxSize().batendo(volta).background(Cores.Fundo, CircleShape), contentAlignment = Alignment.Center) { Titulo("${lugar.numero}", letraNoCirculo(lugar.numero, tamanho * 0.8f), cor = Color.White) }
        }
        else -> Box(Modifier.fillMaxSize().tracejado(tamanho.dp, 5.dp, Cores.Fundo.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) { Titulo("${lugar.numero}", tamanho * 0.36f, cor = Cores.Fundo.copy(alpha = 0.75f)) }
    }
}

/** Círculo tracejado: falta alguém, ou falta sinal. */
internal fun Modifier.tracejado(tamanho: Dp, traco: Dp, cor: Color) = drawBehind {
    val volta = Math.PI.toFloat() * (tamanho - traco).toPx()
    val passo = volta / 28f
    drawCircle(cor, radius = (tamanho - traco).toPx() / 2, style = Stroke(traco.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(passo * 0.58f, passo * 0.42f))))
}
