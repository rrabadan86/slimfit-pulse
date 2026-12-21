import { FormularioLogin } from './formulario';

export default async function Login({ searchParams }: { searchParams: Promise<{ volta?: string; erro?: string }> }) {
  const { volta, erro } = await searchParams;
  return (
    <main className="mx-auto flex min-h-dvh max-w-sm flex-col justify-center gap-8 px-6">
      <div>
        <p className="font-bold text-2xl text-rosa">slimfit</p>
        <h1 className="mt-2 text-3xl font-bold">Entrar</h1>
      </div>
      {erro === 'link' && (
        <p role="alert" className="rounded-xl bg-yellow-400/15 p-3 text-sm text-yellow-200">
          O link de acesso expirou ou já foi usado. Peça um novo na recepção.
        </p>
      )}
      <FormularioLogin volta={volta ?? '/'} />
    </main>
  );
}
