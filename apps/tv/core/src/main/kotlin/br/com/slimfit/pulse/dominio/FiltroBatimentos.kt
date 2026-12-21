package br.com.slimfit.pulse.dominio

import kotlin.math.abs
import kotlin.math.max

/** Parâmetros de limpeza — mesmos de `LIMPEZA_PADRAO` em packages/shared (D4). */
data class ParametrosLimpeza(
    val bpmMin: Int = 30,
    val bpmMax: Int = 230,
    val maxDeltaBpmPorSeg: Double = 25.0,
    val confirmacoes: Int = 3,
    val toleranciaConfirmacao: Int = 10,
    val maxQuedaMs: Long = 10_000,
)

/**
 * Filtro em tempo real de uma pulseira: descarta saltos impossíveis e segura o
 * último valor em quedas de até 10 s, para o card não piscar.
 * Não é thread-safe: use de uma única corrotina.
 */
class FiltroBatimentos(private val p: ParametrosLimpeza = ParametrosLimpeza()) {
    private var ultimoBpm: Int? = null
    private var ultimoTs: Long = 0
    private val candidatas = ArrayList<Pair<Long, Int>>()

    val ultimaLeituraEm: Long? get() = ultimoBpm?.let { ultimoTs }

    /** Registra uma leitura; retorna true se foi aceita. */
    fun aceitar(bpm: Int, ts: Long): Boolean {
        if (bpm < p.bpmMin || bpm > p.bpmMax) return false
        val anterior = ultimoBpm
        if (anterior == null) return aceita(bpm, ts)
        if (ts < ultimoTs) return false
        val dtSeg = max(1.0, (ts - ultimoTs) / 1000.0)
        if (abs(bpm - anterior) <= p.maxDeltaBpmPorSeg * dtSeg) return aceita(bpm, ts)

        candidatas += ts to bpm
        val bpms = candidatas.map { it.second }
        if (bpms.max() - bpms.min() > p.toleranciaConfirmacao) {
            candidatas.clear()
            candidatas += ts to bpm
        } else if (candidatas.size >= p.confirmacoes) {
            return aceita(bpm, ts)
        }
        return false
    }

    /** Valor a exibir no instante `ts`: o último aceito, se tiver no máximo 10 s; senão null (sem sinal). */
    fun valorEm(ts: Long): Int? {
        val bpm = ultimoBpm ?: return null
        return if (ts - ultimoTs <= p.maxQuedaMs) bpm else null
    }

    private fun aceita(bpm: Int, ts: Long): Boolean {
        ultimoBpm = bpm
        ultimoTs = ts
        candidatas.clear()
        return true
    }
}
