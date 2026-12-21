package com.buddyapps.netzmonitor;

/** Kleiner Selbsttest ohne Test-Framework: siehe README, Abschnitt „Selbst bauen". */
public class SelfCheck {
    public static void main(String[] args) {
        // Absender im Titel (üblich)
        check(SmsNotifyListener.from80112("80112", "Ihr Zusatzvolumen", "80112 Ihr Zusatzvolumen"));
        // Absender am Anfang des Texts (manche SMS-Apps)
        check(SmsNotifyListener.from80112("Nachricht", "80112: Zusatzvolumen aktiviert",
                "Nachricht 80112: Zusatzvolumen aktiviert"));
        // Bekannte o2-Bestätigung ohne erkennbaren Absender
        check(SmsNotifyListener.from80112("Unbekannt", "Hallo",
                "Unbekannt Hallo Zusatzvolumen wurde erfolgreich aktiviert"));
        // Fremde SMS, die die Zahl nur erwähnt: darf nicht gelöscht werden
        check(!SmsNotifyListener.from80112("Mama", "Ruf mal 80112 an", "Mama Ruf mal 80112 an"));
        check(!SmsNotifyListener.from80112("Shop", "Dein Code: 80112", "Shop Dein Code: 80112"));
        System.out.println("SelfCheck OK");
    }

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }
}
