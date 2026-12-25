package com.buddyapps.netzmonitor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reine Update-Logik ohne Android-Abhängigkeit (auf dem JVM testbar). */
final class UpdateLogic {
    static final String REPO = "buddy-ctrlhub/netzmonitor";
    static final String ASSET = "netzmonitor.apk";

    private UpdateLogic() {}

    /** Liest Tag und richtige APK-Adresse aus der GitHub-Release-Antwort. */
    static String[] parseRelease(String json) {
        if (json == null) return null;
        Matcher tm = Pattern.compile("\"tag_name\"\\s*:\\s*\"v?([^\"]+)\"").matcher(json);
        Matcher am = Pattern.compile("\"browser_download_url\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        String url = null;
        while (am.find()) {
            if (am.group(1).endsWith("/" + ASSET)) {
                url = am.group(1);
                break;
            }
        }
        if (!tm.find() || url == null) return null;
        return new String[]{tm.group(1), url};
    }

    /** Vergleicht Versionsnummern wie 1.5.6 und 1.5.5 Segment für Segment. */
    static boolean isNewer(String remote, String local) {
        if (remote == null || local == null) return false;
        String[] r = remote.split("\\.");
        String[] l = local.split("\\.");
        for (int i = 0; i < Math.max(r.length, l.length); i++) {
            int rv = i < r.length ? parseInt(r[i]) : 0;
            int lv = i < l.length ? parseInt(l[i]) : 0;
            if (rv != lv) return rv > lv;
        }
        return false;
    }

    private static int parseInt(String s) {
        StringBuilder n = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') n.append(c);
            else break;
        }
        if (n.length() == 0) return 0;
        try {
            return Integer.parseInt(n.toString());
        } catch (Exception e) {
            return 0;
        }
    }
}
