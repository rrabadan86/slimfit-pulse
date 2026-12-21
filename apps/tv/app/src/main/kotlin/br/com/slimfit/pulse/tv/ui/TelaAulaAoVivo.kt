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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.slimfit.pulse.aula.EstadoAula
import br.com.slimfit.pulse.aula.FaseAula
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.tela.LayoutTv
import kotlin.math.ceil
import kotlin.math.roundToInt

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
            Cabecalho(estado, titulo, aoIniciar = aoIniciar, aoFinalizar = { confirmando = true }, focoInicial = !perguntar, aoAdicionar = aoAdicionar)
            if (estado.pulseirasSemAluna.isNotEmpty()) AvisoPulseirasSemAluna(estado.pulseirasSemAluna, dicaSemAluna)
            GradeCards(estado, Modifier.weight(1f))
            Legenda(estado.tipo.zonaAlvo)
            if (aviso != null) Text(aviso, color = Cores.Alerta, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        if (perguntar && estado.fase == FaseAula.AO_VIVO) {
            ConfirmarFinalizar(
                passouDoHorario = estado.perguntarFinalizar,
                aoConfirmar = { confirmando = false; aoFinalizar() },
                aoContinuar = { confirmando = false; adiouPergunta = true },
            )
        }
        if (estado.fase == FaseAula.FINALIZADA) AulaFinalizada(estado, aoNovaTurma, rotuloFim, aoReabrir)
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
) {
    val alvo = estado.tipo.zonaAlvo
    val foco = remember { FocusRequester() }
    LaunchedEffect(estado.fase, focoInicial) { if (focoInicial && estado.fase != FaseAula.FINALIZADA) runCatching { foco.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().height(50.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("slimfit", color = Cores.Rosa, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(titulo, color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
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
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.End),
        ) {
            if (aoAdicionar != null && estado.fase != FaseAula.FINALIZADA) BotaoTv("+ Aluna", aoAdicionar)
            Text(LayoutTv.cronometro(estado.decorridoMs), color = Cores.Texto, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            when (estado.fase) {
                FaseAula.AGUARDANDO -> BotaoTv("▶  Iniciar aula", aoIniciar, Modifier.focusRequester(foco), destaque = true)
                FaseAula.AO_VIVO -> BotaoTv("Finalizar aula", aoFinalizar, Modifier.focusRequester(foco))
                FaseAula.FINALIZADA -> Spacer(Modifier.width(1.dp))
            }
        }
    }
}

@Composable
private fun AvisoPulseirasSemAluna(numeros: List<Int>, dica: String) {
    val texto = if (numeros.size == 1) "Pulseira ${numeros[0]} ligada sem aluna" else "Pulseiras ${numeros.joinToString(", ")} ligadas sem aluna"
    Box(
        Modifier.fillMaxWidth().background(Cores.Alerta, RoundedCornerShape(10.dp)).padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("⚠  $texto — $dica", color = Cores.Fundo, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** Cada aluna fica sempre na mesma posição, por ordem de pulseira (o motor já ordena). */
@Composable
private fun GradeCards(estado: EstadoAula, modifier: Modifier) {
    val cards = estado.cards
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
                        CardAluna(card, estado.tipo.zonaAlvo, Modifier.weight(1f).fillMaxHeight())
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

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
            BotaoTv("Continuar aula", aoContinuar)
            BotaoTv("Finalizar aula", aoConfirmar, Modifier.focusRequester(foco), destaque = true)
        }
    }
}

/** Fim de aula simples: o pódio animado (SPEC → Telas → 3) vem numa próxima etapa. */
@Composable
private fun AulaFinalizada(estado: EstadoAula, aoNovaTurma: () -> Unit, rotulo: String, aoReabrir: (() -> Unit)? = null) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    val podio = estado.cards.sortedByDescending { it.pontos }.take(3)
    Sobreposicao {
        Text("Aula finalizada!", color = Cores.Rosa, fontSize = 48.sp, fontWeight = FontWeight.Bold)
        Text(
            "${estado.cards.sumOf { it.calorias }.roundToInt()} kcal da turma · ${LayoutTv.cronometro(estado.decorridoMs)} de aula",
            color = Cores.Texto, fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
        )
        podio.forEachIndexed { i, c ->
            Text(
                "${i + 1}º  ${c.primeiroNome} · ${c.pontos.roundToInt()} pts",
                color = Cores.Texto, fontSize = 22.sp, textAlign = TextAlign.Center,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            BotaoTv(rotulo, aoNovaTurma, Modifier.focusRequester(foco), destaque = true)
            if (aoReabrir != null) BotaoTv("↻ Retomar ou recomeçar", aoReabrir)
        }
    }
}
