'use client';
import { startTransition, useActionState } from 'react';
import { Campo, classeCampo } from '@/components/ui';
import { adiarMedidas, salvarMedidas } from './actions';
import { comRede } from '@/lib/semRede';

function Medida({ rotulo, nome, unidade, exemplo, valor }: { rotulo: string; nome: string; unidade: string; exemplo: string; valor: string }) {
  return (
    <label className="block min-w-0 text-sm font-semibold">
      {rotulo}
      <span className="mt-1.5 flex h-16 items-center gap-2 rounded-2xl border border-borda bg-superficie px-4 focus-within:border-rosa">
        <input
          name={nome} required inputMode="decimal" autoComplete="off" placeholder={exemplo} defaultValue={valor}
          className="w-full min-w-0 bg-transparent text-2xl font-bold outline-none placeholder:text-zinc-600"
        />
        <span className="text-suave">{unidade}</span>
      </span>
    </label>
  );
}

export function FormularioMedidas({ peso, altura, nascimento, sexo }: { peso: string; altura: string; nascimento: boolean; sexo: boolean }) {
  const [estado, salvar, enviando] = useActionState(comRede(salvarMedidas), undefined);
  return (
    <form
      className="group flex flex-1 flex-col gap-5"
      onSubmit={(e) => {
        // Envia sem o React limpar os campos quando dá erro.
        e.preventDefault();
        const dados = new FormData(e.currentTarget);
        startTransition(() => salvar(dados));
      }}
    >
      <div className="grid grid-cols-2 gap-3">
        <Medida rotulo="Peso" nome="peso_kg" unidade="kg" exemplo="61,5" valor={peso} />
        <Medida rotulo="Altura" nome="altura_cm" unidade="cm" exemplo="165" valor={altura} />
      </div>
      {nascimento && (
        <Campo rotulo="Data de nascimento" dica="Depois de salva, só a professora muda.">
          <input name="nascimento" type="date" required autoComplete="bday" className={classeCampo} />
        </Campo>
      )}
      {sexo && (
        <Campo rotulo="Sexo" dica="Usado no cálculo de calorias.">
          <select name="sexo" required defaultValue="" className={classeCampo}>
            <option value="" disabled>Escolha</option>
            <option value="F">Feminino</option>
            <option value="M">Masculino</option>
          </select>
        </Campo>
      )}
      <p className="rounded-2xl bg-superficie px-4 py-3 text-sm">Só você e a equipe veem seu peso e sua altura. Eles não aparecem na TV.</p>
      <div className="mt-auto flex flex-col gap-1">
        {estado?.erro && <p role="alert" className="mb-2 rounded-2xl bg-red-950 px-4 py-3 text-sm font-semibold text-red-300">{estado.erro}</p>}
        <button type="submit" disabled={enviando} className="h-14 rounded-2xl bg-rosa text-lg font-bold text-white disabled:opacity-60 group-has-[:invalid]:opacity-50">
          {enviando ? 'Salvando…' : 'Salvar e continuar'}
        </button>
        <button type="button" disabled={enviando} onClick={() => startTransition(() => adiarMedidas())} className="h-12 text-sm font-semibold text-suave">
          Agora não
        </button>
      </div>
    </form>
  );
}
