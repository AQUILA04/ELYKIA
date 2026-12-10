package com.optimize.elykia.senraise;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Capacitor bridge. Each call ends in {@code resolve} or {@code reject}.
 * Printing is serialized by {@link SenraisePrinterClient}.
 */
@CapacitorPlugin(name = "SenraisePrinter")
public class SenraisePrinterPlugin extends Plugin {
    private SenraisePrinterClient client;

    @Override
    public void load() {
        client = new SenraisePrinterClient(getContext(), status -> notifyListeners("printerStatusChanged", status));
    }

    @Override
    protected void handleOnDestroy() {
        if (client != null) {
            client.shutdown();
        }
        super.handleOnDestroy();
    }

    @PluginMethod
    public void connect(PluginCall call) {
        long timeout = readLong(call, "timeoutMs", 8_000L);
        run(call, timeout + 3_000L, () -> client.connect(timeout));
    }

    @PluginMethod
    public void disconnect(PluginCall call) {
        run(call, 5_000L, () -> {
            client.disconnect();
            return new JSObject();
        });
    }

    @PluginMethod
    public void getStatus(PluginCall call) {
        run(call, 5_000L, () -> client.getStatus());
    }

    @PluginMethod
    public void printReceipt(PluginCall call) {
        String raw = call.getData() == null ? "{}" : call.getData().toString();
        run(call, 120_000L, () -> client.printReceipt(new JSONObject(raw)));
    }

    private void run(PluginCall call, long waitMs, CallBody body) {
        if (client == null) {
            call.reject("Imprimante indisponible.", "UNAVAILABLE");
            return;
        }
        try {
            // Resolve on this thread, after the worker returns. A timeout rejects here and
            // the worker's late result is discarded, so the call is completed exactly once.
            JSObject result = client.submit(waitMs, body::run);
            call.resolve(result);
        } catch (PrinterException exception) {
            call.reject(exception.getMessage(), exception.code);
        } catch (JSONException exception) {
            call.reject("Ticket illisible.", "INVALID_JOB");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            call.reject("Opération interrompue.", "INTERRUPTED");
        } catch (Exception exception) {
            String message = exception.getMessage();
            call.reject(message == null || message.isEmpty() ? "Erreur imprimante." : message, "PRINTER_ERROR");
        }
    }

    private static long readLong(PluginCall call, String key, long fallback) {
        if (call.getData() == null || !call.getData().has(key) || call.getData().isNull(key)) {
            return fallback;
        }
        return call.getData().optLong(key, fallback);
    }

    private interface CallBody {
        JSObject run() throws PrinterException, JSONException;
    }
}
