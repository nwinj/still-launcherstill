package dev.still.home;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Set;

/** User-enabled, package-scoped Back action. No screenshots, network, event logs,
 * gesture injection or storage of screen contents. Runs in Still's own process. */
public final class ShortVideoService extends AccessibilityService {
    private static final int EVENTS=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            | AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED | AccessibilityEvent.TYPE_VIEW_SCROLLED
            | AccessibilityEvent.TYPE_VIEW_SELECTED | AccessibilityEvent.TYPE_VIEW_CLICKED;
    private static boolean connected;
    static boolean ready() { return connected; }
    private Preferences prefs;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(store,key)->{
        if("endElapsed".equals(key) || "untimedFeeds".equals(key) || "paused".equals(key))
            configure();
    };
    private long nextScan;
    private long nextBack;
    private String pending;
    private int pendingWindow;
    private boolean activityMatch, rechecking;
    private final Runnable scan=this::inspectWindow;
    private final Runnable expiration=this::configure;

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        prefs=new Preferences(this);
        prefs.file.registerOnSharedPreferenceChangeListener(changes);
        configure();
    }
    private void configure() {
        handler.removeCallbacksAndMessages(null);
        pending=null;
        rechecking=false;
        nextScan=nextBack=0;
        AccessibilityServiceInfo info=getServiceInfo();
        connected=info!=null;
        if(!connected) return;
        Set<String> packages=prefs.activeFeeds();
        boolean active=!packages.isEmpty();
        info.eventTypes=active ? EVENTS : 0;
        info.packageNames=active ? packages.toArray(new String[0]) : new String[]{getPackageName()};
        setServiceInfo(info);
        if(active && prefs.timed()) handler.postDelayed(expiration,Math.max(1,prefs.remaining()));
    }
    private void disconnect() {
        connected=false;
        handler.removeCallbacksAndMessages(null);
        if(prefs!=null) prefs.file.unregisterOnSharedPreferenceChangeListener(changes);
        prefs=null;
    }
    @Override public boolean onUnbind(Intent intent) { disconnect(); return super.onUnbind(intent); }
    @Override public void onDestroy() { disconnect(); super.onDestroy(); }
    @Override public void onInterrupt() {
        handler.removeCallbacks(scan);
        pending=null;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if(prefs==null || event==null || event.getPackageName()==null) return;
        if(prefs.expired()) { configure();return; }
        String pkg=event.getPackageName().toString();
        if(!prefs.blocksVideos(pkg)) return;
        VideoFeed feed=VideoFeed.forPackage(pkg);
        int id=event.getWindowId();
        boolean change=event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        boolean queued=pending!=null;
        if(!pkg.equals(pending) || pendingWindow!=id) rechecking=false;
        if(!pkg.equals(pending) || pendingWindow!=id || change) {
            activityMatch=change && feed.viewerClass(event.getClassName());
        }
        pending=pkg; pendingWindow=id;
        if(!queued) handler.postAtTime(scan,Math.max(nextScan,SystemClock.uptimeMillis()));
    }

    private void inspectWindow() {
        String pkg=pending;
        boolean followUp=rechecking;
        rechecking=false;
        pending=null;
        if(prefs==null || !prefs.blocksVideos(pkg)) return;
        long now=SystemClock.uptimeMillis();
        nextScan=now+180;
        if(now<nextBack) return;
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(root==null) return;
        try {
            if(!pkg.equals(String.valueOf(root.getPackageName()))) return;
            VideoFeed feed=VideoFeed.forPackage(pkg);
            boolean sameWindow=root.getWindowId()==pendingWindow;
            // Ignore delayed events from another window, including one in the same app.
            if(pendingWindow>=0 && !sameWindow) return;
            if(!(sameWindow && activityMatch) && !isViewer(root,feed)) return;
            // A delayed event must never dismiss another app or an Android dialog.
            AccessibilityNodeInfo current=getRootInActiveWindow();
            if(current==null) return;
            try {
                if(current.getWindowId()!=root.getWindowId() || !pkg.equals(String.valueOf(current.getPackageName()))
                        || !prefs.blocksVideos(pkg)) return;
                nextBack=SystemClock.uptimeMillis()+900;
                performGlobalAction(GLOBAL_ACTION_BACK);
                // Some app versions keep the selected tab alive after Back.
                // Re-check its actual UI once the transition has completed.
                if(!followUp) {
                    pending=pkg; activityMatch=false; rechecking=true;
                    handler.postAtTime(scan,nextBack);
                }
            } finally { current.recycle(); }
        } finally { root.recycle(); }
    }

    static boolean isViewer(AccessibilityNodeInfo root,VideoFeed feed) {
        Signals signals=new Signals();
        if(visit(root,feed,signals,0,false)) return true;
        if(signals.viewerTitle && signals.backControl) return true;
        return feed==VideoFeed.REDDIT && signals.verticalPager && signals.videoPlayer;
    }
    private static final class Signals {
        int budget=350;
        boolean verticalPager,videoPlayer,viewerTitle,backControl;
    }
    private static boolean visit(AccessibilityNodeInfo node,VideoFeed feed,Signals signals,int depth,
                                 boolean selectedParent) {
        if(node==null || depth>32 || --signals.budget<0 || node.isPassword() || node.isEditable()) return false;
        CharSequence pkg=node.getPackageName();
        if(pkg!=null && !feed.pkg.contentEquals(pkg)) return false;
        boolean selected=node.isSelected() || node.isChecked();
        if(node.isVisibleToUser()) {
            String id=node.getViewIdResourceName();
            if(feed.viewerId(id,selected) || feed.viewerPane(node.getPaneTitle())
                    || feed.viewerClass(node.getClassName())) return true;
            if(node.isHeading() && (feed.viewerPane(node.getText()) || feed.viewerPane(node.getContentDescription())))
                signals.viewerTitle=true;
            if(node.isClickable()) {
                CharSequence desc=node.getContentDescription();
                if(feed.announcedTab(desc)) return true;
                if("Back".equals(desc) || "Navigate up".equals(desc)) signals.backControl=true;
            }
            if((selected || selectedParent) && (feed.selectedLabel(node.getContentDescription())
                    || feed.selectedLabel(node.getText()))) return true;
            if(feed==VideoFeed.REDDIT) {
                String cls=String.valueOf(node.getClassName());
                if(node.isScrollable() && (cls.endsWith("VerticalPager") || cls.endsWith("VerticalViewPager")
                        || (id!=null && id.endsWith("/vertical_pager")))) signals.verticalPager=true;
                if(id!=null && (id.endsWith("/video_player") || id.endsWith("/exo_player_view")
                        || id.endsWith("/exo_play_pause"))) signals.videoPlayer=true;
            }
        }
        int count=Math.min(node.getChildCount(),signals.budget);
        for(int i=0;i<count && signals.budget>0;i++) {
            AccessibilityNodeInfo child=node.getChild(i);
            if(child==null) continue;
            try { if(visit(child,feed,signals,depth+1,selected)) return true; }
            finally { child.recycle(); }
        }
        return false;
    }
}
