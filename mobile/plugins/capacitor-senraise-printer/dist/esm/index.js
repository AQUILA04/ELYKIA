import { registerPlugin } from '@capacitor/core';
export const SenraisePrinter = registerPlugin('SenraisePrinter', {
    web: () => import('./web').then((module) => new module.SenraisePrinterWeb()),
});
export * from './definitions';
