package br.com.slimfit.pulse.nuvem

import br.com.slimfit.pulse.aula.EstadoAula
import br.com.slimfit.pulse.aula.EstadoCard
import br.com.slimfit.pulse.aula.FaseAula
import br.com.slimfit.pulse.aula.FichaCard
import br.com.slimfit.pulse.aula.Tendencia
import br.com.slimfit.pulse.dominio.TipoAula
import br.com.slimfit.pulse.dominio.Zona
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlin.math.round

/**
 * Retrato da aula que a TV principal publica e a espelho desenha (D64). Leva só o que aparece na tela: os dados
 * do verso (idade, recorde, dados da pulseira) vão apenas do card que estiver virado, e só enquanto ele estiver (D69).
 */
data class QuadroEspelho(
    val titulo: String,
    /** Nos cards, fotoUrl é o caminho da foto; cada TV pede a sua URL temporária. */
    val estado: EstadoAula,
    /** Card virado na principal: nº da pulseira e lado, 1 = aluna, 2 = pulseira (D69). */
    val virado: Pair<Int, Int>? = null,
)

/** O que o banco devolve à espelho: o quadro e há quanto tempo ele foi publicado, pelo relógio do servidor. */
data class RetratoEspelho(val quadro: QuadroEspelho, val idadeMs: Long)

object EspelhoJson {
    fun escrever(titulo: String, e: EstadoAula, virado: Pair<Int, Int>? = null): JsonObject = buildJsonObject {
        put("titulo", titulo)
        put("fase", e.fase.name)
        put("tipo", e.tipo.nome)
        put("alvo", e.tipo.zonaAlvo.numero)
        put("ms", e.decorridoMs)
        e.metaTurma?.let { put("meta", it) }
        e.restanteMs?.let { put("resta", it) }
        e.todasEmMs?.let { put("todas", it) }
        put("cards", buildJsonArray { e.cards.forEach { add(card(it)) } })
        val c = virado?.let { v -> e.cards.firstOrNull { it.numeroPulseira == v.first } }
        if (c != null) put("virado", verso(c, virado.second))
    }

    /** Só o que o lado mostrado usa. */
    private fun verso(c: EstadoCard, lado: Int) = buildJsonObject {
        val f = c.ficha
        put("n", c.numeroPulseira)
        put("lado", lado)
        if (lado == 1) {
            f.idade?.let { put("idade", it) }
            put("fcMax", f.fcMax)
            f.aulasNoMes?.let { put("aulas", it) }
            f.recordePontos?.let { decimal("recorde", it) }
            f.posicao?.let { put("pos", it) }
            f.picoBpm?.let { put("pico", it) }
            f.mediaBpm?.let { put("media", it) }
        } else {
            f.modelo?.let { put("modelo", it) }
            f.endereco?.let { put("endereco", it) }
            f.serie?.let { put("serie", it) }
            f.firmware?.let { put("firmware", it) }
            f.rssiDbm?.let { put("rssi", it) }
            f.segundosSemLeitura?.let { put("semLeitura", it) }
            put("quedas", f.quedas)
            put("est", f.segundosEstimados)
        }
    }

    private fun lerVerso(v: JsonObject) = FichaCard(
        idade = v.inteiro("idade"), fcMax = v.inteiro("fcMax") ?: 0, aulasNoMes = v.inteiro("aulas"), recordePontos = v.numero("recorde"),
        posicao = v.inteiro("pos"), picoBpm = v.inteiro("pico"), mediaBpm = v.inteiro("media"),
        modelo = v.texto("modelo"), endereco = v.texto("endereco"), serie = v.texto("serie"), firmware = v.texto("firmware"),
        rssiDbm = v.inteiro("rssi"), segundosSemLeitura = v.inteiro("semLeitura"), quedas = v.inteiro("quedas") ?: 0,
        segundosEstimados = v.inteiro("est") ?: 0,
    )

    private fun card(c: EstadoCard) = buildJsonObject {
        put("n", c.numeroPulseira)
        put("nome", c.nome)
        put("curto", c.primeiroNome)
        caminhoDaFoto(c.fotoUrl)?.let { put("foto", it) }
        c.bpm?.let { put("bpm", it) }
        c.pctFcMax?.let { decimal("pct", it) }
        c.zona?.let { put("z", it.numero) }
        if (c.naZonaAlvo) put("noAlvo", true)
        if (c.tendencia != Tendencia.ESTAVEL) put("tend", c.tendencia.name)
        decimal("kcal", c.calorias)
        decimal("pts", c.pontos)
        put("sAlvo", c.segundosAlvo)
        put("sAtivos", c.segundosAtivos)
        put("sZona", buildJsonArray { Zona.entries.forEach { add(JsonPrimitive(c.segundosPorZona[it] ?: 0)) } })
        put("hist", buildJsonArray { c.historicoPct.forEach { add(it?.let { p -> JsonPrimitive(round(p).toInt()) } ?: JsonNull) } })
        c.bateriaPct?.let { put("bat", it) }
        put("sinal", c.sinal)
        if (c.alerta) put("alerta", true)
        if (c.frase.isNotEmpty()) put("diz", c.frase)
        // O limite em si não vai (D83): só o aviso, que já aparece na TV.
        if (c.acimaDoLimite) put("acima", true)
        if (c.pertoDoLimite) put("perto", true)
        if (c.semSensor) put("semSensor", true)
        c.conquista?.let { put("conquista", it) }
        c.ficha.posicao?.takeIf { it <= 3 }?.let { put("lugar", it) }
    }

    private fun JsonObjectBuilder.decimal(chave: String, v: Double) = put(chave, round(v * 10) / 10)

    /** null se o retrato não for deste formato (versões diferentes nas duas TVs). */
    fun ler(o: JsonObject): QuadroEspelho? = runCatching {
        val alvo = Zona.porNumero(o.inteiro("alvo")!!)
        val verso = o["virado"] as? JsonObject
        val virado = verso?.let { v -> v.inteiro("n")?.let { it to (v.inteiro("lado") ?: 1).coerceIn(1, 2) } }
        QuadroEspelho(
            titulo = o.texto("titulo") ?: "",
            estado = EstadoAula(
                fase = FaseAula.valueOf(o.texto("fase")!!),
                tipo = TipoAula(o.texto("tipo") ?: "", alvo, emptyMap()),
                decorridoMs = o.numero("ms")!!.toLong(),
                cards = o.lista("cards").map { lerCard(it.obj) }.map { if (verso != null && it.numeroPulseira == virado?.first) it.copy(ficha = lerVerso(verso)) else it },
                pulseirasSemAluna = emptyList(),
                perguntarFinalizar = false,
                metaTurma = o.inteiro("meta"),
                restanteMs = o.numero("resta")?.toLong(),
                todasEmMs = o.numero("todas")?.toLong(),
            ),
            virado = virado,
        )
    }.getOrNull()

    private fun lerCard(c: JsonObject): EstadoCard {
        val zonas = c.lista("sZona").map { (it as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0 }
        val nome = c.texto("nome") ?: ""
        return EstadoCard(
            numeroPulseira = c.inteiro("n")!!, nome = nome, fotoUrl = c.texto("foto"),
            bpm = c.inteiro("bpm"), pctFcMax = c.numero("pct"), zona = c.inteiro("z")?.let(Zona::porNumero),
            naZonaAlvo = c.logico("noAlvo") == true,
            tendencia = c.texto("tend")?.let(Tendencia::valueOf) ?: Tendencia.ESTAVEL,
            calorias = c.numero("kcal") ?: 0.0, pontos = c.numero("pts") ?: 0.0,
            segundosAlvo = c.inteiro("sAlvo") ?: 0, segundosAtivos = c.inteiro("sAtivos") ?: 0,
            segundosPorZona = Zona.entries.associateWith { zonas.getOrElse(it.ordinal) { 0 } },
            historicoPct = c.lista("hist").map { (it as? JsonPrimitive)?.doubleOrNull },
            bateriaPct = c.inteiro("bat"), sinal = c.inteiro("sinal") ?: 0, alerta = c.logico("alerta") == true,
            primeiroNome = c.texto("curto") ?: nome.substringBefore(' '),
            frase = c.texto("diz") ?: "", acimaDoLimite = c.logico("acima") == true, pertoDoLimite = c.logico("perto") == true, semSensor = c.logico("semSensor") == true, conquista = c.texto("conquista"),
            ficha = FichaCard(posicao = c.inteiro("lugar")),
        )
    }

    /** ".../object/sign/fotos/<caminho>?token=…" → caminho. A URL temporária da principal não serve para a espelho: ela vence. */
    fun caminhoDaFoto(url: String?): String? =
        url?.substringAfter("/object/sign/fotos/", "")?.substringBefore('?')?.takeIf { it.isNotEmpty() }
}

/** Decide o que a espelho mostra a partir do último retrato, inclusive quando a principal ou a internet somem. */
class AcompanhaEspelho {
    data class Exibicao(val quadro: QuadroEspelho, val aviso: String?)

    private var quadro: QuadroEspelho? = null
    private var publicadoEm = 0L
    private var semInternet = false
    private var ultimoMs = 0L

    /** [retrato] null = não há aula na tela da principal. */
    fun recebeu(retrato: RetratoEspelho?, agoraMs: Long) {
        semInternet = false
        quadro = retrato?.quadro
        publicadoEm = agoraMs - (retrato?.idadeMs ?: 0)
    }

    fun falhou() { semInternet = true }

    fun exibir(agoraMs: Long): Exibicao? {
        val q = quadro ?: return null
        val idade = (agoraMs - publicadoEm).coerceAtLeast(0)
        if (idade > DESISTE_MS) return null
        val e = q.estado
        // Entre um retrato e outro o cronômetro continua andando aqui; sem contato, ele para junto com os números.
        var ms = if (e.fase == FaseAula.AO_VIVO) e.decorridoMs + minOf(idade, SEM_CONTATO_MS) else e.decorridoMs
        // Um retrato que demorou mais na rede não faz o cronômetro voltar um segundo.
        if (e.fase == FaseAula.AO_VIVO && ultimoMs - ms in 1..FOLGA_MS) ms = ultimoMs
        ultimoMs = ms
        val andou = e.copy(decorridoMs = ms, restanteMs = e.restanteMs?.let { it - (ms - e.decorridoMs) }?.takeIf { it > 0 })
        if (idade <= SEM_CONTATO_MS || e.fase == FaseAula.FINALIZADA) return Exibicao(q.copy(estado = andou), null)
        // Batimento velho parado na tela pareceria de agora.
        val parados = e.cards.map { it.copy(bpm = null, pctFcMax = null, zona = null, naZonaAlvo = false, sinal = 0, alerta = false, tendencia = Tendencia.ESTAVEL, frase = "", acimaDoLimite = false, pertoDoLimite = false) }
        val aviso = if (semInternet) "Esta TV está sem internet. A aula continua na TV principal." else "Sem contato com a TV principal. A aula continua lá; esta tela volta sozinha."
        return Exibicao(q.copy(estado = andou.copy(cards = parados), virado = null), aviso)
    }

    companion object {
        const val SEM_CONTATO_MS = 12_000L
        private const val FOLGA_MS = 4_000L
        /** Mesmo prazo em que o banco apaga o retrato. */
        const val DESISTE_MS = 600_000L
    }
}
