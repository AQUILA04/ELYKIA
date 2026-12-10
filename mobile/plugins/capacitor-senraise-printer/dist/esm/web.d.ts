import { WebPlugin } from '@capacitor/core';
import type { ConnectOptions, PrintReceiptRequest, PrintReceiptResult, PrinterStatus, SenraisePrinterPlugin } from './definitions';
/**
 * Web and iOS have no Senraise print service. Every call rejects; the app stays usable.
 */
export declare class SenraisePrinterWeb extends WebPlugin implements SenraisePrinterPlugin {
    connect(_options?: ConnectOptions): Promise<PrinterStatus>;
    disconnect(): Promise<void>;
    getStatus(): Promise<PrinterStatus>;
    printReceipt(_request: PrintReceiptRequest): Promise<PrintReceiptResult>;
    private missing;
}
