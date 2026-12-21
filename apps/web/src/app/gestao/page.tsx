import { usuarioAtual } from '@/lib/supabase/server';

export default async function Gestao() {
  const u = await usuarioAtual();
  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-3xl font-bold">Gestão</h1>
      <p className="text-suave">
        Olá{u ? `, ${u.nome.split(' ')[0]}` : ''}. As telas de alunas, horários, tipos de aula, pulseiras,
        rankings e equipamento chegam na fase 2 (ver docs/SPEC.md → Fases).
      </p>
    </section>
  );
}
