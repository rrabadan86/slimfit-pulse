package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.slimfit.pulse.dominio.Zona

// ------------------------------------------------------------------ modelos de tela

/** Receptor (TV) que pode ser escolhido na configuração. */
data class OpcaoReceptor(val id: String, val nome: String, val sala: String)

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
    /** A pulseira dela está mandando batimento agora. */
    val comSinal: Boolean,
    /** A pulseira não tem ID Bluetooth cadastrado: nunca vai aparecer. */
    val semId: Boolean,
)

data class PreAulaUi(
    /** ex.: "SlimFit · 07:00". null = nenhuma aula. */
    val titulo: String? = null,
    /** ex.: "Vinculação abre às 06:45", "Aula em andamento". */
    val situacao: String = "",
    val zonaAlvo: Zona? = null,
    val alunas: List<AlunaPreAula> = emptyList(),
    val vagas: Int = 9,
    val pulseirasLivres: List<Int> = emptyList(),
    /** Pulseiras cadastradas ligadas perto da TV que não estão na aula. */
    val semAluna: List<Int> = emptyList(),
    val podeIniciar: Boolean = false,
    val podeAdicionar: Boolean = false,
    /** ex.: "TV box da sala · online". */
    val rodape: String = "",
    val alerta: String? = null,
    val carregando: Boolean = false,
)

data class OpcaoAluna(val id: String, val nome: String, val fotoUrl: String?)

data class OpcaoPulseira(
    val id: String,
    val numero: Int,
    /** Está ligada perto da TV agora. */
    val ligada: Boolean,
    val semId: Boolean,
    /** Para o vínculo de ID: o ID Bluetooth que ela já tem. */
    val idAtual: String? = null,
)

// ----------------------------------------------------------------------- telas

@Composable
private fun Topo(titulo: String, aoVoltar: (() -> Unit)?, direita: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("slimfit", color = Cores.Rosa, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(titulo, color = Cores.Texto, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        direita()
        if (aoVoltar != null) BotaoTv("← Voltar", aoVoltar)
    }
}

@Composable
private fun Painel(modifier: Modifier = Modifier, conteudo: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.background(Cores.Superficie, RoundedCornerShape(18.dp)).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = conteudo,
    )
}

@Composable
private fun FaixaMensagem(texto: String, cor: Color = Cores.Alerta) {
    Box(Modifier.fillMaxWidth().background(cor, RoundedCornerShape(10.dp)).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(texto, color = Cores.Fundo, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

/** Configurações → login da TV (D11/D27) e escolha do receptor (qual TV/sala é esta). */
@Composable
fun TelaConfiguracao(
    ui: ConfiguracaoUi,
    aoEntrar: (email: String, senha: String) -> Unit,
    aoEscolherReceptor: (String) -> Unit,
    aoSair: () -> Unit,
    aoTesteSinal: () -> Unit,
    aoSimulador: () -> Unit,
    aoVoltar: (() -> Unit)?,
) {
    var email by rememberSaveable { mutableStateOf("") }
    var senha by rememberSaveable { mutableStateOf("") }
    val foco = remember { FocusRequester() }
    LaunchedEffect(ui.conectadaComo == null) { runCatching { foco.requestFocus() } }
    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Topo("Configurações da TV", aoVoltar)
            if (ui.erro != null) FaixaMensagem(ui.erro, Cores.Problema)
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Painel(Modifier.weight(1.2f).fillMaxHeight()) {
                    Text("1. Login da TV", color = Cores.Texto, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    when {
                        !ui.servidorConfigurado -> Text(
                            "Este APK foi gerado sem o endereço do servidor. Gere de novo com o local.properties preenchido (README → TV).",
                            color = Cores.Alerta, fontSize = 17.sp,
                        )
                        ui.conectadaComo != null -> {
                            Text("Conectada como", color = Cores.TextoSuave, fontSize = 16.sp)
                            Text(ui.conectadaComo, color = Cores.Texto, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text("A TV fica conectada mesmo se desligar.", color = Cores.TextoSuave, fontSize = 15.sp)
                            Spacer(Modifier.weight(1f))
                            BotaoTv("Sair deste login", aoSair)
                        }
                        else -> {
                            Text("Use o login exclusivo da TV (perfil professora), criado no Supabase.", color = Cores.TextoSuave, fontSize = 15.sp)
                            CampoTv("E-mail", email, { email = it.trim() }, Modifier.focusRequester(foco), KeyboardType.Email)
                            CampoTv("Senha", senha, { senha = it }, senha = true)
                            BotaoTv(if (ui.carregando) "Entrando…" else "Entrar", { if (!ui.carregando) aoEntrar(email, senha) }, destaque = true)
                        }
                    }
                }
                Painel(Modifier.weight(1f).fillMaxHeight()) {
                    Text("2. Qual TV é esta", color = Cores.Texto, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    if (ui.conectadaComo == null) {
                        Text("Faça o login primeiro.", color = Cores.TextoSuave, fontSize = 16.sp)
                    } else if (ui.receptores.isEmpty()) {
                        Text(if (ui.carregando) "Carregando…" else "Nenhum receptor cadastrado no banco.", color = Cores.TextoSuave, fontSize = 16.sp)
                    } else {
                        ui.receptores.forEach { r ->
                            val atual = r.id == ui.receptorAtual
                            BotaoTv((if (atual) "✓  " else "") + "${r.nome} · ${r.sala}", { aoEscolherReceptor(r.id) }, Modifier.fillMaxWidth(), destaque = atual)
                        }
                        if (ui.receptorAtual != null) Text("Pronto: a TV já mostra a aula da vez desta sala.", color = Cores.Ok, fontSize = 15.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Text("Ferramentas", color = Cores.TextoSuave, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BotaoTv("Teste de sinal", aoTesteSinal)
                        BotaoTv("Simulador", aoSimulador)
                    }
                }
            }
            if (ui.versao.isNotEmpty()) Text(ui.versao, color = Cores.Apagado, fontSize = 13.sp)
        }
    }
}

@Composable
private fun CampoTv(
    rotulo: String,
    valor: String,
    aoMudar: (String) -> Unit,
    modifier: Modifier = Modifier,
    teclado: KeyboardType = KeyboardType.Text,
    senha: Boolean = false,
) {
    OutlinedTextField(
        value = valor,
        onValueChange = aoMudar,
        label = { Text(rotulo) },
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
        visualTransformation = if (senha) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (senha) KeyboardType.Password else teclado),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Cores.Texto, unfocusedTextColor = Cores.Texto,
            focusedBorderColor = Cores.Rosa, unfocusedBorderColor = Cores.Borda,
            focusedLabelColor = Cores.Rosa, unfocusedLabelColor = Cores.TextoSuave, cursorColor = Cores.Rosa,
        ),
    )
}

/**
 * Antes da aula (SPEC → Telas → TV da sala → 1): turma do horário escolhida sozinha,
 * zona-alvo, alunas já vinculadas com foto e pulseira, pulseiras livres e um único
 * botão, Iniciar aula. A professora também pode adicionar aluna aqui (D26).
 */
@Composable
fun TelaPreAula(
    ui: PreAulaUi,
    aoIniciar: () -> Unit,
    aoAdicionar: () -> Unit,
    aoMenu: () -> Unit,
) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(ui.podeIniciar, ui.titulo) { runCatching { foco.requestFocus() } }
    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("slimfit", color = Cores.Rosa, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Column(Modifier.weight(1f)) {
                    Text(ui.titulo ?: "Nenhuma aula agora", color = Cores.Texto, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(ui.situacao, color = Cores.TextoSuave, fontSize = 15.sp, maxLines = 1)
                }
                ui.zonaAlvo?.let { z ->
                    Box(Modifier.background(Cores.zona(z), RoundedCornerShape(50)).padding(horizontal = 18.dp, vertical = 8.dp)) {
                        Text("ZONA-ALVO: Z${z.numero} · ${z.rotulo} · ${z.faixa}", color = Cores.Fundo, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                BotaoTv("Menu", aoMenu, if (!ui.podeIniciar && !ui.podeAdicionar) Modifier.focusRequester(foco) else Modifier)
            }
            if (ui.alerta != null) FaixaMensagem(ui.alerta)
            if (ui.semAluna.isNotEmpty()) {
                val t = if (ui.semAluna.size == 1) "Pulseira ${ui.semAluna[0]} ligada sem aluna" else "Pulseiras ${ui.semAluna.joinToString(", ")} ligadas sem aluna"
                FaixaMensagem("⚠  $t — toque em Adicionar aluna")
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Painel(Modifier.weight(2.2f).fillMaxHeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Alunas na aula", color = Cores.Texto, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${ui.alunas.size} de ${ui.vagas}", color = Cores.TextoSuave, fontSize = 18.sp)
                    }
                    if (ui.alunas.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text(
                                if (ui.titulo == null) "Quando houver aula, ela aparece aqui sozinha." else "Nenhuma aluna ainda. Elas entram pelo app, pela gestão ou pelo botão Adicionar aluna.",
                                color = Cores.TextoSuave, fontSize = 18.sp, textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(ui.alunas, key = { it.numero }) { a -> CartaoAlunaPre(a) }
                        }
                    }
                }
                Painel(Modifier.weight(1f).fillMaxHeight()) {
                    Text("Pulseiras livres", color = Cores.Texto, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (ui.pulseirasLivres.isEmpty()) "—" else ui.pulseirasLivres.joinToString("  "),
                        color = Cores.TextoSuave, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                    )
                    if (ui.podeAdicionar) BotaoTv("+ Adicionar aluna", aoAdicionar, Modifier.fillMaxWidth().then(if (!ui.podeIniciar) Modifier.focusRequester(foco) else Modifier))
                    if (ui.podeIniciar) {
                        BotaoTv("▶  Iniciar aula", aoIniciar, Modifier.fillMaxWidth().height(64.dp).focusRequester(foco), destaque = true)
                    } else if (ui.titulo != null) {
                        Box(Modifier.fillMaxWidth().height(46.dp).background(Color(0xFF27272A), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Text("Iniciar aula", color = Cores.Apagado, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Text(ui.rodape, color = Cores.Apagado, fontSize = 13.sp)
        }
    }
}

@Composable
private fun CartaoAlunaPre(a: AlunaPreAula) {
    Row(
        Modifier.fillMaxWidth().height(72.dp).background(Cores.Fundo, RoundedCornerShape(14.dp))
            .border(BorderStroke(1.dp, Cores.Borda), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AvatarTv(a.nome, a.fotoUrl, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(a.nome.substringBefore(' '), color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    a.semId -> "sem ID Bluetooth"
                    a.comSinal -> "pulseira ligada"
                    else -> "aguardando pulseira"
                },
                color = when { a.semId -> Cores.Alerta; a.comSinal -> Cores.Ok; else -> Cores.TextoSuave },
                fontSize = 13.sp, maxLines = 1,
            )
        }
        Text("#${a.numero}", color = Cores.Texto, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        Box(Modifier.size(10.dp).background(if (a.comSinal) Cores.Ok else Cores.Apagado, CircleShape))
    }
}

/** Adicionar aluna, passo 1: escolher quem (por ordem alfabética, filtro pela inicial). */
@Composable
fun TelaEscolherAluna(
    alunas: List<OpcaoAluna>,
    mensagem: String?,
    aoEscolher: (OpcaoAluna) -> Unit,
    aoVoltar: () -> Unit,
) {
    var letra by rememberSaveable { mutableStateOf<String?>(null) }
    val letras = alunas.map { it.nome.trim().take(1).uppercase() }.distinct().sorted()
    val lista = alunas.filter { letra == null || it.nome.trim().uppercase().startsWith(letra!!) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Topo("Adicionar aluna · quem é?", aoVoltar)
            if (mensagem != null) FaixaMensagem(mensagem, Cores.Problema)
            if (letras.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BotaoTv("Todas", { letra = null }, destaque = letra == null)
                    letras.take(22).forEach { l -> BotaoTv(l, { letra = l }, destaque = letra == l) }
                }
            }
            if (lista.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("Todas as alunas ativas já estão nesta aula.", color = Cores.TextoSuave, fontSize = 20.sp)
                }
            } else {
                LazyVerticalGrid(GridCells.Fixed(4), Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(lista, key = { it.id }) { a ->
                        val i = lista.indexOf(a)
                        Escolha(Modifier.then(if (i == 0) Modifier.focusRequester(foco) else Modifier), { aoEscolher(a) }) {
                            AvatarTv(a.nome, a.fotoUrl, 40.dp)
                            Text(a.nome, color = Cores.Texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Adicionar aluna, passo 2 (ou vincular ID, no Teste de sinal): escolher a pulseira.
 * As ligadas perto da TV vêm primeiro, a mais forte em destaque.
 */
@Composable
fun TelaEscolherPulseira(
    titulo: String,
    dica: String,
    opcoes: List<OpcaoPulseira>,
    mensagem: String?,
    aoEscolher: (OpcaoPulseira) -> Unit,
    aoVoltar: () -> Unit,
) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Topo(titulo, aoVoltar)
            Text(dica, color = Cores.TextoSuave, fontSize = 17.sp)
            if (mensagem != null) FaixaMensagem(mensagem, Cores.Problema)
            if (opcoes.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("Nenhuma pulseira livre.", color = Cores.TextoSuave, fontSize = 20.sp)
                }
            } else {
                LazyVerticalGrid(GridCells.Fixed(6), Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(opcoes, key = { it.id }) { p ->
                        val i = opcoes.indexOf(p)
                        Escolha(
                            Modifier.height(120.dp).then(if (i == 0) Modifier.focusRequester(foco) else Modifier),
                            { aoEscolher(p) },
                            vertical = true,
                            borda = if (p.ligada) Cores.Ok else Cores.Borda,
                        ) {
                            Text("${p.numero}", color = Cores.Texto, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                when {
                                    p.ligada && i == 0 -> "mais perto da TV"
                                    p.ligada -> "ligada"
                                    p.idAtual != null -> p.idAtual.takeLast(8)
                                    p.semId -> "sem ID"
                                    else -> "desligada"
                                },
                                color = when { p.ligada -> Cores.Ok; p.semId -> Cores.Alerta; else -> Cores.TextoSuave },
                                fontSize = 13.sp, maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Botão grande de escolha, com foco bem visível para o controle remoto. */
@Composable
private fun Escolha(
    modifier: Modifier,
    aoClicar: () -> Unit,
    vertical: Boolean = false,
    borda: Color = Cores.Borda,
    conteudo: @Composable () -> Unit,
) {
    val interacao = remember { MutableInteractionSource() }
    val focado by interacao.collectIsFocusedAsState()
    val m = modifier.fillMaxWidth()
        .background(if (focado) Cores.Rosa.copy(alpha = 0.18f) else Cores.Fundo, RoundedCornerShape(14.dp))
        .border(BorderStroke(if (focado) 3.dp else 2.dp, if (focado) Color.White else borda), RoundedCornerShape(14.dp))
        .clickable(interactionSource = interacao, indication = null, onClick = aoClicar)
        .padding(12.dp)
    if (vertical) {
        Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { conteudo() }
    } else {
        Row(m.height(64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { conteudo() }
    }
}

/** Menu da TV (botão Menu na tela antes da aula). */
@Composable
fun TelaMenu(aoConfiguracoes: () -> Unit, aoTesteSinal: () -> Unit, aoSimulador: () -> Unit, aoVoltar: () -> Unit, versao: String) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    PranchetaTv {
        Column(
            Modifier.fillMaxSize().padding(48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
        ) {
            Text("slimfit", color = Cores.Rosa, fontSize = 56.sp, fontWeight = FontWeight.Bold)
            Text("Menu da TV", color = Cores.Texto, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BotaoTv("← Voltar para a aula", aoVoltar, Modifier.focusRequester(foco), destaque = true)
                BotaoTv("Teste de sinal", aoTesteSinal)
                BotaoTv("Configurações", aoConfiguracoes)
                BotaoTv("Simulador", aoSimulador)
            }
            Text(versao, color = Cores.Apagado, fontSize = 14.sp, modifier = Modifier.width(600.dp), textAlign = TextAlign.Center)
        }
    }
}
