import { Campo, classeCampo } from './ui';

type Valores = { nome?: string | null; altura_cm?: number | string | null; peso_kg?: number | string | null };

const br = (v: number | string | null | undefined) => (v == null ? '' : String(Number(v)).replace('.', ','));

/** Campos que a própria pessoa preenche: editar perfil (D51) e pedido de acesso (D52). */
export function CamposPessoa({ valores = {}, nascimento, sexo }: { valores?: Valores; nascimento?: 'obrigatorio' | 'opcional'; sexo?: boolean }) {
  return (
    <>
      <Campo rotulo="Nome" dica="É como você aparece na TV da sala.">
        <input name="nome" required minLength={2} maxLength={120} autoComplete="name" defaultValue={valores.nome ?? ''} className={classeCampo} />
      </Campo>
      {nascimento && (
        <Campo rotulo="Data de nascimento" dica="Calcula suas zonas de esforço. Depois de salva, só a professora muda.">
          <input name="nascimento" type="date" required={nascimento === 'obrigatorio'} autoComplete="bday" className={classeCampo} />
        </Campo>
      )}
      {sexo && (
        <Campo rotulo="Sexo" dica="Usado no cálculo de calorias.">
          <select name="sexo" defaultValue="" className={classeCampo}>
            <option value="">—</option>
            <option value="F">Feminino</option>
            <option value="M">Masculino</option>
          </select>
        </Campo>
      )}
      <div className="grid grid-cols-2 gap-3">
        <Campo rotulo="Altura (cm)">
          <input name="altura_cm" inputMode="decimal" autoComplete="off" placeholder="165" defaultValue={br(valores.altura_cm)} className={classeCampo} />
        </Campo>
        <Campo rotulo="Peso (kg)">
          <input name="peso_kg" inputMode="decimal" autoComplete="off" placeholder="61,5" defaultValue={br(valores.peso_kg)} className={classeCampo} />
        </Campo>
      </div>
    </>
  );
}
