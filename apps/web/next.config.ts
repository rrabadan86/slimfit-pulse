import type { NextConfig } from 'next';

const config: NextConfig = {
  // packages/shared é TypeScript puro, sem build próprio.
  transpilePackages: ['@slimfit/shared'],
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
