package br.com.slimfit.pulse.tv.nuvem

import android.content.Context
import br.com.slimfit.pulse.nuvem.ArmazenamentoFila
import br.com.slimfit.pulse.nuvem.ArmazenamentoSessao
import br.com.slimfit.pulse.nuvem.Sessao
import java.io.File
import java.io.FileOutputStream

/** Login da TV guardado no aparelho (fica conectada mesmo depois de desligar). */
class SessaoAndroid(context: Context) : ArmazenamentoSessao {
    private val prefs = context.getSharedPreferences("sessao", Context.MODE_PRIVATE)
    @Volatile private var cache: Sessao? = null
    @Volatile private var lida = false

    override fun ler(): Sessao? {
        if (lida) return cache
        synchronized(this) {
            if (!lida) {
                cache = prefs.getString("acesso", null)?.let { acesso ->
                    Sessao(
                        tokenAcesso = acesso,
                        tokenRenovacao = prefs.getString("renovacao", null) ?: return@let null,
                        expiraEmMs = prefs.getLong("expira", 0),
                        usuarioAuthId = prefs.getString("uid", null) ?: return@let null,
                        email = prefs.getString("email", "") ?: "",
                    )
                }
                lida = true
            }
        }
        return cache
    }

    override fun gravar(sessao: Sessao?) {
        synchronized(this) {
            cache = sessao
            lida = true
            prefs.edit().apply {
                if (sessao == null) clear() else {
                    putString("acesso", sessao.tokenAcesso)
                    putString("renovacao", sessao.tokenRenovacao)
                    putLong("expira", sessao.expiraEmMs)
                    putString("uid", sessao.usuarioAuthId)
                    putString("email", sessao.email)
                }
            }.commit()
        }
    }
}

/** Texto em arquivo (fila offline, totais da aula): sobrevive a quedas de energia. */
class FilaEmArquivo(context: Context, nome: String = "fila.json") : ArmazenamentoFila {
    private val arquivo = File(context.filesDir, nome)
    private val temporario = File(context.filesDir, "$nome.tmp")

    override fun ler(): String? = runCatching { arquivo.takeIf { it.exists() }?.readText() }.getOrNull()

    override fun gravar(conteudo: String): Boolean =
        // Grava num temporário e troca, para nunca ficar com um arquivo pela metade.
        runCatching {
            escrever(temporario, conteudo, noFim = false)
            if (!temporario.renameTo(arquivo)) {
                arquivo.writeText(conteudo)
                temporario.delete()
            }
        }.isSuccess

    override fun acrescentar(texto: String): Boolean = runCatching { escrever(arquivo, texto, noFim = true) }.isSuccess

    /** Só volta com o texto no disco: a TV é desligada na tomada. */
    private fun escrever(f: File, texto: String, noFim: Boolean) = FileOutputStream(f, noFim).use {
        it.write(texto.toByteArray())
        it.fd.sync()
    }
}

/** Configuração da TV: qual receptor (TV/sala) ela é. */
class ConfigTv(context: Context) {
    private val prefs = context.getSharedPreferences("config", Context.MODE_PRIVATE)

    var receptorId: String?
        get() = prefs.getString("receptor_id", null)
        set(v) { prefs.edit().putString("receptor_id", v).apply() }

    var salaId: String?
        get() = prefs.getString("sala_id", null)
        set(v) { prefs.edit().putString("sala_id", v).apply() }

    var receptorNome: String?
        get() = prefs.getString("receptor_nome", null)
        set(v) { prefs.edit().putString("receptor_nome", v).apply() }

    /** Esta TV só mostra a aula da principal da sala (D64). */
    var espelho: Boolean
        get() = prefs.getBoolean("espelho", false)
        set(v) { prefs.edit().putBoolean("espelho", v).apply() }

    fun limpar() = prefs.edit().clear().apply()
}
