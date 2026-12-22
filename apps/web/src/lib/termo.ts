/** Termo de consentimento LGPD (D45): tipos, textos de situação e o rascunho inicial. Sem React, para testar. */

export type SituacaoTermo = 'sem_termo' | 'pendente' | 'aceito' | 'revogado';
export type OrigemTermo = 'app' | 'papel' | 'equipe';

/** Retorno de `meu_termo` (app da aluna). */
export type MeuTermo = {
  situacao: SituacaoTermo;
  exigido: boolean;
  versao: number | null;
  resumo: string | null;
  texto: string | null;
  publicado_em: string | null;
  menor: boolean;
  sem_nascimento: boolean;
  ultima_acao: 'aceito' | 'revogado' | null;
  ultima_origem: OrigemTermo | null;
  ultima_em: string | null;
  ultima_versao: number | null;
  exclusao_pedida_em: string | null;
};

/** Uma linha de `gestao_termos`. */
export type TermoAluna = {
  usuario_id: string;
  situacao: SituacaoTermo;
  em: string | null;
  versao: number | null;
  origem: OrigemTermo | null;
  responsavel: string | null;
  registrado_por: string | null;
  exclusao_pedida_em: string | null;
};

/** Cookie do "Agora não": guarda a versão adiada, para o termo não abrir a cada visita. */
export const COOKIE_DEPOIS = 'termo_depois';

/** Ela não pode vincular pulseira? Mesma regra do gatilho no banco. */
export const termoBloqueia = (t: Pick<MeuTermo, 'situacao' | 'exigido'> | null) =>
  t?.situacao === 'revogado' || (t?.situacao === 'pendente' && t.exigido);

/** Abre o termo sozinho? Só para quem ainda não respondeu esta versão nem adiou. */
export const termoAbreSozinho = (t: Pick<MeuTermo, 'situacao' | 'versao'> | null, adiada: string | undefined) =>
  t?.situacao === 'pendente' && adiada !== String(t.versao);

export type Bloco = { tipo: 'titulo' | 'paragrafo'; texto: string } | { tipo: 'lista'; itens: string[] };

/** Formatação simples do texto: "## " é título, "- " é item de lista, o resto é parágrafo. */
export function blocosDoTermo(texto: string): Bloco[] {
  const blocos: Bloco[] = [];
  for (const linha of texto.split(/\r?\n/).map((l) => l.trim())) {
    if (!linha) continue;
    if (linha.startsWith('## ')) blocos.push({ tipo: 'titulo', texto: linha.slice(3) });
    else if (linha.startsWith('- ')) {
      const ultimo = blocos.at(-1);
      if (ultimo?.tipo === 'lista') ultimo.itens.push(linha.slice(2));
      else blocos.push({ tipo: 'lista', itens: [linha.slice(2)] });
    } else blocos.push({ tipo: 'paragrafo', texto: linha });
  }
  return blocos;
}

export const temLacuna = (t: string) => t.includes('[PREENCHER');

// Rascunho para o advogado revisar. Nada disto aparece para as alunas antes de o admin publicar.
export const RASCUNHO_RESUMO = `- A pulseira mede seus batimentos durante a aula para mostrar sua zona de esforço, calorias e pontos.
- Seu nome, sua foto, seus batimentos e sua posição aparecem na TV da sala, para toda a turma. Depois da aula, quem participou vê no app o ranking com nome, foto, pontos e calorias.
- Você pode treinar sem a pulseira, e pode mudar de ideia quando quiser no Perfil do app.`;

export const RASCUNHO_TEXTO = `## Quem cuida dos seus dados
[PREENCHER razão social], CNPJ [PREENCHER], endereço [PREENCHER], é a controladora dos dados. Contato para assuntos de privacidade: [PREENCHER nome e e-mail ou telefone].

## Que dados usamos
- Cadastro: nome, e-mail, foto, data de nascimento, sexo, peso e altura.
- Dados de saúde: frequência cardíaca durante a aula e o que calculamos com ela (zona de esforço, calorias, pontos e minutos em cada zona).
- Participação: aulas feitas, pulseira usada, posição na turma e nos rankings.

## Para que usamos
- Mostrar o seu esforço na TV durante a aula e avisar a professora quando ele estiver muito alto.
- Montar o resumo da sua aula, o seu histórico e os rankings da academia.

## O que aparece para outras pessoas
Durante a aula, a TV da sala mostra para toda a turma seu nome, foto, batimentos, zona, calorias, pontos e posição. Se o seu cartão for aberto na TV, ele também mostra idade, frequência máxima, aulas no mês e recorde. Depois da aula, quem participou dela vê no aplicativo o ranking da turma: primeiro nome com a inicial do sobrenome, foto, pontos, calorias e posição, sem os batimentos. As professoras e a administração veem o seu cadastro e os seus resultados.

## Com quem compartilhamos
Não vendemos os seus dados. Eles ficam guardados em serviços contratados de hospedagem e banco de dados em nuvem: [PREENCHER fornecedores e país onde os dados ficam].

## Por quanto tempo guardamos
Enquanto você for aluna e por [PREENCHER prazo] depois, ou até você pedir a exclusão.

## Seus direitos
Você pode pedir para ver, corrigir ou apagar seus dados e saber com quem foram compartilhados. Pode também retirar esta autorização a qualquer momento, no Perfil do app ou na recepção, sem custo. A retirada vale dali em diante; os dados já guardados são apagados se você pedir.

## Se você não autorizar
Você continua treinando normalmente, só que sem a pulseira.

## Importante
A pulseira não é um equipamento médico e não substitui avaliação de saúde. Se sentir mal-estar, pare e avise a professora.`;
