package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class Estilo(val fundo: Color, val letra: Color, val borda: Color?) {
    /** Sobre o preto: só o contorno. */
    LINHA(Color.Transparent, Cores.Texto, Cores.Borda),
    /** Opção escolhida entre outras. */
    MARCADO(Cores.Texto, Cores.Fundo, Cores.Texto),
    ROSA(Cores.Rosa, Cores.Fundo, null),
    /** Sobre o rosa: o botão principal e os outros. */
    PRETO(Cores.Fundo, Color.White, null),
    CONTORNO(Color.Transparent, Cores.Fundo, Cores.Fundo),
    /** Há algo para resolver ali. */
    AVISO(Color.Transparent, Cores.Alerta, Cores.Alerta),
}

/** Botão em pílula. Quem tem o foco do controle remoto ganha um contorno branco por fora, já que na TV não há toque nem cursor. */
@Composable
fun BotaoTv(
    texto: String,
    aoClicar: () -> Unit,
    modifier: Modifier = Modifier,
    destaque: Boolean = false,
    aviso: Boolean = false,
    estilo: Estilo = if (destaque) Estilo.ROSA else if (aviso) Estilo.AVISO else Estilo.LINHA,
    altura: Dp = 56.dp,
    letra: Float = altura.value * 0.375f,
    margem: Dp = (altura.value * 0.44f).dp,
) {
    val raio = altura / 2
    Tocavel(aoClicar, modifier.height(altura), raio) {
        Box(
            Modifier.matchParentSize().background(estilo.fundo, RoundedCornerShape(raio))
                .then(estilo.borda?.let { Modifier.border(3.dp, it, RoundedCornerShape(raio)) } ?: Modifier),
        )
        Txt(texto, letra, Modifier.align(Alignment.Center).padding(horizontal = margem), cor = estilo.letra)
    }
}

/** Qualquer coisa que se escolhe com o OK. Lê o foco direto, porque pela interação o foco pedido ao abrir a tela se perdia (D48). */
@Composable
fun Tocavel(aoClicar: () -> Unit, modifier: Modifier = Modifier, raio: Dp = 28.dp, corFoco: Color = Color.White, conteudo: @Composable BoxScope.(focado: Boolean) -> Unit) {
    val interacao = remember { MutableInteractionSource() }
    var focado by remember { mutableStateOf(false) }
    Box(
        modifier.onFocusChanged { focado = it.isFocused }.contornoFoco(focado, raio, corFoco)
            .clickable(interactionSource = interacao, indication = null, enabled = LocalComControle.current, role = Role.Button, onClick = aoClicar),
    ) { conteudo(focado) }
}

/** Primeiro foco da tela, dado uma vez só: depois disso quem manda é o controle remoto. */
class PrimeiroFoco {
    internal val pedido = FocusRequester()
    internal var dado = false
}

/**
 * Para o botão que deve abrir a tela já marcado. Quem pede o foco é o próprio botão, quando é montado: listas só montam os
 * botões depois de medir o espaço, e um pedido feito pela tela podia chegar antes de eles existirem (D59).
 */
@Composable
fun Modifier.primeiroFoco(foco: PrimeiroFoco): Modifier {
    LaunchedEffect(Unit) {
        if (!foco.dado) foco.dado = runCatching { foco.pedido.requestFocus() }.isSuccess
    }
    return focusRequester(foco.pedido)
}
