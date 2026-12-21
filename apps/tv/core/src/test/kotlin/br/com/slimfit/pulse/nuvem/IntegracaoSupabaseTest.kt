package br.com.slimfit.pulse.nuvem

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Só leitura, contra um Supabase de verdade. Roda apenas com as variáveis definidas:
 *   SLIMFIT_URL, SLIMFIT_CHAVE (publishable), SLIMFIT_EMAIL, SLIMFIT_SENHA (login de equipe)
 *   ./gradlew :core:test --tests '*Integracao*'
 */
@EnabledIfEnvironmentVariable(named = "SLIMFIT_URL", matches = "https://.+")
class IntegracaoSupabaseTest {
    @Test fun `login, receptor, aula da vez e pulseiras`() = runBlocking {
        val c = ClienteSupabase(System.getenv("SLIMFIT_URL"), System.getenv("SLIMFIT_CHAVE"), SessaoEmMemoria())
        c.entrar(System.getenv("SLIMFIT_EMAIL"), System.getenv("SLIMFIT_SENHA"))
        val repo = RepositorioTv(c)
        val eu = assertNotNull(repo.meuPerfil(), "login sem cadastro em usuarios")
        assertTrue(eu.perfil in setOf("admin", "coach"), "a TV precisa de perfil coach ou admin")
        val rec = repo.receptores()
        assertTrue(rec.isNotEmpty(), "nenhum receptor cadastrado")
        val vez = repo.aulaDaVez(rec.first().salaId)
        println("receptor: ${rec.first()} · aula da vez: $vez")
        vez?.let { println("aula: " + repo.aula(it.aulaId).let { a -> "${a.tipo} ${a.status} ${a.participantes.size} alunas" }) }
        val p = repo.pulseiras()
        assertTrue(p.isNotEmpty())
        println("pulseiras: " + p.joinToString { "${it.numero}${it.bleId?.let { b -> "($b)" } ?: ""}" })
        println("alunas ativas: ${repo.alunasAtivas().size}")
        val hoje = java.time.LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo")).toString()
        println("aulas de hoje: " + repo.aulasDoDia(rec.first().salaId, hoje).joinToString { "${it.tipoNome} ${epochParaIso(it.inicioPrevistoMs)} ${it.status} ${it.alunas}/${it.vagas}" })
    }
}
