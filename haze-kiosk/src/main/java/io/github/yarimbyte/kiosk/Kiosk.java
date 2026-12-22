package io.github.yarimbyte.kiosk;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Log;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A device locked to one app: the app's own home screen cannot be left, and only the apps it lets in open. It works only
 * where the app was made the device owner over the cable; everywhere else every call here does nothing. There is no way
 * out on the device itself: the lock is switched by {@link KioskCommandReceiver}, or by the app.
 */
public final class Kiosk {

    static final String TAG = "HazeKiosk";
    /**
     * Shows Android's "Allow USB debugging?" question. Under the lock it would not open, and a cable that is not trusted
     * yet could never switch the lock off.
     */
    private static final String SYSTEM_UI = "com.android.systemui";
    private static final String PREFS = "haze-kiosk";
    private static final String KEY_ON = "on";
    private static final String KEY_ADDED = "added";

    private Kiosk() {}

    /** Whether this app is the device owner. The lock features need Android 9. */
    public static boolean owner(Context context) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && policy(context).isDeviceOwnerApp(context.getPackageName());
    }

    /** Whether the lock is switched on. */
    public static boolean on(Context context) {
        return owner(context) && prefs(context).getBoolean(KEY_ON, false);
    }

    /** Whether Android holds the lock at this moment. */
    public static boolean locked(Context context) {
        return context.getSystemService(ActivityManager.class).getLockTaskModeState() == ActivityManager.LOCK_TASK_MODE_LOCKED;
    }

    /** Whether an app may be shown and opened: all of them without the lock. */
    public static boolean allows(Context context, String packageName) {
        return !on(context) || policy(context).isLockTaskPermitted(packageName);
    }

    /** The apps that open under the lock, this one included. */
    public static Set<String> allowed(Context context) {
        List<String> wanted = new ArrayList<>();
        if (context.getResources().getBoolean(R.bool.kiosk_browser)) wanted.add(browser(context));
        if (context.getResources().getBoolean(R.bool.kiosk_camera)) wanted.add(camera(context));
        wanted.add(context.getString(R.string.kiosk_vpn));
        wanted.addAll(Arrays.asList(context.getResources().getStringArray(R.array.kiosk_allowed)));
        wanted.addAll(prefs(context).getStringSet(KEY_ADDED, Collections.<String>emptySet()));
        return KioskPlan.allowed(context.getPackageName(), wanted, installed(context));
    }

    /** Switches the lock on, lets {@code added} in as well, and brings the home screen to the front. */
    public static void turnOn(Context context, Collection<String> added) {
        if (!owner(context)) throw new IllegalStateException("not the device owner");
        ComponentName home = home(context);
        prefs(context).edit().putBoolean(KEY_ON, true).putStringSet(KEY_ADDED, new HashSet<>(added)).commit();
        context.getPackageManager().setComponentEnabledSetting(home,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        apply(context);
        context.startActivity(new Intent().setComponent(home).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /** Ends the lock; taking the packages back is what makes Android leave it, whatever is in front. */
    public static void turnOff(Context context) {
        if (!owner(context)) return;
        prefs(context).edit().putBoolean(KEY_ON, false).commit();
        policy(context).setLockTaskPackages(admin(context), new String[0]);
        policy(context).setKeyguardDisabled(admin(context), false);
        policy(context).clearPackagePersistentPreferredActivities(admin(context), context.getPackageName());
    }

    /** Gives the device back entirely: this is an ordinary app again. */
    @SuppressWarnings("deprecation")
    public static void release(Context context) {
        if (!owner(context)) return;
        turnOff(context);
        try {
            policy(context).setAlwaysOnVpnPackage(admin(context), null, false);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            Log.w(TAG, "vpn not released: " + e.getClass().getSimpleName());
        }
        policy(context).clearDeviceOwnerApp(context.getPackageName());
    }

    /** Call this in the home screen's {@code onResume}: the lock (re)starts here, after a restart of the device too. */
    public static void enter(Activity home) {
        if (!on(home)) return;
        // Read again each time: an app installed since is let in.
        apply(home);
        if (!locked(home)) home.startLockTask();
    }

    /** The default browser, or the first one when none is chosen (Android's chooser cannot open under the lock). */
    public static String browser(Context context) {
        return handler(context, new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE));
    }

    private static String camera(Context context) {
        return handler(context, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
    }

    private static void apply(Context context) {
        DevicePolicyManager policy = policy(context);
        ComponentName admin = admin(context);
        Set<String> packages = allowed(context);
        packages.add(SYSTEM_UI);
        policy.setLockTaskPackages(admin, packages.toArray(new String[0]));
        // The Home button, the lock screen and the power menu stay; notifications and recents do not.
        policy.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_HOME
            | DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD
            | DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS);
        IntentFilter filter = new IntentFilter(Intent.ACTION_MAIN);
        filter.addCategory(Intent.CATEGORY_HOME);
        filter.addCategory(Intent.CATEGORY_DEFAULT);
        policy.addPersistentPreferredActivity(admin, filter, home(context));
        // Android refuses this on a device with a PIN: its lock screen stays there.
        policy.setKeyguardDisabled(admin, !context.getResources().getBoolean(R.bool.kiosk_lock_screen));
        connectVpn(context, policy, admin);
    }

    // Not a lockdown: other apps keep their connection while the VPN is down.
    private static void connectVpn(Context context, DevicePolicyManager policy, ComponentName admin) {
        String vpn = context.getString(R.string.kiosk_vpn);
        if (!installed(context).contains(vpn)) return;
        try {
            if (!vpn.equals(policy.getAlwaysOnVpnPackage(admin))) policy.setAlwaysOnVpnPackage(admin, vpn, false);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            Log.w(TAG, "always-on vpn refused: " + e.getClass().getSimpleName());
        }
    }

    /** This app's own home screen, also while it is disabled in the manifest. */
    private static ComponentName home(Context context) {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(context.getPackageName());
        for (ResolveInfo info : context.getPackageManager().queryIntentActivities(intent, PackageManager.MATCH_DISABLED_COMPONENTS)) {
            return new ComponentName(info.activityInfo.packageName, info.activityInfo.name);
        }
        throw new IllegalStateException("no activity of this app has the HOME category");
    }

    private static ComponentName admin(Context context) {
        List<ComponentName> active = policy(context).getActiveAdmins();
        if (active != null) {
            for (ComponentName admin : active) {
                if (admin.getPackageName().equals(context.getPackageName())) return admin;
            }
        }
        throw new IllegalStateException("no active device admin");
    }

    private static DevicePolicyManager policy(Context context) {
        return context.getSystemService(DevicePolicyManager.class);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String handler(Context context, Intent intent) {
        PackageManager packages = context.getPackageManager();
        Set<String> installed = installed(context);
        ResolveInfo chosen = packages.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        if (chosen != null && installed.contains(chosen.activityInfo.packageName)) return chosen.activityInfo.packageName;
        for (ResolveInfo info : packages.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)) {
            if (installed.contains(info.activityInfo.packageName)) return info.activityInfo.packageName;
        }
        return null;
    }

    /** Apps with an icon; the chooser and other system parts are not among them. */
    private static Set<String> installed(Context context) {
        List<ResolveInfo> found = context.getPackageManager()
            .queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Set<String> packages = new HashSet<>();
        for (ResolveInfo info : found) packages.add(info.activityInfo.packageName);
        return packages;
    }
}
