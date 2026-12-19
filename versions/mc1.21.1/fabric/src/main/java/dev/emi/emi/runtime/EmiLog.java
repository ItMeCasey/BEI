package dev.emi.emi.runtime;

import com.itmecasey.bei.Bei;

public final class EmiLog {
    private EmiLog() {}
    public static void error(String message, Throwable error) { Bei.LOGGER.warn("[EMI] " + message, error); }
}
