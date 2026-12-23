/**
 * Política de privacidade pública (D53). Falta revisão jurídica.
 * Preencha aqui os dados da academia; o que estiver `null` aparece marcado na página.
 */
export const DADOS_ACADEMIA: Record<'razaoSocial' | 'cnpj' | 'endereco' | 'contato' | 'prazo' | 'paisServidor', string | null> = {
  razaoSocial: 'Slim Fit Setor Bueno',
  cnpj: '47.599.856/0001-99',
  endereco: 'Rua C235, 847, Setor Nova Suíça, Goiânia',
  /** Nome e e-mail ou telefone da academia para assuntos de privacidade (não use contato pessoal). */
  contato: 'Juliana Rodrigues, slimfit.setorbueno@gmail.com ou (62) 98550-8065',
  /** Ex.: "1 ano". Entra em "por [prazo] depois". */
  prazo: '30 dias',
  /** Cidade e país onde fica a VPS da Hostinger (painel da Hostinger). */
  paisServidor: 'Boston, nos Estados Unidos',
};

const ROTULOS: Record<keyof typeof DADOS_ACADEMIA, string> = {
  razaoSocial: 'razão social',
  cnpj: 'CNPJ',
  endereco: 'endereço',
  contato: 'contato para assuntos de privacidade',
  prazo: 'prazo',
  paisServidor: 'país do servidor',
};

export const ATUALIZADA_EM = '23/12/2026';

export function textoPrivacidade(d: typeof DADOS_ACADEMIA = DADOS_ACADEMIA): string {
  const v = (c: keyof typeof DADOS_ACADEMIA) => d[c] ?? `[a preencher: ${ROTULOS[c]}]`;
  return `O SlimFit Pulse é o aplicativo da academia SlimFit que mostra os batimentos das alunas durante a aula e guarda os resultados de cada uma. Esta página explica que dados ele usa e para quê.

## Quem cuida dos seus dados
${v('razaoSocial')}, CNPJ ${v('cnpj')}, endereço ${v('endereco')}, é a controladora dos dados. Para falar sobre privacidade: ${v('contato')}.

## Que dados usamos
- Cadastro: nome, e-mail, celular, foto, data de nascimento, sexo, peso e altura.
- Dados de saúde: frequência cardíaca durante a aula e o que calculamos com ela (zona de esforço, calorias, pontos e minutos em cada zona).
- Participação: aulas feitas, pulseira usada (ou o seu sensor próprio, se você cadastrar um), posição na turma e nos rankings.
- Acesso: registros técnicos de login, como data, hora e endereço IP.

## Para que usamos
- Mostrar o seu esforço na TV da sala durante a aula e avisar a professora quando ele estiver muito alto.
- Montar o resumo da sua aula, o seu histórico e os rankings da academia.
- Liberar e proteger o seu acesso ao aplicativo. O celular serve para enviar o seu link de acesso pelo WhatsApp e, com a data de nascimento, confirmar que é você.
Os batimentos só são usados com a sua autorização, dada no termo que aparece no aplicativo ou assinada em papel. Para menores de 18 anos, quem assina é a pessoa responsável.

## Entrar com o Google
Se você escolher entrar com o Google, recebemos dele seu nome, seu e-mail e o endereço da sua foto de perfil. Usamos o e-mail para achar o seu cadastro e o nome para preencher o pedido de acesso. Se o seu cadastro estiver sem foto, copiamos a do Google para ele; você pode trocá-la no Perfil do aplicativo. Não temos acesso à sua senha, aos seus e-mails, contatos ou arquivos, e não usamos esses dados para publicidade.
Se você ainda não for cadastrada, a equipe da academia confere o seu pedido. Se ele for recusado, apagamos na hora data de nascimento, sexo, peso e altura, e guardamos nome e e-mail por ${v('prazo')} para o pedido não se repetir.

## O que aparece para outras pessoas
Durante a aula, a TV da sala mostra para toda a turma seu nome, foto, batimentos, zona, calorias, pontos e posição. Se o seu cartão for aberto na TV, ele também mostra idade, frequência máxima, aulas no mês e recorde. Depois da aula, quem participou dela vê no aplicativo o ranking da turma: primeiro nome com a inicial do sobrenome, foto, pontos, calorias e posição, sem os batimentos. As professoras e a administração veem o seu cadastro e os seus resultados.

## Com quem compartilhamos
Não vendemos os seus dados. Para o aplicativo funcionar, eles passam por serviços contratados:
- Supabase: banco de dados, fotos e login, guardados em São Paulo.
- Hostinger: servidor do site, em ${v('paisServidor')}.
- Google: só se você escolher entrar com a conta Google.

## Cookies
Usamos apenas os cookies necessários para manter você conectada e lembrar se você adiou o termo. Não há cookies de publicidade.

## Por quanto tempo guardamos
Enquanto você for aluna e por ${v('prazo')} depois, ou até você pedir a exclusão. Passado esse prazo, apagamos tudo: cadastro, foto, aulas, batimentos, resultados, registro do termo e login.

## Seus direitos
Você pode pedir para ver, corrigir ou apagar seus dados e saber com quem foram compartilhados. No Perfil do aplicativo você corrige foto, nome, altura e peso, retira a autorização dos batimentos e pede a exclusão dos dados. Também pode pedir na recepção, sem custo. Se não ficar satisfeita com a resposta, você pode procurar a Autoridade Nacional de Proteção de Dados (ANPD).

## Mudanças nesta política
Quando algo mudar, atualizamos esta página e a data no começo dela.`;
}
