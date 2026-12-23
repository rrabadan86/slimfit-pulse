package br.com.slimfit.pulse.preview

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import br.com.slimfit.pulse.tv.ui.FontesTv

val Archivo = FontesTv(
    texto = FontFamily(listOf(500, 600, 700, 850).map { Font("archivo_$it.ttf", FontWeight(it)) }),
    larga = FontFamily(Font("archivo_larga.ttf")),
    numero = FontFamily(Font("archivo_numero.ttf")),
)
