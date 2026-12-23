package br.com.slimfit.pulse.receiver

/**
 * Duas formas de procurar pulseiras (D68). A ampla ouve tudo e acha até a pulseira que não anuncia o perfil de batimentos, mas há
 * aparelhos (Chromecast) em que ela não traz nada. A dirigida pede ao Android só monitores cardíacos.
 * Começa na ampla e só reveza enquanto ela não estiver servindo, para não mudar nada onde já funciona.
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
        if (modo == Modo.AMPLA && temMonitor && ouviuNesta) { desde = agoraMs; ouviuNesta = false; return false }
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
) {
    fun texto(aparelho: String): String = listOfNotNull(
        when (vizinhos) { 0 -> "Nenhum Bluetooth por perto"; 1 -> "Ouvindo 1 aparelho Bluetooth"; else -> "Ouvindo $vizinhos aparelhos Bluetooth" },
        if (modo == RodizioBusca.Modo.AMPLA) "busca 1" else "busca 2",
        if (falhas > 0) "falhas ao conectar: $falhas (código $ultimaFalha)" else null,
        aparelho,
    ).joinToString(" · ")

    companion object {
        /** Sem ouvir nada por este tempo, as duas buscas já tiveram a sua vez. */
        const val SURDO_MS = 45_000L
        const val AVISO_SURDO = "Este aparelho não está ouvindo nenhum Bluetooth. Tire-o da tomada por 10 segundos e ligue de novo."
    }
}
