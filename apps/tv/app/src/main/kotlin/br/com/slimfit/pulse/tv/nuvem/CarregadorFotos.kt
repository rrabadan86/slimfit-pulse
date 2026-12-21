package br.com.slimfit.pulse.tv.nuvem

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import br.com.slimfit.pulse.nuvem.ClienteSupabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Baixa as fotos das alunas (URLs temporárias do bucket privado) e guarda em memória.
 * [foto] devolve null enquanto baixa; quando chega, a tela recompõe sozinha.
 * As URLs mudam a cada assinatura, então a chave é o caminho do arquivo (antes do "?").
 */
class CarregadorFotos(private val cliente: ClienteSupabase, private val escopo: CoroutineScope) {
    private val prontas = mutableStateMapOf<String, ImageBitmap>()
    private val pedidas = HashSet<String>()
    private val falhas = LruCache<String, Long>(200)
    private val lru = LruCache<String, Boolean>(80)

    fun foto(url: String?): ImageBitmap? {
        if (url.isNullOrBlank()) return null
        val chave = url.substringBefore('?')
        prontas[chave]?.let { lru.get(chave); return it }
        synchronized(pedidas) {
            val falhou = falhas.get(chave)
            if (falhou != null && System.currentTimeMillis() - falhou < 60_000) return null
            if (!pedidas.add(chave)) return null
        }
        escopo.launch {
            try {
                val bytes = cliente.baixar(url)
                val bmp = withContext(Dispatchers.Default) { decodificar(bytes) }
                if (bmp != null) {
                    prontas[chave] = bmp
                    lru.put(chave, true)
                    if (prontas.size > 80) prontas.keys.firstOrNull { lru.get(it) == null }?.let { prontas.remove(it) }
                } else {
                    falhas.put(chave, System.currentTimeMillis())
                }
            } catch (_: Exception) {
                falhas.put(chave, System.currentTimeMillis())
            } finally {
                synchronized(pedidas) { pedidas.remove(chave) }
            }
        }
        return null
    }

    /** Reduz a foto para no máximo ~256 px: a TV só mostra miniaturas. */
    private fun decodificar(bytes: ByteArray): ImageBitmap? {
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, limites)
        var amostra = 1
        while (limites.outWidth / (amostra * 2) >= 256 && limites.outHeight / (amostra * 2) >= 256) amostra *= 2
        val opcoes = BitmapFactory.Options().apply { inSampleSize = amostra }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opcoes)?.asImageBitmap()
    }
}
