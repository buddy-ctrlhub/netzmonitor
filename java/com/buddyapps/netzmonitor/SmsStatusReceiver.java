package com.buddyapps.netzmonitor;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/**
 * Erfährt, ob die „Weiter“-SMS wirklich rausgegangen ist. Ohne diese Rückmeldung
 * sah es in der App aus, als wäre gesendet worden, obwohl das Netz die SMS
 * abgelehnt hat.
 */
public class SmsStatusReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String text;
        switch (getResultCode()) {
            case Activity.RESULT_OK:
                text = "SMS gesendet";
                break;
            case android.telephony.SmsManager.RESULT_ERROR_NO_SERVICE:
                text = "Kein Netz – SMS nicht gesendet";
                break;
            case android.telephony.SmsManager.RESULT_ERROR_RADIO_OFF:
                text = "Flugmodus – SMS nicht gesendet";
                break;
            case android.telephony.SmsManager.RESULT_ERROR_GENERIC_FAILURE:
                text = "Netz hat die SMS abgelehnt";
                break;
            default:
                text = "SMS fehlgeschlagen (" + getResultCode() + ")";
                break;
        }
        SharedPreferences p = ctx.getSharedPreferences("netzmonitor", Context.MODE_PRIVATE);
        p.edit().putString("smsResult", text)
                .putLong("smsResultAt", System.currentTimeMillis()).apply();
    }
}
