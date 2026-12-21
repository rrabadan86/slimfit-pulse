'use client';
import { useState } from 'react';

export type DadosCard = {
  titulo: string; quando: string; lugar: string; turma: number;
  kcal: number; pontos: number; ativos: number;
  zonas: { zona: number; min: number; fracao: number }[]; zonaAlvo: number;
  foto?: string | null;
};

const ROSA = '#EC4899';
const ZONAS = ['', '#CBD5E1', '#60A5FA', '#4ADE80', '#FB923C', '#DC2626'];
const FONTE = 'Inter, ui-sans-serif, system-ui, sans-serif';

function arredondado(c: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, r: number) {
  c.beginPath();
  c.roundRect(x, y, w, h, r);
  c.fill();
}

/** Desenha o card no formato Story do Instagram (1080×1920). */
export function desenharCard(d: DadosCard, foto: HTMLImageElement | null = null): HTMLCanvasElement {
  const cv = document.createElement('canvas');
  cv.width = 1080;
  cv.height = 1920;
  const c = cv.getContext('2d')!;
  c.fillStyle = '#0B0B0C';
  c.fillRect(0, 0, 1080, 1920);
  c.textAlign = 'center';

  c.fillStyle = ROSA;
  c.font = `800 96px ${FONTE}`;
  c.fillText('slimfit', 540, 220);
  c.fillStyle = '#A1A1AA';
  c.font = `600 40px ${FONTE}`;
  c.fillText(`${d.quando} · ${d.titulo}`, 540, 300);

  c.fillStyle = ROSA;
  arredondado(c, 90, 380, 900, 640, 64);
  // Com foto: lugar à esquerda e foto redonda à direita; sem foto, lugar centralizado.
  const cx = foto ? 345 : 540;
  if (foto) {
    const r = 140, fx = 760, fy = 590;
    c.save();
    c.beginPath();
    c.arc(fx, fy, r, 0, Math.PI * 2);
    c.clip();
    const lado = Math.min(foto.naturalWidth, foto.naturalHeight);
    c.drawImage(foto, (foto.naturalWidth - lado) / 2, (foto.naturalHeight - lado) / 2, lado, lado, fx - r, fy - r, 2 * r, 2 * r);
    c.restore();
    c.strokeStyle = 'rgba(255,255,255,0.85)';
    c.lineWidth = 12;
    c.beginPath();
    c.arc(fx, fy, r, 0, Math.PI * 2);
    c.stroke();
  }
  c.fillStyle = '#FFFFFF';
  c.font = `800 180px ${FONTE}`;
  c.fillText(d.lugar.replace(' lugar', ''), cx, 600);
  c.font = `700 56px ${FONTE}`;
  c.fillText(d.lugar.includes('º') ? 'lugar' : '', cx, 680);
  c.globalAlpha = 0.85;
  c.font = `500 36px ${FONTE}`;
  c.fillText(`de ${d.turma} ${d.turma === 1 ? 'aluna' : 'alunas'}`, cx, 735);
  c.globalAlpha = 1;
  const nums: [number, string][] = [[d.kcal, 'kcal'], [d.pontos, 'pontos'], [d.ativos, 'min ativos']];
  nums.forEach(([v, r], i) => {
    const x = 150 + i * 270;
    c.fillStyle = 'rgba(255,255,255,0.18)';
    arredondado(c, x - 20, 790, 260, 190, 36);
    c.fillStyle = '#FFFFFF';
    c.font = `800 76px ${FONTE}`;
    c.fillText(String(v), x + 110, 885);
    c.font = `500 32px ${FONTE}`;
    c.fillText(r, x + 110, 940);
  });

  c.textAlign = 'left';
  c.fillStyle = '#F4F4F5';
  c.font = `700 48px ${FONTE}`;
  c.fillText('Tempo em cada zona', 90, 1140);
  d.zonas.forEach((z, i) => {
    const y = 1210 + i * 110;
    c.fillStyle = z.zona === d.zonaAlvo ? ROSA : '#A1A1AA';
    c.font = `700 40px ${FONTE}`;
    c.fillText(`Z${z.zona}`, 90, y + 30);
    c.fillStyle = '#1A1A1D';
    arredondado(c, 190, y, 640, 40, 20);
    if (z.min > 0) {
      c.fillStyle = ZONAS[z.zona]!;
      arredondado(c, 190, y, Math.max(40, 640 * z.fracao), 40, 20);
    }
    c.fillStyle = '#F4F4F5';
    c.textAlign = 'right';
    c.font = `600 38px ${FONTE}`;
    c.fillText(`${Math.round(z.min)} min`, 990, y + 32);
    c.textAlign = 'left';
  });

  c.textAlign = 'center';
  c.fillStyle = '#A1A1AA';
  c.font = `500 34px ${FONTE}`;
  c.fillText('#slimfit · treino com monitor cardíaco', 540, 1830);
  return cv;
}

/** Carrega a foto para o canvas; se falhar, o card sai sem foto. */
function carregarImagem(url: string): Promise<HTMLImageElement | null> {
  return new Promise((ok) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => ok(img);
    img.onerror = () => ok(null);
    img.src = url;
  });
}

/** Botão "Compartilhar no Instagram": abre o compartilhamento do celular com a imagem; sem suporte, baixa a imagem. */
export function Compartilhar({ dados }: { dados: DadosCard }) {
  const [msg, setMsg] = useState<string | null>(null);

  async function compartilhar() {
    setMsg(null);
    const foto = dados.foto ? await carregarImagem(dados.foto) : null;
    const blob = await new Promise<Blob | null>((ok) => desenharCard(dados, foto).toBlob(ok, 'image/png'));
    if (!blob) return setMsg('Não deu para gerar a imagem.');
    const arquivo = new File([blob], 'slimfit-aula.png', { type: 'image/png' });
    if (navigator.canShare?.({ files: [arquivo] })) {
      try {
        await navigator.share({ files: [arquivo], title: 'Minha aula na SlimFit' });
      } catch {
        // A aluna fechou o compartilhamento: nada a fazer.
      }
      return;
    }
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = arquivo.name;
    a.click();
    URL.revokeObjectURL(url);
    setMsg('Imagem salva. Abra o Instagram e poste nos Stories.');
  }

  return (
    <div className="flex flex-col gap-2">
      <button type="button" onClick={compartilhar} className="h-14 w-full rounded-2xl bg-rosa text-lg font-bold text-white">
        Compartilhar no Instagram
      </button>
      {msg && <p className="text-center text-sm text-suave">{msg}</p>}
    </div>
  );
}
