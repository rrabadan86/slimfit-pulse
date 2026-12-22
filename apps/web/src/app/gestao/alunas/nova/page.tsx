import EditarCadastro from '../[id]/editar/page';

/** /gestao/alunas/nova reaproveita o formulário de edição. */
export default function NovaAluna() {
  return <EditarCadastro params={Promise.resolve({ id: 'nova' })} searchParams={Promise.resolve({})} />;
}
