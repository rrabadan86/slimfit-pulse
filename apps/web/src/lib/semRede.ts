const SEM_REDE = /failed to fetch|load failed|networkerror|network request failed/i; // Chrome, Safari, Firefox
const SERVIDOR_FORA = /unexpected response/i; // o site reiniciando, por exemplo numa atualização

/** Frase para quando o envio não chegou ao servidor; null se o erro é outro (redirecionamento, versão antiga). */
export function falhaDeEnvio(e: unknown): string | null {
  if (!(e instanceof Error)) return null;
  if (e instanceof TypeError && SEM_REDE.test(e.message)) return 'Sem internet: nada foi salvo. O que você digitou continua aqui; tente de novo.';
  if (SERVIDOR_FORA.test(e.message)) return 'O servidor não respondeu: nada foi salvo. Espere um instante e tente de novo.';
  return null;
}

/** Sem isto, uma queda da internet ao salvar troca a página pela tela de erro e apaga o que foi digitado. */
export function comRede<E extends { erro?: string } | undefined, A>(acao: (estado: E, dados: A) => Promise<E>) {
  return async (estado: E, dados: A): Promise<E> => {
    try {
      return await acao(estado, dados);
    } catch (e) {
      const erro = falhaDeEnvio(e);
      if (!erro) throw e;
      return { erro } as E;
    }
  };
}
