package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.slimfit.pulse.aula.EstadoAula
import br.com.slimfit.pulse.aula.FaseAula
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.tela.LayoutTv
import kotlinx.coroutines.delay
import kotlin.math.ceil

/**
 * Tela "Aula ao vivo" da TV (SPEC → Telas → TV da sala → 2), desenhada na prancheta
 * 1280×720 do mockup. A professora só usa um botão: Iniciar aula → Finalizar aula.
 *
 * @param titulo ex.: "SlimFit · 09:30"
 */
@Composable
fun TelaAulaAoVivo(
    estado: EstadoAula,
    titulo: String,
    aoIniciar: () -> Unit,
    aoFinalizar: () -> Unit,
    aoNovaTurma: () -> Unit,
    /** Aula real: botão para a professora colocar uma aluna atrasada. */
    aoAdicionar: (() -> Unit)? = null,
    rotuloFim: String = "Nova aula (simulador)",
    /** Faixa discreta no rodapé, ex.: "Sem internet · 240 batimentos guardados na TV". */
    aviso: String? = null,
    dicaSemAluna: String = "vincule pelo app",
    /** Aula real finalizada ainda no horário: retomar ou recomeçar (D30). */
    aoReabrir: (() -> Unit)? = null,
    /** Verso do card (D38), aula real: troca a pulseira da aluna da pulseira nº. */
    aoTrocarPulseira: ((Int) -> Unit)? = null,
    aoTirarDaAula: ((Int) -> Unit)? = null,
    /** TV espelho (D64): a mesma aula, sem nenhum botão. */
    somenteVer: Boolean = false,
    /** Principal: avisa qual card está virado (nº, lado), para a espelho virar junto (D69). */
    aoVirar: (Pair<Int, Int>?) -> Unit = {},
    /** Espelho: o card virado na principal. */
    viradoNaPrincipal: Pair<Int, Int>? = null,
) {
    var confirmando by remember { mutableStateOf(false) }
    // "Finalizar aula?" automático 10 min após o previsto; "Continuar" adia até a próxima aula.
    var adiouPergunta by rememberSaveable(estado.fase) { mutableStateOf(false) }
    val perguntar = confirmando || (estado.perguntarFinalizar && !adiouPergunta)

    PranchetaTv {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Cabecalho(estado, titulo, aoIniciar = aoIniciar, aoFinalizar = { confirmando = true }, focoInicial = !perguntar, aoAdicionar = aoAdicionar, somenteVer = somenteVer)
            if (estado.pulseirasSemAluna.isNotEmpty()) AvisoPulseirasSemAluna(estado.pulseirasSemAluna, dicaSemAluna)
            if (somenteVer && aviso != null) FaixaMensagem(aviso)
            GradeCards(estado, Modifier.weight(1f), aoTrocarPulseira, aoTirarDaAula, somenteVer, if (!somenteVer) "Aproxime-se da TV" else if (aviso != null) "Aguardando a principal" else "Chegue perto da principal", aoVirar, viradoNaPrincipal)
            Legenda(estado.tipo.zonaAlvo)
            if (aviso != null && !somenteVer) Text(aviso, color = Cores.Alerta, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        if (perguntar && estado.fase == FaseAula.AO_VIVO) {
            ConfirmarFinalizar(
                passouDoHorario = estado.perguntarFinalizar,
                aoConfirmar = { confirmando = false; aoFinalizar() },
                // Só adia o lembrete se era ele: cancelar um "Finalizar" tocado antes não o desliga (D48).
                aoContinuar = { confirmando = false; if (estado.perguntarFinalizar) adiouPergunta = true },
            )
        }
        if (estado.fase == FaseAula.FINALIZADA) ApresentacaoFimAula(estado, titulo, rotuloFim, aoNovaTurma.takeIf { !somenteVer }, aoReabrir)
    }
}

@Composable
private fun Cabecalho(
    estado: EstadoAula,
    titulo: String,
    aoIniciar: () -> Unit,
    aoFinalizar: () -> Unit,
    focoInicial: Boolean,
    aoAdicionar: (() -> Unit)?,
    somenteVer: Boolean,
) {
    val alvo = estado.tipo.zonaAlvo
    val foco = remember { FocusRequester() }
    LaunchedEffect(estado.fase, focoInicial) { if (focoInicial && estado.fase != FaseAula.FINALIZADA) runCatching { foco.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().height(50.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.weight(0.46f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("slimfit", color = Cores.Rosa, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(titulo, color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.background(Cores.zona(alvo), RoundedCornerShape(50)).padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                "ZONA-ALVO: Z${alvo.numero} · ${alvo.rotulo} · ${alvo.faixa}",
                color = Cores.Fundo, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
            )
        }
        Row(
            Modifier.weight(0.54f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End),
        ) {
            if (aoAdicionar != null && estado.fase != FaseAula.FINALIZADA) BotaoTv("+ Aluna", aoAdicionar)
            Text(LayoutTv.cronometro(estado.decorridoMs), color = Cores.Texto, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            if (!somenteVer) when (estado.fase) {
                FaseAula.AGUARDANDO -> BotaoTv("▶  Iniciar aula", aoIniciar, Modifier.focusRequester(foco), destaque = true)
                FaseAula.AO_VIVO -> BotaoTv("Finalizar aula", aoFinalizar, Modifier.focusRequester(foco))
                FaseAula.FINALIZADA -> Spacer(Modifier.width(1.dp))
            }
        }
    }
}

@Composable
private fun AvisoPulseirasSemAluna(numeros: List<Int>, dica: String) {
    Box(
        Modifier.fillMaxWidth().background(Cores.Alerta, RoundedCornerShape(10.dp)).padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("⚠  ${LayoutTv.semAluna(numeros)} — $dica", color = Cores.Fundo, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** Cada aluna fica sempre na mesma posição, por ordem de pulseira (o motor já ordena). */
@Composable
private fun GradeCards(
    estado: EstadoAula,
    modifier: Modifier,
    aoTrocarPulseira: ((Int) -> Unit)?,
    aoTirarDaAula: ((Int) -> Unit)?,
    somenteVer: Boolean,
    dicaSemSinal: String,
    aoVirar: (Pair<Int, Int>?) -> Unit,
    viradoNaPrincipal: Pair<Int, Int>?,
) {
    val cards = estado.cards
    // Um card virado por vez: (nº da pulseira, lado 1 ou 2). Volta para a frente sozinho em 15 s (D38).
    var viradoAqui by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val virado = if (somenteVer) viradoNaPrincipal else viradoAqui
    val avisar by rememberUpdatedState(aoVirar)
    DisposableEffect(Unit) { onDispose { avisar(null) } }
    LaunchedEffect(viradoAqui) {
        avisar(viradoAqui)
        if (viradoAqui != null) { delay(SEGUNDOS_VERSO * 1000L); viradoAqui = null }
    }
    if (cards.isEmpty()) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("Nenhuma aluna vinculada ainda", color = Cores.TextoSuave, fontSize = 24.sp)
        }
        return
    }
    val colunas = LayoutTv.colunasDaGrade(cards.size)
    val linhas = ceil(cards.size / colunas.toDouble()).toInt()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (l in 0 until linhas) {
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (c in 0 until colunas) {
                    val card = cards.getOrNull(l * colunas + c)
                    if (card != null) {
                        val n = card.numeroPulseira
                        val lado = virado?.takeIf { it.first == n }?.second ?: 0
                        CardAluna(
                            card, estado.tipo.zonaAlvo, Modifier.weight(1f).fillMaxHeight(),
                            lado = lado,
                            compacto = colunas >= 4,
                            dicaSemSinal = dicaSemSinal,
                            aoTocar = if (somenteVer) null else ({ viradoAqui = proximoLado(lado).takeIf { it != 0 }?.let { n to it } }),
                            aoTrocarPulseira = aoTrocarPulseira?.let { f -> { viradoAqui = null; f(n) } },
                            aoTirarDaAula = aoTirarDaAula?.let { f -> { viradoAqui = null; f(n) } },
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Frente → aluna → pulseira → frente. */
internal fun proximoLado(lado: Int): Int = (lado + 1) % 3

/** Tempo que o card fica virado antes de voltar sozinho para a frente. */
const val SEGUNDOS_VERSO = 15

/** Legenda fixa das 5 zonas no rodapé. */
@Composable
private fun Legenda(alvo: Zona) {
    Row(Modifier.fillMaxWidth().height(30.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (z in Zona.entries) {
            Box(
                Modifier.weight(1f).fillMaxHeight().background(Cores.zona(z), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Z${z.numero} ${z.rotulo} ${z.faixa}" + if (z == alvo) "  ★" else "",
                    color = Cores.Fundo, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun Sobreposicao(conteudo: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xCC0B0B0C)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.background(Cores.Superficie, RoundedCornerShape(24.dp)).padding(horizontal = 48.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) { conteudo() }
    }
}

@Composable
private fun ConfirmarFinalizar(passouDoHorario: Boolean, aoConfirmar: () -> Unit, aoContinuar: () -> Unit) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    Sobreposicao {
        Text("Finalizar aula?", color = Cores.Texto, fontSize = 40.sp, fontWeight = FontWeight.Bold)
        if (passouDoHorario) {
            Text("A aula passou 10 min do horário previsto.", color = Cores.TextoSuave, fontSize = 20.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // O foco começa em Continuar: dois OK seguidos no controle não encerram a aula (D48).
            BotaoTv("Continuar aula", aoContinuar, Modifier.focusRequester(foco), destaque = true)
            BotaoTv("Finalizar aula", aoConfirmar)
        }
    }
}
