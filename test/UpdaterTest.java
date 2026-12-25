package com.buddyapps.netzmonitor;

/** Versionsvergleich und Release-Antwort für das Ein-Klick-Update. */
public class UpdaterTest {
    private static int failed = 0;

    private static void eq(String what, Object expected, Object actual) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        System.out.println((ok ? "ok   " : "FAIL ") + what + " -> " + actual
                + (ok ? "" : " (erwartet: " + expected + ")"));
        if (!ok) failed++;
    }

    public static void main(String[] args) {
        eq("1.5.6 > 1.5.5", true, UpdateLogic.isNewer("1.5.6", "1.5.5"));
        eq("1.5.5 = 1.5.5", false, UpdateLogic.isNewer("1.5.5", "1.5.5"));
        eq("1.6 > 1.5.5", true, UpdateLogic.isNewer("1.6", "1.5.5"));
        eq("2.0 > 1.9.9", true, UpdateLogic.isNewer("2.0", "1.9.9"));
        eq("1.5.5 < 1.5.6", false, UpdateLogic.isNewer("1.5.5", "1.5.6"));
        eq("1.5.10 > 1.5.9", true, UpdateLogic.isNewer("1.5.10", "1.5.9"));
        eq("leer nie neuer", false, UpdateLogic.isNewer("", "1.5.5"));
        String json = "{\"tag_name\":\"v1.5.6\",\"assets\":[{\"name\":\"notes.txt\",\"browser_download_url\":\"https://github.com/buddy-ctrlhub/netzmonitor/releases/download/v1.5.6/notes.txt\"},{\"name\":\"netzmonitor.apk\",\"browser_download_url\":\"https://github.com/buddy-ctrlhub/netzmonitor/releases/download/v1.5.6/netzmonitor.apk\"}]}";
        String[] rel = UpdateLogic.parseRelease(json);
        eq("Release-Tag gelesen", "1.5.6", rel == null ? null : rel[0]);
        eq("APK-Link gewählt", true, rel != null && rel[1].endsWith("/netzmonitor.apk"));
        eq("ohne APK unbrauchbar", null, UpdateLogic.parseRelease("{\"tag_name\":\"v9\"}"));
        if (failed > 0) throw new AssertionError(failed + " Tests fehlgeschlagen");
        System.out.println("ALLE TESTS OK");
    }
}
