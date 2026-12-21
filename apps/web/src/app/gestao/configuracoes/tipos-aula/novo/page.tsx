import TipoAula from '../[id]/page';

export default function NovoTipo() {
  return <TipoAula params={Promise.resolve({ id: 'novo' })} />;
}
