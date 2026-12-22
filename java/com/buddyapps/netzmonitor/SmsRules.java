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
     * Kommt die Nachricht von 80112? Nur ein Absender im Titel oder die
     * bekannte o2-Bestätigung zählt. Die Zahl irgendwo im Fließtext reicht
     * nicht: sonst würde jede fremde SMS, die 80112 erwähnt (Bank, Spam),
     * still gelöscht.
     */
    public static boolean from80112(String title, String body, String all) {
        return senderIs80112(title) || all.contains(CONFIRM_MARK);
    }

    /** 80112 als eigene Nummer im Titel, z. B. „80112" oder „80112 – o2". */
    static boolean senderIs80112(String title) {
        if (title == null) return false;
        for (String token : title.split("[^0-9]+")) {
            if (SMS_NUMBER.equals(token)) return true;
        }
        return false;
    }
}
