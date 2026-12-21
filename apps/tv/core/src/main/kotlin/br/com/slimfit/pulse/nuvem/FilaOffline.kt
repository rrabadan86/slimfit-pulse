package br.com.slimfit.pulse.nuvem

import br.com.slimfit.pulse.dominio.Zona
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Onde a fila fica guardada (arquivo no Android), para sobreviver a TV desligada. */
interface ArmazenamentoFila {
    fun ler(): String?
    fun gravar(conteudo: String)
}

class FilaEmMemoria(var conteudo: String? = null) : ArmazenamentoFila {
    override fun ler() = conteudo
    override fun gravar(conteudo: String) { this.conteudo = conteudo }
}

/** O que a TV precisa mandar ao banco. Todas são seguras para repetir. */
sealed interface Operacao {
    data class Iniciar(val aulaId: String, val quandoMs: Long) : Operacao
    data class Leituras(val leituras: List<LeituraNuvem>, val receptorId: String?) : Operacao
    data class Finalizar(val aulaId: String, val quandoMs: Long, val resultados: List<ResultadoAluna>) : Operacao
}

/**
 * Fila de envio da TV (SPEC: "Se a internet cair, a TV continua a aula e sincroniza
 * depois"). Guarda tudo em ordem; [enviar] manda o que conseguir e para no primeiro
 * erro de conexão. Erro definitivo (regra do banco) descarta a operação e fica em
 * [ultimoErro], para não travar a fila para sempre.
 */
class FilaOffline(private val armazenamento: ArmazenamentoFila) {
    private val trava = Mutex()
    private val itens: MutableList<Operacao> = carregar().toMutableList()

    var ultimoErro: String? = null
        private set

    val pendentes: Int get() = synchronized(itens) { itens.size }

    /** Leituras ainda na fila (para mostrar "x batimentos a enviar"). */
    val leiturasPendentes: Int
        get() = synchronized(itens) { itens.sumOf { (it as? Operacao.Leituras)?.leituras?.size ?: 0 } }

    /** A aula já foi finalizada nesta TV e o fim ainda está na fila. */
    fun temFinalizar(aulaId: String): Boolean =
        synchronized(itens) { itens.any { it is Operacao.Finalizar && it.aulaId == aulaId } }

    fun adicionar(op: Operacao) {
        synchronized(itens) {
            itens.add(op)
            salvar()
        }
    }

    suspend fun enviar(repo: RepositorioTv): Boolean = enviar { op ->
        when (op) {
            is Operacao.Iniciar -> repo.iniciar(op.aulaId, op.quandoMs)
            is Operacao.Leituras -> repo.enviarLeituras(op.leituras, op.receptorId)
            is Operacao.Finalizar -> repo.finalizar(op.aulaId, op.quandoMs, op.resultados)
        }
    }

    /** Envia em ordem. Devolve true se a fila ficou vazia. */
    suspend fun enviar(executar: suspend (Operacao) -> Unit): Boolean = trava.withLock {
        while (true) {
            val op = synchronized(itens) { itens.firstOrNull() } ?: return true
            try {
                executar(op)
                ultimoErro = null
            } catch (e: ErroSupabase) {
                if (!e.definitivo) return false
                ultimoErro = e.mensagem
            } catch (e: SemConexao) {
                return false
            } catch (e: NaoConectada) {
                return false
            }
            synchronized(itens) {
                itens.remove(op)
                salvar()
            }
        }
        @Suppress("UNREACHABLE_CODE")
        true
    }

    // --------------------------------------------------------------- arquivo

    private fun salvar() = armazenamento.gravar(JsonArray(itens.map(::paraJson)).toString())

    private fun carregar(): List<Operacao> {
        val t = armazenamento.ler()?.takeIf { it.isNotBlank() } ?: return emptyList()
        return runCatching {
            ClienteSupabase.JSON_LEITOR.parseToJsonElement(t).arr.mapNotNull { deJson(it.obj) }
        }.getOrDefault(emptyList())
    }

    private fun paraJson(op: Operacao): JsonObject = when (op) {
        is Operacao.Iniciar -> buildJsonObject { put("op", "iniciar"); put("aula", op.aulaId); put("ms", op.quandoMs) }
        is Operacao.Finalizar -> buildJsonObject {
            put("op", "finalizar"); put("aula", op.aulaId); put("ms", op.quandoMs)
            put("resultados", RepositorioTv.resultadosJson(op.resultados))
        }
        is Operacao.Leituras -> buildJsonObject {
            put("op", "leituras")
            op.receptorId?.let { put("receptor", it) }
            put("l", buildJsonArray {
                op.leituras.forEach { l ->
                    add(buildJsonArray {
                        add(kotlinx.serialization.json.JsonPrimitive(l.participacaoId))
                        add(kotlinx.serialization.json.JsonPrimitive(l.tsMs))
                        add(kotlinx.serialization.json.JsonPrimitive(l.bpm))
                    })
                }
            })
        }
    }

    private fun deJson(o: JsonObject): Operacao? = when (o.texto("op")) {
        "iniciar" -> Operacao.Iniciar(o.texto("aula")!!, o.numero("ms")!!.toLong())
        "finalizar" -> Operacao.Finalizar(
            o.texto("aula")!!,
            o.numero("ms")!!.toLong(),
            o.lista("resultados").map {
                val r = it.obj
                val z = r.objeto("min_zona")
                ResultadoAluna(
                    participacaoId = r.texto("participacao_id")!!,
                    pontos = r.numero("pontos") ?: 0.0,
                    calorias = r.numero("calorias") ?: 0.0,
                    minPorZona = Zona.entries.associateWith { zz -> z?.numero(zz.numero.toString()) ?: 0.0 },
                    minAlvo = r.numero("min_alvo") ?: 0.0,
                    minAtivos = r.numero("min_ativos") ?: 0.0,
                )
            },
        )
        "leituras" -> Operacao.Leituras(
            o.lista("l").map {
                val a = it.arr
                LeituraNuvem(a[0].str!!, a[1].str!!.toLong(), a[2].str!!.toInt())
            },
            o.texto("receptor"),
        )
        else -> null
    }
}
