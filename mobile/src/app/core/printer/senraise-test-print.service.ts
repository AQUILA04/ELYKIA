import { Injectable } from '@angular/core';
import { Capacitor } from '@capacitor/core';
import { SenraisePrinter, PrinterStatus } from '@elykia/capacitor-senraise-printer';

import { buildElykiaTestReceipt } from './elykia-test-receipt';

@Injectable({ providedIn: 'root' })
export class SenraiseTestPrintService {
  private listening = false;
  lastStatus: PrinterStatus | null = null;

  /**
   * True only when the native Android plugin answers. Web and iOS reject `getStatus`.
   */
  async isAvailable(): Promise<boolean> {
    if (Capacitor.getPlatform() !== 'android') {
      return false;
    }
    try {
      this.lastStatus = await SenraisePrinter.getStatus();
      await this.ensureListening();
      return true;
    } catch {
      return false;
    }
  }

  /**
   * Connects, then sends one trial ticket.
   * Resolves when the service accepted every call (`submitted`), not when paper is out.
   */
  async printSample(now: Date = new Date()): Promise<void> {
    const status = await SenraisePrinter.connect({ timeoutMs: 8000 });
    this.lastStatus = status;
    if (!status.connected) {
      throw new Error("L'imprimante du terminal ne répond pas.");
    }
    if (status.state === 'paper_out') {
      throw new Error("L'imprimante n'a plus de papier.");
    }
    if (status.state === 'overheat') {
      throw new Error("La tête d'impression est trop chaude. Réessayez dans un instant.");
    }
    const result = await SenraisePrinter.printReceipt({
      jobId: `elykia-test-${now.getTime()}`,
      operations: buildElykiaTestReceipt(now),
    });
    if (result.outcome !== 'submitted') {
      throw new Error("Le terminal n'a pas accepté le ticket.");
    }
  }

  private async ensureListening(): Promise<void> {
    if (this.listening) {
      return;
    }
    await SenraisePrinter.addListener('printerStatusChanged', (status) => {
      this.lastStatus = status;
    });
    this.listening = true;
  }
}

export function senraiseErrorMessage(error: unknown): string {
  if (error instanceof Error && error.message.trim()) {
    return error.message;
  }
  if (error && typeof error === 'object' && 'message' in error) {
    const message = (error as { message?: unknown }).message;
    if (typeof message === 'string' && message.trim()) {
      return message;
    }
  }
  return "L'imprimante n'a pas pu imprimer le ticket.";
}
