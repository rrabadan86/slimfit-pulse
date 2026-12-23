package br.com.slimfit.pulse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.slimfit.pulse.tela.BuscaNome
import br.com.slimfit.pulse.tela.LayoutTv

/** Metade rosa à esquerda, com o assunto; o que se escolhe fica à direita, no preto. */
@Composable
private fun LadoRosa(largura: Int, conteudo: @Composable ColumnScope.() -> Unit) = NaCor(Cores.Fundo) {
    Column(Modifier.width(largura.dp).fillMaxHeight().background(Cores.Rosa).padding(36.dp), content = conteudo)
}

/** Uma aluna para escolher: a foto grande e o nome embaixo. */
@Composable
private fun EscolhaAluna(a: OpcaoAluna, tamanho: Float, letra: Float, modifier: Modifier, comSobrenome: Boolean, aoClicar: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Tocavel(aoClicar, modifier.size(tamanho.dp), (tamanho / 2).dp) { AvatarTv(a.nome, a.fotoUrl, tamanho.dp) }
        Txt(primeiroNome(a.nome), letra, Modifier.padding(top = 10.dp), peso = Pesado, entrelinha = 1.1f)
        if (comSobrenome) Txt(a.nome.trim().substringAfter(' ', ""), letra * 0.78f, cor = Cores.TextoSuave, peso = MeioNegrito, entrelinha = 1.15f)
    }
}

/** Uma pulseira ligou perto da TV (D88): primeiro quem costuma vir neste horário. */
@Composable
fun TelaDeQuem(
    numero: Int,
    /** null = parou de mandar batimento. */
    bpm: Int?,
    /** null = carregando. */
    alunas: List<OpcaoAluna>?,
    /** ex.: "7h". */
    hora: String,
    mensagem: String?,
    aoEscolher: (OpcaoAluna) -> Unit,
    aoBuscar: () -> Unit,
    aoVoltar: () -> Unit,
) = PranchetaTv {
    val foco = remember { PrimeiroFoco() }
    val focoBuscar = remember { FocusRequester() }
    Row(Modifier.fillMaxSize()) {
        LadoRosa(500) {
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(400.dp).align(Alignment.CenterHorizontally)) {
                val volta = rememberBatida(bpm ?: 75)
                if (bpm != null) Box(Modifier.fillMaxSize().onda(volta, Cores.Fundo, ate = 1.35f))
                Box(Modifier.fillMaxSize().then(if (bpm != null) Modifier.batendo(volta) else Modifier).background(Cores.Fundo, CircleShape), contentAlignment = Alignment.Center) {
                    Titulo("$numero", letraNoCirculo(numero, 400f), cor = Color.White)
                }
            }
            Txt(bpm?.let { "$it bpm" } ?: "Sem batimento", 44f, Modifier.align(Alignment.CenterHorizontally).padding(top = 32.dp), peso = Pesado)
            Txt(if (bpm != null) "ligou agora, perto da TV" else "a pulseira parou de mandar", 24f, Modifier.align(Alignment.CenterHorizontally), peso = MeioNegrito)
            Spacer(Modifier.weight(1f))
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 56.dp, end = 56.dp, top = 40.dp, bottom = 38.dp)) {
            Titulo("De quem é?", 72f, entrelinha = 1.05f)
            Txt(if (alunas?.any { it.vezes > 0 } == true) "Quem costuma vir às $hora aparece primeiro" else "Em ordem alfabética", 24f, Modifier.padding(top = 4.dp), cor = Cores.TextoSuave, peso = MeioNegrito)
            if (mensagem != null) Recado(mensagem, Modifier.padding(top = 12.dp), Cores.Problema)
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.SpaceEvenly) {
                when {
                    alunas == null -> Txt("Carregando…", 26f, cor = Cores.TextoSuave)
                    alunas.isEmpty() -> Txt("Todas as alunas ativas já estão nesta aula.", 26f, cor = Cores.TextoSuave, linhas = 2)
                    else -> alunas.take(6).chunked(3).forEachIndexed { l, linha ->
                        Row(Modifier.fillMaxWidth()) {
                            linha.forEachIndexed { k, a ->
                                Box(Modifier.weight(1f).entra((l * 3 + k) * 60)) {
                                    EscolhaAluna(a, if (mensagem != null) 120f else 144f, 26f, if (l + k == 0) Modifier.primeiroFoco(foco) else Modifier, comSobrenome = linha.size > 1 && alunas.count { primeiroNome(it.nome) == primeiroNome(a.nome) } > 1) { aoEscolher(a) }
                                }
                            }
                            repeat(3 - linha.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            LaunchedEffect(alunas?.isEmpty()) { if (alunas == null || alunas.isEmpty()) runCatching { focoBuscar.requestFocus() } }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                BotaoTv("Buscar outra aluna", aoBuscar, Modifier.focusRequester(focoBuscar))
                BotaoTv("Voltar", aoVoltar)
            }
        }
    }
}

/** Com mais alunas que isto, o foco começa no teclado; com menos, na primeira aluna. */
private const val POUCAS_ALUNAS = 8

/** Escolher uma aluna pelo nome. Teclado próprio à esquerda, para buscar com o controle remoto (D59). */
@Composable
fun TelaEscolherAluna(
    alunas: List<OpcaoAluna>,
    mensagem: String?,
    aoEscolher: (OpcaoAluna) -> Unit,
    aoVoltar: () -> Unit,
    buscaInicial: String = "",
    titulo: String = "Quem vai entrar na aula?",
    vazio: String = "Todas as alunas ativas já estão nesta aula.",
) = PranchetaTv {
    var texto by rememberSaveable { mutableStateOf(buscaInicial) }
    val lista = remember(alunas, texto) { BuscaNome.filtrar(alunas, texto) { it.nome } }
    val acesas = remember(alunas, texto) { BuscaNome.proximasLetras(alunas, texto) { it.nome } }
    val foco = remember { PrimeiroFoco() }
    val noTeclado = alunas.size > POUCAS_ALUNAS
    Row(Modifier.fillMaxSize()) {
        LadoRosa(500) {
            Txt(titulo, 24f, peso = MeioNegrito)
            Box(Modifier.fillMaxWidth().height(92.dp).padding(top = 6.dp), contentAlignment = Alignment.CenterStart) {
                if (texto.isEmpty()) Txt("Nome ou sobrenome", 34f, cor = Cores.Fundo.copy(alpha = 0.55f))
                else TituloQueCabe(texto.lowercase().replaceFirstChar { it.uppercase() }.replace(' ', '\u00A0'), 62f, minimo = 0.4f)
            }
            Box(Modifier.fillMaxWidth().height(6.dp).background(Cores.Fundo, RoundedCornerShape(3.dp)))
            Spacer(Modifier.weight(1f))
            Teclado(texto, acesas, { texto = it }, foco.takeIf { noTeclado })
            Spacer(Modifier.weight(1f))
            BotaoTv("Voltar", aoVoltar, if (alunas.isEmpty()) Modifier.primeiroFocoSeVazia() else Modifier, estilo = Estilo.CONTORNO)
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 40.dp, end = 40.dp, top = 38.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (alunas.isNotEmpty()) Txt(if (lista.size == 1) "1 aluna" else "${lista.size} alunas", 28f, Modifier.padding(start = 10.dp), peso = Pesado)
            if (mensagem != null) Recado(mensagem, cor = Cores.Problema)
            if (alunas.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Txt(vazio, 26f, cor = Cores.TextoSuave, linhas = 3, alinhar = TextAlign.Center) }
            else LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 14.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(lista, key = { _, a -> a.id }) { i, a ->
                    EscolhaAluna(a, 122f, 23f, if (i == 0 && !noTeclado) Modifier.primeiroFoco(foco) else Modifier, comSobrenome = true) { aoEscolher(a) }
                }
            }
        }
    }
}

/** Lista ainda vazia (carregando): o foco fica em Voltar, sem gastar o primeiro foco da tela. */
@Composable
private fun Modifier.primeiroFocoSeVazia(): Modifier {
    val f = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { f.requestFocus() } }
    return focusRequester(f)
}

/** Letras em ordem alfabética; as que não levam a nenhuma aluna ficam apagadas. */
@Composable
private fun Teclado(texto: String, acesas: Set<Char>, aoMudar: (String) -> Unit, foco: PrimeiroFoco?) {
    // A letra que recebe o primeiro foco não muda enquanto se digita.
    val letraDoFoco = remember(foco != null) { ('A'..'Z').firstOrNull { it in acesas } ?: 'A' }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ('A'..'Z').chunked(6).forEach { linha ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                linha.forEach { l ->
                    Tecla("$l", Modifier.weight(1f).then(if (foco != null && l == letraDoFoco) Modifier.primeiroFoco(foco) else Modifier), acesa = l in acesas) { aoMudar(texto + l) }
                }
                if (linha.size < 6) {
                    Tecla("espaço", Modifier.weight(2.12f), acesa = texto.isNotEmpty() && !texto.endsWith(' ')) { aoMudar("$texto ") }
                    Tecla("apagar", Modifier.weight(2.12f), acesa = texto.isNotEmpty()) { aoMudar(texto.dropLast(1)) }
                }
            }
        }
    }
}

/** Apagada continua recebendo foco, para o controle não pular teclas, mas não faz nada. */
@Composable
private fun Tecla(rotulo: String, modifier: Modifier, acesa: Boolean, aoClicar: () -> Unit) =
    Tocavel({ if (acesa) aoClicar() }, modifier.height(62.dp), 18.dp) {
        Box(Modifier.matchParentSize().background(if (acesa) Cores.Fundo else Cores.Fundo.copy(alpha = 0.14f), RoundedCornerShape(18.dp)))
        Txt(rotulo, if (rotulo.length > 1) 20f else 27f, Modifier.align(Alignment.Center), cor = if (acesa) Color.White else Cores.Fundo.copy(alpha = 0.55f), peso = Pesado)
    }

/** A aluna e a pulseira se encontram: ela vê que está na aula (D88). OK ou Voltar passam adiante antes do tempo. */
@Composable
fun TelaPronta(nome: String, fotoUrl: String?, numero: Int, frase: String, aoFechar: () -> Unit) = PranchetaTv {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    Tocavel(aoFechar, Modifier.fillMaxSize().focusRequester(foco), 0.dp, corFoco = Color.Transparent) {
        CirculoAbrindo(Cores.Rosa)
        val batida = rememberBatida(75)
        NaCor(Cores.Fundo) {
            Row(Modifier.align(Alignment.TopCenter).offset(y = 72.dp), horizontalArrangement = Arrangement.spacedBy((-36).dp)) {
                Box(Modifier.vemDoLado((-900).dp, 250, 700)) { FotoComBorda(nome, fotoUrl, 340f, 14f, Cores.Fundo, Modifier.batendo(batida)) }
                Box(Modifier.size(340.dp).vemDoLado(900.dp, 250, 700).background(Cores.Fundo, CircleShape), contentAlignment = Alignment.Center) { Titulo("$numero", letraNoCirculo(numero, 340f), cor = Color.White) }
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp).width(1160.dp).entra(850, de = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TituloQueCabe("Oi, ${primeiroNome(nome)}!", 118f, alinhar = TextAlign.Center)
                Txt(frase, 36f, Modifier.padding(top = 12.dp))
            }
        }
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
) = PranchetaTv {
    val foco = remember { FocusRequester() }
    var confirmar by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    val (situacao, dica) = when {
        aluna.semId -> "sem sensor" to "Esta pulseira ainda não tem sensor cadastrado e não vai mandar batimento. Troque a pulseira ou vincule o sensor em Pulseiras."
        aluna.comSinal == false -> (aluna.semSinalHaMin?.let { if (it < 1) "sem sinal há menos de 1 min" else "sem sinal há $it min" } ?: "sem sinal") to
            "Peça para ela molhar o sensor e ajustar no braço. Se não voltar, troque a pulseira."
        aluna.comSinal == true -> (aluna.bpm?.let { "$it bpm" } ?: "ligada") to null
        else -> null to null
    }
    Row(Modifier.fillMaxSize()) {
        LadoRosa(500) {
            Spacer(Modifier.weight(1f))
            val semSinal = aluna.semId || aluna.comSinal == false
            Box(Modifier.size(380.dp).align(Alignment.CenterHorizontally)) {
                if (semSinal) Box(Modifier.fillMaxSize().background(Cores.Texto, CircleShape).tracejado(380.dp, 12.dp, Cores.Fundo), contentAlignment = Alignment.Center) { Box(Modifier.alpha(0.5f)) { AvatarTv(aluna.nome, aluna.fotoUrl, 356.dp) } }
                else FotoComBorda(aluna.nome, aluna.fotoUrl, 380f, 14f, Cores.Fundo, aluna.bpm?.let { Modifier.batendo(rememberBatida(it)) } ?: Modifier)
            }
            Spacer(Modifier.weight(1f))
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 56.dp, vertical = 48.dp)) {
            if (mensagem != null) Recado(mensagem, cor = Cores.Problema)
            Spacer(Modifier.weight(1f))
            TituloQueCabe(primeiroNome(aluna.nome), 96f)
            aluna.nome.trim().substringAfter(' ', "").takeIf { it.isNotEmpty() }?.let { Txt(it, 30f, cor = Cores.TextoSuave, peso = MeioNegrito) }
            Txt("Pulseira ${aluna.numero}" + (situacao?.let { ", $it" } ?: ""), 34f, Modifier.padding(top = 18.dp), cor = if (dica != null) Cores.Alerta else Cores.Texto)
            if (dica != null) Txt(dica, 26f, Modifier.padding(top = 12.dp), cor = Cores.TextoSuave, peso = MeioNegrito, linhas = 4, entrelinha = 1.3f)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                BotaoTv("Trocar a pulseira", { if (!ocupado) aoTrocar() }, Modifier.focusRequester(foco), destaque = true, altura = 66.dp, letra = 22f)
                BotaoTv("Voltar", aoVoltar, altura = 66.dp, letra = 22f)
            }
            // Dois toques para tirar; sair do botão desfaz a pergunta.
            BotaoTv(
                if (ocupado) "Tirando…" else if (confirmar) "Confirmar: tirar da aula" else "Tirar da aula",
                { if (!ocupado) { if (confirmar) aoRemover() else confirmar = true } },
                Modifier.padding(top = 18.dp).onFocusChanged { if (!it.hasFocus) confirmar = false }, aviso = confirmar, altura = 66.dp, letra = 22f,
            )
        }
    }
}

/**
 * Escolher a pulseira de uma aluna ou, em Pulseiras, o número de um sensor.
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
) = PranchetaTv {
    val foco = remember { PrimeiroFoco() }
    Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 38.dp)) {
        TopoTv(titulo) {
            if (aoSerDeAluna != null) BotaoTv("É de uma aluna", aoSerDeAluna)
            BotaoTv("Voltar", aoVoltar, if (opcoes.isEmpty()) Modifier.primeiroFocoSeVazia() else Modifier)
        }
        Txt(dica, 24f, Modifier.padding(top = 10.dp), cor = Cores.TextoSuave, peso = MeioNegrito, linhas = 2)
        if (mensagem != null) Recado(mensagem, Modifier.padding(top = 14.dp), Cores.Problema)
        if (opcoes.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Txt("Nenhuma pulseira livre.", 28f, cor = Cores.TextoSuave) }
        else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
            val (colunas, cabe) = LayoutTv.circulos(opcoes.size, maxWidth.value, maxHeight.value - 24f, 40f, 22f, 190f, minColunas = 4)
            val tamanho = cabe.coerceAtLeast(110f)
            LazyVerticalGrid(
                GridCells.Fixed(colunas), Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
            ) {
                itemsIndexed(opcoes, key = { _, p -> p.id }) { i, p ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        val perto = p.ligada && i == 0
                        Tocavel({ aoEscolher(p) }, Modifier.size(tamanho.dp).then(if (i == 0) Modifier.primeiroFoco(foco) else Modifier), (tamanho / 2).dp) {
                            val fundo = if (perto) Modifier.background(Cores.Rosa, CircleShape) else if (p.ligada) Modifier.background(Color.White, CircleShape).padding(6.dp).background(Cores.Ligada, CircleShape) else Modifier.tracejado(tamanho.dp, 4.dp, Cores.Borda)
                            Box(Modifier.fillMaxSize().then(fundo), contentAlignment = Alignment.Center) {
                                Titulo("${p.numero}", letraNoCirculo(p.numero, tamanho * 0.8f), cor = if (perto) Cores.Fundo else if (p.ligada) Color.White else Cores.Apagado)
                            }
                        }
                        Txt(
                            when {
                                p.propria -> if (p.ligada) "sensor dela" else "dela, desligado"
                                perto -> "mais perto"
                                p.ligada -> "ligada"
                                p.idAtual != null -> p.idAtual.takeLast(8)
                                p.semId -> "sem sensor"
                                else -> "desligada"
                            },
                            21f, Modifier.padding(top = 10.dp), cor = when { p.ligada -> Cores.Texto; p.semId -> Cores.Alerta; else -> Cores.TextoSuave },
                        )
                    }
                }
            }
        }
    }
}
