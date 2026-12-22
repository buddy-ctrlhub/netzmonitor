package com.buddyapps.netzmonitor;

/**
 * Tests für die 80112-Erkennung - läuft auf dem JVM (android.jar nur als Classpath):
 *   bash test.sh
 */
public class SmsFrom80112Test {

    private static int failed = 0;

    private static void eq(String what, boolean expected, boolean actual) {
        boolean ok = expected == actual;
        System.out.println((ok ? "ok   " : "FAIL ") + what + " -> " + actual
                + (ok ? "" : " (erwartet: " + expected + ")"));
        if (!ok) failed++;
    }

    public static void main(String[] args) {
        String mark = "Zusatzvolumen wurde erfolgreich aktiviert";
        // Absender im Titel (typisch Samsung)
        eq("Titel 80112", true,
                SmsRules.from80112("80112", "Ihr Zusatzvolumen ist da", "80112 Ihr Zusatzvolumen ist da"));
        // Absender mit Zusatz im Titel
        eq("Titel 80112 – o2", true,
                SmsRules.from80112("80112 – o2", "1 GB gebucht", "80112 – o2 1 GB gebucht"));
        // Zahl am Textanfang ist KEIN Absender: eine fremde SMS darf nicht gelöscht werden
        eq("Text beginnt mit 80112 (kein Absender)", false,
                SmsRules.from80112("Nachricht", "80112: 1 GB gebucht", "Nachricht 80112: 1 GB gebucht"));
        // Erwähnung mitten im Text reicht NICHT
        eq("fremde SMS erwähnt 80112", false,
                SmsRules.from80112("Mama", "Ruf mich zurück 80112", "Mama Ruf mich zurück 80112"));
        eq("Code einer fremden App", false,
                SmsRules.from80112("Shop", "Dein Code: 80112", "Shop Dein Code: 80112"));
        // Bekannte Bestätigung wird immer verworfen
        eq("Bestätigung ohne Absender", true,
                SmsRules.from80112("Info", mark, "Info " + mark));
        eq("ganz fremd", false,
                SmsRules.from80112("Bank", "Ihr Konto", "Bank Ihr Konto"));

        System.out.println(failed == 0 ? "ALLE TESTS OK" : failed + " TEST(S) FEHLGESCHLAGEN");
        if (failed > 0) System.exit(1);
    }
}
