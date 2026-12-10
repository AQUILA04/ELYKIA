import { WebPlugin } from '@capacitor/core';

import type {
  ConnectOptions,
  PrintReceiptRequest,
  PrintReceiptResult,
  PrinterStatus,
  SenraisePrinterPlugin,
} from './definitions';

/**
 * Web and iOS have no Senraise print service. Every call rejects; the app stays usable.
 */
export class SenraisePrinterWeb extends WebPlugin implements SenraisePrinterPlugin {
  async connect(_options?: ConnectOptions): Promise<PrinterStatus> {
    throw this.missing();
  }

  async disconnect(): Promise<void> {
    throw this.missing();
  }

  async getStatus(): Promise<PrinterStatus> {
    throw this.missing();
  }

  async printReceipt(_request: PrintReceiptRequest): Promise<PrintReceiptResult> {
    throw this.missing();
  }

  private missing(): Error {
    return this.unavailable("L'imprimante intégrée n'est pas disponible sur cet appareil.");
  }
}
