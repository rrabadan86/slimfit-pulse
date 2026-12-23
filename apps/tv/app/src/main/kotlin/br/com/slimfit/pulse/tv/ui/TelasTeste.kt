package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.slimfit.pulse.dominio.Fisiologia
import br.com.slimfit.pulse.dominio.Sexo
import br.com.slimfit.pulse.dominio.Zona
import br.com.slimfit.pulse.receiver.DescobertaBle
import br.com.slimfit.pulse.receiver.DispositivoDetectado
import br.com.slimfit.pulse.receiver.EstadoReceptor
import br.com.slimfit.pulse.receiver.IdSensor

/** Perfil usado para calcular zona e kcal de quem está testando a pulseira. */
data class PerfilTeste(val idade: Int = 40, val sexo: Sexo = Sexo.F, val pesoKg: Double = 70.0) {
    val fcMax: Int get() = Fisiologia.fcMaxTanaka(idade)
}

/**
 * Configurações → "Aula de teste": abre uma aula só com as pulseiras ligadas, sem gravar nada no banco.
 * O estado de cada pulseira e a troca de número ficam em [TelaPulseiras] (D63).
 */
@Composable
fun TelaTesteSinal(
    estado: EstadoReceptor,
    dispositivos: List<DispositivoDetectado>,
    selecionado: IdSensor?,
    perfil: PerfilTeste,
    aoSelecionar: (IdSensor) -> Unit,
    aoMudarPerfil: (PerfilTeste) -> Unit,
    aoAbrirAula: () -> Unit,
    aoResolver: () -> Unit,
    aoVoltar: () -> Unit,
    agoraMs: Long,
    /** Número da pulseira cadastrada com este ID Bluetooth (D26), se houver. */
    numeroDe: (IdSensor) -> Int? = { null },
) {
    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 30.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TopoTv("Aula de teste") { BotaoTv("Voltar", aoVoltar) }
            FaixaEstado(estado, aoResolver)
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Box(Modifier.weight(1.7f).fillMaxHeight()) {
                    if (dispositivos.isEmpty()) {
                        Column(
                            Modifier.fillMaxSize().background(Cores.Superficie, RoundedCornerShape(28.dp)).padding(32.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("Nenhuma pulseira encontrada ainda", color = Cores.Texto, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Coloque a pulseira no braço (ela liga com o contato da pele) e feche o app da Coospo, " +
                                    "Strava ou relógio que estejam conectados nela: a pulseira aceita poucas conexões ao mesmo tempo.",
                                color = Cores.TextoSuave, fontSize = 17.sp, textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(dispositivos, key = { it.sensor.chave }) { d ->
                                LinhaDispositivo(d, numeroDe(d.sensor), d.sensor == selecionado, perfil, agoraMs) { aoSelecionar(d.sensor) }
                            }
                        }
                    }
                }
                PainelPerfil(
                    perfil, aoMudarPerfil, podeAbrir = selecionado != null, aoAbrirAula = aoAbrirAula,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun FaixaEstado(estado: EstadoReceptor, aoResolver: () -> Unit) {
    val (texto, cor, resolver) = when (estado) {
        EstadoReceptor.Parado -> Triple("Receptor parado", Cores.Apagado, false)
        EstadoReceptor.Procurando -> Triple("Procurando pulseiras…", Cores.Superficie, false)
        is EstadoReceptor.Ativo -> Triple(
            if (estado.sensoresOuvidos == 1) "Recebendo batimentos de 1 pulseira" else "Recebendo batimentos de ${estado.sensoresOuvidos} pulseiras",
            Cores.Superficie, false,
        )
        is EstadoReceptor.Indisponivel -> Triple(estado.motivo, Cores.Alerta, true)
        is EstadoReceptor.Erro -> Triple(estado.mensagem, Cores.Problema, false)
    }
    val escuro = cor == Cores.Alerta || cor == Cores.Problema
    Row(
        Modifier.fillMaxWidth().height(52.dp).background(cor, RoundedCornerShape(26.dp)).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, color = if (escuro) Cores.Fundo else Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 2)
        if (resolver) BotaoTv("Resolver", aoResolver, estilo = Estilo.PRETO, altura = 44.dp)
    }
}

@Composable
private fun LinhaDispositivo(d: DispositivoDetectado, numero: Int?, selecionado: Boolean, perfil: PerfilTeste, agoraMs: Long, aoClicar: () -> Unit) {
    val atrasado = agoraMs - d.ultimoSinalMs > 5_000
    val bpm = d.bpm?.takeIf { it > 0 && !atrasado }
    val zona = bpm?.let { Zona.porPercentual(Fisiologia.percentual(it, perfil.fcMax)) }
    val corBpm = zona?.let { Cores.zona(it) } ?: Cores.TextoSuave
    Row(
        Modifier.fillMaxWidth().height(96.dp)
            .background(Cores.Superficie, RoundedCornerShape(24.dp))
            .border(BorderStroke(if (selecionado) 3.dp else 1.dp, if (selecionado) Cores.Rosa else Cores.Borda), RoundedCornerShape(24.dp))
            .clickable(onClick = aoClicar)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (numero != null) {
                    Box(Modifier.background(Cores.Rosa, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                        Text("Pulseira $numero", color = Cores.Fundo, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Text(d.nome ?: "Pulseira sem nome", color = Cores.Texto, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Text((d.sensor as? IdSensor.Ble)?.endereco ?: d.sensor.chave, color = Cores.TextoSuave, fontSize = 14.sp)
            val situacao = when {
                !d.conectado -> "conectando…"
                d.semContato -> "sem contato com a pele"
                bpm == null -> "conectada, aguardando batimento"
                else -> "conectada" + (zona?.let { ", zona ${it.numero} ${it.rotulo}" } ?: "")
            }
            Text(situacao, color = if (d.semContato) Cores.Alerta else Cores.TextoSuave, fontSize = 15.sp)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconeSinal(DescobertaBle.barrasSinal(d.rssiDbm))
                Text(d.rssiDbm?.let { "$it dBm" } ?: "?", color = Cores.TextoSuave, fontSize = 13.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconeBateria(d.bateriaPct)
                Text(d.bateriaPct?.let { "$it%" } ?: "?", color = Cores.TextoSuave, fontSize = 13.sp)
            }
        }
        Row(Modifier.width(150.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.End) {
            Text(bpm?.toString() ?: "--", color = corBpm, fontSize = 52.sp, fontWeight = FontWeight.ExtraBold)
            Text(" bpm", color = Cores.TextoSuave, fontSize = 16.sp, modifier = Modifier.padding(bottom = 10.dp))
        }
    }
}

@Composable
private fun PainelPerfil(
    perfil: PerfilTeste,
    aoMudar: (PerfilTeste) -> Unit,
    podeAbrir: Boolean,
    aoAbrirAula: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier.background(Cores.Superficie, RoundedCornerShape(28.dp)).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Quem está com a pulseira", color = Cores.Texto, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Usado só neste teste, para calcular a zona e as kcal.", color = Cores.TextoSuave, fontSize = 14.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Idade", color = Cores.TextoSuave, fontSize = 17.sp, modifier = Modifier.width(70.dp))
            BotaoTv("−", { aoMudar(perfil.copy(idade = (perfil.idade - 1).coerceAtLeast(12))) })
            Text("${perfil.idade}", color = Cores.Texto, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(48.dp))
            BotaoTv("+", { aoMudar(perfil.copy(idade = (perfil.idade + 1).coerceAtMost(90))) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Sexo", color = Cores.TextoSuave, fontSize = 17.sp, modifier = Modifier.width(70.dp))
            BotaoTv("F", { aoMudar(perfil.copy(sexo = Sexo.F)) }, destaque = perfil.sexo == Sexo.F)
            BotaoTv("M", { aoMudar(perfil.copy(sexo = Sexo.M)) }, destaque = perfil.sexo == Sexo.M)
        }
        Text("FC máx (Tanaka): ${perfil.fcMax} bpm", color = Cores.Texto, fontSize = 17.sp)
        Box(Modifier.weight(1f))
        Text(
            if (podeAbrir) "Abre a aula só com as pulseiras reais: um card para cada uma conectada." else "Toque numa pulseira da lista para escolher.",
            color = Cores.TextoSuave, fontSize = 14.sp,
        )
        if (podeAbrir) {
            BotaoTv("Abrir aula", aoAbrirAula, Modifier.fillMaxWidth(), destaque = true)
        } else {
            Box(
                Modifier.fillMaxWidth().height(46.dp).background(Cores.TrilhoMeta, RoundedCornerShape(23.dp)),
                contentAlignment = Alignment.Center,
            ) { Text("Abrir aula com esta pulseira", color = Cores.Apagado, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
