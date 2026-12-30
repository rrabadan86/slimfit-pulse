package br.com.slimfit.pulse.receiver

/**
 * Uma conexão por vez (D92). Várias pulseiras ligadas juntas faziam o app abrir todas as conexões no mesmo instante, e o Bluetooth de
 * TV box e Chromecast se perde nisso. Primeiro quem está na aula; entre iguais, quem espera há mais tempo. Quem falha dá a vez.
 */
class FilaConexoes {
    /** Pulseira que está conectando agora. */
    @get:Synchronized
    var atual: String? = null
        private set
    private var desde = 0L

    private class Tentativa(var ultimaMs: Long, var falhas: Int = 0, var codigo: Int? = null)

    private val tentativas = HashMap<String, Tentativa>()

    /** Quem deve conectar agora, ou null se alguém já está conectando ou se todas esperam a próxima vez. */
    @Synchronized
    fun proxima(candidatas: Collection<String>, agoraMs: Long, prioridade: (String) -> Int): String? {
        if (atual != null) return null
        return candidatas.filter { e -> tentativas[e]?.let { agoraMs - it.ultimaMs >= descanso(it.falhas) } ?: true }
            .minWithOrNull(compareByDescending<String> { prioridade(it) }.thenBy { tentativas[it]?.ultimaMs ?: Long.MIN_VALUE })
    }

    @Synchronized
    fun comecou(endereco: String, agoraMs: Long) {
        atual = endereco
        desde = agoraMs
        tentativas.getOrPut(endereco) { Tentativa(agoraMs) }.ultimaMs = agoraMs
    }

    /** Os batimentos estão ligados: passa a vez. */
    @Synchronized
    fun conectou(endereco: String) {
        tentativas[endereco]?.apply { falhas = 0; codigo = null }
        if (atual == endereco) atual = null
    }

    /** true se era a vez dela, isto é, se foi a conexão que falhou, e não uma pulseira conectada que caiu. */
    @Synchronized
    fun falhou(endereco: String, codigo: Int, agoraMs: Long): Boolean {
        if (atual != endereco) return false
        atual = null
        tentativas.getOrPut(endereco) { Tentativa(agoraMs) }.apply { ultimaMs = agoraMs; falhas++; this.codigo = codigo }
        return true
    }

    /** Quem está conectando há tempo demais: o Android às vezes nunca responde. */
    @Synchronized
    fun vencida(agoraMs: Long): String? = atual?.takeIf { agoraMs - desde > PRAZO_MS }

    @Synchronized
    fun falhas(endereco: String): Int = tentativas[endereco]?.falhas ?: 0

    @Synchronized
    fun codigo(endereco: String): Int? = tentativas[endereco]?.codigo

    companion object {
        const val PRAZO_MS = 15_000L
        const val SEM_RESPOSTA = -1
        /** Conectou, mas a lista de serviços veio sem o batimento. */
        const val INCOMPLETA = -2

        /** 3, 6 e 12 s: dá lugar às outras sem deixar a aluna esperando. */
        fun descanso(falhas: Int): Long = 3_000L shl (falhas - 1).coerceIn(0, 2)

        fun motivo(codigo: Int?): String = when (codigo) {
            null -> ""
            SEM_RESPOSTA -> "sem resposta"
            INCOMPLETA -> "resposta incompleta"
            else -> "código $codigo"
        }
    }
}
