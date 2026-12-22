import { Avatar } from '@/components/ui';
import { urlsDasFotos } from '@/lib/fotos';
import type { UsuarioAtual } from '@/lib/supabase/server';
import { SoForaDaAula } from './soForaDaAula';

/** Foto pequena no topo, que leva ao Perfil. Separada do layout para carregar junto com a página, e não antes dela. */
export async function FotoTopo({ u }: { u: UsuarioAtual }) {
  const fotos = await urlsDasFotos([u.foto_url]);
  return (
    <SoForaDaAula>
      <Avatar nome={u.nome} url={fotos.get(u.foto_url ?? '')} tamanho={36} />
    </SoForaDaAula>
  );
}
