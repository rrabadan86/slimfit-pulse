package br.com.slimfit.pulse.simulacao

import br.com.slimfit.pulse.dominio.Fisiologia
import br.com.slimfit.pulse.dominio.PerfilFisiologico
import br.com.slimfit.pulse.dominio.Sexo
import br.com.slimfit.pulse.dominio.TipoAula
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.aula.FichaAluna
import br.com.slimfit.pulse.aula.HistoricoAluna
import br.com.slimfit.pulse.aula.Participante
import br.com.slimfit.pulse.receiver.IdSensor

/**
 * Turma fictícia de demonstração: 9 alunas nas pulseiras 40–48 e a pulseira 49
 * ligando sozinha por um tempo (aviso "Pulseira 49 ligada sem aluna").
 * TODOS OS NOMES SÃO FICTÍCIOS.
 */
object DemoSimulacao {
    private data class Aluna(val nome: String, val idade: Int, val peso: Double, val repouso: Int, val cond: Double)

    private val alunas = listOf(
        Aluna("Ana Paula", 38, 68.0, 64, 0.6),
        Aluna("Bruna Lima", 31, 61.5, 58, 0.8),
        Aluna("Carla Souza", 47, 74.2, 70, 0.4),
        Aluna("Daniela Reis", 36, 58.0, 62, 0.7),
        Aluna("Fernanda Alves", 41, 80.5, 72, 0.3),
        Aluna("Gabriela Melo", 26, 55.3, 60, 0.9),
        Aluna("Helena Dias", 54, 66.7, 68, 0.5),
        Aluna("Isabela Rocha", 28, 63.0, 61, 0.6),
        Aluna("Juliana Prado", 43, 71.8, 66, 0.5),
    )

    val tipoSlimFit = TipoAula(
        nome = "SlimFit",
        zonaAlvo = Zona.Z4,
        // Provisório (docs/DECISOES.md D2).
        pontosPorMinuto = mapOf(Zona.Z1 to 0.0, Zona.Z2 to 1.0, Zona.Z3 to 2.0, Zona.Z4 to 3.0, Zona.Z5 to 4.0),
    )

    val participantes: List<Participante> = alunas.mapIndexed { i, a ->
        Participante(
            numeroPulseira = 40 + i,
            sensor = IdSensor.Simulado(40 + i),
            nome = a.nome,
            perfil = PerfilFisiologico(a.idade, a.peso, Sexo.F, Fisiologia.fcMaxTanaka(a.idade)),
            ficha = FichaAluna(idade = a.idade, modeloPulseira = "Simulador", aulasNoMes = 4 + i, recordePontos = 90.0 + i * 7,
                limiteBpm = if (i == 6) 135 else null,
                historico = if (i == 8) HistoricoAluna(aulas = 0) else HistoricoAluna(12 + i, 70.0 + i * 5, 80.0 + i * 5, i % 5)),
        )
    }

    val pulseiras: List<PulseiraSimulada> = alunas.mapIndexed { i, a ->
        PulseiraSimulada(
            sensor = IdSensor.Simulado(40 + i),
            fcRepouso = a.repouso,
            fcMax = Fisiologia.fcMaxTanaka(a.idade),
            condicionamento = a.cond,
            bateriaInicial = if (i == 7) 14 else 95 - i * 5,
            rssiMedio = if (i == 4) -88 else -62,
        )
    } + PulseiraSimulada(
        sensor = IdSensor.Simulado(49),
        fcRepouso = 70,
        fcMax = 185,
        condicionamento = 0.5,
        ligadaEntre = 20_000L..80_000L,
    )

    /** Mapa sensor → número da pulseira, como viria do cadastro. */
    val numeroPorSensor: Map<IdSensor, Int> = (40..49).associate { (IdSensor.Simulado(it) as IdSensor) to it }
}
