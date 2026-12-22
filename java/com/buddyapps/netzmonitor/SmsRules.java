package com.buddyapps.netzmonitor;

/**
 * Reine Regeln rund um die o2-SMS - ohne Android, damit sie testbar sind.
 */
public final class SmsRules {

    public static final String SMS_NUMBER = "80112";
    public static final String CONFIRM_MARK = "Zusatzvolumen wurde erfolgreich aktiviert";

    private SmsRules() {
    }

    /**
     * Kommt die Nachricht von 80112? „80112“ irgendwo im Fließtext reicht
     * nicht: sonst würde jede fremde SMS, die die Zahl erwähnt, still gelöscht.
     */
    public static boolean from80112(String title, String body, String all) {
        return title.contains(SMS_NUMBER)
                || body.trim().startsWith(SMS_NUMBER)
                || all.contains(CONFIRM_MARK);
    }
}
