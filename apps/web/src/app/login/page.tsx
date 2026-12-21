import { FormularioLogin } from './formulario';

export default async function Login({ searchParams }: { searchParams: Promise<{ volta?: string }> }) {
  const { volta } = await searchParams;
  return (
    <main className="mx-auto flex min-h-dvh max-w-sm flex-col justify-center gap-8 px-6">
      <div>
        <p className="font-bold text-2xl text-rosa">slimfit</p>
        <h1 className="mt-2 text-3xl font-bold">Entrar</h1>
      </div>
      <FormularioLogin volta={volta ?? '/'} />
    </main>
  );
}
