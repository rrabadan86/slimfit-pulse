import Pulseira from '../[id]/page';

export default function NovaPulseira() {
  return <Pulseira params={Promise.resolve({ id: 'nova' })} />;
}
