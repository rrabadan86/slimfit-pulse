package br.com.slimfit.pulse.receiver

/**
 * Uma pulseira que o receptor está vendo agora, para a tela Pulseiras
 * (SPEC → Configurações) e para o cadastro por detecção na gestão.
 */
data class DispositivoDetectado(
    val sensor: IdSensor,
    val nome: String?,
    val rssiDbm: Int?,
    val bpm: Int?,
    val bateriaPct: Int?,
    val conectado: Boolean,
    /** A pulseira avisou que está sem contato com a pele (bit de contato do 0x2A37). */
    val semContato: Boolean = false,
    /** Última vez (epoch ms) em que chegou anúncio ou batimento desta pulseira. */
    val ultimoSinalMs: Long,
    /** Tentativas seguidas de conectar que falharam, e por quê ([FilaConexoes.motivo]). */
    val falhas: Int = 0,
    val codigoFalha: Int? = null,
    /** Lida pelo anúncio ([AnuncioBatimento]), sem ocupar conexão; conta como [conectado]. */
    val semConexao: Boolean = false,
)

/** Regras puras de descoberta BLE, separadas do Android para poderem ser testadas. */
object DescobertaBle {
    /** Prefixos de nome de pulseiras conhecidas que nem sempre anunciam o UUID 0x180D. */
    private val PREFIXOS = listOf("COOSPO", "HW9", "HW706", "H9", "H6", "H808", "HRM", "POLAR", "WAHOO", "TICKR", "GARMIN HRM", "MAGENE")

    /**
     * Decide se um anúncio parece de monitor cardíaco: anuncia o serviço Heart Rate
     * ou tem um nome conhecido. Na dúvida a conexão GATT confirma (sem 0x180D, a
     * pulseira é ignorada).
     */
    fun pareceMonitorCardiaco(nome: String?, anunciaHeartRate: Boolean): Boolean {
        if (anunciaHeartRate) return true
        val n = nome?.trim()?.uppercase() ?: return false
        return PREFIXOS.any { n.startsWith(it) } || n.contains(" HR") || n.contains("HEART")
    }

    /**
     * Respondeu sem o serviço de batimentos. Com várias pulseiras conectando, a resposta pode chegar pela metade: a que tem número ou
     * anuncia batimentos nunca é descartada, e as outras só depois de repetir (D92).
     */
    fun podeDescartar(temNumero: Boolean, anunciaHeartRate: Boolean, vezes: Int): Boolean = !temNumero && !anunciaHeartRate && vezes >= 3

    /** Barras de sinal (1–3) a partir do RSSI, mesma escala dos cards; sem RSSI conta como bom. */
    fun barrasSinal(rssiDbm: Int?): Int = when {
        rssiDbm == null -> 3
        rssiDbm >= -70 -> 3
        rssiDbm >= -82 -> 2
        else -> 1
    }
}
