package com.optimize.elykia.senraise;

/** Checked failure of a printer call. {@code code} is stable for the TypeScript layer. */
public class PrinterException extends Exception {
    public final String code;

    public PrinterException(String code, String message) {
        super(message);
        this.code = code;
    }
}
