'use client';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import { Campo, classeArquivo, classeCampo } from '@/components/ui';
import { supabaseNavegador } from '@/lib/supabase/client';
import { caminhoApk, enviarApk, formatarTamanho, lerNomeApk } from '@/lib/versoes';
import { registrarVersao } from './actions';

async function resumoSha256(arquivo: File): Promise<string> {
  const h = await crypto.subtle.digest('SHA-256', await arquivo.arrayBuffer());
  return [...new Uint8Array(h)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

/** Envia o APK direto para o bucket (pode ter dezenas de MB) e depois registra a versão. */
export function EnviarVersao({ academiaId, ultimoCodigo }: { academiaId: string; ultimoCodigo: number }) {
  const router = useRouter();
  const [arquivo, setArquivo] = useState<File | null>(null);
  const [versao, setVersao] = useState('');
  const [codigo, setCodigo] = useState('');
  const [notas, setNotas] = useState('');
  const [etapa, setEtapa] = useState<string | null>(null);
  const [erro, setErro] = useState<string | null>(null);
  const [ok, setOk] = useState<string | null>(null);

  function escolher(f: File | null) {
    setArquivo(f);
    setErro(null);
    setOk(null);
    const lido = f ? lerNomeApk(f.name) : null;
    if (lido) {
      setVersao(lido.versao);
      setCodigo(String(lido.versionCode));
    }
  }

  async function publicar(e: React.FormEvent) {
    e.preventDefault();
    setErro(null);
    setOk(null);
    if (!arquivo) return setErro('Escolha o arquivo .apk.');
    if (!arquivo.name.toLowerCase().endsWith('.apk')) return setErro('O arquivo precisa ser um .apk.');
    const versionCode = Number(codigo);
    if (!/^\d+\.\d+\.\d+$/.test(versao)) return setErro('Versão no formato 1.2.3.');
    if (!Number.isInteger(versionCode) || versionCode <= 0) return setErro('Número da versão inválido.');
    if (versionCode <= ultimoCodigo) return setErro(`O número precisa ser maior que ${ultimoCodigo} (o da última versão publicada).`);
    try {
      setEtapa('Conferindo o arquivo…');
      const sha256 = await resumoSha256(arquivo);
      setEtapa(`Enviando ${formatarTamanho(arquivo.size)}…`);
      const caminho = caminhoApk(academiaId, versionCode, versao);
      const sb = supabaseNavegador();
      const pasta = sb.storage.from('apps-tv');
      const falha = await enviarApk({
        enviar: async () => (await pasta.upload(caminho, arquivo, { contentType: 'application/vnd.android.package-archive', upsert: false })).error,
        registrada: async () => {
          const { data, error } = await sb.from('versoes_tv').select('id').eq('version_code', versionCode).limit(1);
          return error ? null : data.length > 0;
        },
        apagar: async () => (await pasta.remove([caminho])).error,
      });
      if (falha) return setErro(falha);
      setEtapa('Publicando…');
      // Com a página aberta desde antes de uma atualização da gestão, este passo não existe mais no servidor.
      const r = await registrarVersao({ versao, versionCode, caminho, tamanhoBytes: arquivo.size, sha256, notas: notas || undefined }).catch(() => null);
      if (!r) return setErro('O arquivo foi enviado, mas a versão não foi publicada. Recarregue a página (F5) e publique de novo.');
      if (r.erro) return setErro(r.erro);
      setOk(r.ok ?? 'Publicada.');
      setArquivo(null);
      setNotas('');
      router.refresh();
    } catch (x) {
      setErro(x instanceof Error ? x.message : 'Erro inesperado');
    } finally {
      setEtapa(null);
    }
  }

  return (
    <form onSubmit={publicar} className="flex flex-col gap-5">
      <Campo rotulo="Arquivo do app (.apk)" dica="Use o APK assinado gerado para a TV, por exemplo slimfit-pulse-tv-0.4.1-v9.apk.">
        <input type="file" accept=".apk,application/vnd.android.package-archive" onChange={(e) => escolher(e.target.files?.[0] ?? null)} className={classeArquivo} />
      </Campo>
      <div className="grid gap-5 sm:grid-cols-2">
        <Campo rotulo="Versão" dica="Lida do nome do arquivo.">
          <input value={versao} onChange={(e) => setVersao(e.target.value.trim())} placeholder="ex.: 0.4.1" className={classeCampo} />
        </Campo>
        <Campo rotulo="Número da versão" dica={`Maior que ${ultimoCodigo}.`}>
          <input value={codigo} onChange={(e) => setCodigo(e.target.value.replace(/\D/g, ''))} inputMode="numeric" placeholder="ex.: 9" className={classeCampo} />
        </Campo>
      </div>
      <Campo rotulo="O que mudou (opcional)">
        <textarea value={notas} onChange={(e) => setNotas(e.target.value)} rows={3} maxLength={500} className={`${classeCampo} h-auto py-2`} />
      </Campo>
      <div className="flex flex-wrap items-center gap-4">
        <button type="submit" disabled={Boolean(etapa)} className="h-11 rounded-xl bg-rosa px-5 text-sm font-bold text-fundo disabled:opacity-60">
          {etapa ?? 'Publicar versão'}
        </button>
        {erro && <p role="alert" className="text-sm text-red-400">{erro}</p>}
        {ok && <p role="status" className="text-sm text-green-400">{ok}</p>}
      </div>
    </form>
  );
}
