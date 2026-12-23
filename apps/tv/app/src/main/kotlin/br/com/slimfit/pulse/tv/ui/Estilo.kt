package br.com.slimfit.pulse.tv.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** A Archivo em três larguras. Quem monta a tela fornece os arquivos: o app lê de res/font, a pré-visualização também. */
@Immutable
class FontesTv(
    val texto: FontFamily = FontFamily.Default,
    /** Larga e pesada, para números gigantes e frases de efeito. */
    val larga: FontFamily = FontFamily.Default,
    /** Um pouco larga, para os batimentos. */
    val numero: FontFamily = FontFamily.Default,
)

val LocalFontes = staticCompositionLocalOf { FontesTv() }

/** false = tudo parado no estado final: quem desligou as animações do aparelho, os testes e as capturas. */
val LocalAnimar = staticCompositionLocalOf { true }

/** false = está coberto por uma pergunta ou apresentação: nada aqui recebe o controle remoto, senão as setas andam por trás dela (D89). */
val LocalComControle = compositionLocalOf { true }

val MeioNegrito = FontWeight(600)
val Negrito = FontWeight(700)
val Pesado = FontWeight(850)

/** Texto na fonte da TV. A cor vem de quem envolve ([NaCor]) quando não é dita. */
@Composable
fun Txt(
    texto: String, tamanho: Float, modifier: Modifier = Modifier, cor: Color = LocalContentColor.current, peso: FontWeight = Negrito,
    linhas: Int = 1, alinhar: TextAlign? = null, entrelinha: Float = 1.15f,
) = Text(
    texto, modifier, color = cor, fontSize = tamanho.sp, fontWeight = peso, fontFamily = LocalFontes.current.texto, maxLines = linhas,
    overflow = TextOverflow.Ellipsis, textAlign = alinhar, lineHeight = entrelinha.em,
)

/** Título ou número grande, na letra larga. */
@Composable
fun Titulo(texto: String, tamanho: Float, modifier: Modifier = Modifier, cor: Color = LocalContentColor.current, linhas: Int = 1, alinhar: TextAlign? = null, entrelinha: Float = 1f, fonte: FontFamily = LocalFontes.current.larga) =
    Text(
        texto, modifier, color = cor, fontSize = tamanho.sp, fontFamily = fonte, letterSpacing = (-0.045f).em, maxLines = linhas, softWrap = linhas > 1,
        overflow = if (linhas > 1) TextOverflow.Ellipsis else TextOverflow.Visible, textAlign = alinhar, lineHeight = entrelinha.em,
    )

/** Título de uma linha que encolhe para caber; só desenha com o tamanho certo, para não piscar. */
@Composable
fun TituloQueCabe(texto: String, tamanho: Float, modifier: Modifier = Modifier, cor: Color = LocalContentColor.current, alinhar: TextAlign? = null, largo: Boolean = true, peso: FontWeight = Pesado, minimo: Float = 0.45f) {
    var fator by remember(texto, tamanho) { mutableFloatStateOf(1f) }
    var pronto by remember(texto, tamanho) { mutableStateOf(false) }
    Text(
        texto, modifier.drawWithContent { if (pronto) drawContent() }, color = cor, fontSize = (tamanho * fator).sp, fontWeight = if (largo) null else peso,
        fontFamily = if (largo) LocalFontes.current.larga else LocalFontes.current.texto, letterSpacing = if (largo) (-0.045f).em else 0.em, maxLines = 1,
        overflow = if (pronto && fator <= minimo) TextOverflow.Ellipsis else TextOverflow.Clip, softWrap = false, textAlign = alinhar, lineHeight = 1.1.em,
        onTextLayout = { r ->
            val precisa = r.multiParagraph.maxIntrinsicWidth
            val cabe = r.layoutInput.constraints.maxWidth
            if (precisa > cabe && fator > minimo) fator = (fator * cabe / precisa * 0.985f).coerceAtLeast(minimo) else pronto = true
        },
    )
}

/** Letra do número dentro de um círculo: três dígitos (sensor próprio) entram menores. */
fun letraNoCirculo(numero: Int, tamanho: Float) = tamanho * if (numero > 99) 0.36f else 0.54f

@Composable
fun NaCor(cor: Color, conteudo: @Composable () -> Unit) = CompositionLocalProvider(LocalContentColor provides cor, content = conteudo)

/** Contorno branco em volta de quem tem o foco do controle remoto, por fora do desenho. */
fun Modifier.contornoFoco(focado: Boolean, raio: Dp, cor: Color = Color.White, folga: Dp = 3.dp, traco: Dp = 5.dp): Modifier = if (!focado) this else drawWithContent {
    drawContent()
    val f = (folga + traco / 2).toPx()
    drawRoundRect(cor, Offset(-f, -f), Size(size.width + 2 * f, size.height + 2 * f), CornerRadius(raio.toPx() + f), style = Stroke(traco.toPx()))
}
