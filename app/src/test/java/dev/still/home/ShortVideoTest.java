package dev.still.home;

import android.accessibilityservice.*;
import android.os.*;
import android.view.accessibility.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.*;
import java.util.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import static dev.still.home.VideoFeed.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,shadows=ShortVideoTest.ServiceShadow.class)
public class ShortVideoTest {
    @Implements(AccessibilityService.class)
    public static class ServiceShadow extends org.robolectric.shadows.ShadowAccessibilityService {
        AccessibilityServiceInfo info=new AccessibilityServiceInfo();
        AccessibilityNodeInfo root,nextRoot;
        int reads;
        @Implementation protected AccessibilityServiceInfo getServiceInfo() {return info;}
        @Implementation protected void setServiceInfo(AccessibilityServiceInfo value) {info=value;}
        @Implementation protected AccessibilityNodeInfo getRootInActiveWindow() {
            reads++;
            var current=root;
            if(nextRoot!=null) {root=nextRoot;nextRoot=null;}
            return current==null?null:AccessibilityNodeInfo.obtain(current);
        }
    }
    private Preferences p;
    private ServiceController<ShortVideoService> controller;
    private ShortVideoService service;
    private ServiceShadow system;
    @Before public void setup() {
        controller=Robolectric.buildService(ShortVideoService.class).create();
        service=controller.get();
        system=org.robolectric.shadow.api.Shadow.extract(service);
        service.onServiceConnected();
        p=new Preferences(service);
    }
    @After public void close(){controller.destroy();}
    private AccessibilityNodeInfo node(VideoFeed app,String id) {
        AccessibilityNodeInfo item=AccessibilityNodeInfo.obtain();
        item.setPackageName(app.pkg);
        item.setVisibleToUser(true);
        item.setViewIdResourceName(app.pkg+":id/"+id);
        return item;
    }
    private void event(VideoFeed app) {
        AccessibilityEvent e=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
        e.setPackageName(app.pkg);
        service.onAccessibilityEvent(e);
        shadowOf(Looper.getMainLooper()).idle();
    }
    @Test public void viewerIdsForFiveSupportedApps() {
        String[] ids={"clips_viewer_view_pager","reel_recycler","fb_shorts_viewer_page",
                "video_feed_pager","spotlight_container"};
        for(VideoFeed app:values()) {
            var root=node(app,"root");
            var video=node(app,ids[app.ordinal()]);
            shadowOf(root).addChild(video);
            assertTrue(app.app,ShortVideoService.isViewer(root,app));
            assertFalse(ShortVideoService.isViewer(root,app==YOUTUBE?INSTAGRAM:YOUTUBE));
        }
    }
    @Test public void tabsMustBeActiveAndLabelsCannotTriggerFromMessages() {
        for(VideoFeed app:values()) {
            var tab=node(app,"tab");
            String label=app==REDDIT?"Watch":app.feature;
            tab.setContentDescription(label+", tab 3 of 5");
            assertFalse(ShortVideoService.isViewer(tab,app));
            tab.setSelected(true);
            assertTrue(ShortVideoService.isViewer(tab,app));
            tab.setVisibleToUser(false);
            assertFalse(ShortVideoService.isViewer(tab,app));
            tab.setVisibleToUser(true);
            tab.setEditable(true);
            assertFalse(ShortVideoService.isViewer(tab,app));
            var post=node(app,"message");
            post.setText("Check out my "+label);
            assertFalse(ShortVideoService.isViewer(post,app));
        }
        assertTrue(FACEBOOK.announcedTab("Reels, selected, tab 4 of 5"));
        assertFalse(FACEBOOK.announcedTab("Reels, not selected, tab 4 of 5"));
        assertFalse(YOUTUBE.viewerId("com.google.android.youtube:id/shorts_tab",false));
        assertTrue(REDDIT.viewerPane("Video feed"));
        assertFalse(REDDIT.viewerPane("Video post"));
    }
    @Test public void onlyChosenAppsDuringSessionAndBreak() {
        assertEquals(0,system.info.eventTypes);
        assertTrue(p.setVideoApps(Set.of(INSTAGRAM.pkg,"other.app")));
        system.root=node(INSTAGRAM,"clips_viewer_view_pager");
        event(INSTAGRAM);
        assertEquals(0,system.reads);
        p.start(15);
        assertArrayEquals(new String[]{INSTAGRAM.pkg},system.info.packageNames);
        assertTrue(system.info.eventTypes!=0);
        assertTrue(p.useParachute());
        event(YOUTUBE);
        assertEquals(0,system.reads);
        event(INSTAGRAM);
        assertEquals(Collections.singletonList(AccessibilityService.GLOBAL_ACTION_BACK),system.getGlobalActionsPerformed());
        SystemClock.sleep(15*60_000L);
        event(INSTAGRAM);
        assertEquals(0,system.info.eventTypes);
        assertEquals(1,system.getGlobalActionsPerformed().size());
    }
    @Test public void anotherForegroundWindowSuppressesBack() {
        p.setVideoApps(Set.of(YOUTUBE.pkg)); p.start(5);
        system.root=node(INSTAGRAM,"clips_viewer_view_pager");
        event(YOUTUBE);
        assertTrue(system.getGlobalActionsPerformed().isEmpty());
    }
    @Test public void normalVideosAndDisabledSessionsStayUsable() {
        p.start(5);
        system.root=node(YOUTUBE,"reel_recycler");
        event(YOUTUBE);
        assertEquals(0,system.reads);
        SystemClock.sleep(5*60_000L);
        assertTrue(p.setPaused(false));
        p.setVideoApps(Set.of(YOUTUBE.pkg)); p.start(5);
        system.root=node(YOUTUBE,"watch_player");
        event(YOUTUBE);
        assertTrue(system.reads>0);
        assertTrue(system.getGlobalActionsPerformed().isEmpty());
    }

    @Test public void feedHeadingNeedsItsOwnBackControl() {
        var root=node(FACEBOOK,"root");
        var heading=node(FACEBOOK,"heading");
        heading.setHeading(true);
        heading.setText("Reels");
        shadowOf(root).addChild(heading);
        assertFalse(ShortVideoService.isViewer(root,FACEBOOK));
        var back=node(FACEBOOK,"back");
        back.setContentDescription("Back"); back.setClickable(true);
        shadowOf(root).addChild(back);
        assertTrue(ShortVideoService.isViewer(root,FACEBOOK));
    }
    @Test public void serviceReconnectsAndStopsAtDeadlineWithoutHome() {
        p.setVideoApps(Set.of(REDDIT.pkg,SNAPCHAT.pkg));
        p.start(1);
        controller.destroy();
        assertFalse(ShortVideoService.ready());
        setup();
        assertTrue(ShortVideoService.ready());
        assertEquals(Set.of(REDDIT.pkg,SNAPCHAT.pkg),new HashSet<>(Arrays.asList(system.info.packageNames)));
        SystemClock.sleep(60_000);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(0,system.info.eventTypes);
        assertFalse(p.blocksVideos(REDDIT.pkg));
    }

    @Test public void untimedActionsContinueUntilExitAndIgnoreUnconfirmedEdits() {
        p.setVideoApps(Set.of(YOUTUBE.pkg));
        assertTrue(p.start(0));
        assertTrue(p.startedUntimed());
        assertArrayEquals(new String[]{YOUTUBE.pkg},system.info.packageNames);
        SystemClock.sleep(24*60*60_000L);
        assertFalse(p.expired());
        p.setVideoApps(Set.of(REDDIT.pkg));
        assertTrue(p.blocksVideos(YOUTUBE.pkg));
        assertFalse(p.blocksVideos(REDDIT.pkg));
        controller.destroy();setup();
        assertArrayEquals(new String[]{YOUTUBE.pkg},system.info.packageNames);
        system.root=node(YOUTUBE,"reel_recycler");
        event(YOUTUBE);
        assertEquals(Collections.singletonList(AccessibilityService.GLOBAL_ACTION_BACK),system.getGlobalActionsPerformed());
        assertTrue(p.setPaused(true));
        assertEquals(0,system.info.eventTypes);
        assertFalse(p.blocksVideos(YOUTUBE.pkg));
        assertTrue(p.setPaused(false));
        assertTrue(p.activeFeeds().isEmpty());
    }
    @Test public void timedSessionSupersedesUntimed() {
        p.setVideoApps(Set.of(INSTAGRAM.pkg));p.start(0);
        assertTrue(p.blocksVideos(INSTAGRAM.pkg));
        p.setVideoApps(Set.of(SNAPCHAT.pkg));p.start(20);
        assertTrue(p.timed());
        assertFalse(p.startedUntimed());
        assertFalse(p.blocksVideos(INSTAGRAM.pkg));
        assertTrue(p.blocksVideos(SNAPCHAT.pkg));
        assertFalse(p.start(0));
        SystemClock.sleep(20*60_000L);
        assertTrue(p.activeFeeds().isEmpty());
        assertTrue(p.setPaused(true));
        assertEquals(0,system.info.eventTypes);
    }

    @Test public void staleEventFromDifferentWindowInSameAppIsIgnored() {
        p.setVideoApps(Set.of(YOUTUBE.pkg));
        p.start(15);
        system.root=node(YOUTUBE,"reel_recycler");
        AccessibilityEvent stale=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        stale.setPackageName(YOUTUBE.pkg);
        shadowOf((AccessibilityRecord)stale).setWindowId(72);
        assertEquals(72,stale.getWindowId());
        assertNotEquals(72,system.root.getWindowId());
        service.onAccessibilityEvent(stale);
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(system.reads>0);
        assertTrue(system.getGlobalActionsPerformed().isEmpty());
    }

    @Test public void savedSetupLimitsServiceToChosenAppsAndStopsOnExit() {
        p.setVideoApps(Set.of(INSTAGRAM.pkg));
        assertTrue(p.saveSetup("Reading",0));
        p.setVideoApps(Set.of(YOUTUBE.pkg));
        assertTrue(p.preview(p.setups().get(0)));
        assertEquals(0,system.info.eventTypes);
        assertTrue(p.start(0));
        assertArrayEquals(new String[]{INSTAGRAM.pkg},system.info.packageNames);
        system.root=node(INSTAGRAM,"clips_viewer_root");
        event(INSTAGRAM);
        assertEquals(1,system.getGlobalActionsPerformed().size());
        assertTrue(p.endSession());
        assertEquals(0,system.info.eventTypes);
        assertEquals(Set.of(YOUTUBE.pkg),p.videoApps());
        SystemClock.sleep(1000);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1,system.getGlobalActionsPerformed().size());
    }
}
