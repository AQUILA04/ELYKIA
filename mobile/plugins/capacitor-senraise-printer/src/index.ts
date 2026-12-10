import { registerPlugin } from '@capacitor/core';

import type { SenraisePrinterPlugin } from './definitions';

export const SenraisePrinter = registerPlugin<SenraisePrinterPlugin>('SenraisePrinter', {
  web: () => import('./web').then((module) => new module.SenraisePrinterWeb()),
});

export * from './definitions';
