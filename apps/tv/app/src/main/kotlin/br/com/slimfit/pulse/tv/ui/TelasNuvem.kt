package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as itensLista
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import br.com.slimfit.pulse.tela.BuscaNome
import br.com.slimfit.pulse.tela.LayoutTv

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
    val usuarioId: String = "",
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
    /** Sala livre: dá para criar uma aula avulsa agora (D39). */
    val podeAvulsa: Boolean = false,
    /** ex.: "TV box da sala · online". */
    val rodape: String = "",
    val alerta: String? = null,
    val carregando: Boolean = false,
    /** ex.: "Segunda, 21 de dezembro". */
    val data: String = "",
    /** Aulas que já aconteceram hoje (até 3, a mais recente por último). */
    val anteriores: List<AulaDoDia> = emptyList(),
    /** Próximas aulas do dia (até 3). */
    val proximas: List<AulaDoDia> = emptyList(),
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

@Composable
private fun CartaoAlunaPre(a: AlunaPreAula, nomeCurto: String, altura: Float, aoClicar: (() -> Unit)? = null) {
    val interacao = remember { MutableInteractionSource() }
    var focado by remember { mutableStateOf(false) }
    // Tudo cresce junto com a altura que o cartão ganhou (D48).
    val f = (altura / 72f).coerceIn(1f, 1.5f)
    Row(
        Modifier.fillMaxWidth().height(altura.dp).background(if (focado) Cores.Rosa.copy(alpha = 0.18f) else Cores.Fundo, RoundedCornerShape(14.dp))
            .border(BorderStroke(if (focado) 3.dp else 1.dp, if (focado) Color.White else Cores.Borda), RoundedCornerShape(14.dp))
            .then(if (aoClicar != null) Modifier.onFocusChanged { focado = it.isFocused }.clickable(interactionSource = interacao, indication = null, onClick = aoClicar) else Modifier)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AvatarTv(a.nome, a.fotoUrl, (38 * f).dp)
        Column(Modifier.weight(1f)) {
            Text(nomeCurto, color = Cores.Texto, fontSize = (18 * f).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    a.semId -> "⚠ sem ID"
                    a.comSinal -> "● ligada"
                    else -> "sem sinal"
                },
                color = when { a.semId -> Cores.Alerta; a.comSinal -> Cores.Ok; else -> Cores.TextoSuave },
                fontSize = (16 * f).sp, maxLines = 1,
            )
        }
        Text("#${a.numero}", color = Cores.Texto, fontSize = (20 * f).sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** Aluna já na aula: trocar a pulseira ou tirar da aula. */
@Composable
fun TelaOpcoesAluna(
    aluna: AlunaPreAula,
    mensagem: String?,
    ocupado: Boolean,
    aoTrocar: () -> Unit,
    aoRemover: () -> Unit,
    aoVoltar: () -> Unit,
) {
    val foco = remember { FocusRequester() }
    var confirmar by remember { mutableStateOf(false) }
    LaunchedEffect(confirmar) { runCatching { foco.requestFocus() } }
    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Topo("Aluna na aula", aoVoltar)
            if (mensagem != null) FaixaMensagem(mensagem, Cores.Problema)
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.width(620.dp).background(Cores.Superficie, RoundedCornerShape(18.dp)).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    AvatarTv(aluna.nome, aluna.fotoUrl, 96.dp)
                    Text(aluna.nome, color = Cores.Texto, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(
                        "Pulseira ${aluna.numero}" + if (aluna.semId) " · sem ID Bluetooth (não vai mandar batimento)" else "",
                        color = if (aluna.semId) Cores.Alerta else Cores.TextoSuave, fontSize = 18.sp, textAlign = TextAlign.Center,
                    )
                    if (!confirmar) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            BotaoTv("Trocar pulseira", { if (!ocupado) aoTrocar() }, Modifier.focusRequester(foco), destaque = true)
                            BotaoTv("Tirar da aula", { confirmar = true })
                        }
                    } else {
                        Text("Tirar ${aluna.nome.substringBefore(' ')} desta aula? A pulseira ${aluna.numero} fica livre.", color = Cores.Texto, fontSize = 18.sp, textAlign = TextAlign.Center)
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            BotaoTv(if (ocupado) "Tirando…" else "Sim, tirar", { if (!ocupado) aoRemover() })
                            BotaoTv("Cancelar", { confirmar = false }, Modifier.focusRequester(foco), destaque = true)
                        }
                    }
                }
            }
        }
    }
}

/** Com mais alunas que isto, o foco começa no teclado; com menos, na primeira aluna. */
private const val POUCAS_ALUNAS = 8

/** Adicionar aluna, passo 1: escolher quem. Teclado próprio à esquerda, para buscar com o controle remoto (D59). */
@Composable
fun TelaEscolherAluna(
    alunas: List<OpcaoAluna>,
    mensagem: String?,
    aoEscolher: (OpcaoAluna) -> Unit,
    aoVoltar: () -> Unit,
    buscaInicial: String = "",
) {
    var texto by rememberSaveable { mutableStateOf(buscaInicial) }
    val lista = remember(alunas, texto) { BuscaNome.filtrar(alunas, texto) { it.nome } }
    val acesas = remember(alunas, texto) { BuscaNome.proximasLetras(alunas, texto) { it.nome } }
    val foco = remember { PrimeiroFoco() }
    val noTeclado = alunas.size > POUCAS_ALUNAS
    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Topo("Adicionar aluna · quem é?", aoVoltar)
            if (mensagem != null) FaixaMensagem(mensagem, Cores.Problema)
            if (alunas.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("Todas as alunas ativas já estão nesta aula.", color = Cores.TextoSuave, fontSize = 20.sp)
                }
            } else {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    TecladoBusca(texto, acesas, { texto = it }, if (noTeclado) foco else null)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "${lista.size} ${if (lista.size == 1) "aluna" else "alunas"}",
                            color = Cores.TextoSuave, fontSize = 17.sp,
                        )
                        LazyVerticalGrid(GridCells.Fixed(2), Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(lista, key = { _, a -> a.id }) { i, a ->
                                Escolha(if (i == 0 && !noTeclado) Modifier.primeiroFoco(foco) else Modifier, { aoEscolher(a) }) {
                                    AvatarTv(a.nome, a.fotoUrl, 44.dp)
                                    Text(a.nome, color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Letras em ordem alfabética; as que não levam a nenhuma aluna ficam apagadas. */
@Composable
private fun TecladoBusca(texto: String, acesas: Set<Char>, aoMudar: (String) -> Unit, foco: PrimeiroFoco?) {
    val primeira = ('A'..'Z').firstOrNull { it in acesas }
    // A letra que recebe o primeiro foco não muda enquanto se digita.
    val letraDoFoco = remember { primeira ?: 'A' }
    Column(Modifier.width(366.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.fillMaxWidth().height(52.dp).background(Cores.Superficie, RoundedCornerShape(12.dp))
                .border(BorderStroke(2.dp, if (texto.isEmpty()) Cores.Borda else Cores.Rosa), RoundedCornerShape(12.dp)).padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (texto.isEmpty()) Text("Nome ou sobrenome", color = Cores.TextoSuave, fontSize = 18.sp)
            else Text(texto.replace(' ', '\u00A0') + "▏", color = Cores.Texto, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        ('A'..'Z').chunked(6).forEach { linha ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                linha.forEach { l ->
                    Tecla("$l", if (foco != null && l == letraDoFoco) Modifier.primeiroFoco(foco) else Modifier, acesa = l in acesas) { aoMudar(texto + l) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tecla("espaço", Modifier, 118, acesa = texto.isNotEmpty() && !texto.endsWith(' ')) { aoMudar("$texto ") }
            Tecla("⌫", Modifier, 118, acesa = texto.isNotEmpty()) { aoMudar(texto.dropLast(1)) }
            Tecla("Limpar", Modifier, 118, acesa = texto.isNotEmpty()) { aoMudar("") }
        }
    }
}

/** Apagada continua recebendo foco, para o controle não pular teclas, mas não faz nada. */
@Composable
private fun Tecla(rotulo: String, modifier: Modifier, largura: Int = 56, acesa: Boolean, aoClicar: () -> Unit) {
    val interacao = remember { MutableInteractionSource() }
    var focada by remember { mutableStateOf(false) }
    Box(
        modifier.size(largura.dp, 50.dp)
            .background(if (focada && acesa) Cores.Rosa else if (acesa) Cores.Superficie else Cores.Fundo, RoundedCornerShape(10.dp))
            .border(BorderStroke(if (focada) 3.dp else 1.dp, if (focada) Color.White else Cores.Borda.copy(alpha = if (acesa) 1f else 0.4f)), RoundedCornerShape(10.dp))
            .onFocusChanged { focada = it.isFocused }
            .clickable(interactionSource = interacao, indication = null) { if (acesa) aoClicar() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            rotulo, fontSize = if (rotulo.length > 1) 16.sp else 21.sp, fontWeight = FontWeight.Bold,
            color = if (!acesa) Cores.Apagado.copy(alpha = 0.6f) else if (focada) Cores.Fundo else Cores.Texto,
        )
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
    val foco = remember { PrimeiroFoco() }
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
                val colunas = LayoutTv.colunasPulseiras(opcoes.size)
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val altura = LayoutTv.alturaLinha(maxHeight.value - 2f, linhasDaGrade(opcoes.size, colunas), 12f, 120f, 200f)
                    val f = altura / 120f
                    LazyVerticalGrid(GridCells.Fixed(colunas), Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(opcoes, key = { it.id }) { p ->
                            val i = opcoes.indexOf(p)
                            Escolha(
                                Modifier.height(altura.dp).then(if (i == 0) Modifier.primeiroFoco(foco) else Modifier),
                                { aoEscolher(p) },
                                vertical = true,
                                borda = if (p.ligada) Cores.Ok else Cores.Borda,
                            ) {
                                Text("${p.numero}", color = Cores.Texto, fontSize = (42 * f).sp, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    when {
                                        p.ligada && i == 0 -> "mais perto"
                                        p.ligada -> "ligada"
                                        p.idAtual != null -> p.idAtual.takeLast(8)
                                        p.semId -> "sem ID"
                                        else -> "desligada"
                                    },
                                    color = when { p.ligada -> Cores.Ok; p.semId -> Cores.Alerta; else -> Cores.TextoSuave },
                                    fontSize = (16 * f).coerceAtMost(22f).sp, maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun linhasDaGrade(n: Int, colunas: Int): Int = (n + colunas - 1) / colunas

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
    var focado by remember { mutableStateOf(false) }
    val m = modifier.fillMaxWidth()
        .background(if (focado) Cores.Rosa.copy(alpha = 0.18f) else Cores.Fundo, RoundedCornerShape(14.dp))
        .border(BorderStroke(if (focado) 3.dp else 2.dp, if (focado) Color.White else borda), RoundedCornerShape(14.dp))
        .onFocusChanged { focado = it.isFocused }.clickable(interactionSource = interacao, indication = null, onClick = aoClicar)
        .padding(12.dp)
    if (vertical) {
        Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { conteudo() }
    } else {
        Row(m.height(64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { conteudo() }
    }
}

/** Menu da TV (botão Menu na tela antes da aula). */
@Composable
fun TelaMenu(
    aoConfiguracoes: () -> Unit,
    aoTesteSinal: () -> Unit,
    aoSimulador: () -> Unit,
    aoVoltar: () -> Unit,
    versao: String,
    /** ex.: "Versão 0.4.1 pronta para instalar", "Baixando 0.4.1… 40%", "App atualizado". */
    situacaoAtualizacao: String = "",
    aoAtualizar: (() -> Unit)? = null,
    aoProcurarAtualizacao: (() -> Unit)? = null,
    /** Criar aula avulsa (D39); null quando a sala não está livre. */
    aoAulaAvulsa: (() -> Unit)? = null,
) {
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
                if (aoAulaAvulsa != null) BotaoTv("+ Aula avulsa", aoAulaAvulsa)
                BotaoTv("Teste de sinal", aoTesteSinal)
                BotaoTv("Configurações", aoConfiguracoes)
                BotaoTv("Simulador", aoSimulador)
            }
            if (situacaoAtualizacao.isNotEmpty() || aoAtualizar != null || aoProcurarAtualizacao != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(situacaoAtualizacao, color = Cores.TextoSuave, fontSize = 16.sp)
                    if (aoAtualizar != null) BotaoTv("⬆  Instalar atualização", aoAtualizar, destaque = true)
                    else if (aoProcurarAtualizacao != null) BotaoTv("Procurar atualização", aoProcurarAtualizacao)
                }
            }
            Text(versao, color = Cores.Apagado, fontSize = 14.sp, modifier = Modifier.width(600.dp), textAlign = TextAlign.Center)
        }
    }
}

// ------------------------------------------------------------- aula da vez com o dia

/** Uma aula da faixa do dia, ao lado da aula da vez. */
data class AulaDoDia(
    val hora: String,
    val tipo: String,
    val alunas: Int,
    val vagas: Int,
    /** Passada: duração real ("52 min"). Próxima: "abre às 07:45" ou "trancada". */
    val detalhe: String,
    val passada: Boolean,
    val zona: Zona? = null,
    val id: String = "",
    /** Finalizada e ainda no horário previsto: dá para retomar ou recomeçar (D30). */
    val reabrivel: Boolean = false,
    /** Passada que foi mesmo feita (finalizada). Agendada que passou do horário: não aconteceu. */
    val feita: Boolean = true,
)

/**
 * Antes da aula (SPEC → TV da sala → 1): a aula da vez no centro, com zona-alvo, alunas
 * vinculadas, pulseiras livres e um único botão, Iniciar aula. À esquerda as aulas que já
 * aconteceram hoje e à direita as próximas (pedido do Rodrigo, mockup aprovado).
 */
@Composable
fun TelaPreAula(
    ui: PreAulaUi,
    aoIniciar: () -> Unit,
    aoAdicionar: () -> Unit,
    aoMenu: () -> Unit,
    /** Tocar no card: trocar a pulseira ou tirar a aluna da aula. */
    aoTocarAluna: ((AlunaPreAula) -> Unit)? = null,
    /** Versão nova já baixada, ex.: "0.4.1" (D29). */
    atualizacao: String? = null,
    aoAtualizar: () -> Unit = {},
    /** Tocar numa aula feita hoje: resultado da turma (D41) e, no horário, retomar ou recomeçar (D30). */
    aoTocarAulaDia: ((AulaDoDia) -> Unit)? = null,
    /** Criar aula avulsa (D39). */
    aoAulaAvulsa: () -> Unit = {},
) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(ui.podeIniciar, ui.titulo) { runCatching { foco.requestFocus() } }
    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("slimfit", color = Cores.Rosa, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(ui.data, color = Cores.TextoSuave, fontSize = 17.sp, modifier = Modifier.weight(1f))
                if (atualizacao != null) BotaoTv("⬆  Atualizar para $atualizacao", aoAtualizar, destaque = true)
                if (ui.podeAvulsa) BotaoTv("+ Aula avulsa", aoAulaAvulsa)
                BotaoTv("Menu", aoMenu)
            }
            if (ui.semAluna.isNotEmpty()) {
                FaixaMensagem("⚠  ${LayoutTv.semAluna(ui.semAluna)} — toque em Adicionar aluna")
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ColunaDia("Hoje", ui.anteriores, "Nenhuma aula antes desta", Modifier.width(210.dp).fillMaxHeight(), aoTocarAulaDia)
                // Aula da vez
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .background(Cores.Superficie, RoundedCornerShape(18.dp))
                        .border(BorderStroke(2.dp, Cores.Rosa), RoundedCornerShape(18.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("AULA DA VEZ", color = Cores.Rosa, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                            Text(ui.titulo ?: "Nenhuma aula agora", color = Cores.Texto, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(ui.situacao, color = Cores.TextoSuave, fontSize = 15.sp, maxLines = 1)
                        }
                        ui.zonaAlvo?.let { z ->
                            Box(Modifier.background(Cores.zona(z), RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 6.dp)) {
                                Text("ZONA-ALVO Z${z.numero} · ${z.rotulo}", color = Cores.Fundo, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                    if (ui.titulo != null) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Alunas na aula", color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${ui.alunas.size} de ${ui.vagas}", color = Cores.TextoSuave, fontSize = 17.sp)
                    }
                    if (ui.alunas.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text(
                                if (ui.titulo == null) (if (ui.podeAvulsa) "Quando houver aula, ela aparece aqui sozinha. Para um evento fora do horário, use Aula avulsa." else "Quando houver aula, ela aparece aqui sozinha.") else "Nenhuma aluna ainda. Elas entram pelo app, pela gestão ou pelo botão Adicionar aluna.",
                                color = Cores.TextoSuave, fontSize = 16.sp, textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        val curtos = LayoutTv.nomesCurtos(ui.alunas.map { it.nome })
                        val colunas = LayoutTv.colunasPreAula(ui.alunas.size)
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                            val altura = LayoutTv.alturaLinha(maxHeight.value - 2f, linhasDaGrade(ui.alunas.size, colunas), 8f, 72f, if (colunas == 2) 108f else 72f)
                            LazyVerticalGrid(GridCells.Fixed(colunas), Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(ui.alunas, key = { _, a -> a.numero }) { i, a -> CartaoAlunaPre(a, curtos[i], altura, aoTocarAluna?.let { f -> { f(a) } }) }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Pulseiras livres", color = Cores.TextoSuave, fontSize = 13.sp)
                            Text(if (ui.pulseirasLivres.isEmpty()) "—" else LayoutTv.faixas(ui.pulseirasLivres), color = Cores.Texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        if (ui.podeAdicionar) BotaoTv("+ Adicionar aluna", aoAdicionar)
                        if (ui.podeIniciar) {
                            BotaoTv("▶  Iniciar aula", aoIniciar, Modifier.width(200.dp).height(56.dp).focusRequester(foco), destaque = true)
                        } else {
                            Box(Modifier.width(200.dp).height(46.dp).background(Color(0xFF27272A), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                Text("Iniciar aula", color = Cores.Apagado, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                ColunaDia("Próximas", ui.proximas, "Última aula do dia", Modifier.width(210.dp).fillMaxHeight())
            }
            Text(ui.rodape, color = Cores.TextoSuave, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ColunaDia(titulo: String, aulas: List<AulaDoDia>, vazio: String, modifier: Modifier, aoTocar: ((AulaDoDia) -> Unit)? = null) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(titulo, color = Cores.TextoSuave, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (aulas.isEmpty()) Text(vazio, color = Cores.TextoSuave, fontSize = 14.sp)
        aulas.forEach { a -> CartaoAulaDia(a, if (a.passada && a.feita && a.id.isNotEmpty() && aoTocar != null) ({ aoTocar(a) }) else null) }
    }
}

@Composable
private fun CartaoAulaDia(a: AulaDoDia, aoClicar: (() -> Unit)? = null) {
    val apagado = a.passada && aoClicar == null
    val interacao = remember { MutableInteractionSource() }
    var focado by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().background(if (focado) Cores.Rosa.copy(alpha = 0.18f) else Cores.Superficie.copy(alpha = if (apagado) 0.6f else 1f), RoundedCornerShape(14.dp))
            .border(BorderStroke(if (focado) 3.dp else 1.dp, if (focado) Color.White else Cores.Borda), RoundedCornerShape(14.dp))
            .then(if (aoClicar != null) Modifier.onFocusChanged { focado = it.isFocused }.clickable(interactionSource = interacao, indication = null, onClick = aoClicar) else Modifier)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(a.hora, color = if (apagado) Cores.TextoSuave else Cores.Texto, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            if (a.passada && a.feita) Text("✓ feita", color = Cores.Ok, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            else if (!a.passada) a.zona?.let { z -> Box(Modifier.size(12.dp).background(Cores.zona(z), CircleShape)) }
        }
        Text(a.tipo, color = Cores.TextoSuave, fontSize = 15.sp, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${a.alunas}/${a.vagas}", color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("alunas", color = Cores.TextoSuave, fontSize = 13.sp)
        }
        Text(if (a.passada && !a.feita) "não aconteceu" else a.detalhe, color = if (a.passada) Cores.TextoSuave else Cores.Alerta, fontSize = 13.sp)
        if (aoClicar != null) Text(if (a.reabrivel) "ver resultado · retomar" else "ver resultado ›", color = Cores.Rosa, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Aula finalizada que ainda está no horário previsto (D30): retomar com os totais ou
 * recomeçar do zero. As duas pedem confirmação.
 */
@Composable
fun TelaReabrirAula(
    titulo: String,
    mensagem: String?,
    ocupado: Boolean,
    aoRetomar: () -> Unit,
    aoRecomecar: () -> Unit,
    aoVoltar: () -> Unit,
) {
    val foco = remember { FocusRequester() }
    var escolha by remember { mutableStateOf<Boolean?>(null) } // false = retomar, true = recomeçar
    LaunchedEffect(escolha) { runCatching { foco.requestFocus() } }
    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Topo("Aula finalizada", aoVoltar)
            if (mensagem != null) FaixaMensagem(mensagem, Cores.Problema)
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.width(760.dp).background(Cores.Superficie, RoundedCornerShape(18.dp)).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Text(titulo, color = Cores.Texto, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    when (escolha) {
                        null -> {
                            Text("Ainda está no horário desta aula. O que você quer fazer?", color = Cores.TextoSuave, fontSize = 18.sp, textAlign = TextAlign.Center)
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                BotaoTv("Retomar aula", { escolha = false }, Modifier.focusRequester(foco), destaque = true)
                                BotaoTv("Recomeçar do zero", { escolha = true })
                            }
                        }
                        false -> {
                            Text(
                                "A aula volta para a tela ao vivo com os pontos, calorias e minutos de cada aluna. O cronômetro continua do início.",
                                color = Cores.Texto, fontSize = 18.sp, textAlign = TextAlign.Center,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                BotaoTv(if (ocupado) "Retomando…" else "Sim, retomar", { if (!ocupado) aoRetomar() }, Modifier.focusRequester(foco), destaque = true)
                                BotaoTv("Cancelar", { escolha = null })
                            }
                        }
                        true -> {
                            Text(
                                "Zera pontos, calorias e minutos de todas as alunas e apaga os batimentos desta aula. As alunas e as pulseiras continuam vinculadas.",
                                color = Cores.Texto, fontSize = 18.sp, textAlign = TextAlign.Center,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                BotaoTv(if (ocupado) "Recomeçando…" else "Sim, recomeçar do zero", { if (!ocupado) aoRecomecar() })
                                BotaoTv("Cancelar", { escolha = null }, Modifier.focusRequester(foco), destaque = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------- aula avulsa (D39)

data class OpcaoTipoAula(val id: String, val nome: String, val zona: Zona)

/** Durações oferecidas para a aula avulsa; 50 já vem marcada. */
val DURACOES_AVULSA = listOf(30, 45, 50, 60)

/**
 * Aula avulsa: a professora escolhe o tipo (a zona-alvo vem dele) e a duração;
 * a aula começa agora e vira a aula da vez da sala.
 */
@Composable
fun TelaAulaAvulsa(
    tipos: List<OpcaoTipoAula>?,
    mensagem: String?,
    ocupado: Boolean,
    aoCriar: (tipoId: String, duracaoMin: Int) -> Unit,
    aoVoltar: () -> Unit,
) {
    var tipo by remember(tipos) { mutableStateOf(tipos?.firstOrNull()?.id) }
    var duracao by remember { mutableStateOf(50) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(tipos) { runCatching { foco.requestFocus() } }
    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Topo("Aula avulsa", aoVoltar)
            if (mensagem != null) FaixaMensagem(mensagem, Cores.Problema)
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.width(900.dp).background(Cores.Superficie, RoundedCornerShape(18.dp)).padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("Começa agora, fora do horário da grade. As alunas entram pelo app ou pelo botão Adicionar aluna.", color = Cores.TextoSuave, fontSize = 16.sp)
                    Text("Tipo de aula", color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    when {
                        tipos == null -> Text("Carregando…", color = Cores.TextoSuave, fontSize = 16.sp)
                        tipos.isEmpty() -> Text("—", color = Cores.TextoSuave, fontSize = 16.sp)
                        else -> LazyVerticalGrid(GridCells.Fixed(3), Modifier.heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(tipos, key = { it.id }) { t ->
                                Escolha(
                                    "${t.nome} · Z${t.zona.numero}", t.id == tipo, { tipo = t.id },
                                    Modifier.fillMaxWidth().then(if (t.id == tipos.first().id) Modifier.focusRequester(foco) else Modifier),
                                    cor = Cores.zona(t.zona),
                                )
                            }
                        }
                    }
                    Text("Duração", color = Cores.Texto, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (m in DURACOES_AVULSA) Escolha("$m min", m == duracao, { duracao = m }, Modifier.width(130.dp))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        val t = tipo
                        BotaoTv(
                            if (ocupado) "Criando…" else "▶  Criar aula agora",
                            { if (!ocupado && t != null) aoCriar(t, duracao) },
                            Modifier.width(260.dp),
                            destaque = t != null,
                        )
                    }
                }
            }
        }
    }
}

/** Opção selecionável (tipo ou duração): marcada fica preenchida; foco com borda branca. */
@Composable
private fun Escolha(texto: String, marcada: Boolean, aoClicar: () -> Unit, modifier: Modifier = Modifier, cor: Color = Cores.Rosa) {
    val interacao = remember { MutableInteractionSource() }
    var focado by remember { mutableStateOf(false) }
    val forma = RoundedCornerShape(12.dp)
    Box(
        modifier.height(50.dp).clip(forma)
            .background(if (marcada) cor else Color(0xFF27272A))
            .border(if (focado) 3.dp else 2.dp, if (focado) Color.White else if (marcada) cor else Cores.Borda, forma)
            .onFocusChanged { focado = it.isFocused }.clickable(interactionSource = interacao, indication = null, onClick = aoClicar)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            (if (marcada) "✓  " else "") + texto, color = if (marcada) Cores.Fundo else Cores.Texto,
            fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

// ------------------------------------------------------------- resultado da aula (D41)

data class LinhaResultadoUi(
    val posicao: Int,
    val nome: String,
    val fotoUrl: String?,
    val pulseira: Int,
    val pontos: Int,
    val kcal: Int,
    val minAlvo: Int,
    val minAtivos: Int,
)

/** Quem fez uma aula já realizada hoje, com os números de cada aluna, por posição. */
@Composable
fun TelaResultadoAula(
    titulo: String,
    detalhe: String,
    zonaAlvo: Zona?,
    linhas: List<LinhaResultadoUi>?,
    aviso: String?,
    aoReabrir: (() -> Unit)?,
    aoVoltar: () -> Unit,
) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("slimfit", color = Cores.Rosa, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Column(Modifier.weight(1f)) {
                    Text(titulo, color = Cores.Texto, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (detalhe.isNotEmpty()) Text(detalhe, color = Cores.TextoSuave, fontSize = 14.sp, maxLines = 1)
                }
                if (aoReabrir != null) BotaoTv("↻ Retomar ou recomeçar", aoReabrir)
                BotaoTv("← Voltar", aoVoltar, Modifier.focusRequester(foco), destaque = true)
            }
            if (aviso != null) FaixaMensagem(aviso)
            val alvo = zonaAlvo?.let { "MIN Z${it.numero}" } ?: "MIN ALVO"
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Cabecalho("", Modifier.width(56.dp))
                Cabecalho("ALUNA", Modifier.weight(1f))
                Cabecalho("PULSEIRA", Modifier.width(90.dp))
                Cabecalho("PONTOS", Modifier.width(100.dp))
                Cabecalho("KCAL", Modifier.width(100.dp))
                Cabecalho(alvo, Modifier.width(100.dp))
                Cabecalho("MIN ATIVOS", Modifier.width(110.dp))
            }
            when {
                linhas == null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("Carregando…", color = Cores.TextoSuave, fontSize = 18.sp)
                }
                linhas.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("Nenhuma aluna fez esta aula.", color = Cores.TextoSuave, fontSize = 18.sp)
                }
                else -> BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                    val altura = LayoutTv.alturaLinha(maxHeight.value - 2f, linhas.size, 6f, 54f, 84f)
                    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        itensLista(linhas, key = { it.pulseira }) { l -> LinhaResultado(l, altura) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Cabecalho(texto: String, modifier: Modifier) {
    Text(texto, color = Cores.TextoSuave, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = modifier, textAlign = if (texto == "ALUNA") TextAlign.Start else TextAlign.End)
}

@Composable
private fun LinhaResultado(l: LinhaResultadoUi, altura: Float) {
    val f = (altura / 54f).coerceIn(1f, 1.35f)
    val podio = l.posicao <= 3 && l.pontos > 0
    Row(
        Modifier.fillMaxWidth().height(altura.dp)
            .background(if (podio) Cores.Rosa.copy(alpha = 0.14f) else Cores.Superficie, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${l.posicao}º", color = if (podio) Cores.Rosa else Cores.Texto, fontSize = (22 * f).sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(56.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AvatarTv(l.nome, l.fotoUrl, (38 * f).dp)
            Text(l.nome, color = Cores.Texto, fontSize = (18 * f).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Numero("#${l.pulseira}", Modifier.width(90.dp), f, Cores.TextoSuave)
        Numero("${l.pontos}", Modifier.width(100.dp), f)
        Numero("${l.kcal}", Modifier.width(100.dp), f)
        Numero("${l.minAlvo}", Modifier.width(100.dp), f)
        Numero("${l.minAtivos}", Modifier.width(110.dp), f)
    }
}

@Composable
private fun Numero(texto: String, modifier: Modifier, f: Float, cor: Color = Cores.Texto) {
    Text(texto, color = cor, fontSize = (20 * f).sp, fontWeight = FontWeight.ExtraBold, modifier = modifier, textAlign = TextAlign.End)
}
