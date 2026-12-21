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
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="pt-BR">
      <body className="min-h-dvh antialiased">
        {children}
        <RegistrarServiceWorker />
      </body>
    </html>
  );
}
