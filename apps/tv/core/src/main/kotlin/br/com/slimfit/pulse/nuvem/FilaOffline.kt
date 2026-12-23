package br.com.slimfit.pulse.nuvem

import br.com.slimfit.pulse.dominio.Zona
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Onde a fila fica guardada (arquivo no Android), para sobreviver a TV desligada. */
interface ArmazenamentoFila {
    fun ler(): String?
    /** Troca tudo. false: não coube no aparelho, ficou o que estava. */
    fun gravar(conteudo: String): Boolean
    /** Escreve no fim, sem reescrever o resto. false: pode não ter gravado. */
    fun acrescentar(texto: String): Boolean = gravar((ler() ?: "") + texto)
}

class FilaEmMemoria(var conteudo: String? = null) : ArmazenamentoFila {
    override fun ler() = conteudo
    override fun gravar(conteudo: String): Boolean { this.conteudo = conteudo; return true }
}

/** O que a TV precisa mandar ao banco. Todas são seguras para repetir. */
sealed interface Operacao {
    /** Aula avulsa criada sem internet, com o id da TV (D72). */
    data class CriarAvulsa(val aulaId: String, val salaId: String, val tipoId: String, val duracaoMin: Int, val inicioMs: Long) : Operacao
    /** Aluna vinculada (ou que trocou de pulseira) sem internet. [quem] é para o aviso, se o banco recusar. */
    data class Vincular(val participacaoId: String, val aulaId: String, val usuarioId: String, val pulseiraId: String, val quem: String) : Operacao
    data class Desvincular(val aulaId: String, val usuarioId: String) : Operacao
    data class Iniciar(val aulaId: String, val quandoMs: Long) : Operacao
    data class Leituras(val leituras: List<LeituraNuvem>, val receptorId: String?) : Operacao
    data class Finalizar(val aulaId: String, val quandoMs: Long, val resultados: List<ResultadoAluna>) : Operacao
}

/**
 * Fila de envio da TV (SPEC: "Se a internet cair, a TV continua a aula e sincroniza
 * depois"). Guarda tudo em ordem; [enviar] manda o que conseguir e para no primeiro
 * erro de conexão. Só a recusa de uma regra do banco descarta a operação, que fica em
 * [ultimoErro], para não travar a fila para sempre.
 *
 * No arquivo, cada operação é uma linha, e `{"feito":n}` tira as n primeiras (D75): reescrever tudo a cada envio
 * travava a TV depois de um dia sem internet.
 */
class FilaOffline(private val armazenamento: ArmazenamentoFila) {
    private val trava = Mutex()
    private var linhas = 0
    /** O arquivo ficou para trás (memória cheia): a próxima escrita refaz tudo, senão `feito` tiraria a operação errada. */
    private var atrasado = false
    private val itens: ArrayDeque<Operacao> = carregar()

    var ultimoErro: String? = null
        private set

    /** Vínculo sem internet que o banco recusou depois; fica até a próxima aula começar. */
    var vinculoRecusado: String? = null
        private set

    /** Aula cujo fim o banco recusou: ela continua aberta lá, e a TV precisa voltar a ela. */
    private var fimRecusado: String? = null
    fun tirarFimRecusado(): String? = fimRecusado.also { fimRecusado = null }

    fun esquecerRecusa() { vinculoRecusado = null }

    /** Há mudança de aula ou de turma por enviar: até lá, o que vale é a cópia da TV, não o banco (D72). */
    val temMudancas: Boolean get() = synchronized(itens) { itens.any { it !is Operacao.Leituras } }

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
            escrever(paraJson(op).toString())
        }
    }

    /** [recriar]: a aula que o banco não tem mais (o horário mudou na gestão com a TV sem internet), para ser criada de novo. */
    suspend fun enviar(repo: RepositorioTv, recriar: (String) -> Operacao.CriarAvulsa? = { null }): Boolean = mandar(recriar) { op ->
        when (op) {
            is Operacao.CriarAvulsa -> repo.criarAulaAvulsa(op.salaId, op.tipoId, op.duracaoMin, op.aulaId, op.inicioMs)
            is Operacao.Vincular -> repo.vincularDaTv(op.participacaoId, op.aulaId, op.usuarioId, op.pulseiraId)
            is Operacao.Desvincular -> repo.desvincular(op.aulaId, op.usuarioId)
            is Operacao.Iniciar -> repo.iniciar(op.aulaId, op.quandoMs)
            is Operacao.Leituras -> repo.enviarLeituras(op.leituras, op.receptorId)
            is Operacao.Finalizar -> repo.finalizar(op.aulaId, op.quandoMs, op.resultados)
        }
    }

    /** Envia em ordem. Devolve true se a fila ficou vazia. */
    suspend fun enviar(executar: suspend (Operacao) -> Unit): Boolean = mandar({ null }, executar)

    internal suspend fun mandar(recriar: (String) -> Operacao.CriarAvulsa?, executar: suspend (Operacao) -> Unit): Boolean = trava.withLock {
        val recriadas = HashSet<String>()
        while (true) {
            val (op, n) = proxima() ?: return true
            try {
                executar(op)
                ultimoErro = null
            } catch (e: ErroSupabase) {
                if (!e.recusa) return false
                val aula = op.aulaId
                if (e.naoEncontrado && aula != null && recriadas.add(aula)) {
                    val nova = recriar(aula)
                    if (nova != null) try {
                        executar(nova)
                        continue
                    } catch (x: ErroSupabase) {
                        if (!x.recusa) return false
                    } catch (x: SemConexao) {
                        return false
                    } catch (x: NaoConectada) {
                        return false
                    }
                }
                ultimoErro = e.mensagem
                if (op is Operacao.Vincular) vinculoRecusado = "${op.quem.substringBefore(' ')} ficou fora da aula: ${e.mensagem}"
                if (op is Operacao.Finalizar) fimRecusado = op.aulaId
                // Um lote junta várias alunas: a recusa de uma não pode levar os batimentos das outras.
                val partes = (op as? Operacao.Leituras)?.leituras?.groupBy { it.participacaoId }.orEmpty()
                if (partes.size > 1) {
                    synchronized(itens) {
                        repeat(n) { itens.removeFirst() }
                        itens.addAll(0, partes.values.map { Operacao.Leituras(it, (op as Operacao.Leituras).receptorId) })
                        reescrever()
                    }
                    continue
                }
            } catch (e: SemConexao) {
                return false
            } catch (e: NaoConectada) {
                return false
            }
            synchronized(itens) { tirar(n) }
        }
        @Suppress("UNREACHABLE_CODE")
        true
    }

    /** O que mandar agora e quantos itens da fila isso leva: leituras seguidas vão juntas, até [MAX_LOTE]. */
    private fun proxima(): Pair<Operacao, Int>? = synchronized(itens) {
        val op = itens.firstOrNull() ?: return null
        if (op !is Operacao.Leituras) return op to 1
        val lote = ArrayList(op.leituras)
        var n = 1
        while (n < itens.size) {
            val x = itens[n] as? Operacao.Leituras ?: break
            // Vêm da divisão de um lote recusado: uma aluna por vez, senão a recusa volta para sempre.
            if (x.receptorId != op.receptorId || lote.size + x.leituras.size > MAX_LOTE || x.umaAluna || op.umaAluna) break
            lote += x.leituras
            n++
        }
        (if (n == 1) op else Operacao.Leituras(lote, op.receptorId)) to n
    }

    private val Operacao.Leituras.umaAluna get() = leituras.all { it.participacaoId == leituras[0].participacaoId }

    private fun tirar(n: Int) {
        repeat(n) { itens.removeFirst() }
        // Os já enviados ficam no arquivo até a fila esvaziar, ou até serem a maior parte dele.
        if (itens.isEmpty() || linhas > 200 && itens.size < linhas / 4) reescrever()
        else escrever("{\"feito\":$n}")
    }

    // --------------------------------------------------------------- arquivo

    private fun escrever(linha: String) {
        linhas++
        if (atrasado || !armazenamento.acrescentar("\n" + linha)) reescrever()
    }

    private fun reescrever() {
        linhas = itens.size
        atrasado = !armazenamento.gravar(itens.joinToString("") { "\n" + paraJson(it) })
    }

    private fun carregar(): ArrayDeque<Operacao> {
        val fila = ArrayDeque<Operacao>()
        val t = armazenamento.ler()?.trim()?.ifEmpty { null } ?: return fila
        // Até a 0.13.0 o arquivo era uma lista só.
        if (t.startsWith("[")) {
            runCatching { ClienteSupabase.JSON_LEITOR.parseToJsonElement(t).arr.mapNotNullTo(fila) { deJson(it.obj) } }
            linhas = fila.size
            armazenamento.gravar(fila.joinToString("") { "\n" + paraJson(it) })
            return fila
        }
        t.lineSequence().filter { it.isNotBlank() }.forEach { l ->
            linhas++
            // Linha pela metade (faltou luz ao gravar): perde só ela.
            val o = runCatching { ClienteSupabase.JSON_LEITOR.parseToJsonElement(l).obj }.getOrNull() ?: return@forEach
            val feito = o.inteiro("feito")
            if (feito != null) repeat(minOf(feito, fila.size)) { fila.removeFirst() }
            else runCatching { deJson(o) }.getOrNull()?.let(fila::add)
        }
        return fila
    }

    private fun paraJson(op: Operacao): JsonObject = when (op) {
        is Operacao.CriarAvulsa -> buildJsonObject {
            put("op", "criar"); put("aula", op.aulaId); put("sala", op.salaId); put("tipo", op.tipoId); put("min", op.duracaoMin); put("ms", op.inicioMs)
        }
        is Operacao.Vincular -> buildJsonObject {
            put("op", "vincular"); put("id", op.participacaoId); put("aula", op.aulaId); put("usuario", op.usuarioId); put("pulseira", op.pulseiraId); put("quem", op.quem)
        }
        is Operacao.Desvincular -> buildJsonObject { put("op", "desvincular"); put("aula", op.aulaId); put("usuario", op.usuarioId) }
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
        "criar" -> Operacao.CriarAvulsa(o.texto("aula")!!, o.texto("sala")!!, o.texto("tipo")!!, o.inteiro("min")!!, o.numero("ms")!!.toLong())
        "vincular" -> Operacao.Vincular(o.texto("id")!!, o.texto("aula")!!, o.texto("usuario")!!, o.texto("pulseira")!!, o.texto("quem") ?: "")
        "desvincular" -> Operacao.Desvincular(o.texto("aula")!!, o.texto("usuario")!!)
        "iniciar" -> Operacao.Iniciar(o.texto("aula")!!, o.numero("ms")!!.toLong())
        "finalizar" -> Operacao.Finalizar(
            o.texto("aula")!!,
            o.numero("ms")!!.toLong(),
            o.lista("resultados").map {
                val r = it.obj
                val z = r.objeto("min_zona")
                ResultadoAluna(
                    participacaoId = r.texto("participacao_id")!!,
                    usuarioId = r.texto("usuario_id"),
                    pontos = r.numero("pontos") ?: 0.0,
                    calorias = r.numero("calorias") ?: 0.0,
                    minPorZona = Zona.entries.associateWith { zz -> z?.numero(zz.numero.toString()) ?: 0.0 },
                    minAlvo = r.numero("min_alvo") ?: 0.0,
                    minAtivos = r.numero("min_ativos") ?: 0.0,
                    sinal = RepositorioTv.lerSinal(r.objeto("sinal")),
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

    private companion object { const val MAX_LOTE = 500 }
}

/** A aula de que a operação depende (os batimentos dependem da participação). */
private val Operacao.aulaId: String? get() = when (this) {
    is Operacao.Vincular -> aulaId
    is Operacao.Iniciar -> aulaId
    is Operacao.Finalizar -> aulaId
    else -> null
}
