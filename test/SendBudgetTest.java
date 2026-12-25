package com.buddyapps.netzmonitor;

/**
 * Grenzwerte der Sende-Logik (Mindestabstand, Stundenfenster, Kappe).
 * Läuft auf dem JVM: bash test.sh
 */
public class SendBudgetTest {

    private static int failed = 0;

    private static void eq(String what, boolean expected, boolean actual) {
        boolean ok = expected == actual;
        System.out.println((ok ? "ok   " : "FAIL ") + what + " -> " + actual
                + (ok ? "" : " (erwartet: " + expected + ")"));
        if (!ok) failed++;
    }

    public static void main(String[] args) {
        long now = 100000000L;
        long min = SendBudget.MIN_GAP_MS;

        eq("erster Send ohne Historie", true,
                SendBudget.canSend(now, 0, 0, 0, 0, false));
        eq("14 Min nach letztem Send gesperrt", false,
                SendBudget.canSend(now, now - min + 60000, 0, now, 1, false));
        eq("15 Min nach letztem Send frei", true,
                SendBudget.canSend(now, now - min, 0, now, 1, false));
        eq("Bestätigung nach Send hebt die Sperre auf", true,
                SendBudget.canSend(now, now - 60000, now - 30000, now, 1, false));
        eq("Wiederholung umgeht die Sperre", true,
                SendBudget.canSend(now, now - 60000, 0, now, 1, true));
        eq("Kappe 8/h blockt", false,
                SendBudget.canSend(now, now - 2 * min, now - min, now, SendBudget.MAX_PER_HOUR, false));
        eq("7 von 8 geht noch", true,
                SendBudget.canSend(now, now - 2 * min, now - min, now, SendBudget.MAX_PER_HOUR - 1, false));
        eq("neue Stunde setzt die Kappe zurück", true,
                SendBudget.canSend(now, now - 2 * min, now - min, now - 3600001, SendBudget.MAX_PER_HOUR, false));
        eq("Block-Start nach Neustart korrigiert", true,
                SendBudget.effectiveBlockStart(500L, 100L) == 100L);
        eq("gültiger Block-Start bleibt", true,
                SendBudget.effectiveBlockStart(500L, 900L) == 500L);
        // 0 heißt „noch nicht gesetzt" und wird vom Aufrufer initialisiert, nicht hier.
        eq("ungesetzter Block-Start bleibt 0", true,
                SendBudget.effectiveBlockStart(0L, 100L) == 0L);

        // Prüfintervall: bei Datenfluss schneller, sonst sparsam
        eq("Datenfluss: 1 s", true, SendBudget.pollDelayMs(false, true, false, true) == 1000L);
        eq("Bildschirm an: 2 s", true, SendBudget.pollDelayMs(true, false, false, false) == 2000L);
        eq("Standby mit Mobilfunk-Automatik: 5 s", true,
                SendBudget.pollDelayMs(false, false, false, true) == 5000L);
        eq("Standby ohne Automatik: 20 s", true,
                SendBudget.pollDelayMs(false, false, false, false) == 20000L);
        eq("nach Send auf Bestätigung warten: 5 s", true,
                SendBudget.pollDelayMs(true, false, true, false) == 5000L);

        System.out.println(failed == 0 ? "ALLE TESTS OK" : failed + " TEST(S) FEHLGESCHLAGEN");
        if (failed > 0) System.exit(1);
    }
}
