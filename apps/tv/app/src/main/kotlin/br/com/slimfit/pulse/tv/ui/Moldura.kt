package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Aonde os botões do alto levam (D88). */
enum class ItemMenu { INICIO, PULSEIRAS, CONFIGURACOES }

/** Recado curto numa faixa de cor, com um botão se houver o que fazer. */
@Composable
fun Recado(texto: String, modifier: Modifier = Modifier, cor: Color = Cores.Alerta, acao: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).background(cor, RoundedCornerShape(24.dp)).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Txt(texto, 20f, Modifier.weight(1f), cor = Cores.Fundo, linhas = 2)
        acao()
    }
}

/** Título da tela à esquerda e os botões à direita, na mesma linha. */
@Composable
fun TopoTv(titulo: String, modifier: Modifier = Modifier, botoes: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) { TituloQueCabe(titulo, 52f) }
        botoes()
    }
}
