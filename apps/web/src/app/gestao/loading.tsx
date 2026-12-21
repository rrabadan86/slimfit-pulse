/** Aparece na hora do clique, enquanto a página busca os dados. */
export default function Carregando() {
  return (
    <div aria-busy="true" aria-label="Carregando" className="flex animate-pulse flex-col gap-4">
      <div className="h-10 w-64 rounded-xl bg-superficie" />
      <div className="h-48 rounded-2xl bg-superficie" />
      <div className="h-48 rounded-2xl bg-superficie" />
    </div>
  );
}
