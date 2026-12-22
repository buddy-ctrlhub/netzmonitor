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
                text = ctx.getString(R.string.sms_ok);
                break;
            case android.telephony.SmsManager.RESULT_ERROR_NO_SERVICE:
                text = ctx.getString(R.string.sms_err_no_service);
                break;
            case android.telephony.SmsManager.RESULT_ERROR_RADIO_OFF:
                text = ctx.getString(R.string.sms_err_radio_off);
                break;
            default:
                // GENERIC_FAILURE heißt alles Mögliche (Guthaben, Nummer, Netz):
                // lieber neutral mit Code melden als „Netz hat abgelehnt" behaupten.
                text = ctx.getString(R.string.sms_err_generic, getResultCode());
                break;
        }
        SharedPreferences p = ctx.getSharedPreferences("netzmonitor", Context.MODE_PRIVATE);
        p.edit().putString("smsResult", text)
                .putLong("smsResultAt", System.currentTimeMillis()).apply();
    }
}
