package br.com.slimfit.pulse.tv.ui

import br.com.slimfit.pulse.dominio.Zona

/** Receptor (TV) que pode ser escolhido na configuração. */
data class OpcaoReceptor(val id: String, val nome: String, val sala: String, val espelho: Boolean = false)

data class ConfiguracaoUi(
    val servidorConfigurado: Boolean = true,
    /** null = ainda não entrou. */
    val conectadaComo: String? = null,
    val receptores: List<OpcaoReceptor> = emptyList(),
    val receptorAtual: String? = null,
    val carregando: Boolean = false,
    val erro: String? = null,
    val versao: String = "",
)

data class AlunaPreAula(
    val numero: Int,
    val nome: String,
    val fotoUrl: String?,
    /** A pulseira dela está mandando batimento agora; null na TV espelho, que não ouve as pulseiras. */
    val comSinal: Boolean?,
    /** A pulseira não tem ID Bluetooth cadastrado: nunca vai aparecer. */
    val semId: Boolean,
    val usuarioId: String = "",
    val bpm: Int? = null,
    /** Minutos desde o último sinal, quando a TV já ouviu esta pulseira hoje. */
    val semSinalHaMin: Int? = null,
)

/** Pulseira ligada perto da TV sem ninguém na aula. */
data class PulseiraLigada(
    val numero: Int,
    val bpm: Int?,
    /** Sensor próprio (D66): a dona entra na aula sem a TV perguntar de quem é. */
    val dona: OpcaoAluna? = null,
)

data class PreAulaUi(
    /** ex.: "SlimFit". null = nenhuma aula. */
    val nome: String? = null,
    /** ex.: "7h". */
    val horaDaAula: String = "",
    /** ex.: "SlimFit das 7h abre em 13 min". */
    val chamada: String = "",
    /** Na chegada: "SlimFit das 7h começa em" e "8:40". */
    val linha: String = "",
    val grande: String = "",
    val zonaAlvo: Zona? = null,
    /** Desafio de hoje, em minutos na zona-alvo. */
    val desafioMin: Int? = null,
    val alunas: List<AlunaPreAula> = emptyList(),
    val vagas: Int = 9,
    val pulseirasLivres: List<Int> = emptyList(),
    /** Das livres, as que ainda não têm sensor cadastrado: não mandam batimento. */
    val livresSemId: Set<Int> = emptySet(),
    val ligadas: List<PulseiraLigada> = emptyList(),
    /** A vinculação abriu ou a aula está em andamento: a TV mostra a chegada sozinha. */
    val aberta: Boolean = false,
    val podeIniciar: Boolean = false,
    val rotuloIniciar: String = "Iniciar aula",
    val podeAdicionar: Boolean = false,
    /** Sala livre: dá para criar uma aula avulsa agora (D39). */
    val podeAvulsa: Boolean = false,
    val alerta: String? = null,
    val carregando: Boolean = false,
    /** ex.: "Segunda, 21 de dezembro". */
    val data: String = "",
    /** ex.: "18:04". */
    val hora: String = "",
    val online: Boolean = true,
    /** Batimentos guardados na TV, esperando a internet. */
    val aEnviar: Int = 0,
    /** Todas as aulas de hoje na sala, em ordem de horário. */
    val dia: List<AulaDoDia> = emptyList(),
    /** TV espelho (D64): só mostra, sem botões nem Pulseiras. */
    val espelho: Boolean = false,
)

data class OpcaoAluna(val id: String, val nome: String, val fotoUrl: String?, /** Aulas dela neste horário nas últimas semanas (D86). */ val vezes: Int = 0)

data class OpcaoPulseira(
    val id: String,
    val numero: Int,
    /** Está ligada perto da TV agora. */
    val ligada: Boolean,
    val semId: Boolean,
    /** Para o vínculo de ID: o ID Bluetooth que ela já tem. */
    val idAtual: String? = null,
    /** É o sensor da própria aluna (D66). */
    val propria: Boolean = false,
)

/** Uma aula na fila do dia. */
data class AulaDoDia(
    /** "07:00". */
    val hora: String,
    val tipo: String,
    val alunas: Int,
    val vagas: Int,
    /** Passada: duração real ("52 min"). Próxima: "abre às 7h45". */
    val detalhe: String,
    val passada: Boolean,
    val zona: Zona? = null,
    val id: String = "",
    /** Finalizada e ainda no horário previsto: dá para retomar ou recomeçar (D30). */
    val reabrivel: Boolean = false,
    /** Passada que foi mesmo feita (finalizada). Agendada que passou do horário: não aconteceu. */
    val feita: Boolean = true,
    /** É a aula da vez. */
    val daVez: Boolean = false,
    /** Em andamento ou com a vinculação aberta. */
    val agora: Boolean = false,
)

data class OpcaoTipoAula(val id: String, val nome: String, val zona: Zona)

/** Durações oferecidas para a aula avulsa; 50 já vem marcada. */
val DURACOES_AVULSA = listOf(30, 45, 50, 60)

internal fun primeiroNome(nome: String) = nome.trim().substringBefore(' ')
