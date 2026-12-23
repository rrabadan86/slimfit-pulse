package br.com.slimfit.pulse.nuvem

import br.com.slimfit.pulse.dominio.Sexo
import br.com.slimfit.pulse.dominio.TipoAula
import br.com.slimfit.pulse.dominio.Zona
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Quem pode entrar na aula, com o que o card precisa para zonas e calorias. */
data class AlunaCopia(
    val id: String,
    val nome: String,
    val fotoCaminho: String?,
    val nascimento: LocalDate?,
    val sexo: Sexo?,
    val pesoKg: Double?,
    val fcMax: Int?,
    /** false = o termo não permite: o banco recusaria. */
    val liberada: Boolean,
    val fcLimite: Int? = null,
    /** Aulas dela nas últimas 4 semanas, por hora de início (D86). */
    val horarios: Map<String, Int> = emptyMap(),
)

data class TipoCopia(val id: String, val tipo: TipoAula)

/** O que a TV sabe da sala: as aulas dos próximos dias com as alunas, o cadastro e as pulseiras. */
data class Copia(
    val salaId: String,
    val emMs: Long,
    val aulas: List<DadosAula>,
    val alunas: List<AlunaCopia>,
    val pulseiras: List<PulseiraNuvem>,
    val tipos: List<TipoCopia>,
)

/** Regra que a TV confere sozinha sem internet; a mensagem vai para a tela. */
class RecusaLocal(mensagem: String) : Exception(mensagem)

/**
 * Cópia guardada na TV para trabalhar sem internet (D72). Com internet é só um espelho do banco;
 * sem internet, as mudanças feitas na TV entram aqui e vão para a [FilaOffline].
 * [mudancas] cresce a cada mudança local: quem buscou do banco antes dela não pode sobrescrever.
 */
class CopiaTv(private val armazenamento: ArmazenamentoFila) {
    @Volatile var atual: Copia? = ler()
        private set
    @Volatile var mudancas = 0
        private set

    /**
     * Cópia nova do banco. [encerradas]: aulas que esta TV já finalizou e o banco ainda não sabe.
     * [aoVivo]: a que está na tela fica, mesmo que a gestão a tenha encerrado.
     */
    @Synchronized fun substituir(salaId: String, o: JsonObject, agoraMs: Long, encerradas: Set<String> = emptySet(), aoVivo: String? = null) {
        val c = lerCopia(salaId, agoraMs, o)
        val nova = c.copy(aulas = c.aulas.filter { it.id !in encerradas })
        val naTela = aoVivo?.takeIf { nova.aula(it) == null }?.let { atual?.aula(it) }
        guardar(if (naTela == null) nova else nova.comAula(naTela))
    }

    /** Aula recém-lida do banco. */
    @Synchronized fun guardarAula(d: DadosAula) {
        val c = atual?.takeIf { it.salaId == d.salaId } ?: return
        if (c.aulas.firstOrNull { it.id == d.id } != d) guardar(c.comAula(d))
    }

    @Synchronized fun limpar() { atual = null; mudancas++; armazenamento.gravar("") }

    // -------------------------------------------------------- mudanças sem internet

    @Synchronized fun criarAvulsa(id: String, tipoId: String, duracaoMin: Int, agoraMs: Long): DadosAula {
        val c = atual ?: throw RecusaLocal(SEM_COPIA)
        val tipo = c.tipos.firstOrNull { it.id == tipoId }?.tipo ?: throw RecusaLocal("Tipo de aula não encontrado.")
        if (c.aulas.any { it.status == StatusAula.EM_ANDAMENTO && !it.esquecida(agoraMs) }) throw RecusaLocal("Já tem uma aula em andamento nesta sala.")
        val inicio = agoraMs / 60_000 * 60_000
        val choque = c.aulas.filter { it.status == StatusAula.AGENDADA && it.inicioPrevistoMs < inicio + duracaoMin * 60_000L && it.fimMs > inicio }.minByOrNull { it.inicioPrevistoMs }
        if (choque != null) throw RecusaLocal("Já tem aula marcada às ${HORA.format(Instant.ofEpochMilli(choque.inicioPrevistoMs))} nesta sala.")
        val d = DadosAula(id, c.salaId, StatusAula.AGENDADA, inicio, duracaoMin, null, vagas = c.pulseirasDoStudio().coerceAtLeast(1), tipo, emptyList(), avulsa = true)
        mudar(c.comAula(d))
        return d
    }

    /** Coloca a aluna na aula, ou troca a pulseira dela (mantém a participação). */
    @Synchronized fun vincular(aulaId: String, usuarioId: String, pulseiraId: String, novoId: () -> String): ParticipanteNuvem {
        val c = atual ?: throw RecusaLocal(SEM_COPIA)
        val d = c.aula(aulaId) ?: throw RecusaLocal(SEM_COPIA)
        if (d.status == StatusAula.FINALIZADA) throw RecusaLocal("Esta aula já terminou.")
        val p = c.pulseiras.firstOrNull { it.id == pulseiraId && it.ativa } ?: throw RecusaLocal("Pulseira não encontrada.")
        if (p.donaId != null && p.donaId != usuarioId) throw RecusaLocal("O sensor ${p.numero} é de outra aluna.")
        d.participantes.firstOrNull { it.pulseiraId == p.id && it.usuarioId != usuarioId }
            ?.let { throw RecusaLocal("Pulseira ${p.numero} já está com ${it.nome}.") }
        val ja = d.participantes.firstOrNull { it.usuarioId == usuarioId }
        val novo = if (ja != null) ja.copy(pulseiraId = p.id, pulseiraNumero = p.numero, bleId = p.bleId, modeloPulseira = p.modelo) else {
            val a = c.alunas.firstOrNull { it.id == usuarioId } ?: throw RecusaLocal("Esta aluna ainda não está na TV: ela precisa de internet uma vez.")
            if (!a.liberada) throw RecusaLocal("${a.nome.substringBefore(' ')} ainda não aceitou o termo da pulseira: ela pode treinar sem pulseira.")
            val vagas = if (d.avulsa) c.pulseirasDoStudio() else d.vagas
            if (d.participantes.size >= vagas) throw RecusaLocal("Turma cheia ($vagas vagas).")
            ParticipanteNuvem(novoId(), a.id, a.nome, a.fotoCaminho, a.nascimento, a.sexo, a.pesoKg, a.fcMax, p.id, p.numero, p.bleId, modeloPulseira = p.modelo, fcLimite = a.fcLimite)
        }
        mudar(c.comAula(d.copy(participantes = d.participantes.filter { it.usuarioId != usuarioId } + novo)))
        return novo
    }

    @Synchronized fun desvincular(aulaId: String, usuarioId: String) = mudarAula(aulaId) { d -> d.copy(participantes = d.participantes.filter { it.usuarioId != usuarioId }) }

    @Synchronized fun iniciar(aulaId: String, agoraMs: Long) =
        mudarAula(aulaId) { if (it.status == StatusAula.AGENDADA) it.copy(status = StatusAula.EM_ANDAMENTO, iniciadaEmMs = agoraMs) else it }

    @Synchronized fun finalizar(aulaId: String) = mudarAula(aulaId) { it.copy(status = StatusAula.FINALIZADA) }

    private fun mudarAula(id: String, f: (DadosAula) -> DadosAula) {
        val c = atual ?: return
        mudar(c.comAula(f(c.aula(id) ?: return)))
    }

    private fun mudar(c: Copia) { mudancas++; guardar(c) }
    private fun guardar(c: Copia) { atual = c; armazenamento.gravar(escrever(c).toString()) }

    private fun ler(): Copia? = runCatching {
        val o = ClienteSupabase.JSON_LEITOR.parseToJsonElement(armazenamento.ler()!!).obj
        lerCopia(o.texto("sala")!!, o.numero("ms")!!.toLong(), o)
    }.getOrNull()

    companion object {
        const val SEM_COPIA = "Sem internet, e esta TV ainda não tem os dados guardados. Conecte uma vez para baixar."
        private val HORA = java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("America/Sao_Paulo"))

        /** Mesmo formato da função tv_copia do banco e do arquivo. */
        fun lerCopia(salaId: String, emMs: Long, o: JsonObject) = Copia(
            salaId, emMs,
            aulas = o.lista("aulas").map { RepositorioTv.lerAula(it.obj) },
            alunas = o.lista("alunas").map {
                val a = it.obj
                AlunaCopia(
                    a.texto("id")!!, a.texto("nome") ?: "", a.texto("foto_url"),
                    a.texto("nascimento")?.let { d -> runCatching { LocalDate.parse(d) }.getOrNull() },
                    when (a.texto("sexo")) { "M" -> Sexo.M; "F" -> Sexo.F; else -> null },
                    a.numero("peso_kg"), a.inteiro("fc_max"), a.logico("liberada") != false,
                    a.inteiro("fc_limite"), RepositorioTv.lerHorarios(a.objeto("horarios")),
                )
            },
            pulseiras = o.lista("pulseiras").map { RepositorioTv.lerPulseira(it.obj) },
            tipos = o.lista("tipos").map { TipoCopia(it.obj.texto("id")!!, RepositorioTv.lerTipo(it.obj)) },
        )

        private fun escrever(c: Copia): JsonObject = buildJsonObject {
            put("sala", c.salaId); put("ms", c.emMs)
            put("aulas", buildJsonArray { c.aulas.forEach { add(escreverAula(it)) } })
            put("alunas", buildJsonArray {
                c.alunas.forEach { a ->
                    add(buildJsonObject {
                        put("id", a.id); put("nome", a.nome); put("foto_url", a.fotoCaminho); put("nascimento", a.nascimento?.toString())
                        put("sexo", a.sexo?.name); put("peso_kg", a.pesoKg); put("fc_max", a.fcMax); put("liberada", a.liberada)
                        put("fc_limite", a.fcLimite); put("horarios", buildJsonObject { a.horarios.forEach { (h, n) -> put(h, n) } })
                    })
                }
            })
            put("pulseiras", buildJsonArray {
                c.pulseiras.forEach { p ->
                    add(buildJsonObject {
                        put("id", p.id); put("numero", p.numero); put("modelo", p.modelo); put("ble_id", p.bleId); put("status", if (p.ativa) "ativa" else "manutencao")
                        put("bateria", p.bateria); put("ultimo_sinal", p.ultimoSinalMs?.let(::epochParaIso)); put("dona_id", p.donaId)
                        p.donaNome?.let { put("dona", buildJsonObject { put("nome", it) }) }
                    })
                }
            })
            put("tipos", buildJsonArray { c.tipos.forEach { t -> add(JsonObject(escreverTipo(t.tipo) + ("id" to JsonPrimitive(t.id)))) } })
        }

        private fun escreverTipo(t: TipoAula): JsonObject = buildJsonObject {
            put("nome", t.nome); put("zona_alvo", t.zonaAlvo.numero)
            put("pontos_por_zona", buildJsonObject { Zona.entries.forEach { z -> put(z.numero.toString(), t.pontosPorMinuto[z] ?: 0.0) } })
        }

        /** O contrário de [RepositorioTv.lerAula]; os totais ficam de fora (a TV guarda os dela em totais_aula.json). */
        private fun escreverAula(d: DadosAula): JsonObject = buildJsonObject {
            put("id", d.id); put("sala_id", d.salaId); put("status", d.status.name.lowercase())
            put("inicio_previsto", epochParaIso(d.inicioPrevistoMs)); put("duracao_min", d.duracaoMin)
            put("iniciada_em", d.iniciadaEmMs?.let(::epochParaIso)); put("vagas", d.vagas); put("avulsa", d.avulsa); put("tipo", escreverTipo(d.tipo))
            put("participantes", buildJsonArray {
                d.participantes.forEach { p ->
                    add(buildJsonObject {
                        put("participacao_id", p.participacaoId); put("usuario_id", p.usuarioId); put("nome", p.nome); put("foto_url", p.fotoCaminho)
                        put("nascimento", p.nascimento?.toString()); put("sexo", p.sexo?.name); put("peso_kg", p.pesoKg); put("fc_max", p.fcMax)
                        put("pulseira_id", p.pulseiraId); put("pulseira_numero", p.pulseiraNumero); put("ble_id", p.bleId)
                        put("pulseira_modelo", p.modeloPulseira); put("aulas_mes", p.aulasNoMes); put("recorde_pontos", p.recordePontos)
                        put("fc_limite", p.fcLimite)
                        p.historico?.let { h -> put("historico", buildJsonObject { put("aulas", h.aulas); put("media", h.mediaPontos); put("melhor_mes", h.melhorDoMes); put("semanas", h.semanasSeguidas) }) }
                    })
                }
            })
        }
    }
}

/** Aberta mais de 1 h depois do fim previsto: ninguém finalizou, e ela não segura a sala (D79). */
fun DadosAula.esquecida(agoraMs: Long) = status == StatusAula.EM_ANDAMENTO && agoraMs > fimMs + 60 * 60_000L

private val DadosAula.fimMs get() = inicioPrevistoMs + duracaoMin * 60_000L

fun Copia.aula(id: String): DadosAula? = aulas.firstOrNull { it.id == id }
private fun Copia.comAula(d: DadosAula) = copy(aulas = (aulas.filter { it.id != d.id } + d).sortedBy { it.inicioPrevistoMs })
private fun Copia.pulseirasDoStudio() = pulseiras.count { it.ativa && it.donaId == null }

/** Mesma regra de `aula_da_vez` no banco: a em andamento, ou a próxima, que abre 15 min antes. */
fun Copia.vez(agoraMs: Long): AulaDaVez? {
    aulas.filter { it.status == StatusAula.EM_ANDAMENTO && !it.esquecida(agoraMs) }.minByOrNull { it.iniciadaEmMs ?: it.inicioPrevistoMs }
        ?.let { return AulaDaVez(it.id, EstadoVez.EM_ANDAMENTO, null) }
    val prox = aulas.filter { it.status == StatusAula.AGENDADA && it.fimMs > agoraMs }.minByOrNull { it.inicioPrevistoMs } ?: return null
    val abre = prox.inicioPrevistoMs - 15 * 60_000L
    return AulaDaVez(prox.id, if (agoraMs >= abre) EstadoVez.ABERTA else EstadoVez.FECHADA, abre)
}

/** Sem internet o relógio de uma TV sem bateria pode voltar no tempo ao religar: antes da última cópia, está errado. */
fun Copia.relogioErrado(agoraMs: Long): Boolean = agoraMs < emMs - 5 * 60_000L

/** Aulas de [dia] para a faixa da tela, juntando o que veio do banco ([doBanco]) com o que mudou na TV. */
fun Copia.resumos(dia: LocalDate, fuso: ZoneId, doBanco: List<AulaResumo>): List<AulaResumo> {
    val minhas = aulas.filter { Instant.ofEpochMilli(it.inicioPrevistoMs).atZone(fuso).toLocalDate() == dia }.map { d ->
        val antes = doBanco.firstOrNull { it.id == d.id }
        AulaResumo(d.id, d.inicioPrevistoMs, d.duracaoMin, d.status, d.iniciadaEmMs, antes?.finalizadaEmMs, d.tipo.nome, d.tipo.zonaAlvo, d.vagas, d.participantes.size, d.avulsa)
    }
    val doDia = doBanco.filter { b -> minhas.none { it.id == b.id } && Instant.ofEpochMilli(b.inicioPrevistoMs).atZone(fuso).toLocalDate() == dia }
    return (minhas + doDia).sortedBy { it.inicioPrevistoMs }
}
