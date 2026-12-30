package br.com.slimfit.pulse.receiver

/**
 * Duas formas de procurar pulseiras (D68). A ampla ouve tudo e acha até a pulseira que não anuncia o perfil de batimentos, mas há
 * aparelhos (Chromecast) em que ela não traz nada. A dirigida pede ao Android só monitores cardíacos.
 * Começa na ampla e só reveza enquanto ela não trouxer nada: se ela ouve outros aparelhos, o rádio está bom e trocar só faria perder
 * anúncio de pulseira com sinal fraco (D71).
 */
class RodizioBusca {
    enum class Modo { AMPLA, DIRIGIDA }

    var modo = Modo.AMPLA
        private set
    private var desde: Long? = null
    private var ouviuNesta = false
    private var amplaOuve = false

    /** Chegou um anúncio qualquer, de pulseira ou não. */
    fun ouviu() {
        ouviuNesta = true
        if (modo == Modo.AMPLA) amplaOuve = true
    }

    /** Devolve true quando [modo] mudou e a busca precisa recomeçar. [temMonitor]: há pulseira à vista ou conectada. */
    fun passo(agoraMs: Long, temMonitor: Boolean): Boolean {
        val inicio = desde ?: agoraMs.also { desde = it }
        if (modo == Modo.AMPLA && ouviuNesta) { desde = agoraMs; ouviuNesta = false; return false }
        // Só a dirigida serve aqui: fica nela, conferindo a ampla de vez em quando.
        val prazo = if (modo == Modo.DIRIGIDA && temMonitor && !amplaOuve) FICAR_MS else TROCA_MS
        if (agoraMs - inicio < prazo) return false
        modo = if (modo == Modo.AMPLA) Modo.DIRIGIDA else Modo.AMPLA
        desde = agoraMs
        ouviuNesta = false
        return true
    }

    companion object {
        const val TROCA_MS = 20_000L
        const val FICAR_MS = 5 * 60_000L
    }
}

/** O que o rádio está ouvindo, para saber de longe se o problema é o aparelho ou a pulseira (D68). */
data class DiagnosticoBle(
    /** Aparelhos Bluetooth diferentes ouvidos no último minuto, de qualquer tipo. */
    val vizinhos: Int,
    val modo: RodizioBusca.Modo,
    /** Já procurou das duas formas e não chegou nada. */
    val surdo: Boolean,
    /** Conexões com pulseira que falharam desde que a busca começou, e o último código do Android. */
    val falhas: Int = 0,
    val ultimaFalha: Int? = null,
    /** Sinal da pulseira que chega mais forte agora, em dBm. */
    val melhorSinal: Int? = null,
    /** Ver [SinalFraco]. */
    val fraco: Boolean = false,
    /** Pulseiras lidas agora pelo anúncio, sem conexão. */
    val semConexao: Int = 0,
) {
    fun texto(aparelho: String): String = listOfNotNull(
        when (vizinhos) { 0 -> "Nenhum Bluetooth por perto"; 1 -> "Ouvindo 1 aparelho Bluetooth"; else -> "Ouvindo $vizinhos aparelhos Bluetooth" },
        melhorSinal?.let { "melhor pulseira $it dBm" },
        if (modo == RodizioBusca.Modo.AMPLA) "busca 1" else "busca 2",
        if (semConexao > 0) "$semConexao ${if (semConexao == 1) "lida" else "lidas"} sem conectar" else null,
        if (falhas > 0) "falhas ao conectar: $falhas (${FilaConexoes.motivo(ultimaFalha)})" else null,
        aparelho,
    ).joinToString(" · ")

    companion object {
        /** Sem ouvir nada por este tempo, as duas buscas já tiveram a sua vez. */
        const val SURDO_MS = 45_000L
        const val AVISO_SURDO = "Este aparelho não está ouvindo nenhum Bluetooth. Tire-o da tomada por 10 segundos e ligue de novo."
        const val AVISO_FRACO = "As pulseiras chegam com sinal fraco. Tire o aparelho de trás da TV (cabo extensor HDMI) e afaste-o do roteador."
    }
}

/** O problema é o lugar do aparelho quando até a pulseira que chega melhor chega fraca (D71). */
class SinalFraco {
    private var desde: Long? = null
    private var avisarAte = 0L

    /** [melhor]: sinal mais forte entre as pulseiras ouvidas agora, null se nenhuma. */
    fun passo(agoraMs: Long, melhor: Int?): Boolean {
        when {
            // Com sinal fraco ela some e volta: o aviso não pisca junto.
            melhor == null -> desde = null
            DescobertaBle.barrasSinal(melhor) > 1 -> { desde = null; avisarAte = 0 }
            else -> if (agoraMs - (desde ?: agoraMs.also { desde = it }) >= FIRME_MS) avisarAte = agoraMs + LEMBRAR_MS
        }
        return agoraMs < avisarAte
    }

    companion object {
        const val FIRME_MS = 8_000L
        const val LEMBRAR_MS = 60_000L
    }
}
