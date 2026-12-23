/** Qualidade do sinal da pulseira numa aula ou num período (D73). Tempos em segundos. */
export type Sinal = { com: number; sem: number; est?: number; quedas: number; fim?: number; rssi?: number | null };

export type LeituraSinal = {
  /** % do tempo com sinal, do primeiro sinal em diante; null = nunca chegou sinal. */
  pct: number | null;
  nivel: 'bom' | 'medio' | 'ruim';
  /** O que olhar, em uma linha. */
  detalhe: string;
};

const minutos = (s: number) => (s < 60 ? `${s} s` : `${Math.round(s / 60)} min`);

/** dBm em palavras, com os mesmos limites da TV. */
export function forca(rssi: number | null | undefined): string | null {
  if (rssi == null) return null;
  return `${rssi >= -70 ? 'forte' : rssi >= -82 ? 'médio' : 'fraco'} (${rssi} dBm)`;
}

export function lerSinal(s: Sinal | null | undefined): LeituraSinal | null {
  if (!s) return null;
  if (!s.com) return { pct: null, nivel: 'ruim', detalhe: 'Nenhum sinal na aula: pulseira desligada, sem bateria, longe da TV ou com o sensor errado.' };
  const pct = Math.min(s.sem > 0 ? 99 : 100, Math.round((100 * s.com) / (s.com + s.sem)));
  const partes = [
    s.quedas === 0 ? 'nenhuma queda' : `${s.quedas} ${s.quedas === 1 ? 'queda' : 'quedas'}`,
    s.sem > 0 ? `${minutos(s.sem)} sem sinal${s.est ? ` (${minutos(s.est)} completados por estimativa)` : ''}` : null,
    (s.fim ?? 0) >= 60 ? `parou ${minutos(s.fim!)} antes do fim` : null,
    forca(s.rssi) && `sinal ${forca(s.rssi)}`,
  ].filter(Boolean);
  return { pct, nivel: pct >= 95 ? 'bom' : pct >= 85 ? 'medio' : 'ruim', detalhe: partes.join(' · ') };
}
