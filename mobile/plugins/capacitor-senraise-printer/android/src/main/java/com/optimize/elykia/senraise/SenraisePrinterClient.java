package com.optimize.elykia.senraise;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.DeadObjectException;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Base64;
import android.util.Log;

import com.getcapacitor.JSObject;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import recieptservice.com.recieptservice.PrinterInterface;

/**
 * Binds the preinstalled Senraise receipt service and runs every binder call on one thread.
 * A dropped service is not reprinted; the next {@link #connect} or {@link #printReceipt} binds again.
 */
public class SenraisePrinterClient {
    static final String TAG = "SenraisePrinter";

    /** Vendor service, from the printing-service document and the vendor demo. */
    static final String SERVICE_PACKAGE = "recieptservice.com.recieptservice";
    static final String SERVICE_CLASS = "recieptservice.com.recieptservice.service.PrinterService";

    /**
     * Broadcasts observed in the vendor React Native bridge.
     * {@code printer_normal_heat} is named OVER_HEATING there; whether it means overheat or
     * "heat back to normal" is not stated in the English 1.2.0 document.
     */
    static final String ACTION_PAPER_OUT = "printer_paper_not_ready";
    static final String ACTION_READY = "printer_paper_ready";
    static final String ACTION_OVERHEAT = "printer_normal_heat";

    /** Vendor demo starts at 24. The service has no documented default. */
    private static final float DEFAULT_TEXT_SIZE = 24f;
    /** 58 mm heads are often 384 dots. Wider paper is an open point; images are scaled down only. */
    static final int MAX_IMAGE_WIDTH_DOTS = 384;
    private static final int MAX_OPERATIONS = 80;
    private static final int MAX_TEXT_CHARS = 2000;
    private static final int MAX_BASE64_CHARS = 1_500_000;

    public interface StatusListener {
        void onStatus(JSObject status);
    }

    private final Context appContext;
    private final StatusListener statusListener;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "senraise-printer");
        thread.setDaemon(true);
        return thread;
    });

    private final Object stateLock = new Object();
    private PrinterInterface printer;
    private IBinder binder;
    private boolean serviceBound;
    private int bindGeneration;
    private int pendingGeneration = -1;
    private CountDownLatch pendingLatch;

    private String printerState = "unknown";
    private String stateSource = "none";
    private long observedAt;
    private String serviceVersion;
    private String lastPublishedKey = "";
    private boolean receiverRegistered;

    private final IBinder.DeathRecipient deathRecipient = () -> markDead();

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            CountDownLatch latch;
            synchronized (stateLock) {
                if (pendingGeneration != bindGeneration) {
                    return;
                }
                try {
                    service.linkToDeath(deathRecipient, 0);
                    binder = service;
                    printer = PrinterInterface.Stub.asInterface(service);
                } catch (RemoteException exception) {
                    Log.w(TAG, "linkToDeath failed", exception);
                    binder = null;
                    printer = null;
                }
                latch = pendingLatch;
            }
            if (latch != null) {
                latch.countDown();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            markDead();
        }
    };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) {
                return;
            }
            String state;
            switch (intent.getAction()) {
                case ACTION_PAPER_OUT:
                    state = "paper_out";
                    break;
                case ACTION_READY:
                    state = "ready";
                    break;
                case ACTION_OVERHEAT:
                    state = "overheat";
                    break;
                default:
                    Log.i(TAG, "Ignored printer broadcast: " + intent.getAction());
                    return;
            }
            JSObject status;
            synchronized (stateLock) {
                printerState = state;
                stateSource = "broadcast";
                observedAt = System.currentTimeMillis();
                status = buildStatusLocked();
            }
            publish(status);
        }
    };

    public SenraisePrinterClient(Context context, StatusListener listener) {
        this.appContext = context.getApplicationContext();
        this.statusListener = listener;
    }

    /**
     * Runs {@code work} on the printer thread and returns its value.
     * On timeout the worker may still finish the binder call; the result is discarded and no
     * second reply is produced. The caller rejects. There is no automatic reprint.
     */
    public JSObject submit(long waitMs, PrinterWork work) throws PrinterException, JSONException, InterruptedException {
        Future<JSObject> future = worker.submit((Callable<JSObject>) () -> {
            JSObject result = work.run();
            return result == null ? new JSObject() : result;
        });
        try {
            return future.get(waitMs, TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.ExecutionException exception) {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            if (cause instanceof PrinterException) {
                throw (PrinterException) cause;
            }
            if (cause instanceof JSONException) {
                throw (JSONException) cause;
            }
            if (cause instanceof InterruptedException) {
                Thread.currentThread().interrupt();
                throw (InterruptedException) cause;
            }
            Log.e(TAG, "printer task failed", cause);
            throw new PrinterException("PRINTER_ERROR", "Erreur imprimante.");
        } catch (java.util.concurrent.TimeoutException exception) {
            throw new PrinterException("TIMEOUT", "Délai dépassé en attendant l'imprimante.");
        } catch (RejectedExecutionException exception) {
            throw new PrinterException("UNAVAILABLE", "Imprimante arrêtée.");
        }
    }

    public JSObject connect(long timeoutMs) throws PrinterException {
        long timeout = clamp(timeoutMs, 500, 30_000);
        PrinterInterface already;
        synchronized (stateLock) {
            already = isAliveLocked() ? printer : null;
        }
        if (already != null) {
            ensureReceiver();
            refreshVersion(already);
            return snapshot();
        }

        releaseBinding();
        CountDownLatch latch = new CountDownLatch(1);
        int generation;
        synchronized (stateLock) {
            generation = bindGeneration;
            pendingGeneration = generation;
            pendingLatch = latch;
        }

        Intent intent = new Intent();
        intent.setComponent(new ComponentName(SERVICE_PACKAGE, SERVICE_CLASS));
        boolean requested;
        try {
            requested = appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE);
        } catch (SecurityException exception) {
            Log.w(TAG, "bindService refused", exception);
            failBind(generation);
            throw new PrinterException("SERVICE_NOT_FOUND", "Le système refuse la connexion au service d'impression.");
        }
        if (!requested) {
            failBind(generation);
            throw new PrinterException(
                "SERVICE_NOT_FOUND",
                "Service d'impression introuvable. Ce terminal ne propose peut-être pas l'imprimante intégrée."
            );
        }
        synchronized (stateLock) {
            if (bindGeneration == generation) {
                serviceBound = true;
            }
        }

        boolean arrived;
        try {
            arrived = latch.await(timeout, TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            releaseBinding();
            throw new PrinterException("INTERRUPTED", "Connexion interrompue.");
        }

        PrinterInterface boundApi;
        synchronized (stateLock) {
            boundApi = isAliveLocked() ? printer : null;
        }
        if (boundApi == null) {
            releaseBinding();
            if (arrived) {
                throw new PrinterException("NOT_CONNECTED", "Le service d'impression a refusé la connexion.");
            }
            throw new PrinterException("TIMEOUT", "Le service d'impression n'a pas répondu à temps.");
        }
        ensureReceiver();
        refreshVersion(boundApi);
        return snapshot();
    }

    public void disconnect() {
        unregisterReceiver();
        releaseBinding();
        snapshot();
    }

    public JSObject getStatus() {
        synchronized (stateLock) {
            if (printer != null && (binder == null || !binder.isBinderAlive())) {
                printer = null;
                binder = null;
            }
        }
        return snapshot();
    }

    public JSObject printReceipt(JSONObject data) throws PrinterException, JSONException {
        String jobId = data.optString("jobId", "").trim();
        if (jobId.isEmpty() || jobId.length() > 80) {
            throw new PrinterException("INVALID_JOB", "Identifiant de ticket manquant.");
        }
        JSONArray operations = data.optJSONArray("operations");
        if (operations == null || operations.length() == 0) {
            throw new PrinterException("INVALID_JOB", "Le ticket ne contient aucune ligne.");
        }
        if (operations.length() > MAX_OPERATIONS) {
            throw new PrinterException("INVALID_JOB", "Le ticket contient trop de commandes.");
        }
        for (int i = 0; i < operations.length(); i++) {
            validateOperation(operations.getJSONObject(i));
        }

        connect(8_000);
        PrinterException failure = null;
        boolean began = false;
        try {
            remote(PrinterInterface::beginWork);
            began = true;
            remote(api -> {
                api.setTextBold(false);
                api.setAlignment(0);
                api.setTextSize(DEFAULT_TEXT_SIZE);
            });
            for (int i = 0; i < operations.length(); i++) {
                executeOperation(operations.getJSONObject(i));
            }
        } catch (PrinterException exception) {
            failure = exception;
        } finally {
            if (began) {
                try {
                    remote(PrinterInterface::endWork);
                } catch (PrinterException exception) {
                    Log.w(TAG, "endWork failed", exception);
                    if (failure == null) {
                        failure = exception;
                    }
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
        JSObject result = new JSObject();
        result.put("jobId", jobId);
        result.put("outcome", "submitted");
        return result;
    }

    public void shutdown() {
        try {
            worker.submit(() -> {
                disconnect();
                return null;
            }).get(3, TimeUnit.SECONDS);
        } catch (Exception exception) {
            Log.w(TAG, "shutdown", exception);
        }
        worker.shutdown();
    }

    private void failBind(int generation) {
        synchronized (stateLock) {
            if (bindGeneration == generation) {
                pendingLatch = null;
                pendingGeneration = -1;
            }
        }
    }

    private void releaseBinding() {
        IBinder toUnlink;
        boolean shouldUnbind;
        synchronized (stateLock) {
            bindGeneration++;
            pendingLatch = null;
            pendingGeneration = -1;
            toUnlink = binder;
            binder = null;
            printer = null;
            shouldUnbind = serviceBound;
            serviceBound = false;
        }
        if (toUnlink != null) {
            try {
                toUnlink.unlinkToDeath(deathRecipient, 0);
            } catch (Exception ignored) {
                // The service is already gone.
            }
        }
        if (shouldUnbind) {
            try {
                appContext.unbindService(connection);
            } catch (Exception exception) {
                Log.w(TAG, "unbindService", exception);
            }
        }
    }

    private void markDead() {
        synchronized (stateLock) {
            binder = null;
            printer = null;
        }
        snapshot();
    }

    private void refreshVersion(PrinterInterface api) {
        if (api == null) {
            return;
        }
        try {
            String version = api.getServiceVersion();
            if (version != null && !version.trim().isEmpty()) {
                synchronized (stateLock) {
                    if (printer == api) {
                        serviceVersion = version.trim();
                    }
                }
            }
        } catch (DeadObjectException exception) {
            markDead();
        } catch (RemoteException exception) {
            Log.w(TAG, "getServiceVersion failed", exception);
        }
    }

    private JSObject snapshot() {
        JSObject status;
        synchronized (stateLock) {
            status = buildStatusLocked();
        }
        publish(status);
        return status;
    }

    private void publish(JSObject status) {
        String key = status.optBoolean("connected")
            + "|" + status.optString("state", "")
            + "|" + status.optString("stateSource", "")
            + "|" + status.optString("serviceVersion", "");
        synchronized (stateLock) {
            if (key.equals(lastPublishedKey)) {
                return;
            }
            lastPublishedKey = key;
        }
        try {
            statusListener.onStatus(status);
        } catch (Exception exception) {
            Log.w(TAG, "status listener", exception);
        }
    }

    private JSObject buildStatusLocked() {
        JSObject status = new JSObject();
        status.put("connected", isAliveLocked());
        status.put("state", printerState);
        status.put("stateSource", stateSource);
        if (observedAt > 0) {
            status.put("observedAt", observedAt);
        }
        if (serviceVersion != null) {
            status.put("serviceVersion", serviceVersion);
        }
        return status;
    }

    private boolean isAliveLocked() {
        return printer != null && binder != null && binder.isBinderAlive();
    }

    private void ensureReceiver() {
        if (receiverRegistered) {
            return;
        }
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_PAPER_OUT);
        filter.addAction(ACTION_READY);
        filter.addAction(ACTION_OVERHEAT);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // The sender is another app, so the receiver must be exported (Android 13+).
                appContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                appContext.registerReceiver(receiver, filter);
            }
            receiverRegistered = true;
        } catch (Exception exception) {
            Log.w(TAG, "registerReceiver failed", exception);
        }
    }

    private void unregisterReceiver() {
        if (!receiverRegistered) {
            return;
        }
        receiverRegistered = false;
        try {
            appContext.unregisterReceiver(receiver);
        } catch (Exception exception) {
            Log.w(TAG, "unregisterReceiver", exception);
        }
    }

    private void remote(RemoteCall call) throws PrinterException {
        PrinterInterface api;
        synchronized (stateLock) {
            if (!isAliveLocked()) {
                throw new PrinterException("NOT_CONNECTED", "Imprimante non connectée.");
            }
            api = printer;
        }
        try {
            call.run(api);
        } catch (DeadObjectException exception) {
            markDead();
            throw new PrinterException("REMOTE_ERROR", "Le service d'impression s'est arrêté.");
        } catch (RemoteException exception) {
            Log.w(TAG, "printer call failed", exception);
            throw new PrinterException("REMOTE_ERROR", "Le service d'impression a renvoyé une erreur.");
        }
    }

    private void validateOperation(JSONObject operation) throws PrinterException, JSONException {
        String type = operation.optString("type", "");
        switch (type) {
            case "text":
                requireText(operation, "text");
                if (operation.has("align") && !operation.isNull("align")) {
                    alignment(operation.getString("align"));
                }
                if (operation.has("size") && !operation.isNull("size")) {
                    readTextSize(operation);
                }
                break;
            case "align":
                alignment(operation.optString("align", ""));
                break;
            case "bold":
                if (!operation.has("enabled") || operation.isNull("enabled")) {
                    throw new PrinterException("INVALID_OPERATION", "Gras manquant.");
                }
                break;
            case "feed":
                int lines = operation.optInt("lines", -1);
                if (lines < 1 || lines > 20) {
                    throw new PrinterException("INVALID_OPERATION", "Nombre de lignes hors limite.");
                }
                break;
            case "qr":
                requireText(operation, "data");
                clampInt(operation.optInt("moduleSize", 6), 1, 16);
                clampInt(operation.optInt("errorLevel", 1), 0, 3);
                break;
            case "image":
                String base64 = operation.optString("base64", "");
                if (base64.isEmpty() || base64.length() > MAX_BASE64_CHARS) {
                    throw new PrinterException("INVALID_OPERATION", "Image manquante ou trop lourde.");
                }
                break;
            case "table":
                readTable(operation);
                break;
            default:
                throw new PrinterException("INVALID_OPERATION", "Commande d'impression inconnue.");
        }
    }

    private void executeOperation(JSONObject operation) throws PrinterException, JSONException {
        switch (operation.getString("type")) {
            case "text":
                if (operation.has("align") && !operation.isNull("align")) {
                    int align = alignment(operation.getString("align"));
                    remote(api -> api.setAlignment(align));
                }
                if (operation.has("bold") && !operation.isNull("bold")) {
                    boolean bold = operation.getBoolean("bold");
                    remote(api -> api.setTextBold(bold));
                }
                if (operation.has("size") && !operation.isNull("size")) {
                    float size = readTextSize(operation);
                    remote(api -> api.setTextSize(size));
                }
                String text = operation.getString("text");
                if (!text.endsWith("\n")) {
                    text = text + "\n";
                }
                String line = text;
                remote(api -> api.printText(line));
                break;
            case "align":
                int align = alignment(operation.getString("align"));
                remote(api -> api.setAlignment(align));
                break;
            case "bold":
                boolean bold = operation.getBoolean("enabled");
                remote(api -> api.setTextBold(bold));
                break;
            case "feed":
                int lines = operation.getInt("lines");
                remote(api -> api.nextLine(lines));
                break;
            case "qr":
                String data = operation.getString("data");
                int moduleSize = clampInt(operation.optInt("moduleSize", 6), 1, 16);
                int errorLevel = clampInt(operation.optInt("errorLevel", 1), 0, 3);
                remote(api -> api.printQRCode(data, moduleSize, errorLevel));
                break;
            case "image":
                printImage(operation.getString("base64"));
                break;
            case "table":
                Table table = readTable(operation);
                remote(api -> api.printTableText(table.columns, table.weights, table.alignments));
                break;
            default:
                throw new PrinterException("INVALID_OPERATION", "Commande d'impression inconnue.");
        }
    }

    private void printImage(String raw) throws PrinterException {
        String payload = raw;
        int comma = raw.indexOf(',');
        if (raw.startsWith("data:") && comma >= 0) {
            payload = raw.substring(comma + 1);
        }
        byte[] bytes;
        try {
            bytes = Base64.decode(payload, Base64.DEFAULT);
        } catch (IllegalArgumentException exception) {
            throw new PrinterException("INVALID_OPERATION", "Image illisible.");
        }
        Bitmap decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if (decoded == null) {
            throw new PrinterException("INVALID_OPERATION", "Image illisible.");
        }
        Bitmap toPrint = decoded;
        try {
            if (decoded.getWidth() > MAX_IMAGE_WIDTH_DOTS) {
                int height = Math.max(1, Math.round(
                    decoded.getHeight() * (MAX_IMAGE_WIDTH_DOTS / (float) decoded.getWidth())
                ));
                toPrint = Bitmap.createScaledBitmap(decoded, MAX_IMAGE_WIDTH_DOTS, height, true);
            }
            Bitmap printed = toPrint;
            remote(api -> api.printBitmap(printed));
        } finally {
            if (toPrint != decoded && !toPrint.isRecycled()) {
                toPrint.recycle();
            }
            if (!decoded.isRecycled()) {
                decoded.recycle();
            }
        }
    }

    private static String requireText(JSONObject operation, String key) throws PrinterException {
        String value = operation.optString(key, "").replace("\u0000", "");
        if (value.trim().isEmpty()) {
            throw new PrinterException("INVALID_OPERATION", "Texte manquant.");
        }
        if (value.length() > MAX_TEXT_CHARS) {
            throw new PrinterException("INVALID_OPERATION", "Texte trop long.");
        }
        return value;
    }

    private static float readTextSize(JSONObject operation) throws PrinterException {
        double size = operation.optDouble("size", Double.NaN);
        if (Double.isNaN(size) || size < 8d || size > 96d) {
            throw new PrinterException("INVALID_OPERATION", "Taille de texte hors limite.");
        }
        return (float) size;
    }

    /** Vendor document: 0 left, 1 center, 2 right. */
    static int alignment(String value) throws PrinterException {
        if (value == null) {
            throw new PrinterException("INVALID_OPERATION", "Alignement manquant.");
        }
        switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "left":
                return 0;
            case "center":
                return 1;
            case "right":
                return 2;
            default:
                throw new PrinterException("INVALID_OPERATION", "Alignement inconnu.");
        }
    }

    private static Table readTable(JSONObject operation) throws PrinterException, JSONException {
        JSONArray columns = operation.optJSONArray("columns");
        JSONArray weights = operation.optJSONArray("weights");
        JSONArray alignments = operation.optJSONArray("alignments");
        if (columns == null || weights == null || alignments == null) {
            throw new PrinterException("INVALID_OPERATION", "Tableau incomplet.");
        }
        int count = columns.length();
        if (count < 1 || count > 8 || weights.length() != count || alignments.length() != count) {
            throw new PrinterException("INVALID_OPERATION", "Colonnes du tableau incohérentes.");
        }
        Table table = new Table(count);
        for (int i = 0; i < count; i++) {
            String cell = columns.optString(i, "");
            if (cell.length() > MAX_TEXT_CHARS) {
                throw new PrinterException("INVALID_OPERATION", "Cellule trop longue.");
            }
            table.columns[i] = cell;
            int weight = weights.optInt(i, 0);
            if (weight < 1 || weight > 20) {
                throw new PrinterException("INVALID_OPERATION", "Largeur de colonne hors limite.");
            }
            table.weights[i] = weight;
            table.alignments[i] = alignment(alignments.optString(i, ""));
        }
        return table;
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static long clamp(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }

    private interface RemoteCall {
        void run(PrinterInterface api) throws RemoteException;
    }

    public interface PrinterWork {
        JSObject run() throws PrinterException, JSONException;
    }

    private static final class Table {
        final String[] columns;
        final int[] weights;
        final int[] alignments;

        Table(int count) {
            columns = new String[count];
            weights = new int[count];
            alignments = new int[count];
        }
    }
}
