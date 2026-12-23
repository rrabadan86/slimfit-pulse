package br.com.slimfit.pulse.nuvem

import br.com.slimfit.pulse.aula.HistoricoAluna
import br.com.slimfit.pulse.aula.QualidadeSinal
import br.com.slimfit.pulse.aula.TotaisAluna
import br.com.slimfit.pulse.dominio.Sexo
import br.com.slimfit.pulse.dominio.TipoAula
import br.com.slimfit.pulse.dominio.Zona
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import kotlin.math.roundToInt

data class PerfilTv(val id: String, val nome: String, val perfil: String, val academiaId: String)
data class Receptor(
    val id: String,
    val nome: String,
    val salaId: String,
    val salaNome: String,
    /** Só mostra a aula da principal da sala (D64). */
    val espelho: Boolean = false,
    /** Último sinal de vida, pelo relógio do servidor. */
    val ultimaSyncMs: Long? = null,
)

enum class EstadoVez { EM_ANDAMENTO, ABERTA, FECHADA }
data class AulaDaVez(val aulaId: String, val estado: EstadoVez, val abreEmMs: Long?)

data class AlunaNuvem(val id: String, val nome: String, val fotoCaminho: String?)

data class PulseiraNuvem(
    val id: String,
    val numero: Int,
    val modelo: String,
    val bleId: String?,
    val ativa: Boolean,
    val bateria: Int?,
    val ultimoSinalMs: Long? = null,
    /** Sensor próprio (D66): só a dona usa. */
    val donaId: String? = null,
    val donaNome: String? = null,
)

data class ParticipanteNuvem(
    val participacaoId: String,
    val usuarioId: String,
    val nome: String,
    val fotoCaminho: String?,
    val nascimento: LocalDate?,
    val sexo: Sexo?,
    val pesoKg: Double?,
    val fcMax: Int?,
    val pulseiraId: String,
    val pulseiraNumero: Int,
    val bleId: String?,
    /** Totais já gravados no banco (aula retomada depois de finalizada, D30). */
    val totais: TotaisAluna? = null,
    /** Verso do card (D38). */
    val modeloPulseira: String? = null,
    val aulasNoMes: Int? = null,
    val recordePontos: Double? = null,
    /** Limite de batimentos anotado pela equipe (D83). */
    val fcLimite: Int? = null,
    val historico: HistoricoAluna? = null,
)

enum class StatusAula { AGENDADA, EM_ANDAMENTO, FINALIZADA }

data class DadosAula(
    val id: String,
    val salaId: String,
    val status: StatusAula,
    val inicioPrevistoMs: Long,
    val duracaoMin: Int,
    val iniciadaEmMs: Long?,
    val vagas: Int,
    val tipo: TipoAula,
    val participantes: List<ParticipanteNuvem>,
    /** Criada na hora pela TV, fora da grade (D39). */
    val avulsa: Boolean = false,
)

/** Leitura de batimento enviada ao banco (tabela leituras_fc). */
data class LeituraNuvem(val participacaoId: String, val tsMs: Long, val bpm: Int)

/** Resultado de uma aluna no fim da aula. */
data class ResultadoAluna(
    val participacaoId: String,
    val pontos: Double,
    val calorias: Double,
    val minPorZona: Map<Zona, Double>,
    val minAlvo: Double,
    val minAtivos: Double,
    val sinal: QualidadeSinal? = null,
    /** Se ela saiu e entrou de novo pelo celular, a participação é outra: o banco acha pela aluna (D75). */
    val usuarioId: String? = null,
)

/** Bateria de uma pulseira ouvida pela TV, para o sinal de vida. */
/** [nome] só nos sensores sem cadastro: é a lista que a aluna vê em "Meu sensor" (D66). */
data class SinalPulseira(val bleId: String, val bateria: Int?, val nome: String? = null, val rssi: Int? = null)

/** Aula do dia para a faixa lateral da TV. */
data class AulaResumo(
    val id: String,
    val inicioPrevistoMs: Long,
    val duracaoMin: Int,
    val status: StatusAula,
    val iniciadaEmMs: Long?,
    val finalizadaEmMs: Long?,
    val tipoNome: String,
    val zonaAlvo: Zona,
    val vagas: Int,
    val alunas: Int,
    val avulsa: Boolean = false,
)

/** Tipo de aula cadastrado, para criar a aula avulsa (D39). */
data class TipoAulaNuvem(val id: String, val nome: String, val zonaAlvo: Zona)

/** Versão do app publicada pela gestão (D29). */
data class VersaoTv(
    val versionCode: Int,
    val versao: String,
    val caminho: String,
    val tamanhoBytes: Long,
    val sha256: String,
    val notas: String?,
)

/** Tudo o que a TV pede ou manda ao Supabase, já em tipos do app. */
class RepositorioTv(private val c: ClienteSupabase) {

    suspend fun meuPerfil(): PerfilTv? {
        val uid = c.sessao?.usuarioAuthId ?: return null
        val r = c.selecionar("usuarios?select=id,nome,perfil,academia_id&auth_user_id=eq.$uid")
        val o = r.firstOrNull()?.obj ?: return null
        return PerfilTv(o.texto("id")!!, o.texto("nome") ?: "", o.texto("perfil") ?: "", o.texto("academia_id")!!)
    }

    suspend fun receptores(): List<Receptor> =
        c.selecionar("receptores?select=id,nome,sala_id,modo,ultima_sync,salas(nome)&order=modo.desc,nome").map {
            val o = it.obj
            Receptor(
                o.texto("id")!!, o.texto("nome") ?: "TV", o.texto("sala_id")!!, o.objeto("salas")?.texto("nome") ?: "",
                espelho = o.texto("modo") == "espelho", ultimaSyncMs = o.instante("ultima_sync"),
            )
        }

    /** Principal: publica a aula para as espelhos da sala (null = nenhuma aula na tela). Devolve se há espelho ligada. */
    suspend fun publicarEspelho(receptorId: String, dados: JsonObject?): Boolean =
        (c.rpc("tv_espelho_publicar", buildJsonObject { put("p_receptor", receptorId); put("p_dados", dados ?: JsonNull) }) as? JsonPrimitive)?.content == "true"

    /** Espelho: o retrato mais recente da aula da sala, ou null sem aula na tela da principal. */
    suspend fun lerEspelho(receptorId: String): RetratoEspelho? {
        val o = c.rpc("tv_espelho_ler", buildJsonObject { put("p_receptor", receptorId) }) as? JsonObject ?: return null
        val quadro = o.objeto("dados")?.let(EspelhoJson::ler) ?: return null
        return RetratoEspelho(quadro, o.numero("idade_ms")?.toLong() ?: 0)
    }

    suspend fun aulaDaVez(salaId: String): AulaDaVez? {
        val r = c.rpc("aula_da_vez", buildJsonObject { put("p_sala", salaId) }).arr
        val o = r.firstOrNull()?.obj ?: return null
        val estado = when (o.texto("estado")) {
            "em_andamento" -> EstadoVez.EM_ANDAMENTO
            "aberta" -> EstadoVez.ABERTA
            else -> EstadoVez.FECHADA
        }
        return AulaDaVez(o.texto("aula_id")!!, estado, o.instante("abre_em"))
    }

    suspend fun aula(aulaId: String): DadosAula = lerAula(c.rpc("tv_aula", buildJsonObject { put("p_aula", aulaId) }).obj)

    /** Aulas da sala num dia (data local, AAAA-MM-DD), em ordem de horário. */
    suspend fun aulasDoDia(salaId: String, data: String): List<AulaResumo> =
        c.selecionar(
            "aulas?select=id,grade_id,inicio_previsto,duracao_min,status,iniciada_em,finalizada_em," +
                "tipos_aula(nome,zona_alvo),grades(vagas),participacoes(count)" +
                "&sala_id=eq.$salaId&data=eq.$data&status=neq.cancelada&order=inicio_previsto",
        ).map { lerResumo(it.obj) }

    suspend fun tiposAula(): List<TipoAulaNuvem> =
        c.selecionar("tipos_aula?select=id,nome,zona_alvo&order=nome").map {
            val o = it.obj
            TipoAulaNuvem(o.texto("id")!!, o.texto("nome") ?: "", Zona.porNumero(o.inteiro("zona_alvo") ?: 4))
        }

    /**
     * Cria a aula avulsa na sala com o [id] escolhido pela TV (repetir não duplica). Sem [inicioMs], começa agora e o
     * banco recusa se cruzar com outra; com ele, a aula já aconteceu sem internet (D72).
     */
    suspend fun criarAulaAvulsa(salaId: String, tipoId: String, duracaoMin: Int, id: String, inicioMs: Long? = null) {
        c.rpc("tv_criar_aula_avulsa", buildJsonObject {
            put("p_sala", salaId); put("p_tipo", tipoId); put("p_duracao_min", duracaoMin)
            put("p_id", id); inicioMs?.let { put("p_inicio", epochParaIso(it)) }
        })
    }

    /** Tudo o que a TV precisa para trabalhar sem internet (D72). */
    suspend fun copia(salaId: String): JsonObject = c.rpc("tv_copia", buildJsonObject { put("p_sala", salaId) }).obj

    /** Vínculo feito sem internet, com o id de participação criado na TV. */
    suspend fun vincularDaTv(participacaoId: String, aulaId: String, usuarioId: String, pulseiraId: String) {
        c.rpc("tv_vincular", buildJsonObject {
            put("p_id", participacaoId); put("p_aula", aulaId); put("p_usuario", usuarioId); put("p_pulseira", pulseiraId)
        })
    }

    /** A versão mais nova publicada, ou null se nenhuma. */
    suspend fun ultimaVersao(): VersaoTv? =
        c.selecionar("versoes_tv?select=version_code,versao,caminho,tamanho_bytes,sha256,notas&order=version_code.desc&limit=1")
            .firstOrNull()?.obj?.let { o ->
                VersaoTv(
                    versionCode = o.inteiro("version_code")!!,
                    versao = o.texto("versao")!!,
                    caminho = o.texto("caminho")!!,
                    tamanhoBytes = o.numero("tamanho_bytes")?.toLong() ?: 0L,
                    sha256 = o.texto("sha256")!!,
                    notas = o.texto("notas"),
                )
            }

    /** URL temporária (15 min) para baixar o APK. */
    suspend fun urlDoApk(caminho: String): String? = c.urlsAssinadas("apps-tv", listOf(caminho), segundos = 900)[caminho]

    suspend fun baixarApk(url: String, destino: java.io.File, progresso: (Long, Long) -> Unit) = c.baixarPara(url, destino, progresso)

    /** Quem pode entrar na aula: alunas e a equipe que treina (D60). */
    suspend fun alunasAtivas(): List<AlunaNuvem> =
        c.selecionar("usuarios?select=id,nome,foto_url&treina=is.true&ativo=eq.true&order=nome").map {
            val o = it.obj
            AlunaNuvem(o.texto("id")!!, o.texto("nome") ?: "", o.texto("foto_url"))
        }

    /** Aluna → aulas dela nas últimas 4 semanas, por hora de início (D86). */
    suspend fun quemCostumaVir(salaId: String): Map<String, Map<String, Int>> =
        c.rpc("tv_quem_costuma_vir", buildJsonObject { put("p_sala", salaId) }).arr.associate { it.obj.texto("usuario_id")!! to lerHorarios(it.obj.objeto("horarios")) }

    suspend fun pulseiras(): List<PulseiraNuvem> =
        c.selecionar("pulseiras?select=id,numero,modelo,ble_id,status,bateria,ultimo_sinal,dona_id,dona:usuarios!pulseiras_dona_id_fkey(nome)&arquivada_em=is.null&or=(dona_id.is.null,ble_id.not.is.null)&order=numero").map { lerPulseira(it.obj) }

    suspend fun vincular(aulaId: String, usuarioId: String, pulseiraId: String) {
        c.rpc("equipe_vincular", buildJsonObject {
            put("p_aula", aulaId); put("p_usuario", usuarioId); put("p_pulseira", pulseiraId)
        })
    }

    suspend fun desvincular(aulaId: String, usuarioId: String) {
        c.rpc("equipe_desvincular", buildJsonObject { put("p_aula", aulaId); put("p_usuario", usuarioId) })
    }

    /** Grava (ou apaga, com null) o ID Bluetooth de uma pulseira. */
    suspend fun gravarBleId(pulseiraId: String, bleId: String?) {
        c.atualizar("pulseiras?id=eq.$pulseiraId", buildJsonObject {
            if (bleId == null) put("ble_id", JsonNull) else put("ble_id", bleId.uppercase())
        })
    }

    /** Cadastra o sensor como próprio da aluna; devolve o número dela (D66). */
    suspend fun darSensor(usuarioId: String, bleId: String, nome: String?): Int? =
        (c.rpc("equipe_dar_sensor", buildJsonObject {
            put("p_usuario", usuarioId); put("p_ble_id", bleId.uppercase()); nome?.let { put("p_nome", it) }
        }) as? JsonPrimitive)?.content?.toIntOrNull()

    suspend fun sinal(receptorId: String, versao: String, pulseiras: List<SinalPulseira>): Int {
        val lista = buildJsonArray {
            pulseiras.forEach { p ->
                add(buildJsonObject { put("ble_id", p.bleId.uppercase()); p.bateria?.let { put("bateria", it) }; p.nome?.let { put("nome", it) }; p.rssi?.let { put("rssi", it) } })
            }
        }
        val r = c.rpc("tv_sinal", buildJsonObject {
            put("p_receptor", receptorId); put("p_versao", versao); put("p_pulseiras", lista)
        })
        return (r as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
    }

    suspend fun iniciar(aulaId: String, quandoMs: Long) {
        c.rpc("tv_iniciar_aula", buildJsonObject { put("p_aula", aulaId); put("p_iniciada_em", epochParaIso(quandoMs)) })
    }

    /** Retomar (zerar = false) ou recomeçar do zero uma aula finalizada, no horário previsto (D30). */
    suspend fun reabrir(aulaId: String, zerar: Boolean) {
        c.rpc("tv_reabrir_aula", buildJsonObject { put("p_aula", aulaId); put("p_zerar", zerar) })
    }

    suspend fun finalizar(aulaId: String, quandoMs: Long, resultados: List<ResultadoAluna>) {
        c.rpc("tv_finalizar_aula", buildJsonObject {
            put("p_aula", aulaId)
            put("p_finalizada_em", epochParaIso(quandoMs))
            put("p_resultados", resultadosJson(resultados))
        })
    }

    suspend fun enviarLeituras(leituras: List<LeituraNuvem>, receptorId: String?) {
        if (leituras.isEmpty()) return
        c.inserir("leituras_fc", leiturasJson(leituras, receptorId), ignorarRepetidas = true)
    }

    suspend fun urlsDasFotos(caminhos: List<String>): Map<String, String> =
        c.urlsAssinadas("fotos", caminhos.distinct())

    companion object {
        fun lerPulseira(o: JsonObject) = PulseiraNuvem(
            id = o.texto("id")!!,
            numero = o.inteiro("numero")!!,
            modelo = o.texto("modelo") ?: "",
            bleId = o.texto("ble_id"),
            ativa = o.texto("status") == "ativa",
            bateria = o.inteiro("bateria"),
            ultimoSinalMs = o.instante("ultimo_sinal"),
            donaId = o.texto("dona_id"),
            donaNome = o.objeto("dona")?.texto("nome"),
        )

        fun lerTipo(tipo: JsonObject): TipoAula {
            val pontos = tipo.objeto("pontos_por_zona")
            return TipoAula(
                nome = tipo.texto("nome") ?: "",
                zonaAlvo = Zona.porNumero(tipo.inteiro("zona_alvo") ?: 4),
                pontosPorMinuto = Zona.entries.associateWith { z -> pontos?.numero(z.numero.toString()) ?: 0.0 },
            )
        }

        fun lerResumo(o: JsonObject): AulaResumo {
            val tipo = o.objeto("tipos_aula")
            return AulaResumo(
                id = o.texto("id")!!,
                inicioPrevistoMs = o.instante("inicio_previsto")!!,
                duracaoMin = o.inteiro("duracao_min") ?: 50,
                status = when (o.texto("status")) {
                    "em_andamento" -> StatusAula.EM_ANDAMENTO
                    "finalizada" -> StatusAula.FINALIZADA
                    else -> StatusAula.AGENDADA
                },
                iniciadaEmMs = o.instante("iniciada_em"),
                finalizadaEmMs = o.instante("finalizada_em"),
                tipoNome = tipo?.texto("nome") ?: "Aula",
                zonaAlvo = Zona.porNumero(tipo?.inteiro("zona_alvo") ?: 4),
                vagas = o.objeto("grades")?.inteiro("vagas") ?: 9,
                alunas = o.lista("participacoes").firstOrNull()?.let { (it as? JsonObject)?.inteiro("count") } ?: 0,
                avulsa = o.containsKey("grade_id") && o.texto("grade_id") == null,
            )
        }

        fun lerAula(o: JsonObject): DadosAula {
            return DadosAula(
                id = o.texto("id")!!,
                salaId = o.texto("sala_id")!!,
                status = when (o.texto("status")) {
                    "em_andamento" -> StatusAula.EM_ANDAMENTO
                    "finalizada" -> StatusAula.FINALIZADA
                    else -> StatusAula.AGENDADA
                },
                inicioPrevistoMs = o.instante("inicio_previsto")!!,
                duracaoMin = o.inteiro("duracao_min") ?: 50,
                iniciadaEmMs = o.instante("iniciada_em"),
                vagas = o.inteiro("vagas") ?: 9,
                tipo = lerTipo(o.objeto("tipo")!!),
                participantes = o.lista("participantes").map {
                    val p = it.obj
                    ParticipanteNuvem(
                        participacaoId = p.texto("participacao_id")!!,
                        usuarioId = p.texto("usuario_id")!!,
                        nome = p.texto("nome") ?: "",
                        fotoCaminho = p.texto("foto_url"),
                        nascimento = p.texto("nascimento")?.let { d -> runCatching { LocalDate.parse(d) }.getOrNull() },
                        sexo = when (p.texto("sexo")) { "M" -> Sexo.M; "F" -> Sexo.F; else -> null },
                        pesoKg = p.numero("peso_kg"),
                        fcMax = p.inteiro("fc_max"),
                        pulseiraId = p.texto("pulseira_id")!!,
                        pulseiraNumero = p.inteiro("pulseira_numero")!!,
                        bleId = p.texto("ble_id"),
                        totais = lerTotais(p),
                        modeloPulseira = p.texto("pulseira_modelo"),
                        aulasNoMes = p.inteiro("aulas_mes"),
                        recordePontos = p.numero("recorde_pontos"),
                        fcLimite = p.inteiro("fc_limite"),
                        historico = lerHistorico(p.objeto("historico")),
                    )
                },
                avulsa = o.logico("avulsa") == true,
            )
        }

        fun lerHistorico(o: JsonObject?): HistoricoAluna? = o?.inteiro("aulas")?.let { HistoricoAluna(it, o.numero("media"), o.numero("melhor_mes"), o.inteiro("semanas") ?: 0) }

        /** {"07:00": 6} */
        fun lerHorarios(o: JsonObject?): Map<String, Int> = o?.keys?.associateWith { o.inteiro(it) ?: 0 } ?: emptyMap()

        /** Totais da participação no banco; null se ainda não há nada contado. */
        fun lerTotais(p: JsonObject): TotaisAluna? {
            val pontos = p.numero("pontos") ?: 0.0
            val calorias = p.numero("calorias") ?: 0.0
            val ativos = p.numero("min_ativos") ?: 0.0
            if (pontos <= 0.0 && calorias <= 0.0 && ativos <= 0.0) return null
            val zonas = p.objeto("min_zona")
            return TotaisAluna(
                calorias = calorias,
                pontos = pontos,
                segundosAlvo = ((p.numero("min_alvo") ?: 0.0) * 60).roundToInt(),
                segundosAtivos = (ativos * 60).roundToInt(),
                segundosPorZona = Zona.entries.associateWith { z -> ((zonas?.numero(z.numero.toString()) ?: 0.0) * 60).roundToInt() },
            )
        }

        fun resultadosJson(resultados: List<ResultadoAluna>): JsonArray = buildJsonArray {
            resultados.forEach { r ->
                add(buildJsonObject {
                    put("participacao_id", r.participacaoId)
                    r.usuarioId?.let { put("usuario_id", it) }
                    put("pontos", arred(r.pontos, 2))
                    put("calorias", arred(r.calorias, 1))
                    put("min_zona", buildJsonObject { Zona.entries.forEach { z -> put(z.numero.toString(), arred(r.minPorZona[z] ?: 0.0, 1)) } })
                    put("min_alvo", arred(r.minAlvo, 1))
                    put("min_ativos", arred(r.minAtivos, 1))
                    r.sinal?.let { put("sinal", sinalJson(it)) }
                })
            }
        }

        fun sinalJson(q: QualidadeSinal): JsonObject = buildJsonObject {
            put("com", q.com); put("sem", q.sem); put("est", q.estimados); put("quedas", q.quedas); put("fim", q.semNoFim)
            q.rssi?.let { put("rssi", it) }
        }

        fun lerSinal(o: JsonObject?): QualidadeSinal? = o?.let {
            QualidadeSinal(it.inteiro("com") ?: 0, it.inteiro("sem") ?: 0, it.inteiro("est") ?: 0, it.inteiro("quedas") ?: 0, it.inteiro("rssi"), it.inteiro("fim") ?: 0)
        }

        fun leiturasJson(leituras: List<LeituraNuvem>, receptorId: String?): JsonArray = buildJsonArray {
            leituras.forEach { l ->
                add(buildJsonObject {
                    put("participacao_id", l.participacaoId)
                    put("ts", epochParaIso(l.tsMs))
                    put("bpm", l.bpm)
                    receptorId?.let { put("receptor_id", it) }
                })
            }
        }

        private fun arred(v: Double, casas: Int): Double {
            val f = Math.pow(10.0, casas.toDouble())
            return Math.round(v * f) / f
        }

    }
}
