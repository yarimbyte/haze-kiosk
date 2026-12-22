package io.github.yarimbyte.kiosk;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import java.util.Arrays;
import java.util.Collections;

/**
 * The cable's side of the lock, for the first setup and as the last resort. The manifest guards it with
 * {@code android.permission.DUMP}, which adb's shell holds and no installed app can get. The answer is the broadcast's
 * result, so the command's own output says what happened:
 * {@code adb shell am broadcast -n <your app>/io.github.yarimbyte.kiosk.KioskCommandReceiver -a io.github.yarimbyte.kiosk.STATUS}.
 */
public final class KioskCommandReceiver extends BroadcastReceiver {

    private static final String PREFIX = "io.github.yarimbyte.kiosk.";
    /** With ON: more package names to let in, separated by commas. */
    private static final String EXTRA_ALLOW = "allow";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = String.valueOf(intent.getAction());
        try {
            switch (action) {
                case PREFIX + "ON":
                    String allow = intent.getStringExtra(EXTRA_ALLOW);
                    Kiosk.turnOn(context, allow == null ? Collections.<String>emptyList() : Arrays.asList(allow.split(",")));
                    break;
                case PREFIX + "OFF":
                    Kiosk.turnOff(context);
                    break;
                case PREFIX + "RELEASE":
                    Kiosk.release(context);
                    break;
                case PREFIX + "STATUS":
                    break;
                default:
                    setResultData("unknown command");
                    return;
            }
            String status = "owner=" + Kiosk.owner(context) + " on=" + Kiosk.on(context)
                + " locked=" + Kiosk.locked(context) + " allowed=" + Kiosk.allowed(context);
            Log.i(Kiosk.TAG, action + " " + status);
            setResultData(status);
        } catch (RuntimeException e) {
            Log.w(Kiosk.TAG, action + " failed", e);
            setResultData("failed: " + e.getMessage());
        }
    }
}
