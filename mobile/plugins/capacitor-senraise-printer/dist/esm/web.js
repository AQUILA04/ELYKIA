import { WebPlugin } from '@capacitor/core';
/**
 * Web and iOS have no Senraise print service. Every call rejects; the app stays usable.
 */
export class SenraisePrinterWeb extends WebPlugin {
    async connect(_options) {
        throw this.missing();
    }
    async disconnect() {
        throw this.missing();
    }
    async getStatus() {
        throw this.missing();
    }
    async printReceipt(_request) {
        throw this.missing();
    }
    missing() {
        return this.unavailable("L'imprimante intégrée n'est pas disponible sur cet appareil.");
    }
}
