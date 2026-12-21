/** Aparece na hora do toque, enquanto a página busca os dados (sensação de "travou"). */
export default function Carregando() {
  return (
    <div aria-busy="true" aria-label="Carregando" className="flex animate-pulse flex-col gap-5">
      <div className="h-40 rounded-3xl bg-superficie" />
      <div className="h-56 rounded-3xl bg-superficie" />
      <div className="h-14 rounded-2xl bg-superficie" />
    </div>
  );
}
