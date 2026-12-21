'use client';
import { useEffect } from 'react';

/** Registra o service worker para o app ser instalável (PWA). */
export function RegistrarServiceWorker() {
  useEffect(() => {
    if ('serviceWorker' in navigator && process.env.NODE_ENV === 'production') {
      navigator.serviceWorker.register('/sw.js').catch(() => {});
    }
  }, []);
  return null;
}
