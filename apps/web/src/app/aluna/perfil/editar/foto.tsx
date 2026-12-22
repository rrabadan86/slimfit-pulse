'use client';
import { useState, useTransition } from 'react';
import { Avatar } from '@/components/ui';
import { trocarMinhaFoto } from '../actions';

const LADO = 800;

/** Corta no centro e reduz para 800 px: envia rápido no 4G e tira a localização que o celular grava na foto. */
async function reduzir(arquivo: File): Promise<Blob> {
  const url = URL.createObjectURL(arquivo);
  try {
    const img = new Image(); // o <img> já respeita a rotação gravada pela câmera
    img.src = url;
    await img.decode();
    const corte = Math.min(img.naturalWidth, img.naturalHeight);
    const lado = Math.min(LADO, corte);
    const tela = document.createElement('canvas');
    tela.width = tela.height = lado;
    tela.getContext('2d')!.drawImage(img, (img.naturalWidth - corte) / 2, (img.naturalHeight - corte) / 2, corte, corte, 0, 0, lado, lado);
    return await new Promise((ok, falha) => tela.toBlob((b) => (b ? ok(b) : falha(new Error('sem imagem'))), 'image/jpeg', 0.85));
  } finally {
    URL.revokeObjectURL(url);
  }
}

export function MinhaFoto({ nome, url }: { nome: string; url?: string }) {
  const [enviando, iniciar] = useTransition();
  const [msg, setMsg] = useState<{ erro?: string; ok?: string }>();

  function escolher(e: React.ChangeEvent<HTMLInputElement>) {
    const arquivo = e.target.files?.[0];
    e.target.value = ''; // escolher a mesma foto de novo também conta
    if (!arquivo) return;
    setMsg(undefined);
    iniciar(async () => {
      try {
        const form = new FormData();
        form.set('foto', await reduzir(arquivo), 'foto.jpg');
        setMsg(await trocarMinhaFoto(form));
      } catch {
        setMsg({ erro: 'Não consegui ler essa foto. Tente outra.' });
      }
    });
  }

  const botao = (rotulo: string, camera: boolean) => (
    <label className={`flex min-h-12 cursor-pointer items-center justify-center rounded-2xl border border-borda px-3 text-center text-sm font-bold focus-within:border-rosa ${enviando ? 'pointer-events-none opacity-60' : ''}`}>
      {rotulo}
      <input type="file" accept="image/*" capture={camera ? 'user' : undefined} disabled={enviando} onChange={escolher} className="sr-only" />
    </label>
  );

  return (
    <section className="flex flex-col items-center gap-4 rounded-3xl bg-superficie p-5">
      <span className={enviando ? 'animate-pulse' : ''}>
        <Avatar nome={nome} url={url} tamanho={112} />
      </span>
      <div className="grid w-full grid-cols-2 gap-3">
        {botao('Tirar foto', true)}
        {botao('Escolher foto', false)}
      </div>
      <p aria-live="polite" className={`text-center text-sm ${msg?.erro ? 'font-semibold text-red-400' : msg?.ok ? 'font-semibold text-green-400' : 'text-suave'}`}>
        {enviando ? 'Enviando a foto…' : (msg?.erro ?? msg?.ok ?? 'Ela aparece na TV da sala durante a aula.')}
      </p>
    </section>
  );
}
