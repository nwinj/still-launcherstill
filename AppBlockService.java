package dev.still.home;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.KeyguardManager;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.os.*;
import android.provider.Settings;
import android.telecom.TelecomManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;
import java.util.*;

/**
 * User-enabled focus check, independent of the optional short-video filter.
 * Inspect only the foreground package. Never traverse views or store event data.
 */
public final class AppBlockService extends AccessibilityService {
    private static final int EVENTS=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            | AccessibilityEvent.TYPE_WINDOWS_CHANGED;
    private static boolean connected;
    static boolean ready() { return connected; }

    private Preferences prefs;
    private final Set<String> allowed=new HashSet<>();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private long nextHome, nextToast;
    private final Runnable check=this::checkActiveApp;
    private final Runnable settled=this::checkActiveApp;
    private final Runnable boundary=this::configure;
    private final SharedPreferences.OnSharedPreferenceChangeListener changed=(store,key)->{
        if(key==null || key.equals("until") || key.equals("endElapsed") || key.equals("untimedFeeds")
                || key.equals("paused") || key.equals("breakEnd") || key.equals("setupName")
                || key.equals("apps") || key.equals("tools") || key.equals("session.apps")
                || key.equals("session.tools")) {
            // A single session change may update several preference keys atomically.
            handler.removeCallbacks(boundary);
            handler.postAtFrontOfQueue(boundary);
        }
    };

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        prefs=new Preferences(this);
        prefs.file.registerOnSharedPreferenceChangeListener(changed);
        prefs.file.edit().remove("launcherOnly").apply();
        configure();
    }

    private boolean active() {
        return prefs!=null && prefs.inSession() && !prefs.expired() && !prefs.paused();
    }
    private void configure() {
        handler.removeCallbacksAndMessages(null);
        if(prefs==null) return;
        AccessibilityServiceInfo info=getServiceInfo();
        connected=info!=null;
        if(!connected) return;
        boolean enabled=active();
        info.packageNames=null;
        info.eventTypes=enabled?EVENTS:0;
        setServiceInfo(info);
        allowed.clear();
        nextHome=0;
        if(!enabled) return;
        // The Activity and the service have different in-memory preference objects.
        prefs=new Preferences(this);
        allowed.addAll(prefs.apps);
        allowed.add(getPackageName());
        allowed.addAll(Arrays.asList("android","com.android.systemui","com.android.settings",
                "com.android.phone","com.android.server.telecom","com.android.incallui",
                "com.android.emergency","com.google.android.apps.safetyhub",
                "com.android.permissioncontroller","com.google.android.permissioncontroller"));
        allowHandler(new Intent(Settings.ACTION_SETTINGS));
        allowHandler(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        allowHandler(new Intent(Intent.ACTION_DIAL));
        TelecomManager telecom=getSystemService(TelecomManager.class);
        if(telecom!=null) {
            try { allowed.add(telecom.getDefaultDialerPackage()); }
            catch(SecurityException ignored) { /* The dial intent is also resolved above. */ }
        }
        Toolbox toolbox=new Toolbox(this);
        for(String tool:prefs.tools) {
            if(!allowHandler(toolbox.intent(tool))) allowHandler(toolbox.fallback(tool));
        }
        // Home/Recents providers host navigation on many phones.
        Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for(ResolveInfo r:getPackageManager().queryIntentActivities(home,0)) {
            if(r.activityInfo!=null) allowed.add(r.activityInfo.packageName);
        }
        if(prefs.timed()) {
            long wait=prefs.onBreak()?prefs.breakRemaining():prefs.remaining();
            handler.postDelayed(boundary,Math.max(1,wait));
        }
        if(!prefs.onBreak()) scheduleCheck();
    }

    private boolean allowHandler(Intent intent) {
        if(intent==null) return false;
        ComponentName component=intent.resolveActivity(getPackageManager());
        if(component==null || "android".equals(component.getPackageName())) return false;
        allowed.add(component.getPackageName());
        return true;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if(prefs==null || event==null || (event.getEventType() & EVENTS)==0) return;
        if(prefs.expired()) { configure(); return; }
        if(active() && !prefs.onBreak()) scheduleCheck();
    }

    private void scheduleCheck() {
        // An app opened from Recents or a side panel can take focus after the
        // initial window event. Re-check the actual foreground after the animation.
        handler.removeCallbacks(check); handler.post(check);
        handler.removeCallbacks(settled);
        // A rapid reopen inside the Home cooldown still needs a check after it.
        handler.postDelayed(settled,Math.max(300,nextHome-SystemClock.uptimeMillis()+20));
    }

    private String foreground() {
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(root==null) return null;
        try {
            CharSequence name=root.getPackageName();
            return name==null?null:name.toString();
        } finally { root.recycle(); }
    }

    private boolean canRedirect() {
        return active() && !prefs.onBreak() && getSystemService(PowerManager.class).isInteractive()
                && !getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    private void checkActiveApp() {
        if(!canRedirect()) return;
        String pkg=foreground();
        if(pkg==null || allowed.contains(pkg)) return;
        // Avoid interfering with the system, input methods and non-launchable components.
        try {
            String ime=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);
            if(ime!=null && ime.startsWith(pkg+"/")) return;
        } catch(SecurityException ignored) {
            // A vendor may restrict reading the input method setting.
        }
        if(getPackageManager().getLaunchIntentForPackage(pkg)==null) return;
        long now=SystemClock.uptimeMillis();
        if(now<nextHome) return;
        // Never act solely on a delayed event or a background window.
        if(!pkg.equals(foreground()) || !canRedirect()) return;
        nextHome=now+450;
        if(performGlobalAction(GLOBAL_ACTION_HOME) && now>=nextToast) {
            nextToast=now+3500;
            Toast.makeText(this,"App unavailable during this session",Toast.LENGTH_SHORT).show();
        }
    }

    @Override public void onInterrupt() {
        handler.removeCallbacks(check);
        handler.removeCallbacks(settled);
    }
    private void disconnect() {
        connected=false;
        handler.removeCallbacksAndMessages(null);
        if(prefs!=null) prefs.file.unregisterOnSharedPreferenceChangeListener(changed);
        allowed.clear();
        prefs=null;
    }
    @Override public boolean onUnbind(Intent intent) { disconnect();return super.onUnbind(intent); }
    @Override public void onDestroy() { disconnect();super.onDestroy(); }
}
