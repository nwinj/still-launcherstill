package dev.still.home;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.*;
import android.os.*;
import android.view.accessibility.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static android.view.accessibility.AccessibilityEvent.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,shadows=ShortVideoTest.ServiceShadow.class)
public class AppBlockTest {
    static final String ALLOWED="example.read", OTHER="example.games";
    ServiceController<AppBlockService> controller;
    AppBlockService service;
    ShortVideoTest.ServiceShadow system;
    Preferences prefs;

    @Before public void setup() {
        connect();
        prefs=new Preferences(service);
        install(ALLOWED);
        install(OTHER);
        prefs.toggle(prefs.apps,ALLOWED);
        idle();
    }
    @After public void close() {controller.destroy();}
    void connect() {
        controller=Robolectric.buildService(AppBlockService.class).create();
        service=controller.get();
        system=org.robolectric.shadow.api.Shadow.extract(service);
        service.onServiceConnected();
    }
    void install(String pkg) {
        var pm=shadowOf(service.getPackageManager());
        ComponentName main=new ComponentName(pkg,pkg+".Main");
        var info=pm.addActivityIfNotPresent(main);
        info.exported=true;
        pm.addOrUpdateActivity(info);
        IntentFilter f=new IntentFilter(Intent.ACTION_MAIN);
        f.addCategory(Intent.CATEGORY_LAUNCHER);
        pm.addIntentFilterForActivity(main,f);
    }
    void idle(){shadowOf(Looper.getMainLooper()).idle();}
    void advance(long ms){shadowOf(Looper.getMainLooper()).idleFor(ms,TimeUnit.MILLISECONDS);}
    void foreground(String pkg) {
        system.root=AccessibilityNodeInfo.obtain();
        system.root.setPackageName(pkg);
    }
    void event(int type,String pkg) {
        AccessibilityEvent event=AccessibilityEvent.obtain(type);
        if(pkg!=null) event.setPackageName(pkg);
        service.onAccessibilityEvent(event);
        idle();
    }
    void homes(int count) {
        assertEquals(Collections.nCopies(count,AccessibilityService.GLOBAL_ACTION_HOME),
                system.getGlobalActionsPerformed());
    }
    @Test @Config(sdk={28,34,35})
    public void recentsOrSidebarOnlyRedirectDuringSession() {
        assertTrue(AppBlockService.ready());
        assertEquals(0,system.info.eventTypes);
        foreground(OTHER); event(TYPE_WINDOW_STATE_CHANGED,OTHER);
        assertEquals(0,system.reads);
        foreground(ALLOWED); prefs.start(20);idle();
        assertTrue((system.info.eventTypes & TYPE_WINDOWS_CHANGED)!=0);
        assertTrue((system.info.eventTypes & TYPE_WINDOW_STATE_CHANGED)!=0);
        event(TYPE_WINDOW_STATE_CHANGED,ALLOWED);
        homes(0);
        foreground(OTHER);event(TYPE_WINDOW_STATE_CHANGED,OTHER);
        homes(1);
        foreground(ALLOWED);advance(600);
        // A sidebar may report a window change without a package name.
        foreground(OTHER);event(TYPE_WINDOWS_CHANGED,null);
        homes(2);
        foreground(ALLOWED);advance(600);
        event(TYPE_WINDOW_STATE_CHANGED,OTHER);
        homes(2);
    }
    @Test public void handlesDelayedFocusAndSkipsStaleForeground() {
        prefs.start(0);idle();
        system.root=null;
        event(TYPE_WINDOWS_CHANGED,null);
        foreground(OTHER);advance(305);
        homes(1);
        foreground(ALLOWED);advance(500);
        event(TYPE_WINDOW_STATE_CHANGED,OTHER);
        advance(320);
        homes(1);
        foreground(OTHER);
        system.nextRoot=AccessibilityNodeInfo.obtain();
        system.nextRoot.setPackageName(ALLOWED);
        event(TYPE_WINDOW_STATE_CHANGED,OTHER);
        homes(1);
    }
    @Test public void breakExpiryReturnsHomeWithoutAnotherEvent() {
        prefs.start(15);idle();
        assertTrue(prefs.useParachute());idle();
        foreground(OTHER);event(TYPE_WINDOW_STATE_CHANGED,OTHER);
        advance(299999);homes(0);
        advance(1);homes(1);
        foreground(ALLOWED);advance(1000);
        assertTrue(prefs.useParachute());idle();
        foreground(OTHER);event(TYPE_WINDOWS_CHANGED,null);homes(1);
        prefs.endBreak();idle();
        homes(2);
    }
    @Test public void shortBreakEndsWithSessionAndNeverRedirects() {
        prefs.start(1);idle();
        prefs.useParachute();idle();
        foreground(OTHER);
        advance(60000);event(TYPE_WINDOWS_CHANGED,null);
        assertEquals(0,system.info.eventTypes);homes(0);
        assertTrue(prefs.endSession());idle();
        event(TYPE_WINDOW_STATE_CHANGED,OTHER);homes(0);
    }
    @Test public void untimedRemovalExitAndDisconnect() {
        foreground(ALLOWED);prefs.start(0);idle();homes(0);
        prefs.toggle(prefs.apps,ALLOWED);idle();homes(1);
        prefs.endSession();idle();advance(1000);
        assertEquals(0,system.info.eventTypes);
        foreground(OTHER);event(TYPE_WINDOW_STATE_CHANGED,OTHER);homes(1);
        prefs.start(0);idle();homes(2);
        controller.destroy();
        assertFalse(AppBlockService.ready());
        connect();foreground(OTHER);idle();homes(1);
    }
    @Test public void recalledSetupUsesItsOwnSelectionAndRejectsOtherApps() {
        prefs.saveSetup("Read",10);
        prefs.toggle(prefs.apps,ALLOWED);
        prefs.toggle(prefs.apps,OTHER);
        prefs.preview(prefs.setups().get(0));
        foreground(ALLOWED);prefs.start(10);idle();homes(0);
        foreground(OTHER);event(TYPE_WINDOWS_CHANGED,null);homes(1);
    }
    @Test public void toolProviderAndCriticalSurfacesStayAccessible() {
        String calculator="com.google.android.calculator";
        install(calculator);
        prefs.start(0);idle();
        for(String pkg:Arrays.asList("com.android.settings","com.android.phone",
                "com.android.systemui","com.android.emergency","example.noicon",service.getPackageName(),calculator)) {
            if(!pkg.startsWith("example.") && !pkg.equals(service.getPackageName())) install(pkg);
            foreground(pkg);event(TYPE_WINDOW_STATE_CHANGED,pkg);advance(500);homes(0);
        }
        prefs.toggle(prefs.tools,"Calculator");idle();homes(1);
    }
    @Test public void noActionsOnLockScreenOrOutsideSession() {
        var keyguard=shadowOf(service.getSystemService(KeyguardManager.class));
        keyguard.setKeyguardLocked(true);
        foreground(OTHER);prefs.start(2);idle();
        event(TYPE_WINDOW_STATE_CHANGED,OTHER);advance(500);homes(0);
        keyguard.setKeyguardLocked(false);
        event(TYPE_WINDOWS_CHANGED,null);homes(1);
        advance(120000);
        assertTrue(prefs.expired());assertEquals(0,system.info.eventTypes);
        event(TYPE_WINDOW_STATE_CHANGED,OTHER);homes(1);
    }
    @Test public void immediateReopenIsCheckedAfterNavigationSettles() {
        prefs.start(0);idle();
        foreground(OTHER);event(TYPE_WINDOW_STATE_CHANGED,OTHER);homes(1);
        foreground(ALLOWED);event(TYPE_WINDOWS_CHANGED,null);advance(30);
        foreground(OTHER);event(TYPE_WINDOWS_CHANGED,null);
        homes(1);advance(500);homes(2);
    }
}
