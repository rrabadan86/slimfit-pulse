import type { NextConfig } from 'next';

const config: NextConfig = {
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
