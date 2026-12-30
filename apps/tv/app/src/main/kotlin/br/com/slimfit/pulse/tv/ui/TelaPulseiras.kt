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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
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
import br.com.slimfit.pulse.receiver.ResultadoAnuncio
import br.com.slimfit.pulse.tela.CartaoPulseira
import br.com.slimfit.pulse.tela.CartaoPulseira.Situacao
import br.com.slimfit.pulse.tela.LayoutTv
import br.com.slimfit.pulse.tela.PainelPulseiras
import java.time.ZoneId

private enum class Filtro { TODAS, LIGADAS, NOVAS }

private val FUSO = ZoneId.of("America/Sao_Paulo")
private const val COLUNAS = 5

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
    aoVoltar: () -> Unit,
    aoResolver: () -> Unit,
    /** Dar ou trocar o número de um sensor; null quando a TV não está conectada ao banco. */
    aoDarNumero: ((IdSensor.Ble) -> Unit)?,
    aoDesvincular: ((IdSensor.Ble) -> Unit)?,
    /** Chave do cartão marcado; fica fora da tela para voltar ao mesmo lugar depois de escolher o número. */
    escolhida: String?,
    aoEscolher: (String) -> Unit,
    /** O que o rádio ouve e em que aparelho, para o suporte por foto (D68). */
    ouvindo: String? = null,
    surdo: Boolean = false,
    sinalFraco: Boolean = false,
    /** Leitura sem conectar (D93): o que a pulseira em teste transmite, e como começar ou parar (null). */
    teste: ResultadoAnuncio? = null,
    aoTestar: ((IdSensor.Ble?) -> Unit)? = null,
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

    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 30.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    TituloQueCabe("Pulseiras", 52f)
                    if (ouvindo != null) Txt(ouvindo, 15f, cor = Cores.TextoSuave, peso = MeioNegrito, linhas = 2)
                }
                fun estilo(f: Filtro) = if (filtro == f) Estilo.MARCADO else if (f == Filtro.NOVAS && novas > 0) Estilo.AVISO else Estilo.LINHA
                BotaoTv("Todas ${cartoes.size}", { filtro = Filtro.TODAS }, desceParaCartao.focusRequester(focoFiltro), estilo = estilo(Filtro.TODAS))
                BotaoTv("Ligadas ${cartoes.count { it.ligada }}", { filtro = Filtro.LIGADAS }, desceParaCartao, estilo = estilo(Filtro.LIGADAS))
                BotaoTv("Novas $novas", { filtro = Filtro.NOVAS }, desceParaCartao, estilo = estilo(Filtro.NOVAS))
                BotaoTv("Voltar", aoVoltar, desceParaCartao)
            }
            when (estado) {
                is EstadoReceptor.Indisponivel -> Recado(estado.motivo) { BotaoTv("Resolver", aoResolver, estilo = Estilo.PRETO, altura = 48.dp) }
                is EstadoReceptor.Erro -> Recado(estado.mensagem, cor = Cores.Problema)
                else -> if (mensagem != null) Recado(mensagem, cor = if (mensagem.startsWith("Pronto")) Cores.Ok else Cores.Alerta)
                else if (surdo) Recado(DiagnosticoBle.AVISO_SURDO)
                else if (sinalFraco) Recado(DiagnosticoBle.AVISO_FRACO)
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (lista.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxHeight().padding(60.dp), contentAlignment = Alignment.Center) {
                        Txt(
                            when (filtro) {
                                Filtro.NOVAS -> "Nenhuma pulseira nova por perto. Coloque a pulseira no braço: ela liga com o contato da pele. " +
                                    "Feche o app da Coospo, o Strava ou o relógio, se estiverem conectados nela."
                                Filtro.LIGADAS -> "Nenhuma pulseira ligada agora. Elas ligam com o contato da pele."
                                Filtro.TODAS -> "Procurando pulseiras…"
                            },
                            28f, cor = Cores.TextoSuave, peso = MeioNegrito, linhas = 6, alinhar = TextAlign.Center, entrelinha = 1.35f,
                        )
                    }
                } else {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                        val linhas = (lista.size + COLUNAS - 1) / COLUNAS
                        val altura = LayoutTv.alturaLinha(maxHeight.value - 12f, linhas, 12f, 132f, 180f)
                        // As beiradas a mais deixam aparecer o contorno do foco.
                        LazyVerticalGrid(
                            GridCells.Fixed(COLUNAS), Modifier.offset(x = (-8).dp).width(maxWidth + 16.dp).fillMaxHeight(),
                            state = rolagem, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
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
                if (atual != null) Detalhe(atual, agoraMs, focoPainel, focoCartao, voltaParaCartao, aoDarNumero, aoDesvincular, teste, aoTestar)
            }
        }
    }
}

/** Cor da zona só quando se sabe quem usa: sem a FC máxima dela, o batimento fica branco. */
private fun corDoBpm(c: CartaoPulseira): Color {
    val fc = c.uso?.fcMax ?: return Cores.Texto
    return c.bpm?.let { Zona.porPercentual(Fisiologia.percentual(it, fc)) }?.let { Cores.zona(it) } ?: Cores.Texto
}

private fun textoSituacao(c: CartaoPulseira): String {
    val quem = c.uso?.nome ?: c.dona?.let { "de $it" }
    return when (c.situacao) {
        Situacao.LIGADA -> quem ?: "livre"
        Situacao.SEM_CONTATO -> quem ?: "fora do braço"
        Situacao.CONECTANDO -> "conectando…"
        Situacao.DESLIGADA -> quem ?: "desligada"
        Situacao.SEM_SENSOR -> "sem sensor"
        Situacao.MANUTENCAO -> "manutenção"
    }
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
    var focado by remember { mutableStateOf(false) }
    // Livre e fora do braço é o normal de uma pulseira guardada.
    val problema = c.uso != null && (!c.ligada || c.situacao == Situacao.SEM_CONTATO) || c.ligada && (c.bateria ?: 100) <= 20
    val viva = c.ligada || c.situacao == Situacao.CONECTANDO
    val fundo = when { c.nova -> Cores.Alerta; problema -> Cores.ComProblema; viva -> Cores.Ligada; else -> Cores.Desligada }
    Tocavel(aoClicar, modifier.fillMaxWidth().height(altura.dp).onFocusChanged { if (it.isFocused != focado) { focado = it.isFocused; aoFocar(it.isFocused) } }, 24.dp) {
        NaCor(if (c.nova) Cores.Fundo else if (viva || c.uso != null) Cores.Texto else Cores.Apagado) {
            Column(
                Modifier.fillMaxSize().background(fundo, RoundedCornerShape(24.dp)).then(if (marcado) Modifier.border(4.dp, Cores.Rosa, RoundedCornerShape(24.dp)) else Modifier).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { TituloQueCabe(c.numero?.toString() ?: "Nova", if (c.nova) 28f else 42f) }
                    c.bpm?.let { Txt("$it", 24f, cor = if (c.nova) Cores.Fundo else corDoBpm(c), peso = Pesado) }
                }
                if (c.nova) {
                    Txt(c.nomeSensor ?: "Sem nome", 18f, peso = MeioNegrito)
                    TituloQueCabe(if (comEscolha) "Dar um número" else c.sensor?.endereco.orEmpty(), 18f, largo = false, minimo = 0.6f)
                } else {
                    TituloQueCabe(textoSituacao(c), 20f, largo = false, minimo = 0.75f)
                    Row(Modifier.height(22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (c.situacao == Situacao.SEM_CONTATO && c.uso != null) Txt("sem contato", 16f, cor = Cores.Alerta)
                        else if (c.ligada) {
                            IconeSinal(DescobertaBle.barrasSinal(c.rssiDbm))
                            IconeBateria(c.bateria, modifier = Modifier.padding(start = 6.dp).size(26.dp, 15.dp))
                            Txt(c.bateria?.let { "$it%" } ?: "?", 16f, cor = if ((c.bateria ?: 100) <= 20) Cores.Alerta else Cores.TextoSuave)
                        } else if (c.situacao == Situacao.DESLIGADA) {
                            if (c.uso != null) Txt("desligada", 16f, cor = Cores.Alerta)
                            else Txt(PainelPulseiras.vista(c.ultimoSinalMs, agoraMs, FUSO), 15f, peso = MeioNegrito)
                        }
                    }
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
    teste: ResultadoAnuncio?,
    aoTestar: ((IdSensor.Ble?) -> Unit)?,
) = NaCor(Cores.Fundo) {
    // Dois toques para desvincular; mudar de pulseira ou sair do botão desfaz a pergunta.
    var confirmar by remember(c.chave) { mutableStateOf(false) }
    Column(Modifier.padding(top = 8.dp).width(372.dp).fillMaxHeight().background(Cores.Rosa, RoundedCornerShape(28.dp)).padding(horizontal = 26.dp, vertical = 22.dp)) {
        val emTeste = teste?.takeIf { it.endereco.equals(c.sensor?.endereco, ignoreCase = true) }
        val podeTestar = aoTestar != null && !c.nova && !c.semConexao && c.uso == null && c.dona == null && (c.ligada || c.situacao == Situacao.CONECTANDO)
        if (emTeste != null && aoTestar != null) {
            PainelTeste(c, emTeste)
            Spacer(Modifier.weight(1f))
            BotaoTv("Voltar a conectar", { runCatching { focoCartao.requestFocus() }; aoTestar(null) }, volta.fillMaxWidth().focusRequester(foco), estilo = Estilo.PRETO)
            return@Column
        }
        TituloQueCabe(c.numero?.toString() ?: "Nova", if (c.nova || podeTestar) 92f else 132f)
        (c.uso?.nome ?: c.dona)?.let { TituloQueCabe(it, 36f, largo = false) }
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Linha(
                c.bpm?.let { "$it bpm" } ?: when (c.situacao) {
                    Situacao.LIGADA -> "Aguardando batimento"
                    Situacao.SEM_CONTATO -> "Sem contato com a pele"
                    Situacao.CONECTANDO -> "Conectando…"
                    Situacao.DESLIGADA -> "Desligada"
                    Situacao.SEM_SENSOR -> "Sem sensor"
                    Situacao.MANUTENCAO -> "Em manutenção"
                },
                24f,
            )
            c.falha?.let { Linha("Está ligada, mas ainda não conectou: $it.") }
            c.dona?.let { Linha("Sensor próprio: só $it usa este número") }
            if (c.situacao == Situacao.SEM_SENSOR) {
                Linha("Coloque a pulseira no braço. Ela aparece aqui como Nova: escolha-a e dê o número ${c.numero}.")
            } else {
                c.bateria?.let { Linha("Bateria $it%", 24f) }
                if (c.ligada && c.rssiDbm != null) Linha("Sinal ${sinal(c.rssiDbm)} (${c.rssiDbm} dBm)", 24f)
                if (c.semConexao) Linha("Lida sem conectar")
                if (!c.ligada) Linha(PainelPulseiras.vista(c.ultimoSinalMs, agoraMs, FUSO).replaceFirstChar { it.uppercase() })
                c.sensor?.let { Linha("Sensor ${it.endereco}", 16f) }
            }
        }
        Spacer(Modifier.weight(1f))
        val sensor = c.sensor
        if (sensor != null && aoDarNumero != null) Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // O número do sensor próprio é da aluna, não muda.
            if (c.dona == null) BotaoTv(if (c.nova) "Dar um número" else "Trocar número", { aoDarNumero(sensor) }, volta.fillMaxWidth().focusRequester(foco), estilo = Estilo.PRETO)
            if (!c.nova && aoDesvincular != null) {
                BotaoTv(
                    if (confirmar) "Confirmar: desvincular" else "Desvincular sensor",
                    { if (confirmar) { confirmar = false; runCatching { focoCartao.requestFocus() }; aoDesvincular(sensor) } else confirmar = true },
                    volta.fillMaxWidth().then(if (c.dona != null) Modifier.focusRequester(foco) else Modifier).onFocusChanged { if (!it.hasFocus) confirmar = false },
                    estilo = if (confirmar) Estilo.PRETO else Estilo.CONTORNO,
                )
            }
            if (podeTestar) BotaoTv("Testar sem conectar", { runCatching { focoCartao.requestFocus() }; aoTestar?.invoke(sensor) }, volta.fillMaxWidth(), estilo = Estilo.CONTORNO)
        }
    }
}

/** Letra grande de propósito: este painel é lido por foto. */
@Composable
private fun PainelTeste(c: CartaoPulseira, t: ResultadoAnuncio) {
    TituloQueCabe("${c.numero} sem conexão", 40f)
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Linha(t.referencia?.let { "Batimento para comparar: $it" } ?: "Sem batimento para comparar", 21f)
        Linha(if (t.anuncios == 0) "Esperando a pulseira transmitir. Deixe-a no braço." else "${t.anuncios} transmissões ouvidas")
        t.linhas.forEach { Linha(it, 20f) }
        if (t.anuncios > 0) Linha(if (t.palpites.isEmpty()) "Nenhum valor acompanha o batimento." else "Pode ser o batimento: ${t.palpites.joinToString("; ")}")
    }
}

@Composable
private fun Linha(texto: String, tamanho: Float = 19f) = Txt(texto, tamanho, peso = MeioNegrito, linhas = 4, entrelinha = 1.25f)
