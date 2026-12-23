/** "Meu sensor" (D66): a TV ouve, a aluna escolhe no celular. Sem React, para testar. */

export type SensorPerto = { id: string; nome: string; fim: string };
export type MeuSensor = { numero: number; nome: string; visto_em: string | null; bateria: number | null; em_aula: boolean };
export type DadosSensor = { meu: MeuSensor | null; tv_ligada: boolean; perto: SensorPerto[] };

/** Nome de cada sensor na lista; o fim do ID entra só quando há dois com o mesmo nome. */
export function nomesDosSensores(perto: SensorPerto[]): { id: string; nome: string; detalhe: string | null }[] {
  const vezes = new Map<string, number>();
  for (const s of perto) vezes.set(s.nome, (vezes.get(s.nome) ?? 0) + 1);
  return perto.map((s) => ({ id: s.id, nome: s.nome, detalhe: vezes.get(s.nome)! > 1 ? `ID termina em ${s.fim}` : null }));
}

/** A TV manda sinal a cada 30 s; com folga, até 90 s conta como "ouvindo agora". */
export const ouvindoAgora = (s: MeuSensor, agora = Date.now()) => !!s.visto_em && agora - Date.parse(s.visto_em) < 90_000;

/** Mensagens do banco em texto para a aluna. */
export function erroSensor(msg: string | undefined): string {
  if (msg && /não está mais ouvindo/.test(msg)) return 'A TV parou de ouvir esse sensor. Ajuste no corpo, chegue perto da TV e escolha de novo.';
  if (msg && /já é o número/.test(msg)) return 'Esse sensor já está cadastrado. Se for o seu, fale com a professora.';
  if (msg && /numa aula/.test(msg)) return 'Seu sensor está numa aula. Troque a pulseira na aula ou espere ela terminar.';
  return 'Não deu certo. Tente de novo.';
}
