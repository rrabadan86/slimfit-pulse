package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Botão pensado para o controle remoto (D-pad): foco bem visível com borda branca
 * grossa, já que na TV não há toque nem cursor.
 */
@Composable
fun BotaoTv(
    texto: String,
    aoClicar: () -> Unit,
    modifier: Modifier = Modifier,
    destaque: Boolean = false,
) {
    val interacao = remember { MutableInteractionSource() }
    var focado by remember { mutableStateOf(false) }
    val fundo = if (destaque) Cores.Rosa else Cores.Superficie
    val texto_ = if (destaque) Cores.Fundo else Cores.Texto
    Button(
        onClick = aoClicar,
        // Lido direto do foco: pela interação, o foco pedido ao abrir a tela se perdia e a borda não aparecia (D48).
        modifier = modifier.onFocusChanged { focado = it.isFocused }.height(46.dp),
        interactionSource = interacao,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = fundo, contentColor = texto_),
        border = BorderStroke(if (focado) 3.dp else 2.dp, if (focado) Color.White else if (destaque) fundo else Cores.Borda),
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        Text(texto, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
