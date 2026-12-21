import path from 'node:path';
import type { NextConfig } from 'next';

const config: NextConfig = {
  // Build enxuto para o Docker (deploy/): só o necessário para rodar com `node server.js`.
  output: 'standalone',
  outputFileTracingRoot: path.join(import.meta.dirname, '../..'),
  // packages/shared é TypeScript puro, sem build próprio.
  transpilePackages: ['@slimfit/shared'],
  // Fotos das alunas (até 5 MB, igual ao limite do bucket).
  experimental: { serverActions: { bodySizeLimit: '6mb' } },
  async headers() {
    return [
      {
        source: '/sw.js',
        headers: [
          { key: 'Cache-Control', value: 'no-cache, no-store, must-revalidate' },
          { key: 'Service-Worker-Allowed', value: '/' },
        ],
      },
    ];
  },
};

export default config;
