import { notFound } from 'next/navigation';
import { fcMaxPorIdade, idadeEm } from '@slimfit/shared';
import { FormAcao } from '@/components/formulario';
import { formatarCelular } from '@/lib/celular';
import { Avatar, Campo, Cartao, Selo, Titulo, classeArquivo, classeCampo, Voltar } from '@/components/ui';
import { exigirEquipe } from '@/lib/gestao';
import { temChaveServico } from '@/lib/supabase/admin';
import { supabaseServidor } from '@/lib/supabase/server';
import type { TermoAluna } from '@/lib/termo';
import { AvisoExclusao } from '../../avisoExclusao';
import { CartaoTermo } from './cartaoTermo';
import { enviarFoto, gerarAcesso, salvarPessoa } from '../../actions';
import { urlsDasFotos } from '@/lib/fotos';

/** Cadastro: dados, foto, acesso ao app e termo. Também é o formulário de aluna nova. */
export default async function EditarCadastro({
  params,
  searchParams,
}: {
  params: Promise<{ id: string }>;
  searchParams: Promise<{ criada?: string; limite?: string }>;
}) {
  const eu = await exigirEquipe();
  const { id } = await params;
  const { criada, limite: limiteSalvo } = await searchParams;
  const nova = id === 'nova';
  const sb = await supabaseServidor();
  const { data: p } = nova
    ? { data: null }
    : await sb
        .from('usuarios')
        .select('id, nome, email, celular, perfil, treina, nascimento, sexo, peso_kg, altura_cm, fc_max, fc_max_manual, evo_id, ativo, auth_user_id, foto_url, inativa_desde')
        .eq('id', id)
        .maybeSingle();
  if (!nova && !p) notFound();
  const termo = p?.treina ? (((await sb.rpc('gestao_termos', { p_usuario: id })).data as TermoAluna[] | null)?.[0] ?? null) : null;
  const { data: limite } = nova ? { data: null } : await sb.from('limites_bpm').select('bpm').eq('usuario_id', id).maybeSingle();
  const fotos = await urlsDasFotos([p?.foto_url ?? null]);
  const podeEditar = nova || eu.perfil === 'admin' || p?.perfil === 'aluna';
  const idade = p?.nascimento ? idadeEm(p.nascimento, new Date()) : null;
  // Ano digitado errado: a ficha precisa abrir para corrigir.
  const fcIdade = idade && idade > 0 && idade < 120 ? fcMaxPorIdade(idade) : null;

  return (
    <>
      {p?.treina ? <Voltar href={`/gestao/alunas/${id}`}>Perfil</Voltar> : <Voltar href="/gestao/alunas">Alunas</Voltar>}
      <Titulo>{nova ? 'Nova aluna' : p!.nome}</Titulo>
      {!nova && <p className="-mt-4 mb-6 text-sm text-suave">Editar cadastro</p>}
      {criada && <p className="mb-4 rounded-xl bg-green-500/15 p-3 text-sm text-green-300">Cadastro criado. Agora você pode enviar a foto e gerar o acesso ao app.</p>}
      {limiteSalvo === '0' && <p className="mb-4 rounded-xl bg-red-500/15 p-3 text-sm text-red-300">O limite de bpm não foi salvo. Preencha de novo e salve.</p>}

      {p && <AvisoExclusao id={id} nome={p.nome} inativaDesde={p.inativa_desde} admin={eu.perfil === 'admin'} editando />}

      <div className="grid gap-6 lg:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]">
        <Cartao>
          <FormAcao acao={salvarPessoa.bind(null, nova ? null : id)} rotulo={nova ? 'Cadastrar' : 'Salvar'}>
            <fieldset disabled={!podeEditar} className="grid gap-4 sm:grid-cols-2">
              <div className="sm:col-span-2">
                <Campo rotulo="Nome completo">
                  <input name="nome" required defaultValue={p?.nome ?? ''} className={classeCampo} />
                </Campo>
              </div>
              <Campo rotulo="E-mail" dica="É o login dela no app.">
                <input name="email" type="email" defaultValue={p?.email ?? ''} className={classeCampo} />
              </Campo>
              <Campo rotulo="Celular" dica="Com DDD. Recebe o link de acesso pelo WhatsApp e confirma que é ela.">
                <input name="celular" type="tel" placeholder="(62) 90000-0000" defaultValue={p?.celular ? formatarCelular(p.celular) : ''} className={classeCampo} />
              </Campo>
              {eu.perfil === 'admin' ? (
                <Campo rotulo="Perfil">
                  <select name="perfil" defaultValue={p?.perfil ?? 'aluna'} className={classeCampo}>
                    <option value="aluna">Aluna</option>
                    <option value="coach">Professora (coach)</option>
                    <option value="admin">Admin</option>
                  </select>
                </Campo>
              ) : (
                <input type="hidden" name="perfil" value="aluna" />
              )}
              <Campo rotulo="Data de nascimento">
                <input name="nascimento" type="date" defaultValue={p?.nascimento ?? ''} className={classeCampo} />
              </Campo>
              <Campo rotulo="Sexo" dica="Usado no cálculo de calorias.">
                <select name="sexo" defaultValue={p?.sexo ?? ''} className={classeCampo}>
                  <option value="">—</option>
                  <option value="F">Feminino</option>
                  <option value="M">Masculino</option>
                </select>
              </Campo>
              <Campo rotulo="Peso (kg)">
                <input name="peso_kg" type="number" step="0.1" min="20" max="300" defaultValue={p?.peso_kg ?? ''} className={classeCampo} />
              </Campo>
              <Campo rotulo="Altura (cm)">
                <input name="altura_cm" type="number" step="0.1" min="100" max="250" defaultValue={p?.altura_cm ?? ''} className={classeCampo} />
              </Campo>
              <Campo
                rotulo="FC máxima (ajuste manual)"
                dica={
                  fcIdade
                    ? `Pela idade (Tanaka): ${fcIdade} bpm. Deixe vazio para usar esse valor.`
                    : 'Vazio = calculada pela idade (Tanaka).'
                }
              >
                <input name="fc_max_manual" type="number" min="100" max="240" defaultValue={p?.fc_max_manual ?? ''} className={classeCampo} />
              </Campo>
              <Campo rotulo="Limite de bpm" dica="Só com orientação médica (gestante, coração). A TV avisa quando ela passar. Só a equipe vê.">
                <input name="fc_limite" type="number" min="80" max="220" defaultValue={limite?.bpm ?? ''} className={classeCampo} />
              </Campo>
              <Campo rotulo="ID no EVO" dica="Opcional, para a integração com o PainelSF.">
                <input name="evo_id" defaultValue={p?.evo_id ?? ''} className={classeCampo} />
              </Campo>
              <label className="flex items-center gap-2 text-sm font-semibold sm:col-span-2">
                <input name="ativo" type="checkbox" defaultChecked={p?.ativo ?? true} className="size-4 accent-rosa" />
                Cadastro ativo
              </label>
              {(nova || p?.perfil === 'aluna') && (
                <p className="-mt-2 text-xs text-suave sm:col-span-2">
                  Desmarque quando ela sair da academia. Os dados são apagados 30 dias depois; reativar antes cancela.
                </p>
              )}
              {eu.perfil === 'admin' && (
                <label className="flex items-start gap-2 text-sm font-semibold sm:col-span-2">
                  <input name="treina" type="checkbox" defaultChecked={p?.treina ?? true} className="mt-0.5 size-4 shrink-0 accent-rosa" />
                  <span>
                    Faz aula com pulseira
                    <span className="block text-xs font-normal text-suave">Vale para professora e admin: entra nas turmas, no ranking e tem histórico. Aluna sempre faz.</span>
                  </span>
                </label>
              )}
            </fieldset>
            {!nova && p!.fc_max && <p className="text-sm text-suave">FC máxima em uso: <strong className="text-texto">{p!.fc_max} bpm</strong></p>}
          </FormAcao>
        </Cartao>

        {!nova && (
          <div className="flex flex-col gap-6">
            <Cartao>
              <h2 className="mb-4 font-bold">Foto</h2>
              <div className="mb-4 flex justify-center">
                <Avatar nome={p!.nome} url={fotos.get(p!.foto_url ?? '')} tamanho={120} />
              </div>
              {podeEditar && (
                <FormAcao acao={enviarFoto.bind(null, id)} rotulo="Enviar foto" rotuloEnviando="Enviando…" limpar className="flex flex-col gap-3">
                  <input name="foto" type="file" accept="image/jpeg,image/png,image/webp" capture="user" className={classeArquivo} />
                </FormAcao>
              )}
            </Cartao>
            <Cartao>
              <h2 className="mb-2 flex items-center gap-2 font-bold">
                Acesso ao app {p!.auth_user_id ? <Selo cor="ok">com acesso</Selo> : <Selo>sem acesso</Selo>}
              </h2>
              <p className="mb-4 text-sm text-suave">
                {p!.auth_user_id
                  ? 'Se ela esqueceu a senha, gere um link para definir outra.'
                  : 'Se ela tem Gmail, basta entrar com o Google: não precisa de link. Senão, gere um link e mande pelo WhatsApp.'}
              </p>
              {!temChaveServico() ? (
                <p className="text-sm text-yellow-300">Falta configurar a SUPABASE_SERVICE_ROLE_KEY no servidor.</p>
              ) : podeEditar ? (
                <FormAcao
                  acao={gerarAcesso.bind(null, id)}
                  rotulo={p!.auth_user_id ? 'Gerar link de nova senha' : 'Gerar link de acesso'}
                  rotuloEnviando="Gerando…"
                  className="flex flex-col gap-3"
                />
              ) : null}
            </Cartao>
            {termo && (
              <div id="termo" className="scroll-mt-20">
              <CartaoTermo id={id} nome={p!.nome} t={termo} menor={idade !== null && idade < 18} admin={eu.perfil === 'admin'} />
              </div>
            )}
          </div>
        )}
      </div>
    </>
  );
}
