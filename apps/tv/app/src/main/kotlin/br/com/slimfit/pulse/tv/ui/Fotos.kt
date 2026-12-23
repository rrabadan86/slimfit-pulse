package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

/**
 * Fotos das alunas por URL. No Android, quem fornece baixa e guarda em memória
 * (devolve null enquanto carrega); na pré-visualização do computador não há fotos.
 */
val LocalFotos = staticCompositionLocalOf<(String?) -> ImageBitmap?> { { null } }

/** Foto redonda, ou as iniciais enquanto não houver foto. */
@Composable
fun AvatarTv(nome: String, fotoUrl: String?, tamanho: Dp, cor: Color = Cores.avatar(nome), corTexto: Color = Cores.Fundo) {
    val foto = LocalFotos.current(fotoUrl)
    Box(Modifier.size(tamanho).clip(CircleShape).background(cor), contentAlignment = Alignment.Center) {
        if (foto != null) {
            Image(foto, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(tamanho))
        } else {
            val iniciais = nome.trim().split(Regex("\\s+")).take(2).joinToString("") { it.take(1).uppercase() }
            Text(iniciais, color = corTexto, fontSize = (tamanho.value * 0.38f).sp, fontFamily = LocalFontes.current.texto, fontWeight = FontWeight.ExtraBold)
        }
    }
}
