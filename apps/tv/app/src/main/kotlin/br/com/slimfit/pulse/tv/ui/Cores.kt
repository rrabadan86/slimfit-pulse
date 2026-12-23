package br.com.slimfit.pulse.tv.ui

import androidx.compose.ui.graphics.Color
import br.com.slimfit.pulse.dominio.Zona

/** Preto, o rosa da SlimFit e as cores das zonas (D87). */
object Cores {
    val Fundo = Color(0xFF0B0B0C)
    val Superficie = Color(0xFF18181B)
    val Ligada = Color(0xFF2A2A2E)
    val Desligada = Color(0xFF141416)
    val ComProblema = Color(0xFF4A1D33)
    val Trilho = Color(0xFF34343A)
    val TrilhoMeta = Color(0xFF29292D)
    val Borda = Color(0xFF6B6B73)
    val Texto = Color(0xFFF4F4F5)
    val TextoSuave = Color(0xFFC9C9CF)
    val Apagado = Color(0xFFA1A1AA)
    val Rosa = Color(0xFFEC4899)
    val RosaEscuro = Color(0xFF3A1026)
    val Problema = Color(0xFFF87171)
    val Ok = Color(0xFF4ADE80)
    val Alerta = Color(0xFFFACC15)
    /** Limite passado: o mesmo vermelho da zona 5 em qualquer batimento. */
    val Limite = Color(0xFFF04438)

    /** A letra preta precisa ser lida sobre todas; por isso a zona 5 é mais clara aqui que no app. */
    fun zona(z: Zona): Color = if (z == Zona.Z5) Limite else Color(z.corArgb)

    private val FundosAvatar = listOf(0xFFF7C9A9, 0xFFF2D7C6, 0xFFCFE3F1, 0xFFF9D67A, 0xFFD8D3EE, 0xFFFBE1D0, 0xFFBFE3D3, 0xFFF4C6DB, 0xFFF6E3B4).map { Color(it) }
    /** Quem não tem foto fica sempre com a mesma cor. */
    fun avatar(nome: String): Color = FundosAvatar[Math.floorMod(nome.hashCode(), FundosAvatar.size)]
}
