package br.com.slimfit.pulse.nuvem

import java.io.File
import java.security.MessageDigest

/** Em que pé está a atualização do app (D29). */
sealed interface EstadoAtualizacao {
    data object Nenhuma : EstadoAtualizacao
    data class Baixando(val versao: String, val pct: Int) : EstadoAtualizacao
    /** Baixada e conferida: falta a professora tocar em Atualizar (e o Android em Instalar). */
    data class Pronta(val versao: String, val arquivo: File, val notas: String?) : EstadoAtualizacao
    data class Erro(val versao: String, val mensagem: String) : EstadoAtualizacao
}

/**
 * Confere se há versão mais nova, baixa para [pasta] e confere o SHA-256. Não instala:
 * quem instala é o Android. Guarda só o APK da versão mais nova.
 */
class Atualizador(
    private val repo: RepositorioTv,
    private val pasta: File,
    private val versaoAtual: Int,
) {
    @Volatile var estado: EstadoAtualizacao = EstadoAtualizacao.Nenhuma
        private set

    suspend fun verificar(aoMudar: (EstadoAtualizacao) -> Unit = {}): EstadoAtualizacao {
        fun mudar(e: EstadoAtualizacao) = e.also { estado = it; aoMudar(it) }
        val v = repo.ultimaVersao()
        if (v == null || v.versionCode <= versaoAtual) {
            pasta.listFiles()?.forEach { it.delete() } // já atualizou: limpa o APK antigo
            return mudar(EstadoAtualizacao.Nenhuma)
        }
        val destino = File(pasta, "slimfit-${v.versionCode}.apk")
        (estado as? EstadoAtualizacao.Pronta)?.let { if (it.arquivo == destino && destino.exists()) return it }
        if (destino.exists() && sha256(destino) == v.sha256) return mudar(EstadoAtualizacao.Pronta(v.versao, destino, v.notas))
        pasta.listFiles()?.forEach { it.delete() }
        val url = repo.urlDoApk(v.caminho) ?: return mudar(EstadoAtualizacao.Erro(v.versao, "arquivo da versão não encontrado"))
        val parcial = File(pasta, "slimfit-${v.versionCode}.parcial")
        var ultimoPct = -1
        repo.baixarApk(url, parcial) { feitos, total ->
            val t = if (total > 0) total else v.tamanhoBytes
            val pct = if (t > 0) (feitos * 100 / t).toInt().coerceIn(0, 100) else 0
            if (pct != ultimoPct) { ultimoPct = pct; mudar(EstadoAtualizacao.Baixando(v.versao, pct)) }
        }
        if (sha256(parcial) != v.sha256) {
            parcial.delete()
            return mudar(EstadoAtualizacao.Erro(v.versao, "o arquivo baixado não confere; tenta de novo na próxima verificação"))
        }
        parcial.renameTo(destino)
        return mudar(EstadoAtualizacao.Pronta(v.versao, destino, v.notas))
    }

    companion object {
        fun sha256(f: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { e ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = e.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
