import { FormAcao } from '@/components/formulario';
import { Campo, classeCampo } from '@/components/ui';
import { resumoCodigo, type Conferencia } from '@/lib/linkAcesso';
import { supabaseAdmin, temChaveServico } from '@/lib/supabase/admin';
import { confirmarAcesso } from './actions';

export const dynamic = 'force-dynamic';
export const metadata = { referrer: 'no-referrer' as const, robots: { index: false } };

/**
 * Destino do link de acesso gerado na gestão. Pede dados que só a dona do cadastro deve saber (D61), sem dizer de quem
 * é o link. Abrir a página não gasta nada: a prévia do WhatsApp abre o endereço sozinha.
 */
export default async function Confirmar({ searchParams }: { searchParams: Promise<{ c?: string }> }) {
  const { c } = await searchParams;
  const codigo = typeof c === 'string' ? c : '';
  let situacao: Conferencia['situacao'] | 'falha' = 'invalido';
  if (codigo) {
    const { data, error } = temChaveServico()
      ? await supabaseAdmin().rpc('servico_conferir_link', { p_hash: resumoCodigo(codigo) })
      : { data: null, error: true };
    situacao = error ? 'falha' : (data as Conferencia).situacao;
  }
  return (
    <main className="mx-auto flex min-h-dvh max-w-sm flex-col justify-center gap-8 px-6">
      <div>
        <p className="text-2xl font-bold text-rosa">slimfit</p>
        <h1 className="mt-2 text-3xl font-bold">{situacao === 'valido' ? 'Confirme que é você' : 'Link de acesso'}</h1>
        <p className="mt-2 text-suave">
          {situacao === 'valido'
            ? 'Use os mesmos dados do seu cadastro na academia. Depois você cria a sua senha.'
            : situacao === 'bloqueado'
              ? 'Este link foi bloqueado depois de 5 tentativas erradas. Peça um novo na recepção da SlimFit e confira o seu cadastro.'
              : situacao === 'falha'
                ? 'Não consegui abrir o link agora. Tente de novo em instantes.'
                : 'Este link expirou ou já foi usado. Peça um novo na recepção da SlimFit.'}
        </p>
      </div>
      {situacao === 'valido' && (
        <FormAcao acao={confirmarAcesso.bind(null, codigo)} rotulo="Continuar" rotuloEnviando="Conferindo…" className="flex flex-col gap-4" largo manter>
          <Campo rotulo="Data de nascimento">
            <input name="nascimento" type="date" autoComplete="bday" required className={classeCampo} />
          </Campo>
          <Campo rotulo="4 últimos números do seu celular">
            <input name="final" inputMode="numeric" pattern="[0-9]{4}" maxLength={4} title="4 números" autoComplete="off" required className={classeCampo} />
          </Campo>
        </FormAcao>
      )}
    </main>
  );
}
