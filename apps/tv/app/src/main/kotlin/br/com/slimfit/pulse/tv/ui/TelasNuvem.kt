package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Configurações: login da TV (D11/D27) e qual TV é esta (receptor da sala). */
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
) = PranchetaTv {
    var email by rememberSaveable { mutableStateOf("") }
    var senha by rememberSaveable { mutableStateOf("") }
    val foco = remember { FocusRequester() }
    val focoVoltar = remember { FocusRequester() }
    // Sem login, começa no e-mail; sem sala escolhida, na primeira TV; pronta, em Voltar.
    LaunchedEffect(ui.conectadaComo == null, pronta, ui.receptores.isEmpty()) { runCatching { if (pronta && ui.conectadaComo != null) focoVoltar.requestFocus() else foco.requestFocus() } }
    Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 34.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        TopoTv("Configurações") {
            if (!espelho) BotaoTv("Pulseiras", { aoAbrirMenu(ItemMenu.PULSEIRAS) })
            if (pronta) BotaoTv("Voltar", { aoAbrirMenu(ItemMenu.INICIO) }, Modifier.focusRequester(focoVoltar))
        }
        if (ui.erro != null) Recado(ui.erro, cor = Cores.Problema)
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Painel(Modifier.weight(1.1f).fillMaxHeight()) {
                Txt("Login da TV", 30f, peso = Pesado)
                when {
                    !ui.servidorConfigurado -> Txt("Este APK foi gerado sem o endereço do servidor. Gere de novo com o local.properties preenchido (README → TV).", 21f, cor = Cores.Alerta, linhas = 4)
                    ui.conectadaComo != null -> {
                        TituloQueCabe(ui.conectadaComo, 28f, largo = false)
                        Txt("A TV fica conectada mesmo se desligar.", 20f, cor = Cores.TextoSuave, peso = MeioNegrito, linhas = 2)
                        Spacer(Modifier.weight(1f))
                        BotaoTv("Sair deste login", aoSair, if (!pronta && ui.receptores.isEmpty()) Modifier.focusRequester(foco) else Modifier)
                    }
                    else -> {
                        Txt("Use o login exclusivo da TV (perfil professora), criado no Supabase.", 20f, cor = Cores.TextoSuave, peso = MeioNegrito, linhas = 2)
                        CampoTv("E-mail", email, { email = it.trim() }, Modifier.focusRequester(foco), KeyboardType.Email)
                        CampoTv("Senha", senha, { senha = it }, senha = true)
                        BotaoTv(if (ui.carregando) "Entrando…" else "Entrar", { if (!ui.carregando) aoEntrar(email, senha) }, destaque = true)
                    }
                }
            }
            Painel(Modifier.weight(1f).fillMaxHeight()) {
                Txt("Qual TV é esta", 30f, peso = Pesado)
                if (ui.conectadaComo == null) {
                    Txt("Faça o login primeiro.", 20f, cor = Cores.TextoSuave, peso = MeioNegrito)
                } else if (ui.receptores.isEmpty()) {
                    Txt(if (ui.carregando) "Carregando…" else "Nenhum receptor cadastrado no banco.", 20f, cor = Cores.TextoSuave, peso = MeioNegrito, linhas = 2)
                } else {
                    ui.receptores.forEachIndexed { i, r ->
                        val atual = r.id == ui.receptorAtual
                        BotaoTv(
                            "${r.nome}, ${r.sala}" + if (r.espelho) ", espelho" else "", { aoEscolherReceptor(r.id) },
                            Modifier.fillMaxWidth().then(if (i == 0 && !pronta) Modifier.focusRequester(foco) else Modifier), destaque = atual,
                        )
                    }
                    if (ui.receptorAtual != null) Txt(if (espelho) "Pronto: esta TV mostra a aula da TV principal da sala." else "Pronto: a TV já mostra a aula da vez desta sala.", 20f, cor = Cores.Ok, peso = MeioNegrito, linhas = 2)
                }
                Spacer(Modifier.weight(1f))
                if (!espelho) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BotaoTv("Aula de teste", aoTesteSinal)
                    BotaoTv("Simulador", aoSimulador)
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Txt(listOf(ui.versao, situacaoAtualizacao).filter { it.isNotEmpty() }.joinToString(". "), 19f, Modifier.weight(1f), cor = Cores.TextoSuave, peso = MeioNegrito, linhas = 2)
            if (aoAtualizar != null) BotaoTv("Instalar atualização", aoAtualizar, destaque = true)
            else if (aoProcurarAtualizacao != null) BotaoTv("Procurar atualização", aoProcurarAtualizacao)
        }
    }
}

@Composable
private fun Painel(modifier: Modifier = Modifier, conteudo: @Composable ColumnScope.() -> Unit) =
    Column(modifier.background(Cores.Superficie, RoundedCornerShape(28.dp)).padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = conteudo)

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
        label = { Txt(rotulo, 18f, peso = MeioNegrito) }, textStyle = LocalTextStyle.current.copy(fontSize = 20.sp),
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
) = PranchetaTv {
    val foco = remember { FocusRequester() }
    var escolha by remember { mutableStateOf<Boolean?>(null) } // false = retomar, true = recomeçar
    LaunchedEffect(escolha) { runCatching { foco.requestFocus() } }
    Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (mensagem != null) Recado(mensagem, cor = Cores.Problema)
        Spacer(Modifier.weight(1f))
        Txt(titulo.replace(" · ", ", "), 30f, cor = Cores.TextoSuave)
        Titulo(when (escolha) { null -> "Aula finalizada"; false -> "Retomar a aula?"; true -> "Recomeçar do zero?" }, 88f, Modifier.padding(top = 10.dp), entrelinha = 1.1f)
        Txt(
            when (escolha) {
                null -> "Ainda está no horário desta aula. O que você quer fazer?"
                false -> "A aula volta para a tela ao vivo com os pontos, calorias e minutos de cada aluna. O cronômetro continua do início."
                true -> "Zera pontos, calorias e minutos de todas as alunas e apaga os batimentos desta aula. As alunas e as pulseiras continuam vinculadas."
            },
            27f, Modifier.padding(top = 18.dp).width(940.dp), cor = Cores.TextoSuave, peso = MeioNegrito, linhas = 4, alinhar = TextAlign.Center, entrelinha = 1.35f,
        )
        Row(Modifier.padding(top = 40.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            when (escolha) {
                null -> {
                    BotaoTv("Retomar aula", { escolha = false }, Modifier.focusRequester(foco), destaque = true, altura = 66.dp)
                    BotaoTv("Recomeçar do zero", { escolha = true }, altura = 66.dp)
                    BotaoTv("Voltar", aoVoltar, altura = 66.dp)
                }
                false -> {
                    BotaoTv(if (ocupado) "Retomando…" else "Sim, retomar", { if (!ocupado) aoRetomar() }, Modifier.focusRequester(foco), destaque = true, altura = 66.dp)
                    BotaoTv("Cancelar", { escolha = null }, altura = 66.dp)
                }
                true -> {
                    BotaoTv(if (ocupado) "Recomeçando…" else "Sim, recomeçar do zero", { if (!ocupado) aoRecomecar() }, altura = 66.dp)
                    BotaoTv("Cancelar", { escolha = null }, Modifier.focusRequester(foco), destaque = true, altura = 66.dp)
                }
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

/**
 * Aula avulsa (D39): a professora escolhe o tipo (a zona-alvo vem dele) e a duração;
 * a aula começa agora e vira a aula da vez da sala.
 */
@Composable
fun TelaAulaAvulsa(
    tipos: List<OpcaoTipoAula>?,
    mensagem: String?,
    ocupado: Boolean,
    aoCriar: (tipoId: String, duracaoMin: Int) -> Unit,
    aoVoltar: () -> Unit,
) = PranchetaTv {
    var tipo by remember(tipos) { mutableStateOf(tipos?.firstOrNull()?.id) }
    var duracao by remember { mutableStateOf(50) }
    val foco = remember { PrimeiroFoco() }
    val focoVoltar = remember { FocusRequester() }
    // Descer sempre leva ao passo seguinte: do tipo à duração marcada, e dela a Criar, nunca a Voltar.
    val focoDuracao = remember { FocusRequester() }
    val focoCriar = remember { FocusRequester() }
    LaunchedEffect(tipos.isNullOrEmpty()) { if (tipos.isNullOrEmpty()) runCatching { focoVoltar.requestFocus() } }
    Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 40.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Column {
            TituloQueCabe("Qual aula começa agora?", 64f)
            Txt("Fora do horário da grade. As alunas entram pelo app, pela pulseira ou por Adicionar aluna.", 24f, Modifier.padding(top = 8.dp), cor = Cores.TextoSuave, peso = MeioNegrito, linhas = 2)
        }
        if (mensagem != null) Recado(mensagem, cor = Cores.Problema)
        if (tipos.isNullOrEmpty()) Txt(if (tipos == null) "Carregando…" else "Nenhum tipo de aula cadastrado na gestão.", 28f, cor = Cores.TextoSuave)
        else {
            // Até três por linha; acima de seis, os cartões rolam.
            val linhas = (tipos.size + 2) / 3
            LazyVerticalGrid(
                GridCells.Fixed(tipos.size.coerceIn(1, 3)), Modifier.fillMaxWidth().height(if (linhas == 1) 266.dp else 290.dp), contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(tipos, key = { it.id }) { t ->
                    val marcado = t.id == tipo
                    Tocavel({ tipo = t.id }, Modifier.height(if (linhas == 1) 250.dp else 130.dp).then(if (t.id == tipos.first().id) Modifier.primeiroFoco(foco) else Modifier).focusProperties { if (tipos.indexOf(t) / 3 == linhas - 1) down = focoDuracao }) {
                        Column(Modifier.fillMaxSize().background(if (marcado) Cores.zona(t.zona) else Cores.Superficie, RoundedCornerShape(28.dp)).padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            NaCor(if (marcado) Cores.Fundo else Cores.Texto) {
                                TituloQueCabe(t.nome, if (linhas == 1) 50f else 34f, minimo = 0.4f)
                                Txt("Alvo na zona ${t.zona.numero}", if (linhas == 1) 26f else 21f, cor = if (marcado) Cores.Fundo else Cores.zona(t.zona))
                            }
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (m in DURACOES_AVULSA) BotaoTv("$m min", { duracao = m }, Modifier.focusProperties { if (tipo != null) down = focoCriar }.then(if (m == duracao) Modifier.focusRequester(focoDuracao) else Modifier), estilo = if (m == duracao) Estilo.MARCADO else Estilo.LINHA, altura = 66.dp, letra = 23f)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val t = tipo
            if (t != null) BotaoTv(if (ocupado) "Criando…" else "Criar aula agora", { if (!ocupado) aoCriar(t, duracao) }, Modifier.focusRequester(focoCriar), destaque = true, altura = 66.dp, letra = 23f)
            BotaoTv("Voltar", aoVoltar, Modifier.focusRequester(focoVoltar), altura = 66.dp, letra = 23f)
        }
    }
}
