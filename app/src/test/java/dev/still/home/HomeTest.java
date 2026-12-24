package dev.still.home;

import android.app.KeyguardManager;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import java.io.*;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import static dev.still.home.MainActivity.Screen.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers="w393dp-h852dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HomeTest {
    MainActivity a;
    ActivityController<MainActivity> controller;

    @Before public void setup() {
        shadowOf(RuntimeEnvironment.getApplication().getSystemService(BatteryManager.class))
            .setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY,87);
        controller=Robolectric.buildActivity(MainActivity.class).setup();
        a=controller.get();
        // Existing launcher-only regression cases use the explicit skip option.
        a.prefs.file.edit().putBoolean("launcherOnly",true).apply();
    }
    @After public void close() { controller.pause().stop().destroy(); }
    private View find(View v,String text) {
        if(text.equals(v.getContentDescription()) ||
                (v instanceof TextView && text.contentEquals(((TextView)v).getText()))) return v;
        if(v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++) {
                View found=find(g.getChildAt(i),text);
                if(found!=null)return found;
            }
        }
        return null;
    }
    private void click(String name) {
        View v=find(a.root,name);
        assertNotNull(name,v);
        assertTrue(v.performClick());
    }
    private void capture(String name) throws Exception {
        int w=a.dp(a.getResources().getConfiguration().screenWidthDp);
        int h=a.dp(a.getResources().getConfiguration().screenHeightDp);
        for(int i=0;i<2;i++){
            a.root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            a.root.layout(0,0,w,h);
        }
        if(name.equals("Home")||name.equals("Small")) {
            View phone=find(a.root,"Phone");
            assertTrue("Touch target too small",phone.getHeight()>=a.dp(48));
        }
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        a.root.draw(new Canvas(b));
        if(name.endsWith("Clock")) {
            int ink=0;
            for(int x=0;x<w;x+=4)for(int y=h/3;y<h/2;y+=4)
                if(Color.red(b.getPixel(x,y))>127) ink++;
            assertTrue("Clock digits not visible",ink>80);
        }
        File dir=new File("build/screens"); dir.mkdirs();
        try(OutputStream out=new FileOutputStream(new File(dir,name+".png"))) {
            assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
        }
        b.recycle();
    }

    @Test public void navigation() throws Exception {
        capture("Home");
        assertNotNull(find(a.root,"Phone"));
        click("Page 1 of 2. Next page");
        assertNotNull(find(a.root,"Calendar"));
        capture("Second");
        a.onBackPressed();
        click("Show clock"); capture("Clock");
        click("Open toolbox");
        assertEquals(HOME,a.screen);
        click("Settings"); capture("Settings");
        click("Tools"); capture("Tools");
        click("Music, selected");
        a.onBackPressed(); a.onBackPressed();
        assertNull(find(a.root,"Music"));
        click("Session timer");capture("Session");
        click("30 minutes"); capture("Review");
        assertFalse(a.prefs.timed());
        click("Start session");
        assertTrue(a.prefs.timed());
        capture("TimedHome");
        click("Session timer"); capture("Running");
        click("Use a parachute"); capture("ConfirmBreak");
        click("Cancel");
        assertEquals(3,a.prefs.available());
    }
    @Test public void limitAndPersistence() {
        Preferences p=a.prefs;
        for(int i=0;i<10;i++) assertTrue(p.toggle(p.apps,"pkg."+i));
        assertFalse(p.toggle(p.apps,"pkg.10"));
        assertTrue(p.toggle(p.apps,"pkg.4"));
        assertTrue(p.toggle(p.apps,"pkg.10"));
        assertEquals(10,p.apps.size());
        assertEquals(p.apps,new Preferences(a).apps);
        assertFalse(p.toggle(p.tools,"Phone"));
    }
    @Test public void expiredSessionStaysInStill() {
        a.prefs.file.edit().putString("previous","other.home/.Launcher").commit();
        a.startSession(1);
        SystemClock.sleep(60_000);
        shadowOf(Looper.getMainLooper()).idleFor(1100,TimeUnit.MILLISECONDS);
        assertRegularHome();
        assertEquals(3,a.prefs.available());
    }
    @Test public void timedSessionLocksSelectionsAndExit() {
        a.prefs.toggle(a.prefs.apps,"example.app");
        a.startSession(180);
        long end=a.prefs.deadline();
        assertTrue(a.prefs.timed());
        assertNull(find(a.root,"Settings"));
        a.leave();
        assertFalse(a.prefs.paused());
        assertNull(find(a.root,"Leave now"));
        assertNull(find(a.root,"Use without a timer"));
        a.settings(); assertEquals(FOCUS,a.screen);
        a.apps(); assertEquals(FOCUS,a.screen);
        a.tools(); assertEquals(FOCUS,a.screen);
        a.startSession(1);
        assertEquals(end,a.prefs.deadline());
        assertFalse(a.prefs.toggle(a.prefs.apps,"example.app"));
        assertFalse(a.prefs.toggle(a.prefs.apps,"another.app"));
        assertFalse(a.prefs.toggle(a.prefs.tools,"Camera"));
        controller.newIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER));
        assertTrue(a.prefs.timed());
        assertEquals(HOME,a.screen);
        assertEquals(end,a.prefs.deadline());
    }
    @Test public void freeModeCanLeaveAndReturn() {
        a.settings(); click("Leave Still, Return to your usual launcher");
        assertTrue(a.prefs.paused());
        controller.newIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER));
        assertFalse(a.prefs.paused());
        assertEquals(HOME,a.screen);
    }
    @Test public void threeBreaksAndNoFourth() {
        // This test advances five minutes in a single jump. Do not generate intermediate animation frames.
        org.robolectric.shadows.ShadowChoreographer.setPaused(true);
        a.startSession(60);
        long end=a.prefs.deadline();
        for(int left=2;left>=0;left--) {
            click("Parachutes");click("Use a parachute");click("Start break");
            assertEquals(BREAK,a.screen);
            assertEquals(left,a.prefs.available());
            assertFalse(a.prefs.useParachute());
            assertFalse(a.prefs.toggle(a.prefs.tools,"Music"));
            assertFalse(a.prefs.toggle(a.prefs.apps,"another.app"));
            assertFalse(a.prefs.setPaused(true));
            assertFalse(a.prefs.start(20));
            assertEquals(end,a.prefs.deadline());
            Preferences stored=new Preferences(a);
            assertEquals(left,stored.available());
            assertTrue(stored.onBreak());
            SystemClock.sleep(299_000);
            assertTrue(stored.onBreak());
            SystemClock.sleep(1_000);
            assertFalse(stored.onBreak());
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(HOME,a.screen);
        }
        click("Session timer");
        assertNotNull(find(a.root,"No parachutes left"));
        assertNull(find(a.root,"Use a parachute"));
        assertFalse(a.prefs.useParachute());
        assertEquals(45*60_000L,a.prefs.remaining(),1000.0);
    }
    @Test public void shorterSessionCapsBreakAndNextSessionResets() {
        Preferences state=a.prefs;
        assertFalse(state.useParachute());
        assertTrue(state.start(2));
        assertTrue(state.useParachute());
        assertTrue(state.breakRemaining()<=120000);
        SystemClock.sleep(120000);
        assertTrue(state.expired());
        assertFalse(state.onBreak());
        assertTrue(state.setPaused(true));
        assertTrue(state.toggle(state.apps,"another.app"));
        assertTrue(state.start(90));
        assertEquals(3,state.available());
    }
    @Test public void survivesRecreationDuringBreak() {
        a.startSession(45);
        click("Parachutes");click("Use a parachute");click("Start break");
        controller.recreate(); a=controller.get();
        assertEquals(2,a.prefs.available());
        assertEquals(BREAK,a.screen);
        click("End break");
        assertEquals(HOME,a.screen);
        assertEquals(2,a.prefs.available());
        assertTrue(a.prefs.timed());
        assertFalse(a.prefs.onBreak());
    }
    @Test public void customDuration() throws Exception {
        click("Session timer");
        click("Next");
        assertEquals(FOCUS,a.screen);
        EditText hours=(EditText)findEdit(a.root);
        EditText minutes=(EditText)((ViewGroup)hours.getParent()).getChildAt(2);
        hours.setText("1"); minutes.setText("35");
        capture("Custom");
        click("Next");
        assertNotNull(find(a.root,"1 hr 35 min"));
        click("Start session");
        assertEquals(95*60_000L,a.prefs.remaining(),1000.0);
    }
    @Test public void clockOnScreenOff() {
        a.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(CLOCK,a.screen);
        assertNull(find(a.root,"Messages"));
        shadowOf(a.getSystemService(KeyguardManager.class)).setKeyguardLocked(true);
        click("Open toolbox");
        assertEquals(CLOCK,a.screen);
        assertNull(find(a.root,"Messages"));
    }
    @Test public void disabledCover() {
        a.prefs.cover(false);
        a.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(HOME,a.screen);
    }
    @Test @Config(qualifiers="w320dp-h568dp-xhdpi")
    public void smallDisplay() throws Exception { capture("Small"); a.clock();capture("SmallClock"); }

    private static final String[] SAMPLE={"Gmail","Instagram","Drive","Kindle","Meet","Photos","Signal","Slack","WhatsApp","Zoom"};
    private String pkg(String name) { return "example."+name.toLowerCase(java.util.Locale.ROOT); }
    private void installSampleApps() { installApps(SAMPLE); }
    private void installApps(String[] names) {
        var pm=shadowOf(a.getPackageManager());
        for(String name:names) {
            String pkg="example."+name.toLowerCase(java.util.Locale.ROOT);
            ComponentName component=new ComponentName(pkg,pkg+".Main");
            var info=pm.addActivityIfNotPresent(component);
            info.nonLocalizedLabel=name;
            info.applicationInfo.nonLocalizedLabel=name;
            info.exported=true;
            pm.addOrUpdateActivity(info);
            IntentFilter f=new IntentFilter(Intent.ACTION_MAIN); f.addCategory(Intent.CATEGORY_LAUNCHER);
            pm.addIntentFilterForActivity(component,f);
        }
    }
    @Test public void appSelectionAndLaunch() throws Exception {
        installSampleApps();
        click("Session timer");
        click("Use without a timer");
        click("My apps, Choose apps");
        for(int i=0;i<100 && find(a.root,"Gmail, unselected")==null;i++) {
            Thread.sleep(10);
            shadowOf(Looper.getMainLooper()).idle();
        }
        click("Gmail, unselected"); click("Instagram, unselected");
        capture("MyApps");
        ((EditText)findEdit(a.root)).setText("Inst");
        // ListView commits the filtered rows on the next layout pass.
        capture("FilteredPicker");
        assertNull(find(a.root,"Gmail, selected"));
        assertNotNull(find(a.root,"Instagram, selected"));
        click("Done");
        assertEquals(CONFIRM,a.screen);
        capture("UntimedApps");
        click("Start without a timer");
        assertEquals(2,a.prefs.apps.size());
        click("Gmail");
        assertEquals("example.gmail",shadowOf(a).getNextStartedActivity().getComponent().getPackageName());
        a.startSession(30);
        click("Session timer");click("Use a parachute");click("Start break");
        for(int i=0;i<100 && find(a.root,"Kindle")==null;i++) {
            Thread.sleep(10); shadowOf(Looper.getMainLooper()).idle();
        }
        capture("Break");
        assertNull(find(a.root,"Kindle, unselected"));
        click("Kindle");
        assertEquals("example.kindle",shadowOf(a).getNextStartedActivity().getComponent().getPackageName());
        assertEquals(2,a.prefs.apps.size());
        controller.pause().stop();
        SystemClock.sleep(301000);
        controller.restart().start().resume();
        assertEquals(HOME,a.screen);
        assertNull(find(a.root,"Kindle"));
    }
    private View findEdit(View v) {
        if(v instanceof EditText) return v;
        if(v instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++) {
            View field=findEdit(g.getChildAt(i)); if(field!=null)return field;
        }
        return null;
    }
    @Test public void notesPersistLocally() {
        click("Notes");click("New note");
        ((EditText)findEdit(a.root)).setText("To do");
        click("Save");
        assertNotNull(find(a.root,"To do"));
        a.onBackPressed();click("Notes");
        assertNotNull(find(a.root,"To do"));
    }
    @Test @Config(sdk={28,35})
    @GraphicsMode(GraphicsMode.Mode.LEGACY)
    public void launcherAcrossVersions() {
        assertNotNull(find(a.root,"Phone"));
        click("Show clock");click("Open toolbox");
        click("Session timer");click("1 hour");click("Start session");
        assertTrue(a.prefs.deadline()>0);
    }

    @Test public void chooseVideoAppsAndCheckAccessBeforeStarting() throws Exception {
        click("Session timer"); click("30 minutes");
        click("Block short videos, Off · Choose apps");
        assertEquals(VIDEOS,a.screen);
        click("Select all");
        assertEquals(5,a.prefs.videoApps().size());
        click("Facebook, selected, Reels");
        click("Reddit, selected, Watch & video feeds");
        assertEquals(3,a.prefs.videoApps().size());
        capture("Videos");
        a.onBackPressed();
        assertEquals(CONFIRM,a.screen);
        click("Set up video blocking");
        assertEquals(VIDEOS,a.screen);
        assertFalse(a.prefs.timed());
        click("Open Accessibility settings");
        assertEquals(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS,
                shadowOf(a).getNextStartedActivity().getAction());
        controller.recreate(); a=controller.get();
        assertEquals(VIDEOS,a.screen);
        assertEquals(3,a.prefs.videoApps().size());
        click("Continue without blocking");
        assertTrue(a.prefs.videoApps().isEmpty());
        click("Start session");
        assertTrue(a.prefs.timed());
        assertEquals(30*60_000L,a.prefs.remaining(),1000.0);
    }

    @Test @Config(shadows=ShortVideoTest.ServiceShadow.class)
    public void connectedBlockerReviewAndBreak() throws Exception {
        var service=Robolectric.buildService(ShortVideoService.class).create();
        try {
            service.get().onServiceConnected();
            click("Session timer"); click("30 minutes");
            click("Block short videos, Off · Choose apps");
            click("Instagram, unselected, Reels");
            click("YouTube, unselected, Shorts");
            click("Snapchat, unselected, Spotlight");
            capture("Picker");
            click("Done");
            capture("VideoReview");
            click("Start session");
            assertTrue(a.prefs.blocksVideos(VideoFeed.SNAPCHAT.pkg));
            assertFalse(a.prefs.blocksVideos(VideoFeed.FACEBOOK.pkg));
            click("Parachutes"); capture("VideoSession");
            click("Use a parachute"); click("Start break");
            assertTrue(a.prefs.blocksVideos(VideoFeed.INSTAGRAM.pkg));
            assertFalse(a.prefs.setVideoApps(java.util.Collections.emptySet()));
            a.videoPicker(1);
            assertEquals(BREAK,a.screen);
        } finally {service.destroy();}
    }

    @Test @Config(qualifiers="en-rUS-w412dp-h824dp-xxhdpi")
    public void referenceClock() throws Exception {
        android.provider.Settings.System.putString(a.getContentResolver(),
                android.provider.Settings.System.TIME_12_24,"12");
        shadowOf(a.getSystemService(KeyguardManager.class)).setKeyguardLocked(true);
        a.clock();
        a.tick(new java.util.GregorianCalendar(2026,11,23,6,38).getTime());
        capture("ReferenceClock");
        assertNotNull(find(a.root,"6:38"));
        assertNotNull(find(a.root,"Wednesday, December 23"));
        assertNotNull(find(a.root,"87%"));
        assertEquals(1,allGlyphs(a.root));
        controller.recreate(); a=controller.get();
        assertEquals(CLOCK,a.screen);
        assertEquals(1,allGlyphs(a.root));
    }
    private int allGlyphs(View v) {
        if(v instanceof Glyph g) {
            assertEquals(Glyph.Shape.BATTERY,g.shape);
            return 1;
        }
        int n=0;
        if(v instanceof ViewGroup group) for(int i=0;i<group.getChildCount();i++) n+=allGlyphs(group.getChildAt(i));
        return n;
    }
    private void setCorrection(int enabled,int mode) {
        android.provider.Settings.Secure.putInt(a.getContentResolver(),"accessibility_display_daltonizer_enabled",enabled);
        android.provider.Settings.Secure.putInt(a.getContentResolver(),"accessibility_display_daltonizer",mode);
    }
    @Test public void grayscaleSettingsAndRefresh() throws Exception {
        setCorrection(0,0);
        click("Settings");capture("DisplaySettings");
        click("Grayscale for all apps, Color correction is off");
        capture("Grayscale");
        click("Open color correction");
        assertEquals("com.android.settings.ACCESSIBILITY_COLOR_SPACE_SETTINGS",shadowOf(a).getNextStartedActivity().getAction());
        controller.pause();
        setCorrection(1,0);
        controller.resume();
        assertNotNull(find(a.root,"Grayscale is on"));
        click("Done");
        assertEquals(SETTINGS,a.screen);
        assertNotNull(find(a.root,"Grayscale for all apps, Grayscale is on"));
        setCorrection(1,12);
        assertEquals("Another correction is on",a.colorStatus());
    }
    @Test public void setupKeepsSessionDuration() throws Exception {
        setCorrection(0,0);
        click("Session timer");click("30 minutes");
        click("Grayscale for all apps, Color correction is off");
        assertEquals(GRAYSCALE,a.screen);
        controller.recreate(); a=controller.get();
        setCorrection(1,0);
        click("Back to session");
        assertEquals(CONFIRM,a.screen);
        assertNotNull(find(a.root,"30 minutes"));
        capture("GrayscaleReview");
        click("Start session");
        assertEquals(30*60_000L,a.prefs.remaining(),1000);
        a.grayscale(0);
        assertEquals(FOCUS,a.screen);
    }
    @Test public void screenOffHidesToolboxAndBottomControl() throws Exception {
        a.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(CLOCK,a.screen);
        assertEquals(1,allGlyphs(a.root));
        assertEquals(a.root.getChildAt(0),find(a.root,"Open toolbox"));
        click("Open toolbox");
        assertEquals(HOME,a.screen);
        assertNotNull(find(a.root,"Phone"));
    }

    private void withOtherLauncher() {
        controller.pause().stop().destroy();
        a.prefs.file.edit().clear().commit();
        var pm=shadowOf(a.getPackageManager());
        var launcher=new android.content.pm.ResolveInfo();
        launcher.activityInfo=pm.addActivityIfNotPresent(new ComponentName("example.home","example.home.Launcher"));
        launcher.activityInfo.exported=true;
        launcher.isDefault=true;
        launcher.priority=1000;
        var intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        pm.setResolveInfosForIntent(intent,java.util.Collections.singletonList(launcher));
        controller=Robolectric.buildActivity(MainActivity.class,
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)).setup();
        a=controller.get();
        assertEquals(WELCOME,a.screen);
    }
    @Test public void welcomePromptsOnceAndSkipOffersBothModes() throws Exception {
        withOtherLauncher();
        capture("Welcome");
        controller.recreate(); a=controller.get();
        assertEquals(WELCOME,a.screen);
        click("Not now");
        assertEquals(MODES,a.screen);
        assertNull(shadowOf(a).getNextStartedActivity());
        capture("Modes");
        click("Use without a timer, Choose your apps and video filters. Change them or leave at any time.");
        assertEquals(CONFIRM,a.screen);
        click("Start without a timer");
        assertEquals(BLOCKING,a.screen);
        click("Use launcher only");
        click("Start without a timer");
        assertEquals(HOME,a.screen);
        controller.newIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER));
        assertEquals(HOME,a.screen);
        controller.recreate(); a=controller.get();
        assertEquals(HOME,a.screen);
        assertTrue(a.prefs.answeredHomePrompt());
    }
    @Test public void welcomeRequestsAndroidHomeRole() {
        withOtherLauncher();
        var manager=a.getSystemService(android.app.role.RoleManager.class);
        shadowOf(manager).addAvailableRole(android.app.role.RoleManager.ROLE_HOME);
        click("Set as default Home");
        var request=shadowOf(a).getNextStartedActivity();
        assertNotNull(request);
        assertEquals("android.app.role.action.REQUEST_ROLE",request.getAction());
        assertEquals("android.app.role.HOME",request.getStringExtra("android.intent.extra.ROLE_NAME"));
        controller.newIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
        assertEquals(MODES,a.screen);
        assertTrue(a.prefs.file.getString("previous","").startsWith("example.home/"));
    }
    @Test @Config(sdk=28) @GraphicsMode(GraphicsMode.Mode.LEGACY)
    public void olderAndroidUsesHomeSettings() {
        withOtherLauncher();
        click("Set as default Home");
        assertEquals(android.provider.Settings.ACTION_HOME_SETTINGS,shadowOf(a).getNextStartedActivity().getAction());
        assertEquals(MODES,a.screen);
    }
    @Test public void untimedReviewReturnsFromAllPickers() throws Exception {
        click("Session timer");click("Use without a timer");
        assertEquals(CONFIRM,a.screen);
        assertNotNull(find(a.root,"Untimed setup"));
        capture("Untimed");
        click("My apps, Choose apps");
        assertEquals(APPS,a.screen);
        controller.recreate(); a=controller.get();
        assertEquals(APPS,a.screen);
        a.onBackPressed();
        assertEquals(CONFIRM,a.screen);
        click("Tools, "+String.join(", ",a.prefs.tools));
        click("Music, selected");a.onBackPressed();
        assertEquals(CONFIRM,a.screen);
        assertFalse(a.prefs.tools.contains("Music"));
        click("Grayscale for all apps, "+a.colorStatus()); click("Back to session");
        assertEquals(CONFIRM,a.screen);
        click("Block short videos, Off · Choose apps");
        click("YouTube, unselected, Shorts");
        controller.recreate(); a=controller.get();
        assertEquals(VIDEOS,a.screen);
        assertTrue(a.prefs.videoApps().contains(VideoFeed.YOUTUBE.pkg));
        a.onBackPressed();click("Set up video blocking");
        assertEquals(VIDEOS,a.screen);
        click("Continue without blocking");
        click("Start without a timer");
        assertTrue(a.prefs.startedUntimed());
        assertFalse(a.prefs.timed());
        assertTrue(a.prefs.activeFeeds().isEmpty());
        assertNotNull(find(a.root,"Settings"));
    }
    @Test @Config(shadows=ShortVideoTest.ServiceShadow.class)
    public void untimedFilteringAndExit() throws Exception {
        var service=Robolectric.buildService(ShortVideoService.class).create();
        try {
            service.get().onServiceConnected();
            click("Session timer"); click("Use without a timer");
            click("Block short videos, Off · Choose apps");
            click("Instagram, unselected, Reels");
            click("YouTube, unselected, Shorts");
            capture("UntimedVideos");
            assertFalse(a.prefs.blocksVideos(VideoFeed.YOUTUBE.pkg));
            click("Done"); click("Start without a timer");
            assertTrue(a.prefs.blocksVideos(VideoFeed.YOUTUBE.pkg));
            assertFalse(a.prefs.blocksVideos(VideoFeed.FACEBOOK.pkg));
            assertFalse(a.prefs.timed());
            assertFalse(a.prefs.toggle(a.prefs.apps,"example.mail"));
            click("Settings");capture("ActiveUntimed");
            click("Stop video blocking, Instagram, YouTube");
            assertFalse(a.prefs.blocksVideos(VideoFeed.YOUTUBE.pkg));
            click("Untimed setup, Review apps and short videos");
            click("Block short videos, Off · Choose apps");
            click("Reddit, unselected, Watch & video feeds");
            click("Done"); click("Start without a timer");
            assertTrue(a.prefs.blocksVideos(VideoFeed.REDDIT.pkg));
            a.leave();
            assertFalse(a.prefs.blocksVideos(VideoFeed.REDDIT.pkg));
            assertTrue(a.prefs.paused());
        } finally {service.destroy();}
    }

    private void assertRegularHome() {
        assertEquals(HOME,a.screen);
        assertFalse(a.isFinishing());
        assertFalse(a.prefs.paused());
        assertFalse(a.prefs.inSession());
        assertEquals(0,a.prefs.deadline());
        assertEquals(0,a.prefs.breakRemaining());
        assertTrue(a.prefs.activeFeeds().isEmpty());
        assertNotNull(find(a.root,"Session timer"));
        assertNotNull(find(a.root,"Settings"));
        assertNotNull(find(a.root,"Search apps"));
        assertNull(find(a.root,"Exit untimed mode"));
        assertNull(shadowOf(a).getNextStartedActivity());
    }
    private ListView results() throws Exception {
        ViewGroup layout=(ViewGroup)a.root.getChildAt(0);
        ListView list=(ListView)layout.getChildAt(layout.getChildCount()-1);
        for(int i=0;i<100 && list.getAdapter()==null;i++) {
            Thread.sleep(10);shadowOf(Looper.getMainLooper()).idle();
        }
        assertNotNull(list.getAdapter());
        return list;
    }
    private void awaitRow(String name) throws Exception {
        for(int i=0;i<100 && find(a.root,name)==null;i++) {
            Thread.sleep(10);shadowOf(Looper.getMainLooper()).idle();
        }
        assertNotNull(name,find(a.root,name));
    }
    @Test public void allAppsSearchIsIndependentOfSelection() throws Exception {
        installSampleApps();
        a.prefs.toggle(a.prefs.apps,pkg("Gmail"));
        a.home();
        capture("Regular");
        click("Search apps");
        assertEquals(BROWSE,a.screen);
        ListView list=results();
        assertEquals(10,list.getCount());
        assertEquals("example.drive",list.getItemAtPosition(0));
        capture("AllApps");
        EditText search=(EditText)findEdit(a.root);
        search.setText("  InST  ");
        assertEquals(1,list.getCount());
        assertEquals(pkg("Instagram"),list.getItemAtPosition(0));
        capture("SearchResult");
        list.performItemClick(list.getChildAt(0),0,0);
        assertEquals(pkg("Instagram"),shadowOf(a).getNextStartedActivity().getComponent().getPackageName());
        assertEquals(1,a.prefs.apps.size());
        search.setText("");
        assertEquals(10,list.getCount());
    }
    @Test public void untimedExitStopsFilterAndRestoresBrowse() throws Exception {
        installSampleApps();
        for(String name:new String[]{"Gmail","Signal","Drive","Meet","Photos"}) a.prefs.toggle(a.prefs.apps,pkg(name));
        a.prefs.setVideoApps(java.util.Set.of(VideoFeed.INSTAGRAM.pkg));
        a.prefs.start(0);a.home();
        assertTrue(a.prefs.blocksVideos(VideoFeed.INSTAGRAM.pkg));
        capture("UntimedHome");
        assertNotNull(find(a.root,"Photos"));
        assertNull(find(a.root,"Instagram"));
        click("Search apps");
        assertEquals(5,results().getCount());
        capture("SelectedApps");
        ((EditText)findEdit(a.root)).setText("Instagram");
        assertEquals(0,results().getCount());
        a.onBackPressed();
        click("Exit untimed mode");
        assertRegularHome();
        assertFalse(new Preferences(a).startedUntimed());
        assertFalse(a.prefs.blocksVideos(VideoFeed.INSTAGRAM.pkg));
        click("Search apps");
        assertEquals(10,results().getCount());
    }
    @Test public void untimedMyAppsAndToolsHideUnselected() throws Exception {
        installSampleApps();
        a.prefs.toggle(a.prefs.apps,pkg("Gmail"));
        a.prefs.toggle(a.prefs.apps,pkg("Kindle"));
        a.startSession(0);
        click("Settings");click("My apps, 2 of 10 selected");
        awaitRow("Gmail, selected");
        assertNull(find(a.root,"Signal, unselected"));
        click("Gmail, selected");awaitRow("Kindle, selected");
        assertNull(find(a.root,"Gmail, unselected"));
        assertNull(find(a.root,"Gmail"));
        a.onBackPressed();click("Tools");
        assertNull(find(a.root,"Album, unselected"));
        click("Music, selected");
        assertNull(find(a.root,"Music, unselected"));
        a.onBackPressed();a.onBackPressed();
        assertNull(find(a.root,"Gmail"));
        assertNotNull(find(a.root,"Kindle"));
        click("Exit untimed mode");
        click("Settings");click("My apps, 1 of 10 selected");
        awaitRow("Gmail, unselected");
    }
    @Test public void timedSearchAndBackgroundExpiry() throws Exception {
        installSampleApps();
        a.prefs.toggle(a.prefs.apps,pkg("Drive"));
        a.startSession(15);
        assertFalse(a.prefs.endSession());
        assertNull(find(a.root,"Exit untimed mode"));
        click("Search apps");
        assertEquals(1,results().getCount());
        assertEquals(pkg("Drive"),results().getItemAtPosition(0));
        ((EditText)findEdit(a.root)).setText("Gmail");
        assertEquals(0,results().getCount());
        controller.pause().stop();
        SystemClock.sleep(901000);
        controller.restart().start().resume();
        assertRegularHome();
        click("Search apps");
        assertEquals(10,results().getCount());
    }
    @Test public void allTenFitOnTallScreenAndExpiryEndsBreak() throws Exception {
        installSampleApps();
        for(String name:SAMPLE) assertTrue(a.prefs.toggle(a.prefs.apps,pkg(name)));
        a.startSession(3);
        capture("TenApps");
        assertNotNull(find(a.root,"Phone"));
        for(String name:SAMPLE) {
            View item=find(a.root,name);
            assertNotNull(name,item);
            assertTrue(item.getHeight()>=a.dp(48));
        }
        click("Session timer");click("Use a parachute");click("Start break");
        assertEquals(BREAK,a.screen);
        SystemClock.sleep(181000);
        shadowOf(Looper.getMainLooper()).idle();
        assertRegularHome();
    }
    @Test public void timerEndsWithoutDismissingClock() {
        a.startSession(1);a.clock();
        SystemClock.sleep(61000);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(CLOCK,a.screen);
        assertFalse(a.prefs.inSession());
        click("Open toolbox");
        assertRegularHome();
    }

    @Test public void customTimeAndNoteSurviveRecreation() throws Exception {
        click("Session timer");
        ((EditText)find(a.root,"Hours")).setText("1");
        ((EditText)find(a.root,"Minutes")).setText("25");
        controller.recreate(); a=controller.get();
        assertEquals(FOCUS,a.screen);
        click("Next");
        assertNotNull(find(a.root,"1 hr 25 min"));
        click("Cancel");
        assertEquals("25",((EditText)find(a.root,"Minutes")).getText().toString());
        a.onBackPressed();
        click("Notes"); click("New note");
        EditText text=(EditText)findEdit(a.root);
        text.setText("Reading list\nChapter one"); text.setSelection(4);
        controller.recreate(); a=controller.get();
        assertEquals(EDIT,a.screen);
        text=(EditText)findEdit(a.root);
        assertEquals("Reading list\nChapter one",text.getText().toString());
        assertEquals(4,text.getSelectionStart());
        click("Save");
        assertNotNull(find(a.root,"Reading list"));
    }

    @Test public void backDoesNotTurnOffUntimedIfStillIsNotDefault() {
        withOtherLauncher();
        click("Not now");
        click("Go to home screen");
        a.startSession(0);
        click("Use launcher only");
        click("Start without a timer");
        a.onBackPressed();
        assertFalse(a.isFinishing());
        assertTrue(a.prefs.startedUntimed());
        click("Exit untimed mode");
        assertRegularHome();
    }

    @Test public void endTimeShowsDateAtMidnightAndMatchesRunningSession() throws Exception {
        android.provider.Settings.System.putString(a.getContentResolver(),
                android.provider.Settings.System.TIME_12_24,"24");
        java.util.Date now=new java.util.GregorianCalendar(2026,11,23,23,45).getTime();
        assertEquals("Ends at 23:55",a.endLabel(now,10*60000L));
        String tomorrow=a.endLabel(now,20*60000L);
        assertTrue(tomorrow.contains("24") && tomorrow.endsWith("00:05"));
        click("Session timer"); click("2 hours");
        a.tick(now);
        assertNotNull(find(a.root,a.endLabel(now,120*60000L)));
        click("Start session");
        click("Session timer");
        capture("FinishTime");
        assertNotNull(find(a.root,a.endLabel(new java.util.Date(),a.prefs.remaining())));
    }

    @Test public void recallReviewCancelAndExpireWithoutChangingRegularHome() throws Exception {
        installSampleApps();
        Preferences p=a.prefs;
        p.toggle(p.apps,pkg("Kindle"));p.toggle(p.apps,pkg("Drive"));
        p.toggle(p.tools,"Camera");
        click("Session timer");click("30 minutes");
        click("Save setup");
        click("Save");
        assertEquals(SAVE_SETUP,a.screen);
        ((EditText)findEdit(a.root)).setText("  Study  ");
        controller.recreate(); a=controller.get(); p=a.prefs;
        assertEquals("  Study  ",((EditText)findEdit(a.root)).getText().toString());
        capture("NameSetup");
        click("Save");
        assertEquals(CONFIRM,a.screen);
        assertFalse(p.inSession());
        assertEquals("Study",p.setups().get(0).name);
        click("Cancel");
        p.toggle(p.apps,pkg("Kindle"));p.toggle(p.apps,pkg("Drive"));
        p.toggle(p.apps,pkg("Gmail"));p.toggle(p.tools,"Camera");
        p.saveSetup("Evening",0);
        p.toggle(p.apps,pkg("Slack"));
        p.toggle(p.apps,pkg("Meet"));
        p.saveSetup("Work",60);
        a.focus();
        capture("TimerSetups");
        click("Saved setups"); capture("SavedSetups");
        click("Study, 30 minutes · 2 apps · 0 feeds");
        assertEquals("Study",p.previewName());
        assertFalse(p.tools.contains("Camera"));
        assertFalse(p.apps.contains(pkg("Gmail")));
        assertFalse(p.inSession());
        capture("ReviewSetup");
        click("My apps, Kindle, Drive");
        awaitRow("Drive, selected");
        click("Drive, selected");
        controller.recreate(); a=controller.get();p=a.prefs;
        assertFalse(p.apps.contains(pkg("Drive")));
        assertTrue(p.apps.contains(pkg("Kindle")));
        assertTrue(new Preferences(a).apps.contains(pkg("Gmail")));
        click("Done");
        click("Cancel");
        assertEquals(SETUPS,a.screen);
        assertTrue(p.apps.contains(pkg("Gmail")));
        assertTrue(p.tools.contains("Camera"));
        click("Study, 30 minutes · 2 apps · 0 feeds");
        click("Start session");
        assertTrue(p.timed());
        assertFalse(p.apps.contains(pkg("Gmail")));
        assertNull(find(a.root,"Saved setups"));
        assertFalse(p.preview(p.setups().get(0)));
        assertFalse(p.saveSetup("Forbidden",1));
        controller.recreate();a=controller.get();
        assertEquals(java.util.List.of(pkg("Kindle"),pkg("Drive")),a.prefs.apps);
        assertFalse(a.prefs.tools.contains("Camera"));
        SystemClock.sleep(1801000);
        shadowOf(Looper.getMainLooper()).idle();
        assertRegularHome();
        assertTrue(a.prefs.apps.contains(pkg("Gmail")));
        assertTrue(a.prefs.tools.contains("Camera"));
        assertEquals(3,a.prefs.setups().size());
    }

    @Test public void untimedSetupEditsAreTemporaryAndFeedFilterIsIndependent() {
        Preferences p=a.prefs;
        p.toggle(p.apps,"example.one");
        p.setVideoApps(java.util.Set.of(VideoFeed.YOUTUBE.pkg));
        p.saveSetup("Offline",0);
        p.toggle(p.apps,"example.two");p.setVideoApps(java.util.Set.of(VideoFeed.REDDIT.pkg));
        assertTrue(p.preview(p.setups().get(0)));
        assertTrue(p.start(0));
        assertTrue(p.toggle(p.apps,"example.one"));
        assertTrue(new Preferences(a).apps.isEmpty());
        assertTrue(new Preferences(a).blocksVideos(VideoFeed.YOUTUBE.pkg));
        p.stopUntimedFilter();
        assertTrue(p.activeFeeds().isEmpty());
        assertTrue(p.endSession());
        assertTrue(p.apps.contains("example.two"));
        assertEquals(java.util.Set.of(VideoFeed.REDDIT.pkg),p.videoApps());
        assertEquals(java.util.Set.of(VideoFeed.YOUTUBE.pkg),p.setups().get(0).feeds);
        assertTrue(p.preview(p.setups().get(0)));
        p.setVideoApps(java.util.Set.of(VideoFeed.FACEBOOK.pkg));
        assertTrue(p.start(5));
        assertTrue(new Preferences(a).blocksVideos(VideoFeed.FACEBOOK.pkg));
        assertFalse(p.blocksVideos(VideoFeed.REDDIT.pkg));
        assertTrue(p.useParachute());
        assertTrue(p.blocksVideos(VideoFeed.FACEBOOK.pkg));
        SystemClock.sleep(301000);
        assertTrue(p.endSession());
        assertTrue(p.activeFeeds().isEmpty());
        assertEquals(java.util.Set.of(VideoFeed.REDDIT.pkg),p.videoApps());
    }

    @Test public void savedSetupsRequireConfirmationForOverwriteAndDelete() {
        a.prefs.saveSetup("Evening",0);
        click("Session timer"); click("1 hour"); click("Save setup");
        ((EditText)findEdit(a.root)).setText("Evening");
        click("Save");
        assertEquals(0,a.prefs.setups().get(0).minutes);
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
            .getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(60,a.prefs.setups().get(0).minutes);
        click("Cancel");click("Saved setups");click("Evening, 1 hour · 0 apps · 0 feeds");
        click("Delete setup");
        assertEquals(1,a.prefs.setups().size());
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
            .getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(a.prefs.setups().isEmpty());
        assertEquals(FOCUS,a.screen);
    }
    @Test public void largePickerAndAccentSearchRestoreAcrossRecreation() throws Exception {
        String[] apps=new String[251];
        for(int i=0;i<250;i++) apps[i]="Example"+i;
        apps[250]="Café";
        installApps(apps);
        a.apps();
        ListView list=results();
        capture("LargePicker");
        assertEquals(251,list.getCount());
        assertTrue(list.getChildCount()>0 && list.getChildCount()<25);
        ((EditText)findEdit(a.root)).setText("CAFE");
        assertEquals(1,list.getCount());
        capture("Accents");
        click("Café, unselected");
        assertEquals(1,a.prefs.apps.size());
        controller.recreate();a=controller.get();
        assertEquals(APPS,a.screen);
        list=results();
        assertEquals(1,list.getCount());
        assertEquals("CAFE",((EditText)findEdit(a.root)).getText().toString());
        click("Clear search");
        assertEquals(251,list.getCount());
        assertEquals(1,a.prefs.apps.size());
    }

    @Test public void searchRotationDoesNotRevealExtraApps() throws Exception {
        installSampleApps();
        a.prefs.toggle(a.prefs.apps,pkg("Drive"));
        a.startSession(5);
        click("Search apps");
        ((EditText)findEdit(a.root)).setText("Instagram");
        controller.recreate();a=controller.get();
        assertEquals(BROWSE,a.screen);
        assertEquals(0,results().getCount());
        click("Clear search");
        assertEquals(1,results().getCount());
        assertEquals(pkg("Drive"),results().getItemAtPosition(0));
    }

    @Test public void unavailableSelectionCanBeRemoved() throws Exception {
        a.prefs.toggle(a.prefs.apps,"missing.package");
        a.apps();
        awaitRow("missing.package, unavailable, tap to remove");
        click("missing.package, unavailable, tap to remove");
        assertEquals(0,results().getCount());
        assertTrue(a.prefs.apps.isEmpty());
    }

    @Test public void countdownResumesAfterClockAndExpiresInSearch() throws Exception {
        a.startSession(2);
        click("Show clock");
        SystemClock.sleep(5000);
        click("Open toolbox");
        shadowOf(Looper.getMainLooper()).idleFor(1100,TimeUnit.MILLISECONDS);
        assertNotNull(find(a.root,"1:54"));
        click("Search apps");
        assertEquals(0,results().getCount());
        SystemClock.sleep(115000);
        shadowOf(Looper.getMainLooper()).idle();
        assertRegularHome();
    }

    @Test @Config(qualifiers="w320dp-h568dp-xhdpi")
    public void longCustomTimeRemainsOnOneLine() throws Exception {
        a.startSession(60*125+30);
        capture("LongTimerHome");
        TextView timer=(TextView)find(a.root,"Session timer");
        assertEquals(1,timer.getLineCount());
        assertTrue(timer.getPaint().measureText(timer.getText().toString())<=timer.getWidth());
        click("Session timer");
        capture("LongTimer");
        assertNotNull(find(a.root,"125:30:00"));
    }
    @Test @Config(shadows=ShortVideoTest.ServiceShadow.class)
    public void newSessionExplainsAndChecksAppAccess() throws Exception {
        a.prefs.file.edit().remove("launcherOnly").apply();
        click("Session timer");click("30 minutes");
        capture("AppBlockingOff");
        click("Start session");
        assertEquals(BLOCKING,a.screen);
        assertFalse(a.prefs.inSession());
        capture("AppBlockingSetup");
        click("Open Accessibility settings");
        assertEquals(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS,
                shadowOf(a).getNextStartedActivity().getAction());
        controller.recreate();a=controller.get();
        assertEquals(BLOCKING,a.screen);
        controller.pause();
        var s=Robolectric.buildService(AppBlockService.class).create();
        try {
            s.get().onServiceConnected();
            controller.resume();
            assertNotNull(find(a.root,"App blocking is on"));
            click("Back to session");
            capture("AppBlockingOn");
            assertNotNull(find(a.root,"30 minutes"));
            click("Start session");
            assertTrue(a.prefs.timed());
            click("Session timer");
            capture("AppBlockingTimer");
            click("Block other apps, On · Applies to Recents and sidebars");
            a.onBackPressed();
            assertEquals(FOCUS,a.screen);
        } finally {s.destroy();}
    }
}
