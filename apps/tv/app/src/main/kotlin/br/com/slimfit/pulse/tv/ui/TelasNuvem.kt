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
    /** TV espelho (D64): só mostra, sem botões nem Pulseiras no menu. */
    val espelho: Boolean = false,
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
    /** É o sensor da própria aluna (D66). */
    val propria: Boolean = false,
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
internal fun FaixaMensagem(texto: String, cor: Color = Cores.Alerta) {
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
    aoAbrirMenu: (ItemMenu) -> Unit,
    /** Falta o login ou a sala: o Início ainda não existe. */
    pronta: Boolean,
    situacaoAtualizacao: String = "",
    /** Versão nova já baixada (D29). */
    aoAtualizar: (() -> Unit)? = null,
    aoProcurarAtualizacao: (() -> Unit)? = null,
    /** Esta TV é espelho (D64): sem Bluetooth, sem Pulseiras nem testes. */
    espelho: Boolean = false,
) {
    var email by rememberSaveable { mutableStateOf("") }
    var senha by rememberSaveable { mutableStateOf("") }
    val foco = remember { FocusRequester() }
    val focoMenu = remember { FocusRequester() }
    MolduraTv(ItemMenu.CONFIGURACOES, aoAbrirMenu, itensDoMenu(pronta, espelho), focoAtual = focoMenu) {
        // Sem login, começa no e-mail; já conectada, no menu.
        LaunchedEffect(ui.conectadaComo == null) { runCatching { if (ui.conectadaComo == null) foco.requestFocus() else focoMenu.requestFocus() } }
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Configurações", color = Cores.Texto, fontSize = 30.sp, fontWeight = FontWeight.Bold)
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
                            BotaoTv((if (atual) "✓  " else "") + "${r.nome} · ${r.sala}" + if (r.espelho) " · espelho" else "", { aoEscolherReceptor(r.id) }, Modifier.fillMaxWidth(), destaque = atual)
                        }
                        if (ui.receptorAtual != null) Text(if (espelho) "Pronto: esta TV mostra a aula da TV principal da sala." else "Pronto: a TV já mostra a aula da vez desta sala.", color = Cores.Ok, fontSize = 15.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    if (!espelho) Text("Ferramentas", color = Cores.TextoSuave, fontSize = 15.sp)
                    if (!espelho) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BotaoTv("Aula de teste", aoTesteSinal)
                        BotaoTv("Simulador", aoSimulador)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(listOf(ui.versao, situacaoAtualizacao).filter { it.isNotEmpty() }.joinToString(" · "), color = Cores.TextoSuave, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 2)
                if (aoAtualizar != null) BotaoTv("⬆  Instalar atualização", aoAtualizar, destaque = true)
                else if (aoProcurarAtualizacao != null) BotaoTv("Procurar atualização", aoProcurarAtualizacao)
            }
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
internal fun CartaoAlunaPre(a: AlunaPreAula, nomeCurto: String, altura: Float, aoClicar: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val interacao = remember { MutableInteractionSource() }
    var focado by remember { mutableStateOf(false) }
    // Tudo cresce junto com a altura que o cartão ganhou (D48).
    val f = (altura / 72f).coerceIn(1f, 1.5f)
    Row(
        modifier.fillMaxWidth().height(altura.dp).background(if (focado) Cores.Rosa.copy(alpha = 0.18f) else Cores.Fundo, RoundedCornerShape(14.dp))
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
                    a.semId -> "sem sensor"
                    a.comSinal == null -> "na aula"
                    a.comSinal -> "● ligada"
                    else -> "sem sinal"
                },
                color = if (a.semId) Cores.Alerta else when (a.comSinal) { null -> Cores.TextoSuave; true -> Cores.Ok; false -> Cores.Alerta },
                fontSize = (16 * f).sp, maxLines = 1,
            )
        }
        Text("${a.numero}", color = Cores.TextoSuave, fontSize = (20 * f).sp, fontWeight = FontWeight.ExtraBold)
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
    PranchetaTv {
        LaunchedEffect(confirmar) { runCatching { foco.requestFocus() } }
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
    titulo: String = "Adicionar aluna · quem é?",
    vazio: String = "Todas as alunas ativas já estão nesta aula.",
) {
    var texto by rememberSaveable { mutableStateOf(buscaInicial) }
    val lista = remember(alunas, texto) { BuscaNome.filtrar(alunas, texto) { it.nome } }
    val acesas = remember(alunas, texto) { BuscaNome.proximasLetras(alunas, texto) { it.nome } }
    val foco = remember { PrimeiroFoco() }
    val noTeclado = alunas.size > POUCAS_ALUNAS
    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Topo(titulo, aoVoltar)
            if (mensagem != null) FaixaMensagem(mensagem, Cores.Problema)
            if (alunas.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(vazio, color = Cores.TextoSuave, fontSize = 20.sp)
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
 * Adicionar aluna, passo 2 (ou dar um número a um sensor, em Pulseiras): escolher a pulseira.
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
    /** "É de uma aluna": o sensor não é do studio (D66). */
    aoSerDeAluna: (() -> Unit)? = null,
) {
    val foco = remember { PrimeiroFoco() }
    PranchetaTv {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Topo(titulo, aoVoltar) { if (aoSerDeAluna != null) BotaoTv("É de uma aluna", aoSerDeAluna) }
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
                                        p.propria -> if (p.ligada) "sensor dela" else "dela · desligado"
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

internal fun linhasDaGrade(n: Int, colunas: Int): Int = (n + colunas - 1) / colunas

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
// ------------------------------------------------------------- aula da vez com o dia

/** Uma aula da faixa do dia, ao lado da aula da vez. */
data class AulaDoDia(
    val hora: String,
    val tipo: String,
    val alunas: Int,
    val vagas: Int,
    /** Passada: duração real ("52 min"). Próxima: "abre 07:45". */
    val detalhe: String,
    val passada: Boolean,
    val zona: Zona? = null,
    val id: String = "",
    /** Finalizada e ainda no horário previsto: dá para retomar ou recomeçar (D30). */
    val reabrivel: Boolean = false,
    /** Passada que foi mesmo feita (finalizada). Agendada que passou do horário: não aconteceu. */
    val feita: Boolean = true,
    /** É a aula mostrada em "Aula da vez". */
    val daVez: Boolean = false,
    /** Em andamento ou com a vinculação aberta. */
    val agora: Boolean = false,
)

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
    PranchetaTv {
        LaunchedEffect(escolha) { runCatching { foco.requestFocus() } }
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
    val foco = remember { PrimeiroFoco() }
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
                                    Modifier.fillMaxWidth().then(if (t.id == tipos.first().id) Modifier.primeiroFoco(foco) else Modifier),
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
