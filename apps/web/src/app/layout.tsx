import type { Metadata, Viewport } from 'next';
import { RegistrarServiceWorker } from './registrar-sw';
import './globals.css';

export const metadata: Metadata = {
  title: 'SlimFit Pulse',
  description: 'Frequencímetro da SlimFit: aula ao vivo, app da aluna e gestão.',
  applicationName: 'SlimFit Pulse',
  appleWebApp: { capable: true, title: 'SlimFit', statusBarStyle: 'black-translucent' },
};

export const viewport: Viewport = {
  themeColor: '#0B0B0C',
  width: 'device-width',
  initialScale: 1,
  // Usa a tela toda no iPhone; os cabeçalhos e menus compensam com env(safe-area-inset-*).
  viewportFit: 'cover',
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    // suppressHydrationWarning: extensões do navegador (ex.: assinador digital BRy) põem atributos
    // no <html> antes do React carregar; só vale para os atributos desta tag.
    <html lang="pt-BR" suppressHydrationWarning>
      <body className="min-h-dvh antialiased">
        {children}
        <RegistrarServiceWorker />
      </body>
    </html>
  );
}
