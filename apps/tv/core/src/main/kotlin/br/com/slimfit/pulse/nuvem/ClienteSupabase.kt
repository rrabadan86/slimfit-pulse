package br.com.slimfit.pulse.nuvem

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Sessão de login guardada na TV (o refresh token mantém a TV conectada por meses). */
data class Sessao(
    val tokenAcesso: String,
    val tokenRenovacao: String,
    /** epoch ms em que o token de acesso expira. */
    val expiraEmMs: Long,
    val usuarioAuthId: String,
    val email: String,
)

/** Onde a sessão fica guardada: SharedPreferences no Android, memória nos testes. */
interface ArmazenamentoSessao {
    fun ler(): Sessao?
    fun gravar(sessao: Sessao?)
}

class SessaoEmMemoria(private var s: Sessao? = null) : ArmazenamentoSessao {
    override fun ler() = s
    override fun gravar(sessao: Sessao?) { s = sessao }
}

/** Erro devolvido pelo Supabase (HTTP 4xx/5xx). [mensagem] já vem em português quando é do nosso banco. */
class ErroSupabase(val status: Int, val codigo: String?, val mensagem: String) : Exception(mensagem) {
    /** Repetir agora não muda a resposta. */
    val definitivo: Boolean get() = status in 400..499 && status != 401 && status != 408 && status != 429 || naoEncontrado
    /** "não encontrada" do nosso banco: o PostgREST devolve como 500. */
    val naoEncontrado: Boolean get() = codigo == "P0002"
    /**
     * Uma regra do nosso banco disse não (código do Postgres): só isto faz a fila descartar (D82). Projeto suspenso (402),
     * bloqueio no caminho (403 sem código) e função que falta durante uma atualização passam: a fila espera.
     */
    val recusa: Boolean get() = naoEncontrado || status in 400..499 && codigo != null && SQLSTATE.matches(codigo) && (!codigo.startsWith("42") || codigo == "42501")

    private companion object { val SQLSTATE = Regex("[0-9A-Z]{5}") }
}

/** O servidor não atendeu (rede, 5xx, limite): não é uma recusa, e repetir depois resolve. */
val Throwable.semServidor: Boolean get() = this is SemConexao || this is ErroSupabase &&
    (!definitivo || status == 402 || status == 403 && codigo == null || codigo?.startsWith("PGRST2") == true)

/** Sem internet, DNS ou servidor fora: a TV continua e tenta de novo depois. */
class SemConexao(causa: Throwable) : Exception("sem conexão com o servidor", causa)

class NaoConectada : Exception("a TV ainda não está conectada (faça o login em Configurações)")

/**
 * Cliente mínimo do Supabase para a TV (D27): login por e-mail e senha (GoTrue),
 * chamadas ao banco (PostgREST, com a RLS do login da TV) e URLs temporárias das fotos.
 * Renova o token sozinho. Todas as funções rodam em [Dispatchers.IO].
 */
class ClienteSupabase(
    url: String,
    private val chavePublica: String,
    private val armazenamento: ArmazenamentoSessao,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    private val relogio: () -> Long = System::currentTimeMillis,
    /** A hora do servidor, a cada resposta: o relógio de uma TV box atrasa e volta no tempo (D82). */
    private val aoSaberHora: (Long) -> Unit = {},
) {
    private val base = url.trimEnd('/')
    private val renovando = Mutex()

    val conectada: Boolean get() = armazenamento.ler() != null
    val sessao: Sessao? get() = armazenamento.ler()

    suspend fun entrar(email: String, senha: String): Sessao {
        val corpo = buildJsonObject { put("email", email.trim().lowercase()); put("password", senha) }
        val r = enviar("POST", "/auth/v1/token?grant_type=password", corpo, autenticar = false)
        return guardar(r.jsonObject, email.trim().lowercase())
    }

    fun sair() = armazenamento.gravar(null)

    suspend fun rpc(funcao: String, argumentos: JsonObject = JsonObject(emptyMap())): JsonElement =
        enviar("POST", "/rest/v1/rpc/$funcao", argumentos)

    /** GET no PostgREST. [consulta] é o caminho com filtros, ex.: `pulseiras?select=id,numero&order=numero`. */
    suspend fun selecionar(consulta: String): JsonArray = enviar("GET", "/rest/v1/$consulta", null).jsonArray

    suspend fun atualizar(consulta: String, valores: JsonObject) {
        enviar("PATCH", "/rest/v1/$consulta", valores, prefer = "return=minimal")
    }

    /** Insere linhas; com [ignorarRepetidas], linha que já existe (mesma chave) é ignorada. */
    suspend fun inserir(tabela: String, linhas: JsonArray, ignorarRepetidas: Boolean = false) {
        val prefer = if (ignorarRepetidas) "resolution=ignore-duplicates,return=minimal" else "return=minimal"
        enviar("POST", "/rest/v1/$tabela", linhas, prefer = prefer)
    }

    /** URLs temporárias de arquivos de um bucket privado. Caminhos que falharem ficam de fora. */
    suspend fun urlsAssinadas(bucket: String, caminhos: List<String>, segundos: Int = 3600): Map<String, String> {
        if (caminhos.isEmpty()) return emptyMap()
        val corpo = buildJsonObject {
            put("expiresIn", segundos)
            put("paths", JsonArray(caminhos.map { kotlinx.serialization.json.JsonPrimitive(it) }))
        }
        val r = enviar("POST", "/storage/v1/object/sign/$bucket", corpo).jsonArray
        return r.mapNotNull { e ->
            val o = e.jsonObject
            val caminho = o.texto("path") ?: return@mapNotNull null
            val assinada = o.texto("signedURL") ?: return@mapNotNull null
            caminho to "$base/storage/v1$assinada"
        }.toMap()
    }

    /** Baixa um arquivo (foto) por URL completa. */
    suspend fun baixar(url: String): ByteArray = withContext(Dispatchers.IO) {
        try {
            http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) throw ErroSupabase(r.code, null, "falha ao baixar arquivo (${r.code})")
                r.body?.bytes() ?: ByteArray(0)
            }
        } catch (e: IOException) {
            throw SemConexao(e)
        }
    }

    /**
     * Baixa um arquivo grande (APK) direto para o disco, sem carregar na memória.
     * [progresso] recebe (baixados, total; total = -1 se o servidor não informar).
     */
    suspend fun baixarPara(url: String, destino: java.io.File, progresso: (Long, Long) -> Unit = { _, _ -> }) = withContext(Dispatchers.IO) {
        try {
            http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) throw ErroSupabase(r.code, null, "falha ao baixar arquivo (${r.code})")
                val corpo = r.body ?: throw ErroSupabase(r.code, null, "resposta vazia")
                val total = corpo.contentLength()
                destino.parentFile?.mkdirs()
                corpo.byteStream().use { entrada ->
                    destino.outputStream().use { saida ->
                        val buf = ByteArray(64 * 1024)
                        var feitos = 0L
                        while (true) {
                            val n = entrada.read(buf)
                            if (n < 0) break
                            saida.write(buf, 0, n)
                            feitos += n
                            progresso(feitos, total)
                        }
                    }
                }
            }
        } catch (e: IOException) {
            throw SemConexao(e)
        }
    }

    // ------------------------------------------------------------------ interno

    private suspend fun tokenValido(): String {
        val s = armazenamento.ler() ?: throw NaoConectada()
        if (s.expiraEmMs - relogio() > 60_000) return s.tokenAcesso
        return renovar(s).tokenAcesso
    }

    private suspend fun renovar(antiga: Sessao): Sessao = renovando.withLock {
        val atual = armazenamento.ler() ?: throw NaoConectada()
        if (atual.tokenAcesso != antiga.tokenAcesso && atual.expiraEmMs - relogio() > 60_000) return atual
        val corpo = buildJsonObject { put("refresh_token", atual.tokenRenovacao) }
        val r = try {
            enviar("POST", "/auth/v1/token?grant_type=refresh_token", corpo, autenticar = false)
        } catch (e: ErroSupabase) {
            if (e.status !in 400..401) throw e
            armazenamento.gravar(null) // refresh revogado: precisa logar de novo
            throw NaoConectada() // e não uma recusa: a fila descartaria o que ia mandar
        }
        guardar(r.jsonObject, atual.email)
    }

    private fun guardar(o: JsonObject, email: String): Sessao {
        val s = Sessao(
            tokenAcesso = o.texto("access_token") ?: error("resposta de login sem token"),
            tokenRenovacao = o.texto("refresh_token") ?: error("resposta de login sem refresh token"),
            expiraEmMs = relogio() + (o.numero("expires_in")?.toLong() ?: 3600L) * 1000,
            usuarioAuthId = o.objeto("user")?.texto("id") ?: "",
            email = email,
        )
        armazenamento.gravar(s)
        return s
    }

    private suspend fun enviar(
        metodo: String,
        caminho: String,
        corpo: JsonElement?,
        autenticar: Boolean = true,
        prefer: String? = null,
        repetiu: Boolean = false,
    ): JsonElement {
        val token = if (autenticar) tokenValido() else null
        val (status, texto) = withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(base + caminho)
                .header("apikey", chavePublica)
                .header("Accept", "application/json")
                .apply {
                    header("Authorization", "Bearer ${token ?: chavePublica}")
                    prefer?.let { header("Prefer", it) }
                    val b = corpo?.toString()?.toRequestBody(JSON)
                    method(metodo, b ?: if (metodo == "GET") null else ByteArray(0).toRequestBody(JSON))
                }
                .build()
            try {
                http.newCall(req).execute().use { r ->
                    r.headers.getDate("Date")?.let { aoSaberHora(it.time) }
                    r.code to (r.body?.string() ?: "")
                }
            } catch (e: IOException) {
                throw SemConexao(e)
            }
        }
        if (status == 401 && autenticar && !repetiu) {
            armazenamento.ler()?.let { renovar(it) } ?: throw NaoConectada()
            return enviar(metodo, caminho, corpo, autenticar, prefer, repetiu = true)
        }
        if (status !in 200..299) throw erro(status, texto)
        if (texto.isBlank()) return JsonNull
        return JSON_LEITOR.parseToJsonElement(texto)
    }

    private fun erro(status: Int, texto: String): ErroSupabase {
        val o = runCatching { JSON_LEITOR.parseToJsonElement(texto).jsonObject }.getOrNull()
        val codigo = o?.texto("code") ?: o?.texto("error_code") ?: o?.texto("error")
        val msg = o?.texto("message") ?: o?.texto("msg") ?: o?.texto("error_description") ?: texto.take(200)
        val traduzida = when {
            codigo == "invalid_credentials" || msg.contains("Invalid login credentials") -> "e-mail ou senha incorretos"
            codigo == "email_not_confirmed" -> "e-mail ainda não confirmado no Supabase"
            msg.startsWith("duplicate key") && msg.contains("ble_id") -> "este ID Bluetooth já está em outra pulseira"
            else -> msg
        }
        return ErroSupabase(status, codigo, traduzida)
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
        val JSON_LEITOR = Json { ignoreUnknownKeys = true }
    }
}
