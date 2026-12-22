import { FUSO, diaLocal, num, segundaDaSemana } from './aluna';
import type { DadosVez } from './alunaDados';

/** Saudação da tela Aula (D51), sem React, para testar. */

const partes = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit', hourCycle: 'h23', timeZone: FUSO });
const horaMinuto = (d: Date) => partes.format(d).split(':').map(Number) as [number, number];

export function saudacao(agora: Date) {
  const [h] = horaMinuto(agora);
  if (h >= 5 && h < 12) return 'Bom dia';
  return h >= 12 && h < 18 ? 'Boa tarde' : 'Boa noite';
}

/** "18h" ou "18h30". */
export function horaFalada(iso: string) {
  const [h, m] = horaMinuto(new Date(iso));
  return `${h}h${m ? String(m).padStart(2, '0') : ''}`;
}

/** A linha embaixo do nome: o que mais importa para ela agora. */
export function fraseDoDia(d: Pick<DadosVez, 'estado' | 'aula' | 'pulseiras' | 'ultima' | 'semana'>, agora: Date): string {
  const minha = d.pulseiras.some((p) => p.estado === 'minha');
  if (minha && d.estado === 'em_andamento') return 'Aproveite a aula!';
  if (minha && d.aula) return `Sua aula é hoje às ${horaFalada(d.aula.inicio_previsto)}`;
  if (d.ultima?.status === 'finalizada' && diaLocal(new Date(d.ultima.inicio)) === diaLocal(agora)) return 'Aula concluída, mandou bem!';
  const { aulas } = d.semana;
  if (aulas > 0) {
    const pontos = Math.round(num(d.semana.pontos));
    return [`${aulas} ${aulas === 1 ? 'aula' : 'aulas'} nesta semana`, pontos > 0 && `${pontos} ${pontos === 1 ? 'ponto' : 'pontos'}`].filter(Boolean).join(' · ');
  }
  const diasDesdeSegunda = Math.round((Date.parse(diaLocal(agora)) - Date.parse(segundaDaSemana(agora.toISOString()))) / 86_400_000);
  return diasDesdeSegunda <= 2 ? 'Bora começar a semana?' : 'Ainda dá tempo de treinar nesta semana!';
}
