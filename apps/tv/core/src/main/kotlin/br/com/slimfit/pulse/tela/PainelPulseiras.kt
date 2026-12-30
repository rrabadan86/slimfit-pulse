package br.com.slimfit.pulse.tela

import br.com.slimfit.pulse.nuvem.PulseiraNuvem
import br.com.slimfit.pulse.receiver.DispositivoDetectado
import br.com.slimfit.pulse.receiver.FilaConexoes
import br.com.slimfit.pulse.receiver.IdSensor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Quem está com a pulseira na aula da vez. */
data class UsoPulseira(val nome: String, val fcMax: Int?)

/** Um cartão da tela Pulseiras (D63): um número cadastrado ou um sensor ainda sem número. */
data class CartaoPulseira(
    /** null = pulseira nova: o sensor está perto da TV, mas ninguém disse qual é o número. */
    val numero: Int?,
    val sensor: IdSensor.Ble?,
    val situacao: Situacao,
    val bpm: Int? = null,
    val rssiDbm: Int? = null,
    val bateria: Int? = null,
    val uso: UsoPulseira? = null,
    /** Nome que o sensor anuncia, ex.: "HW9". */
    val nomeSensor: String? = null,
    val ultimoSinalMs: Long? = null,
    /** Sensor próprio (D66): nome da dona. */
    val dona: String? = null,
    /** Ligada e ouvida, mas a conexão falhou: "2 tentativas, código 133". */
    val falha: String? = null,
    val semConexao: Boolean = false,
) {
    enum class Situacao { LIGADA, SEM_CONTATO, CONECTANDO, DESLIGADA, SEM_SENSOR, MANUTENCAO }

    val chave: String get() = numero?.let { "n:$it" } ?: sensor!!.chave
    val nova: Boolean get() = numero == null
    val ligada: Boolean get() = situacao == Situacao.LIGADA || situacao == Situacao.SEM_CONTATO
}

object PainelPulseiras {
    /** Sem batimento nem anúncio há mais tempo que isto, a pulseira conta como desligada. */
    const val VALIDADE_MS = 10_000L

    /** Números em ordem e, no fim, as pulseiras novas (a mais perto da TV primeiro). */
    fun montar(
        cadastradas: List<PulseiraNuvem>,
        detectados: List<DispositivoDetectado>,
        usos: Map<Int, UsoPulseira>,
        agoraMs: Long,
    ): List<CartaoPulseira> {
        val porMac = detectados.filter { agoraMs - it.ultimoSinalMs < VALIDADE_MS }
            .mapNotNull { d -> (d.sensor as? IdSensor.Ble)?.let { it.endereco.uppercase() to d } }.toMap()
        val comNumero = cadastradas.sortedBy { it.numero }.map { p ->
            val mac = p.bleId?.uppercase()
            val d = mac?.let { porMac[it] }
            CartaoPulseira(
                numero = p.numero,
                sensor = mac?.let { IdSensor.Ble(it) },
                situacao = when {
                    d != null -> situacaoDe(d)
                    !p.ativa -> CartaoPulseira.Situacao.MANUTENCAO
                    mac == null -> CartaoPulseira.Situacao.SEM_SENSOR
                    else -> CartaoPulseira.Situacao.DESLIGADA
                },
                bpm = d?.let(::bpmDe), rssiDbm = d?.rssiDbm, bateria = d?.bateriaPct ?: p.bateria,
                uso = usos[p.numero], nomeSensor = d?.nome, ultimoSinalMs = d?.ultimoSinalMs ?: p.ultimoSinalMs,
                dona = p.donaId?.let { p.donaNome?.substringBefore(' ') ?: "aluna" },
                falha = d?.let(::falhaDe), semConexao = d?.semConexao == true,
            )
        }
        val conhecidos = cadastradas.mapNotNull { it.bleId?.uppercase() }.toSet()
        val novas = porMac.filterKeys { it !in conhecidos }
            .map { (mac, d) ->
                CartaoPulseira(null, IdSensor.Ble(mac), situacaoDe(d), bpmDe(d), d.rssiDbm, d.bateriaPct, null, d.nome, d.ultimoSinalMs, falha = falhaDe(d), semConexao = d.semConexao)
            }
            .sortedWith(compareByDescending<CartaoPulseira> { it.rssiDbm ?: Int.MIN_VALUE }.thenBy { it.chave })
        return comNumero + novas
    }

    private fun situacaoDe(d: DispositivoDetectado) = when {
        !d.conectado -> CartaoPulseira.Situacao.CONECTANDO
        d.semContato -> CartaoPulseira.Situacao.SEM_CONTATO
        else -> CartaoPulseira.Situacao.LIGADA
    }

    private fun falhaDe(d: DispositivoDetectado): String? =
        if (d.conectado || d.falhas == 0) null
        else "${d.falhas} ${if (d.falhas == 1) "tentativa" else "tentativas"}, ${FilaConexoes.motivo(d.codigoFalha)}"

    private fun bpmDe(d: DispositivoDetectado) = d.bpm?.takeIf { it > 0 && d.conectado && !d.semContato }

    private val HORA = DateTimeFormatter.ofPattern("HH:mm")
    private val DIA = DateTimeFormatter.ofPattern("dd/MM")

    /** "vista hoje 17:34", "vista ontem 19:20", "vista 20/12"; "sem sinal ainda" se nunca apareceu. */
    fun vista(ultimoMs: Long?, agoraMs: Long, fuso: ZoneId): String {
        if (ultimoMs == null) return "sem sinal ainda"
        val quando = Instant.ofEpochMilli(ultimoMs).atZone(fuso)
        val hoje = Instant.ofEpochMilli(agoraMs).atZone(fuso).toLocalDate()
        return when (quando.toLocalDate()) {
            hoje -> "vista hoje ${HORA.format(quando)}"
            hoje.minusDays(1) -> "vista ontem ${HORA.format(quando)}"
            else -> "vista ${DIA.format(quando)}"
        }
    }
}
