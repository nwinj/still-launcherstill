package dev.still.home;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.provider.*;
import java.util.*;

final class Toolbox {
    static final List<String> ALL = Arrays.asList(
        "Phone", "Messages", "Alarm", "Directions", "Music", "Notes", "Camera",
        "Calendar", "Calculator", "Timer", "Album", "Podcasts", "Hotspot",
        "Directory", "Weather", "Authenticator", "Rideshare");
    private final Context context;
    private final PackageManager pm;
    Toolbox(Context ctx) { context = ctx; pm = ctx.getPackageManager(); }

    // One entry per package, even if an app publishes several launcher activities.
    Map<String,String> installed(String self) {
        Map<String,String> result = new HashMap<>();
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo item : pm.queryIntentActivities(query, 0)) {
            String pkg = item.activityInfo.packageName;
            if (!pkg.equals(self)) result.put(pkg, item.loadLabel(pm).toString());
        }
        return result;
    }

    String label(String pkg) {
        try { return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); }
        catch (PackageManager.NameNotFoundException e) { return null; }
    }

    private Intent installedApp(String... packages) {
        for (String pkg : packages) {
            Intent intent = pm.getLaunchIntentForPackage(pkg);
            if (intent != null) return intent;
        }
        return null;
    }
    private Intent category(String name) {
        return Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, name);
    }
    Intent intent(String tool) {
        switch (tool) {
            case "Phone": return new Intent(Intent.ACTION_DIAL);
            case "Messages":
                String sms = Telephony.Sms.getDefaultSmsPackage(context);
                Intent inbox = sms == null ? null : installedApp(sms);
                return inbox != null ? inbox : category(Intent.CATEGORY_APP_MESSAGING);
            case "Alarm": return new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            case "Directions": return category(Intent.CATEGORY_APP_MAPS);
            case "Music": return category(Intent.CATEGORY_APP_MUSIC);
            case "Camera": return new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
            case "Calendar": return category(Intent.CATEGORY_APP_CALENDAR);
            case "Calculator": return category(Intent.CATEGORY_APP_CALCULATOR);
            case "Timer": return new Intent(AlarmClock.ACTION_SHOW_TIMERS);
            case "Album": return category(Intent.CATEGORY_APP_GALLERY);
            case "Hotspot": return new Intent("android.settings.TETHER_SETTINGS");
            case "Directory": return new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=nearby"));
            case "Podcasts": return installedApp("au.com.shiftyjelly.pocketcasts", "de.danoeh.antennapod",
                "com.bambuna.podcastaddict", "fm.player", "com.spotify.music");
            case "Rideshare": return installedApp("com.ubercab", "me.lyft.android");
            case "Weather": return installedApp("com.google.android.apps.weather","com.sec.android.daemonapp",
                "com.accuweather.android", "com.weather.Weather", "org.breezyweather");
            case "Authenticator": return installedApp("com.google.android.apps.authenticator2",
                "com.azure.authenticator", "com.beemdevelopment.aegis", "com.authy.authy",
                "org.fedorahosted.freeotp");
            default: return null;
        }
    }

    Intent fallback(String tool) {
        switch (tool) {
            case "Messages": return new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"));
            case "Directions": return new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="));
            case "Music": return installedApp("com.google.android.apps.youtube.music","com.spotify.music",
                "org.videolan.vlc","com.sec.android.app.music");
            case "Timer": return new Intent(AlarmClock.ACTION_SET_TIMER);
            case "Album": return installedApp("com.google.android.apps.photos", "com.sec.android.gallery3d");
            case "Hotspot": return new Intent(Settings.ACTION_WIRELESS_SETTINGS);
            case "Calculator": return installedApp("com.google.android.calculator","com.sec.android.app.popupcalculator");
            default: return null;
        }
    }
}
