package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.slimfit.pulse.dominio.Fisiologia
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.receiver.DescobertaBle
import br.com.slimfit.pulse.receiver.DiagnosticoBle
import br.com.slimfit.pulse.receiver.EstadoReceptor
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.tela.CartaoPulseira
import br.com.slimfit.pulse.tela.CartaoPulseira.Situacao
import br.com.slimfit.pulse.tela.LayoutTv
import br.com.slimfit.pulse.tela.PainelPulseiras
import java.time.ZoneId

private enum class Filtro { TODAS, LIGADAS, NOVAS }

private val FUSO = ZoneId.of("America/Sao_Paulo")
private const val COLUNAS = 4

/**
 * Pulseiras (D63): todos os números de uma vez, com batimento, sinal, bateria e quem está usando, e as pulseiras novas no fim.
 * O painel à direita acompanha o cartão marcado; OK no cartão leva aos botões dele.
 */
@Composable
fun TelaPulseiras(
    estado: EstadoReceptor,
    cartoes: List<CartaoPulseira>,
    agoraMs: Long,
    mensagem: String?,
    aoAbrirMenu: (ItemMenu) -> Unit,
    aoResolver: () -> Unit,
    /** Dar ou trocar o número de um sensor; null quando a TV não está conectada ao banco. */
    aoDarNumero: ((IdSensor.Ble) -> Unit)?,
    aoDesvincular: ((IdSensor.Ble) -> Unit)?,
    /** Chave do cartão marcado; fica fora da tela para voltar ao mesmo lugar depois de escolher o número. */
    escolhida: String?,
    aoEscolher: (String) -> Unit,
    itensMenu: List<ItemMenu> = ItemMenu.entries,
    /** O que o rádio ouve e em que aparelho, para o suporte por foto (D68). */
    ouvindo: String? = null,
    surdo: Boolean = false,
    sinalFraco: Boolean = false,
) {
    var filtro by rememberSaveable { mutableStateOf(Filtro.TODAS) }
    val lista = when (filtro) {
        Filtro.TODAS -> cartoes
        Filtro.LIGADAS -> cartoes.filter { it.ligada }
        Filtro.NOVAS -> cartoes.filter { it.nova }
    }
    val novas = cartoes.count { it.nova }
    val atual = lista.firstOrNull { it.chave == escolhida } ?: lista.firstOrNull()
    val focoCartao = remember { FocusRequester() }
    val focoPainel = remember { FocusRequester() }
    val focoFiltro = remember { FocusRequester() }
    val primeiro = remember { PrimeiroFoco() }
    var focoNoCartao by remember { mutableStateOf<String?>(null) }

    // A pulseira marcada pode sumir da lista (desligou ou ganhou número): sem isto o controle ficaria sem foco.
    val listaAgora by rememberUpdatedState(lista)
    val sumiu = focoNoCartao != null && lista.none { it.chave == focoNoCartao }
    LaunchedEffect(sumiu) { if (sumiu) { focoNoCartao = null; runCatching { focoFiltro.requestFocus() } } }

    val rolagem = rememberLazyGridState(lista.indexOfFirst { it.chave == escolhida }.coerceAtLeast(0))
    // Caminhos do controle até o cartão marcado; só valem com ele montado (a grade desmonta o que rolou para fora da tela).
    fun cartaoAVista() = atual != null && rolagem.layoutInfo.visibleItemsInfo.any { it.key == atual.chave }
    val desceParaCartao = Modifier.focusProperties { if (cartaoAVista()) down = focoCartao }
    val voltaParaCartao = Modifier.focusProperties { if (cartaoAVista()) left = focoCartao }

    MolduraTv(ItemMenu.PULSEIRAS, aoAbrirMenu, itensMenu) {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Pulseiras", color = Cores.Texto, fontSize = if (ouvindo == null) 30.sp else 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
                    if (ouvindo != null) Text(ouvindo, color = Cores.TextoSuave, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BotaoTv("Todas · ${cartoes.size}", { filtro = Filtro.TODAS }, desceParaCartao.focusRequester(focoFiltro), destaque = filtro == Filtro.TODAS)
                BotaoTv("Ligadas · ${cartoes.count { it.ligada }}", { filtro = Filtro.LIGADAS }, desceParaCartao, destaque = filtro == Filtro.LIGADAS)
                BotaoTv("Novas · $novas", { filtro = Filtro.NOVAS }, desceParaCartao, destaque = filtro == Filtro.NOVAS, aviso = novas > 0)
            }
            when (estado) {
                is EstadoReceptor.Indisponivel -> Faixa(estado.motivo, Cores.Alerta) { BotaoTv("Resolver", aoResolver) }
                is EstadoReceptor.Erro -> Faixa(estado.mensagem, Cores.Problema)
                else -> if (mensagem != null) Faixa(mensagem, if (mensagem.startsWith("Pronto")) Cores.Ok else Cores.Alerta)
                else if (surdo) Faixa(DiagnosticoBle.AVISO_SURDO, Cores.Alerta)
                else if (sinalFraco) Faixa(DiagnosticoBle.AVISO_FRACO, Cores.Alerta)
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (lista.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxHeight().background(Cores.Superficie, RoundedCornerShape(16.dp)).padding(40.dp), contentAlignment = Alignment.Center) {
                        Text(
                            when (filtro) {
                                Filtro.NOVAS -> "Nenhuma pulseira nova por perto. Coloque a pulseira no braço: ela liga com o contato da pele. " +
                                    "Feche o app da Coospo, o Strava ou o relógio, se estiverem conectados nela."
                                Filtro.LIGADAS -> "Nenhuma pulseira ligada agora. Elas ligam com o contato da pele."
                                Filtro.TODAS -> "Procurando pulseiras…"
                            },
                            color = Cores.TextoSuave, fontSize = 19.sp, textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                        val linhas = (lista.size + COLUNAS - 1) / COLUNAS
                        val altura = LayoutTv.alturaLinha(maxHeight.value - 6f, linhas, 12f, 128f, 190f)
                        LazyVerticalGrid(
                            GridCells.Fixed(COLUNAS), Modifier.fillMaxSize(),
                            state = rolagem,
                            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(lista, key = { it.chave }) { c ->
                                Cartao(
                                    c, altura, agoraMs, marcado = c.chave == atual?.chave, comEscolha = aoDarNumero != null,
                                    modifier = if (c.chave == atual?.chave) Modifier.focusRequester(focoCartao).primeiroFoco(primeiro) else Modifier,
                                    aoFocar = { focado ->
                                        if (focado) { focoNoCartao = c.chave; aoEscolher(c.chave) } else if (focoNoCartao == c.chave && listaAgora.any { it.chave == c.chave }) focoNoCartao = null
                                    },
                                    aoClicar = {
                                        aoEscolher(c.chave)
                                        if (c.nova && c.sensor != null && aoDarNumero != null) aoDarNumero(c.sensor!!)
                                        else runCatching { focoPainel.requestFocus() }
                                    },
                                )
                            }
                        }
                    }
                }
                if (atual != null) Detalhe(atual, agoraMs, focoPainel, focoCartao, voltaParaCartao, aoDarNumero, aoDesvincular)
            }
        }
    }
}

@Composable
private fun Faixa(texto: String, cor: Color, acao: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(cor, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(texto, color = Cores.Fundo, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 2)
        acao()
    }
}

/** Cor da zona só quando se sabe quem usa: sem a FC máxima dela, o batimento fica branco. */
private fun corDoBpm(c: CartaoPulseira): Color {
    val fc = c.uso?.fcMax ?: return Cores.Texto
    return c.bpm?.let { Zona.porPercentual(Fisiologia.percentual(it, fc)) }?.let { Cores.zona(it) } ?: Cores.Texto
}

private fun textoSituacao(c: CartaoPulseira): Pair<String, Color> = when (c.situacao) {
    Situacao.SEM_CONTATO -> (c.uso?.nome ?: c.dona?.let { "de $it" } ?: "livre") to if (c.uso != null) Cores.Texto else Cores.Ok
    Situacao.CONECTANDO -> "conectando…" to Cores.TextoSuave
    Situacao.LIGADA -> (c.uso?.nome ?: c.dona?.let { "de $it" } ?: "livre") to if (c.uso != null) Cores.Texto else Cores.Ok
    Situacao.DESLIGADA -> (c.uso?.nome ?: c.dona?.let { "de $it" } ?: "desligada") to if (c.uso != null) Cores.Texto else Cores.TextoSuave
    Situacao.SEM_SENSOR -> "sem sensor" to Cores.Alerta
    Situacao.MANUTENCAO -> "manutenção" to Cores.TextoSuave
}

private fun sinal(rssi: Int?) = when (DescobertaBle.barrasSinal(rssi)) { 3 -> "forte"; 2 -> "médio"; else -> "fraco" }

@Composable
private fun Cartao(
    c: CartaoPulseira,
    altura: Float,
    agoraMs: Long,
    marcado: Boolean,
    comEscolha: Boolean,
    modifier: Modifier,
    aoFocar: (Boolean) -> Unit,
    aoClicar: () -> Unit,
) {
    val interacao = remember { MutableInteractionSource() }
    var focado by remember { mutableStateOf(false) }
    val forma = RoundedCornerShape(16.dp)
    val apagado = !c.ligada && c.situacao != Situacao.CONECTANDO && !c.nova && c.uso == null
    val borda = when { focado -> Color.White; c.nova -> Cores.Alerta; marcado -> Cores.Rosa; else -> Cores.Borda }
    Column(
        modifier.fillMaxWidth().height(altura.dp).background(if (focado) Cores.Repouso else Cores.Superficie, forma)
            .border(BorderStroke(if (focado) 4.dp else if (c.nova || marcado) 2.dp else 1.dp, borda), forma)
            .onFocusChanged { if (it.isFocused != focado) { focado = it.isFocused; aoFocar(it.isFocused) } }
            .clickable(interactionSource = interacao, indication = null, onClick = aoClicar)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                c.numero?.toString() ?: "Nova", modifier = Modifier.weight(1f), maxLines = 1,
                color = if (c.nova) Cores.Alerta else if (apagado) Cores.SemSinal else Cores.Texto,
                fontSize = if (c.nova) 24.sp else 34.sp, fontWeight = FontWeight.ExtraBold,
            )
            c.bpm?.let { Text("$it", color = corDoBpm(c), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold) }
        }
        if (c.nova) {
            Text(c.nomeSensor ?: "Sem nome", color = Cores.Texto, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (comEscolha) Text("Dar um número ›", color = Cores.Rosa, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            else Text(c.sensor?.endereco ?: "", color = Cores.TextoSuave, fontSize = 13.sp, maxLines = 1)
        } else {
            val (texto, cor) = textoSituacao(c)
            Text(texto, color = cor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (c.situacao == Situacao.SEM_CONTATO) {
                    Text("sem contato", color = Cores.Alerta, fontSize = 14.sp, maxLines = 1)
                } else if (c.ligada) {
                    IconeSinal(DescobertaBle.barrasSinal(c.rssiDbm))
                    Spacer(Modifier.width(4.dp))
                    IconeBateria(c.bateria)
                    val baixa = (c.bateria ?: 100) <= 20
                    Text(c.bateria?.let { "$it%" } ?: "—", color = if (baixa) Cores.Problema else Cores.TextoSuave, fontSize = 14.sp, fontWeight = if (baixa) FontWeight.ExtraBold else FontWeight.Normal)
                } else if (c.situacao == Situacao.DESLIGADA) {
                    if (c.uso != null) Text("desligada", color = Cores.Alerta, fontSize = 14.sp, maxLines = 1)
                    else Text(PainelPulseiras.vista(c.ultimoSinalMs, agoraMs, FUSO), color = Cores.TextoSuave, fontSize = 14.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Detalhe(
    c: CartaoPulseira,
    agoraMs: Long,
    foco: FocusRequester,
    focoCartao: FocusRequester,
    volta: Modifier,
    aoDarNumero: ((IdSensor.Ble) -> Unit)?,
    aoDesvincular: ((IdSensor.Ble) -> Unit)?,
) {
    // Dois toques para desvincular; mudar de pulseira ou sair do botão desfaz a pergunta.
    var confirmar by remember(c.chave) { mutableStateOf(false) }
    Column(
        Modifier.width(310.dp).fillMaxHeight().background(Cores.Superficie, RoundedCornerShape(16.dp)).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(c.numero?.toString() ?: "Nova", color = if (c.nova) Cores.Alerta else Cores.Texto, fontSize = if (c.nova) 40.sp else 56.sp, fontWeight = FontWeight.ExtraBold)
            (c.uso?.nome ?: c.dona)?.let { Text(it, color = Cores.Texto, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        if (c.bpm != null) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${c.bpm}", color = corDoBpm(c), fontSize = 46.sp, fontWeight = FontWeight.ExtraBold)
                Text("bpm", color = Cores.TextoSuave, fontSize = 18.sp, modifier = Modifier.padding(bottom = 9.dp))
            }
        } else {
            Text(
                when (c.situacao) {
                    Situacao.LIGADA -> "Aguardando batimento"
                    Situacao.SEM_CONTATO -> "Sem contato com a pele"
                    Situacao.CONECTANDO -> "Conectando…"
                    Situacao.DESLIGADA -> "Desligada"
                    Situacao.SEM_SENSOR -> "Sem sensor"
                    Situacao.MANUTENCAO -> "Em manutenção"
                },
                color = if (c.situacao == Situacao.SEM_CONTATO || c.situacao == Situacao.SEM_SENSOR) Cores.Alerta else Cores.TextoSuave,
                fontSize = 20.sp, fontWeight = FontWeight.Bold,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            c.dona?.let { Linha("Sensor próprio: só $it usa este número") }
            if (c.situacao == Situacao.SEM_SENSOR) {
                Linha("Coloque a pulseira no braço. Ela aparece aqui como Nova: escolha-a e dê o número ${c.numero}.")
            } else {
                c.bateria?.let { Linha("Bateria $it%") }
                if (c.ligada && c.rssiDbm != null) Linha("Sinal ${sinal(c.rssiDbm)} (${c.rssiDbm} dBm)")
                c.sensor?.let { Linha("Sensor ${it.endereco}") }
                Linha(if (c.ligada) "Último sinal agora" else PainelPulseiras.vista(c.ultimoSinalMs, agoraMs, FUSO).replaceFirstChar { it.uppercase() })
            }
        }
        Spacer(Modifier.weight(1f))
        val sensor = c.sensor
        if (sensor != null && aoDarNumero != null) {
            // O número do sensor próprio é da aluna, não muda.
            if (c.dona == null) BotaoTv(if (c.nova) "Dar um número" else "Trocar número", { aoDarNumero(sensor) }, volta.fillMaxWidth().focusRequester(foco), destaque = c.nova)
            if (!c.nova && aoDesvincular != null) {
                BotaoTv(
                    if (confirmar) "Confirmar: desvincular" else "Desvincular sensor",
                    { if (confirmar) { confirmar = false; runCatching { focoCartao.requestFocus() }; aoDesvincular(sensor) } else confirmar = true },
                    volta.fillMaxWidth().then(if (c.dona != null) Modifier.focusRequester(foco) else Modifier).onFocusChanged { if (!it.hasFocus) confirmar = false },
                )
            }
        }
    }
}

@Composable
private fun Linha(texto: String) = Text(texto, color = Cores.TextoSuave, fontSize = 15.sp)
