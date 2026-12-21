import Pessoa from '../[id]/page';

/** /gestao/alunas/nova reaproveita o formulário de edição. */
export default function NovaAluna() {
  return <Pessoa params={Promise.resolve({ id: 'nova' })} searchParams={Promise.resolve({})} />;
}
