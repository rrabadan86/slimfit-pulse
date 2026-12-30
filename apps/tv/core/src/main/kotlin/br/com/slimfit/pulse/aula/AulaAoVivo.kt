package br.com.slimfit.pulse.aula

import br.com.slimfit.pulse.tela.LayoutTv
import br.com.slimfit.pulse.dominio.FiltroBatimentos
import br.com.slimfit.pulse.dominio.Fisiologia
import br.com.slimfit.pulse.dominio.ParametrosLimpeza
import br.com.slimfit.pulse.dominio.PerfilFisiologico
import br.com.slimfit.pulse.dominio.TipoAula
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.receiver.DescobertaBle
import br.com.slimfit.pulse.receiver.IdSensor
import br.com.slimfit.pulse.receiver.LeituraPulseira

data class Participante(
    val numeroPulseira: Int,
    val sensor: IdSensor,
    val nome: String,
    val perfil: PerfilFisiologico,
    val fotoUrl: String? = null,
    val ficha: FichaAluna = FichaAluna(),
)

/** Dados do cadastro para o verso do card (D38). Peso e altura ficam fora da TV, de propósito. */
data class FichaAluna(
    /** Idade real (null = sem data de nascimento no cadastro). */
    val idade: Int? = null,
    val modeloPulseira: String? = null,
    val aulasNoMes: Int? = null,
    /** Maior pontuação dela numa aula anterior. */
    val recordePontos: Double? = null,
    /** Batimentos que ela não deve passar, anotados pela equipe (D83). */
    val limiteBpm: Int? = null,
    val historico: HistoricoAluna? = null,
)

/** Verso do card (D38): lado da aluna e lado da pulseira. */
data class FichaCard(
    val idade: Int? = null,
    val fcMax: Int = 0,
    val aulasNoMes: Int? = null,
    val recordePontos: Double? = null,
    /** Posição ao vivo por pontos (desempate por calorias); null antes de pontuar. */
    val posicao: Int? = null,
    val picoBpm: Int? = null,
    val mediaBpm: Int? = null,
    val modelo: String? = null,
    /** Endereço Bluetooth (MAC) ou "ANT+ nº"; null no simulador. */
    val endereco: String? = null,
    val serie: String? = null,
    val firmware: String? = null,
    val rssiDbm: Int? = null,
    /** Segundos desde a última leitura recebida; null se nunca chegou. */
    val segundosSemLeitura: Int? = null,
    /** Vezes que o sinal caiu durante a aula. */
    val quedas: Int = 0,
    /** Segundos completados por estimativa em quedas curtas (D73). */
    val segundosEstimados: Int = 0,
)

/**
 * Como a pulseira se comportou na aula (D73), em segundos. Conta do primeiro sinal em diante,
 * para quem chegou atrasada não parecer pulseira ruim.
 */
data class QualidadeSinal(
    val com: Int = 0,
    /** Sem sinal, em buracos que depois voltaram. */
    val sem: Int = 0,
    /** Parte de [sem] completada por estimativa (buraco de até 1 min). */
    val estimados: Int = 0,
    val quedas: Int = 0,
    /** Média de dBm nos segundos com sinal. */
    val rssi: Int? = null,
    /** Segundos sem sinal até o fim da aula: tirou a pulseira antes, ou ela parou. */
    val semNoFim: Int = 0,
)

enum class FaseAula { AGUARDANDO, AO_VIVO, FINALIZADA }
enum class Tendencia { SUBINDO, DESCENDO, ESTAVEL }

/** Tudo o que um card da TV mostra. */
data class EstadoCard(
    val numeroPulseira: Int,
    val nome: String,
    val fotoUrl: String?,
    /** null = sem sinal há mais de 10 s. */
    val bpm: Int?,
    val pctFcMax: Double?,
    val zona: Zona?,
    val naZonaAlvo: Boolean,
    val tendencia: Tendencia,
    val calorias: Double,
    val pontos: Double,
    val segundosAlvo: Int,
    val segundosAtivos: Int,
    val segundosPorZona: Map<Zona, Int>,
    /** % da FC máx a cada [PASSO_HISTORICO_MS] nos últimos 5 min (null = sem sinal), para o mini gráfico. */
    val historicoPct: List<Double?>,
    val bateriaPct: Int?,
    /** 0 = sem sinal, 1 = fraco, 2 = médio, 3 = bom. */
    val sinal: Int,
    /** Acima de 95% da FC máx por mais de 2 min: card marcado para a professora. */
    val alerta: Boolean,
    val ficha: FichaCard = FichaCard(),
    /** "Ana", ou "Ana P." quando há outra Ana na turma (D44). */
    val primeiroNome: String = nome.trim().substringBefore(' '),
    val qualidade: QualidadeSinal = QualidadeSinal(),
    /** "Suba 3%", "No alvo 2:16", "Baixe para 130"; vazia sem sinal. */
    val frase: String = "",
    /** Passou do limite dela (D83). */
    val acimaDoLimite: Boolean = false,
    /** Quase no limite dela, ou acima dele há pouco tempo (D90). */
    val pertoDoLimite: Boolean = false,
    /** A pulseira dela não tem sensor vinculado: chegar perto da TV não resolve (D91). */
    val semSensor: Boolean = false,
    /** Só no fim da aula (D85). */
    val conquista: String? = null,
) {
    val iniciais: String get() = nome.trim().split(Regex("\\s+")).take(2).joinToString("") { it.take(1).uppercase() }
    val minutosAlvo: Int get() = segundosAlvo / 60
    val bateriaBaixa: Boolean get() = (bateriaPct ?: 100) <= 20
    /** O card acende no alvo, acima dele ou com aviso. Quem tem limite só acende acima do alvo se passar do limite dela. */
    fun aceso(alvo: Zona): Boolean = naZonaAlvo || acimaDoLimite || alerta || (zona != null && zona > alvo && !pertoDoLimite && frase != Desafio.NO_SEU_RITMO)
}

/** Mini gráfico: um ponto a cada 5 s, janela de 5 min. */
const val PASSO_HISTORICO_MS = 5_000L
const val PONTOS_HISTORICO = 60

/** Maior tempo sem leitura que a TV completa por estimativa (D73). */
const val MAX_BURACO_SEG = 60

data class EstadoAula(
    val fase: FaseAula,
    val tipo: TipoAula,
    /** Tempo desde o início (cronômetro crescente). */
    val decorridoMs: Long,
    val cards: List<EstadoCard>,
    /** Pulseiras cadastradas ligadas perto da TV sem aluna vinculada. */
    val pulseirasSemAluna: List<Int>,
    /** Passou 10 min do horário previsto: a TV pergunta "Finalizar aula?". */
    val perguntarFinalizar: Boolean,
    /** Soma dos pontos que a turma busca hoje (D84); null = ninguém tem histórico. */
    val metaTurma: Int? = null,
    /** Últimos 5 min: quanto falta. */
    val restanteMs: Long? = null,
    /** Quando a turma toda ficou junta no alvo, no tempo da aula. */
    val todasEmMs: Long? = null,
) {
    val pontosTurma: Int get() = cards.sumOf { it.pontos }.toInt()
    /** O aviso de limite nunca é coberto. */
    val todasNoAlvo: Boolean get() = fase == FaseAula.AO_VIVO && todasEmMs != null && decorridoMs - todasEmMs in 0 until Desafio.MOSTRA_TODAS_MS && cards.none { it.acimaDoLimite }
}

/** Totais de uma aluna, para guardar no aparelho e retomar se a TV reiniciar. */
data class TotaisAluna(
    val calorias: Double,
    val pontos: Double,
    val segundosAlvo: Int,
    val segundosAtivos: Int,
    val segundosPorZona: Map<Zona, Int>,
    val historicoPct: List<Double?> = emptyList(),
    val qualidade: QualidadeSinal = QualidadeSinal(),
)

fun EstadoCard.totais() = TotaisAluna(calorias, pontos, segundosAlvo, segundosAtivos, segundosPorZona, historicoPct, qualidade)

/**
 * Motor da aula ao vivo. Recebe leituras de qualquer receptor, limpa os dados,
 * acumula pontos/calorias/minutos segundo a segundo enquanto a aula está ao vivo
 * e monta o estado da tela. Queda de até [MAX_BURACO_SEG] é completada quando o sinal volta (D73);
 * acima disso não conta nada (D4/D5).
 * Não é thread-safe: chame de uma única corrotina.
 */
class AulaAoVivo(
    val tipo: TipoAula,
    participantes: List<Participante>,
    /** Cadastro de pulseiras: sensor → número, para detectar pulseira ligada sem aluna. */
    private val numeroPorSensor: Map<IdSensor, Int> = emptyMap(),
    private val duracaoPrevistaMin: Int = 50,
    private val limpeza: ParametrosLimpeza = ParametrosLimpeza(),
) {
    private val participantes = participantes.sortedBy { it.numeroPulseira }.toMutableList()

    private inner class Acumulado(var p: Participante) {
        val filtro = FiltroBatimentos(limpeza)
        var calorias = 0.0
        var pontos = 0.0
        var segundosAlvo = 0
        var segundosAtivos = 0
        val segundosPorZona = Zona.entries.associateWith { 0 }.toMutableMap()
        val ultimos = ArrayDeque<Int?>() // FC por segundo, últimos 20 s
        val historico = ArrayDeque<Double?>()
        var segundosAcima95 = 0
        var bateria: Int? = null
        var rssi: Int? = null
        var serie: String? = null
        var firmware: String? = null
        var ultimaLeituraMs: Long? = null
        var pico: Int? = null
        var somaBpm = 0L
        var segundosComBpm = 0
        var tinhaSinal = false
        var sinal = MedidorSinal()
        /** Último bpm contado, para completar o buraco quando o sinal voltar. */
        var bpmAntes: Int? = null
        /** Segundos seguidos sem sinal, depois do primeiro sinal. */
        var buraco = 0
        /** Segundos seguidos no alvo; uma saída curta não zera. */
        var seguidos = 0
        var fora = 0
        var acima = 0
        var deVolta = 0
        var acimaDoLimite = false
        var perto = false
    }

    private class MedidorSinal {
        var com = 0
        var sem = 0
        var estimados = 0
        var quedas = 0
        var somaRssi = 0L
        var nRssi = 0

        fun ler(buraco: Int) = QualidadeSinal(com, sem, estimados, quedas, if (nRssi > 0) Math.round(somaRssi.toDouble() / nRssi).toInt() else null, buraco)
        fun somar(q: QualidadeSinal) {
            com += q.com; sem += q.sem; estimados += q.estimados; quedas += q.quedas
            q.rssi?.let { somaRssi += it.toLong() * q.com; nRssi += q.com }
        }
    }

    private val porSensor = this.participantes.associate { it.sensor to Acumulado(it) }.toMutableMap()
    private val avulsas = HashMap<Int, Long>() // número → última leitura
    private var fase = FaseAula.AGUARDANDO
    private var iniciadaEm: Long? = null
    private var finalizadaEm: Long? = null
    private var ultimoSegundo: Long? = null
    private var juntas = 0
    private var todasEm: Long? = null

    fun registrar(l: LeituraPulseira) {
        // Fecha os segundos anteriores com o estado de antes desta leitura, para que a
        // série por segundo não dependa da frequência com que a tela pede o estado.
        atualizar(l.timestampMs - 1)
        val a = porSensor[l.sensor]
        if (a == null) {
            numeroPorSensor[l.sensor]?.let { avulsas[it] = l.timestampMs }
            return
        }
        a.filtro.aceitar(l.bpm, l.timestampMs)
        l.bateriaPct?.let { a.bateria = it }
        l.rssiDbm?.let { a.rssi = it }
        l.serie?.let { a.serie = it }
        l.firmware?.let { a.firmware = it }
        a.ultimaLeituraMs = l.timestampMs
    }

    /** Aluna que entrou depois (atrasada ou adicionada pela professora). Mesmo sensor substitui. */
    fun adicionar(p: Participante) {
        remover(p.numeroPulseira)
        porSensor.remove(p.sensor)?.let { antigo -> participantes.remove(antigo.p) }
        participantes.add(p)
        participantes.sortBy { it.numeroPulseira }
        porSensor[p.sensor] = Acumulado(p)
    }

    /**
     * A aluna troca de pulseira no meio da aula (D38): os totais dela continuam;
     * só o que é da pulseira (bateria, sinal, série, quedas) recomeça.
     */
    fun trocarPulseira(numeroAntigo: Int, novo: Participante) = trocarPulseiras(listOf(numeroAntigo to novo))

    /** Várias de uma vez (número antigo → como fica): duas alunas podem ter trocado de pulseira entre si. */
    fun trocarPulseiras(trocas: List<Pair<Int, Participante>>) {
        val tiradas = trocas.map { (numero, novo) ->
            val antigo = participantes.firstOrNull { it.numeroPulseira == numero }
            antigo?.let(participantes::remove)
            novo to antigo?.let { porSensor.remove(it.sensor) }
        }
        tiradas.forEach { (novo, acc) -> if (acc == null) adicionar(novo) else recolocar(novo, acc) }
    }

    private fun recolocar(novo: Participante, acc: Acumulado) {
        remover(novo.numeroPulseira)
        porSensor.remove(novo.sensor)?.let { participantes.remove(it.p) }
        acc.p = novo
        acc.bateria = null; acc.rssi = null; acc.serie = null; acc.firmware = null
        acc.ultimaLeituraMs = null; acc.tinhaSinal = false
        acc.sinal = MedidorSinal(); acc.bpmAntes = null; acc.buraco = 0
        acc.ultimos.clear()
        acc.acimaDoLimite = false; acc.perto = false; acc.acima = 0; acc.deVolta = 0; acc.seguidos = 0; acc.fora = 0
        participantes.add(novo)
        participantes.sortBy { it.numeroPulseira }
        porSensor[novo.sensor] = acc
    }

    /** Tira a aluna da pulseira [numeroPulseira] da tela. */
    fun remover(numeroPulseira: Int) {
        val p = participantes.firstOrNull { it.numeroPulseira == numeroPulseira } ?: return
        participantes.remove(p)
        porSensor.remove(p.sensor)
    }

    /** A equipe mudou o limite no meio da aula. */
    fun mudarLimite(numeroPulseira: Int, bpm: Int?) {
        val i = participantes.indexOfFirst { it.numeroPulseira == numeroPulseira }
        val a = participantes.getOrNull(i)?.let { porSensor[it.sensor] } ?: return
        if (a.p.ficha.limiteBpm == bpm) return
        a.p = a.p.copy(ficha = a.p.ficha.copy(limiteBpm = bpm))
        participantes[i] = a.p
        a.acimaDoLimite = false; a.perto = false; a.acima = 0; a.deVolta = 0
    }

    val numeros: List<Int> get() = participantes.map { it.numeroPulseira }

    /** Retoma os totais guardados (TV reiniciou no meio da aula). Só soma ao que já contou. */
    fun restaurar(numeroPulseira: Int, t: TotaisAluna) {
        val p = participantes.firstOrNull { it.numeroPulseira == numeroPulseira } ?: return
        val a = porSensor[p.sensor] ?: return
        a.calorias += t.calorias
        a.pontos += t.pontos
        a.segundosAlvo += t.segundosAlvo
        a.segundosAtivos += t.segundosAtivos
        t.segundosPorZona.forEach { (z, seg) -> a.segundosPorZona[z] = a.segundosPorZona.getValue(z) + seg }
        a.sinal.somar(t.qualidade)
        if (a.historico.isEmpty()) t.historicoPct.takeLast(PONTOS_HISTORICO).forEach { a.historico.addLast(it) }
    }

    fun iniciar(agoraMs: Long) {
        check(fase == FaseAula.AGUARDANDO) { "aula já iniciada" }
        atualizar(agoraMs)
        fase = FaseAula.AO_VIVO
        iniciadaEm = agoraMs
    }

    fun finalizar(agoraMs: Long) {
        check(fase == FaseAula.AO_VIVO) { "aula não está ao vivo" }
        atualizar(agoraMs)
        fase = FaseAula.FINALIZADA
        finalizadaEm = agoraMs
    }

    /** Avança os acumuladores até `agoraMs` (resolução de 1 s) e devolve o estado da tela. */
    fun estado(agoraMs: Long): EstadoAula {
        atualizar(agoraMs)
        val decorrido = when (fase) {
            FaseAula.AGUARDANDO -> 0L
            FaseAula.AO_VIVO -> agoraMs - iniciadaEm!!
            FaseAula.FINALIZADA -> finalizadaEm!! - iniciadaEm!!
        }
        val restante = duracaoPrevistaMin * 60_000L - decorrido
        val retaFinal = fase == FaseAula.AO_VIVO && restante in 1..Desafio.RETA_FINAL_MS
        avulsas.entries.removeAll { agoraMs - it.value > limpeza.maxQuedaMs }
        return EstadoAula(
            fase = fase,
            tipo = tipo,
            decorridoMs = decorrido,
            cards = comPosicao(comNomeCurto(participantes.map { card(porSensor.getValue(it.sensor), agoraMs, retaFinal) })),
            pulseirasSemAluna = avulsas.keys.sorted(),
            perguntarFinalizar = fase == FaseAula.AO_VIVO && decorrido > (duracaoPrevistaMin + 10) * 60_000L,
            metaTurma = Desafio.metaDaTurma(
                porSensor.values.filter { decorrido < Desafio.PRAZO_CHEGAR_MS || it.sinal.com > 0 || it.pontos > 0 }.map { it.p.ficha.historico?.mediaPontos },
            ),
            restanteMs = restante.takeIf { retaFinal },
            todasEmMs = todasEm,
        )
    }

    private fun atualizar(agoraMs: Long) {
        val alvo = Math.floorDiv(agoraMs, 1000L)
        if (ultimoSegundo != null && alvo <= ultimoSegundo!!) return
        var s = ultimoSegundo ?: (alvo - 1)
        while (s < alvo) {
            s++
            amostrar(s * 1000)
        }
        ultimoSegundo = alvo
    }

    private fun amostrar(t: Long) {
        val aoVivo = fase == FaseAula.AO_VIVO
        for (a in porSensor.values) {
            val bpm = a.filtro.valorEm(t)
            a.ultimos.addLast(bpm)
            if (a.ultimos.size > 20) a.ultimos.removeFirst()
            if (t % PASSO_HISTORICO_MS == 0L) {
                a.historico.addLast(bpm?.let { Fisiologia.percentual(it, a.p.perfil.fcMax) })
                if (a.historico.size > PONTOS_HISTORICO) a.historico.removeFirst()
            }
            conferirLimite(a, bpm)
            if (bpm == null) {
                if (aoVivo && a.tinhaSinal) a.sinal.quedas++
                if (aoVivo && a.bpmAntes != null) a.buraco++
                a.tinhaSinal = false
                a.segundosAcima95 = 0
                continue
            }
            a.tinhaSinal = true
            val pct = Fisiologia.percentual(bpm, a.p.perfil.fcMax)
            a.segundosAcima95 = if (pct > 95.0) a.segundosAcima95 + 1 else 0
            if (!aoVivo) continue
            a.pico = maxOf(a.pico ?: 0, bpm)
            a.somaBpm += bpm
            a.segundosComBpm++
            a.sinal.com++
            a.rssi?.let { a.sinal.somaRssi += it; a.sinal.nRssi++ }
            fecharBuraco(a, bpm)
            contar(a, bpm)
            if (Zona.porPercentual(pct) == tipo.zonaAlvo) { a.seguidos++; a.fora = 0 } else if (++a.fora > 5) a.seguidos = 0
        }
        if (aoVivo) conferirTodas(t)
    }

    private fun conferirLimite(a: Acumulado, bpm: Int?) {
        val limite = a.p.ficha.limiteBpm ?: return
        if (bpm != null && bpm > limite) { a.acima++; a.deVolta = 0 } else { a.deVolta++; a.acima = 0 }
        if (a.acima >= Desafio.SEG_ACIMA) a.acimaDoLimite = true
        else if (a.deVolta >= Desafio.SEG_DE_VOLTA) a.acimaDoLimite = false
        a.perto = bpm != null && bpm >= limite - if (a.perto) Desafio.BPM_LONGE else Desafio.BPM_PERTO
    }

    /** Quem tem limite não entra na conta: a turma não depende dela, nem a TV a empurra para a zona. */
    private fun conferirTodas(t: Long) {
        val inicio = iniciadaEm ?: return
        val contam = porSensor.values.filter { it.p.ficha.limiteBpm == null && (it.tinhaSinal || it.bpmAntes != null && it.buraco <= MAX_BURACO_SEG) }
        juntas = if (contam.size >= 2 && contam.all { it.tinhaSinal && it.fora == 0 && it.seguidos > 0 }) juntas + 1 else 0
        val agora = t - inicio
        if (juntas >= Desafio.SEG_TODAS && agora - (todasEm ?: -Desafio.ENTRE_TODAS_MS) >= Desafio.ENTRE_TODAS_MS && porSensor.values.none { it.acimaDoLimite }) todasEm = agora
    }

    /** O sinal voltou: buraco curto é completado em linha reta entre o antes e o depois; longo fica sem contar, para não inventar treino. */
    private fun fecharBuraco(a: Acumulado, bpm: Int) {
        val antes = a.bpmAntes
        val n = a.buraco
        a.bpmAntes = bpm
        a.buraco = 0
        if (antes == null || n == 0) return
        a.sinal.sem += n
        // Os primeiros segundos sem leitura já contaram com o último valor (filtro de 10 s).
        if (n + limpeza.maxQuedaMs / 1000 > MAX_BURACO_SEG) return
        a.sinal.estimados += n
        for (i in 1..n) contar(a, Math.round(antes + (bpm - antes) * i / (n + 1.0)).toInt())
    }

    /** Um segundo de treino com [bpm]. */
    private fun contar(a: Acumulado, bpm: Int) {
        val pct = Fisiologia.percentual(bpm, a.p.perfil.fcMax)
        val z = Zona.porPercentual(pct)
        if (z != null) a.segundosPorZona[z] = a.segundosPorZona.getValue(z) + 1
        if (z == tipo.zonaAlvo) a.segundosAlvo++
        if (pct >= 60.0) a.segundosAtivos++
        a.pontos += (z?.let { tipo.pontosPorMinuto[it] } ?: 0.0) / 60
        a.calorias += Fisiologia.kcalPorMinutoKeytel(bpm, a.p.perfil) / 60
    }

    private fun comNomeCurto(cards: List<EstadoCard>): List<EstadoCard> {
        val curtos = LayoutTv.nomesCurtos(cards.map { it.nome })
        return cards.mapIndexed { i, c -> c.copy(primeiroNome = curtos[i]) }
    }

    private fun card(a: Acumulado, agoraMs: Long, retaFinal: Boolean): EstadoCard {
        val bpm = a.filtro.valorEm(agoraMs)
        val pct = bpm?.let { Fisiologia.percentual(it, a.p.perfil.fcMax) }
        val zona = pct?.let { Zona.porPercentual(it) }
        return EstadoCard(
            numeroPulseira = a.p.numeroPulseira,
            nome = a.p.nome,
            fotoUrl = a.p.fotoUrl,
            bpm = bpm,
            pctFcMax = pct,
            zona = zona,
            naZonaAlvo = zona != null && zona == tipo.zonaAlvo,
            tendencia = tendencia(a.ultimos),
            calorias = a.calorias,
            pontos = a.pontos,
            segundosAlvo = a.segundosAlvo,
            segundosAtivos = a.segundosAtivos,
            segundosPorZona = a.segundosPorZona.toMap(),
            historicoPct = a.historico.toList(),
            bateriaPct = a.bateria,
            sinal = if (bpm == null) 0 else DescobertaBle.barrasSinal(a.rssi),
            alerta = a.segundosAcima95 > 120,
            ficha = FichaCard(
                idade = a.p.ficha.idade,
                fcMax = a.p.perfil.fcMax,
                aulasNoMes = a.p.ficha.aulasNoMes,
                recordePontos = a.p.ficha.recordePontos,
                picoBpm = a.pico,
                mediaBpm = if (a.segundosComBpm > 0) (a.somaBpm / a.segundosComBpm).toInt() else null,
                modelo = a.p.ficha.modeloPulseira,
                endereco = when (val s = a.p.sensor) {
                    is IdSensor.Ble -> s.endereco.uppercase()
                    is IdSensor.Ant -> "ANT+ ${s.numeroDispositivo}"
                    else -> null
                },
                serie = a.serie,
                firmware = a.firmware,
                rssiDbm = a.rssi,
                segundosSemLeitura = a.ultimaLeituraMs?.let { ((agoraMs - it).coerceAtLeast(0) / 1000).toInt() },
                quedas = a.sinal.quedas,
                segundosEstimados = a.sinal.estimados,
            ),
            qualidade = a.sinal.ler(a.buraco),
            frase = if (pct == null) "" else Desafio.frase(
                pct, zona, tipo.zonaAlvo, a.seguidos, a.p.ficha.limiteBpm, a.acimaDoLimite, a.perto, bpm ?: 0, a.segundosAcima95 > 120, retaFinal, a.pontos, a.p.ficha.recordePontos,
            ),
            acimaDoLimite = a.acimaDoLimite && bpm != null,
            semSensor = bpm == null && (a.p.sensor as? IdSensor.Simulado)?.let { it.id < 0 } == true,
            pertoDoLimite = a.perto && !a.acimaDoLimite && bpm != null,
            conquista = if (fase != FaseAula.FINALIZADA) null
                else Desafio.conquista(a.pontos, a.segundosAlvo, a.segundosAtivos, a.p.ficha.recordePontos, a.p.ficha.historico, a.p.ficha.limiteBpm != null),
        )
    }

    /** Posição ao vivo: por pontos, desempate por calorias; só quem já pontuou. */
    private fun comPosicao(cards: List<EstadoCard>): List<EstadoCard> {
        val ordem = cards.filter { it.pontos > 0.0 }
            .sortedWith(compareByDescending<EstadoCard> { it.pontos }.thenByDescending { it.calorias })
            .mapIndexed { i, c -> c.numeroPulseira to i + 1 }.toMap()
        return cards.map { c -> c.copy(ficha = c.ficha.copy(posicao = ordem[c.numeroPulseira])) }
    }

    /** Média dos últimos 5 s contra os 5 s anteriores; ±2 bpm é estável. */
    private fun tendencia(ultimos: ArrayDeque<Int?>): Tendencia {
        if (ultimos.size < 10) return Tendencia.ESTAVEL
        val recentes = ultimos.takeLast(5).filterNotNull()
        val anteriores = ultimos.toList().takeLast(10).take(5).filterNotNull()
        if (recentes.isEmpty() || anteriores.isEmpty()) return Tendencia.ESTAVEL
        val d = recentes.average() - anteriores.average()
        return when {
            d > 2 -> Tendencia.SUBINDO
            d < -2 -> Tendencia.DESCENDO
            else -> Tendencia.ESTAVEL
        }
    }
}
