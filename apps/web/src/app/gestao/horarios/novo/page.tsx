import Grade from '../[id]/page';

export default function NovoHorario() {
  return <Grade params={Promise.resolve({ id: 'novo' })} />;
}
