package com.buddyapps.netzmonitor;

/**
 * Reine Sende-Logik (ohne Android, damit testbar): Mindestabstand zwischen
 * SMS, Stundenfenster und die harte Kappe pro Stunde.
 */
public final class SendBudget {

    /** Mindestabstand zwischen zwei SMS ohne neue o2-Bestätigung. */
    public static final long MIN_GAP_MS = 15 * 60 * 1000L;
    public static final int MAX_PER_HOUR = 8;

    private SendBudget() {
    }

    /** Rollt das Stundenfenster weiter, wenn die Stunde um ist: {hourStart, hourCount}. */
    public static long[] rollWindow(long now, long hourStart, int hourCount) {
        if (now - hourStart > 3600000L) return new long[]{now, 0};
        return new long[]{hourStart, hourCount};
    }

    /**
     * Block-Start nach einem Neustart: der Traffic-Zähler beginnt bei 0,
     * ein gespeicherter Stand größer als der aktuelle Zähler ist ungültig.
     */
    public static long effectiveBlockStart(long stored, long bytes) {
        return bytes < stored ? bytes : stored;
    }

    /**
     * Wie lange bis zur nächsten Volumen-Prüfung (TrafficStats ist billig).
     * Bei Datenverkehr im Sekundentakt, damit ein schneller Download die
     * 789-MB-Schwelle nicht überspringt; ohne Verkehr wird geschont.
     */
    public static long pollDelayMs(boolean interactive, boolean active,
                                   boolean pendingRecent, boolean mobileAuto) {
        if (pendingRecent) return 5000;
        if (active) return 1000;
        if (interactive) return 2000;
        if (mobileAuto) return 5000;
        return 20000;
    }

    /**
     * Darf jetzt gesendet werden? Nach einer o2-Bestätigung seit dem letzten
     * Send ist der neue Block voll und darf sofort nachgebucht werden; die
     * eine Wiederholung (resend) umgeht nur den Mindestabstand.
     */
    public static boolean canSend(long now, long lastSend, long lastConfirm,
                                  long hourStart, int hourCount, boolean resend) {
        boolean confirmedSinceSend = lastConfirm > 0 && lastConfirm >= lastSend;
        if (!resend && !confirmedSinceSend && lastSend > 0 && now - lastSend < MIN_GAP_MS) return false;
        return rollWindow(now, hourStart, hourCount)[1] < MAX_PER_HOUR;
    }
}
