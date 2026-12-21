package br.com.slimfit.pulse.tv.ui

import androidx.compose.ui.graphics.Color
import br.com.slimfit.pulse.dominio.Zona

/** Paleta do mockup: fundo escuro e o rosa da SlimFit. */
object Cores {
    val Fundo = Color(0xFF0B0B0C)
    val FaixaCard = Color(0xE60B0B0C)
    val Superficie = Color(0xFF18181B)
    val Borda = Color(0xFF3F3F46)
    val Texto = Color(0xFFF4F4F5)
    val TextoSuave = Color(0xFFA1A1AA)
    val Apagado = Color(0xFF52525B)
    val Rosa = Color(0xFFEC4899)
    val SemSinal = Color(0xFF71717A)
    /** Com batimento, abaixo da Z1 (menos de 50% da FC máx). */
    val Repouso = Color(0xFF27272A)
    val Problema = Color(0xFFF87171)
    val Ok = Color(0xFF4ADE80)
    val Alerta = Color(0xFFFACC15)
    val Z5Pulso = Color(0xFFF05252)

    fun zona(z: Zona): Color = Color(z.corArgb)
}
