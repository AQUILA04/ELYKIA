import type { PluginListenerHandle } from '@capacitor/core';
/** Paper state. `unknown` means no broadcast has been observed yet. */
export type PrinterState = 'ready' | 'paper_out' | 'overheat' | 'unknown';
/**
 * `broadcast` — last state came from the printer service.
 * `none` — no broadcast observed (the service has no status query).
 */
export type PrinterStateSource = 'broadcast' | 'none';
export interface PrinterStatus {
    connected: boolean;
    state: PrinterState;
    stateSource: PrinterStateSource;
    /** Epoch millis of the last broadcast. Absent until one arrives. */
    observedAt?: number;
    serviceVersion?: string;
}
export type PrintAlign = 'left' | 'center' | 'right';
export interface TextOperation {
    type: 'text';
    text: string;
    bold?: boolean;
    align?: PrintAlign;
    /** Vendor font size. The service default is undocumented; the plugin starts a job at 24. */
    size?: number;
}
export interface AlignOperation {
    type: 'align';
    align: PrintAlign;
}
export interface BoldOperation {
    type: 'bold';
    enabled: boolean;
}
export interface FeedOperation {
    type: 'feed';
    lines: number;
}
export interface QrOperation {
    type: 'qr';
    data: string;
    /** 1–16. Default 6. */
    moduleSize?: number;
    /** 0–3. Default 1. */
    errorLevel?: number;
}
export interface ImageOperation {
    type: 'image';
    /** Raw base64 or a data URL. Wider than 384 dots is scaled down. */
    base64: string;
}
export interface TableOperation {
    type: 'table';
    columns: string[];
    weights: number[];
    alignments: PrintAlign[];
}
export type PrintOperation = TextOperation | AlignOperation | BoldOperation | FeedOperation | QrOperation | ImageOperation | TableOperation;
export interface ConnectOptions {
    timeoutMs?: number;
}
export interface PrintReceiptRequest {
    jobId: string;
    operations: PrintOperation[];
}
/** `submitted` means every service call returned. It does not mean paper came out. */
export interface PrintReceiptResult {
    jobId: string;
    outcome: 'submitted';
}
export interface SenraisePrinterPlugin {
    connect(options?: ConnectOptions): Promise<PrinterStatus>;
    disconnect(): Promise<void>;
    getStatus(): Promise<PrinterStatus>;
    printReceipt(request: PrintReceiptRequest): Promise<PrintReceiptResult>;
    addListener(eventName: 'printerStatusChanged', listenerFunc: (status: PrinterStatus) => void): Promise<PluginListenerHandle>;
}
