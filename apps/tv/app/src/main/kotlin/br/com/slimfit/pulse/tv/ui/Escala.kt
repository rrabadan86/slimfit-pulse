package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.background

/**
 * Desenha `conteudo` numa "prancheta" fixa de [largura]×[altura] dp (as medidas do
 * mockup, 1280×720) e ajusta a densidade para ela ocupar a tela inteira, seja a TV
 * 720p, 1080p ou 4K. Sobras de proporção ficam em faixas da cor [fundo].
 * A letra grande do aparelho não vale aqui: as medidas já são para ler do fundo da sala, e num celular elas estourariam a tela.
 */
@Composable
fun PranchetaTv(
    largura: Float = 1280f,
    altura: Float = 720f,
    fundo: Color = Cores.Fundo,
    conteudo: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(fundo), contentAlignment = Alignment.Center) {
        val atual = LocalDensity.current
        val fator = minOf(maxWidth.value / largura, maxHeight.value / altura)
        CompositionLocalProvider(LocalDensity provides Density(atual.density * fator, 1f), LocalContentColor provides Cores.Texto, LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = LocalFontes.current.texto)) {
            Box(Modifier.requiredSize(largura.dp, altura.dp).clipToBounds()) { conteudo() }
        }
    }
}

/** Escala o conteúdo pelo espaço que ele recebeu: com poucas alunas os cards crescem, com muitas encolhem até [minimo]. */
@Composable
fun EscalaPorEspaco(
    larguraBase: Float,
    alturaBase: Float,
    modifier: Modifier = Modifier,
    minimo: Float = 0.7f,
    maximo: Float = 2.2f,
    conteudo: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier) {
        val atual = LocalDensity.current
        val fator = minOf(maxWidth.value / larguraBase, maxHeight.value / alturaBase).coerceIn(minimo, maximo)
        CompositionLocalProvider(LocalDensity provides Density(atual.density * fator, atual.fontScale)) {
            conteudo()
        }
    }
}
