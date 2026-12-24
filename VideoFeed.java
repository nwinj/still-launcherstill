package dev.still.home;

import java.util.Locale;

/** Only viewer-specific identifiers, selected navigation controls and video panes
 * count. An ordinary feed can contain previews and inactive Reels/Shorts tabs. */
enum VideoFeed {
    INSTAGRAM("Instagram","Reels","com.instagram.android",
            "clips_viewer_view_pager clips_viewer_root clips_viewer_fragment clips_viewer_media_info_layout clips_viewer",
            "clips_tab reels_tab","ClipsViewerActivity ReelsViewerActivity"),
    YOUTUBE("YouTube","Shorts","com.google.android.youtube",
            "reel_recycler reel_time_bar reel_progress_bar reel_player_page_view reel_watch_fragment_container reel_watch_fragment_root reel_watch_pager reel_video_player shorts_player shorts_video_pager",
            "shorts_tab","ShortsActivity ReelWatchActivity"),
    FACEBOOK("Facebook","Reels","com.facebook.katana",
            "fb_shorts_viewer_fragment fb_shorts_viewer_page fb_shorts_video_container reels_viewer reels_viewer_pager",
            "reels_tab","ReelPlayerActivity ReelViewerActivity ReelWatchActivity FbShortsViewerActivity"),
    REDDIT("Reddit","Watch & video feeds","com.reddit.frontpage",
            "video_feed_pager video_carousel_pager video_feed_view_pager immersive_video_feed watch_feed_pager video_feed_recycler_view video_feed_container immersive_video_player video_feed_viewer",
            "watch_tab videos_tab","VideoFeedActivity VideoCarouselActivity ImmersiveVideoActivity"),
    SNAPCHAT("Snapchat","Spotlight","com.snapchat.android",
            "spotlight_container spotlight_fragment spotlight_fullscreen spotlight_player spotlight_story_player spotlight_swipe_layer spotlight_unified_carousel",
            "spotlight_tab","SpotlightActivity SpotlightViewerActivity");

    final String app, feature, pkg;
    private final String[] viewers,tabs,activities;
    VideoFeed(String app,String feature,String pkg,String viewers,String tabs,String activities) {
        this.app=app; this.feature=feature; this.pkg=pkg;
        this.viewers=viewers.split(" ");
        this.tabs=tabs.split(" ");
        this.activities=activities.split(" ");
    }
    static VideoFeed forPackage(String name) {
        for(VideoFeed feed:values()) if(feed.pkg.equals(name)) return feed;
        return null;
    }
    private static boolean matches(String[] options,String candidate) {
        for(String option:options) if(option.equals(candidate)) return true;
        return false;
    }
    boolean viewerClass(CharSequence name) {
        if(name==null) return false;
        String full=name.toString();
        return matches(activities,full.substring(full.lastIndexOf('.')+1));
    }
    boolean viewerId(String id,boolean selected) {
        if(id==null) return false;
        String prefix=pkg+":id/";
        if(id.startsWith(prefix)) id=id.substring(prefix.length());
        else if(id.indexOf(':')>=0) return false;
        return matches(viewers,id) || (selected && matches(tabs,id));
    }
    boolean selectedLabel(CharSequence raw) {
        if(raw==null || raw.length()>64) return false;
        String s=raw.toString().trim().toLowerCase(Locale.ROOT);
        int comma=s.indexOf(',');
        if(comma>=0) s=s.substring(0,comma).trim();
        if(s.endsWith(" tab")) s=s.substring(0,s.length()-4);
        if(this==REDDIT) return s.equals("watch") || s.equals("videos") || s.equals("video feed");
        return s.equals(feature.toLowerCase(Locale.ROOT));
    }
    // Some apps announce the selected state as part of the tab description.
    boolean announcedTab(CharSequence raw) {
        if(raw==null || raw.length()>72) return false;
        String s=raw.toString().trim().toLowerCase(Locale.ROOT);
        if(s.startsWith("selected, ")) return selectedLabel(s.substring(10));
        if(!selectedLabel(s)) return false;
        for(String part:s.split(",")) if(part.trim().equals("selected")) return true;
        return false;
    }
    boolean viewerPane(CharSequence name) {
        if(name==null || name.length()>60) return false;
        String pane=name.toString().toLowerCase(Locale.ROOT).trim();
        if(this==REDDIT) return pane.equals("video feed") || pane.equals("watch videos")
                || pane.equals("video carousel") || pane.equals("watch");
        String label=feature.toLowerCase(Locale.ROOT);
        return pane.equals(label) || pane.equals(label+" viewer") || pane.equals(label+" player");
    }
}
