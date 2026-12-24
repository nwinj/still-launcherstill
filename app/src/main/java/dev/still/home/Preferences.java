package dev.still.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
import java.util.*;

final class Preferences {
    static final int LIMIT = 10;
    static final int PARACHUTES = 3;
    static final long BREAK_MS = 5 * 60_000L;
    private final int boot;
    final SharedPreferences file;
    final List<String> apps=new ArrayList<>(), tools=new ArrayList<>();
    private final SharedPreferences library;
    private SessionSetup preview;
    static final String DEFAULTS = "Phone,Messages,Alarm,Directions,Music,Notes,Camera,Calendar,Calculator,Timer";

    Preferences(Context context) {
        file = context.getSharedPreferences("still", Context.MODE_PRIVATE);
        library = context.getSharedPreferences("setups", Context.MODE_PRIVATE);
        boot = Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        // Elapsed time survives process death and includes sleep. After a reboot,
        // anchor the remaining wall-clock duration on the new elapsed time base.
        if (timed() && (boot != file.getInt("boot", -2) || !file.contains("endElapsed"))) {
            long left = Math.max(0, Math.min(deadline()-System.currentTimeMillis(),
                    file.getLong("duration",Long.MAX_VALUE)));
            file.edit().putInt("boot",boot).putLong("endElapsed",SystemClock.elapsedRealtime()+left)
                    .remove("breakEnd").apply();
        }
        loadSelection();
    }

    // A recalled setup is a working copy. Never overwrite the regular Home list.
    private String key(String name) {
        return file.contains("setupName") ? "session."+name : name;
    }
    private void loadSelection() {
        apps.clear();
        apps.addAll(read(key("apps"), ""));
        tools.clear();
        tools.addAll(read(key("tools"), DEFAULTS));
    }
    SessionSetup snapshot(String name,int minutes) {
        return new SessionSetup(name,minutes,apps,tools,videoApps());
    }
    String previewName() { return preview==null ? null : preview.name; }
    boolean preview(SessionSetup setup) {
        if(setup==null || inSession()) return false;
        preview=setup;
        apps.clear(); apps.addAll(setup.apps);
        tools.clear(); tools.addAll(setup.tools);
        return true;
    }
    void cancelPreview() {
        if(preview==null) return;
        preview=null;
        loadSelection();
    }
    List<SessionSetup> setups() {
        List<SessionSetup> result=new ArrayList<>();
        for(String name:library.getAll().keySet()) {
            SessionSetup item=SessionSetup.decode(library.getString(name,null));
            if(item!=null && item.name.equals(name)) result.add(item);
        }
        result.sort((a,b)->a.name.compareToIgnoreCase(b.name));
        return result;
    }
    boolean hasSetup(String name) { return library.contains(name); }
    boolean saveSetup(String name,int minutes) {
        if(inSession() || name.trim().isEmpty() || minutes<0) return false;
        SessionSetup setup=snapshot(name,minutes);
        library.edit().putString(setup.name,setup.encode()).apply();
        return true;
    }
    void deleteSetup(String name) {
        if(!inSession()) library.edit().remove(name).apply();
    }

    private List<String> read(String key, String defaults) {
        List<String> result = new ArrayList<>();
        for (String s : file.getString(key, defaults).split(",")) {
            if (!s.isEmpty() && !result.contains(s)) result.add(s);
        }
        return result;
    }

    boolean toggle(List<String> list, String name) {
        if (timed() || (startedUntimed() && !list.contains(name))) return false;
        if (list == tools && name.equals("Phone")) return false;
        if (!list.remove(name)) {
            if (list == apps && list.size() >= LIMIT) return false;
            list.add(name);
        }
        save(list);
        return true;
    }

    private void save(List<String> list) {
        if(preview==null) file.edit().putString(key(list == apps ? "apps" : "tools"), String.join(",", list)).apply();
    }

    // Zero means open-ended. A paused session forwards Home to the previous launcher.
    long deadline() { return file.getLong("until", 0); }
    boolean paused() { return file.getBoolean("paused", false); }
    boolean timed() { return deadline() != 0; }
    long remaining() {
        return Math.max(0, file.getLong("endElapsed",0) - SystemClock.elapsedRealtime());
    }
    boolean expired() { return timed() && remaining()==0; }
    boolean startedUntimed() { return !paused() && !timed() && file.contains("untimedFeeds"); }
    boolean inSession() { return timed() || startedUntimed(); }
    boolean endSession() {
        // setPaused refuses a live countdown and clears the timer, active
        // feed filters and breaks in one write. Stay in Still after either mode.
        return inSession() && setPaused(false);
    }
    boolean start(int minutes) {
        if (timed() || minutes < 0) return false;
        SharedPreferences.Editor edit=file.edit().putBoolean("paused",false);
        Set<String> chosen=videoApps();
        if(preview!=null) {
            edit.putString("setupName",preview.name)
                    .putString("session.apps",String.join(",",apps))
                    .putString("session.tools",String.join(",",tools))
                    .putStringSet("session.videoApps",chosen);
            preview=null;
        }
        if (minutes==0) {
            // Keep edits on the review screen separate from the running filter.
            edit.putStringSet("untimedFeeds",chosen).apply();
            return true;
        }
        long duration = minutes * 60_000L;
        edit.remove("untimedFeeds").putInt("boot",boot)
                .putLong("until",System.currentTimeMillis()+duration)
                .putLong("duration",duration).putLong("endElapsed",SystemClock.elapsedRealtime()+duration)
                .putInt("used",0).remove("breakEnd").apply();
        return true;
    }
    boolean setPaused(boolean paused) {
        if (timed() && !expired()) return false;
        file.edit().putBoolean("paused",paused).remove("untimedFeeds").remove("until").remove("endElapsed")
                .remove("breakEnd").remove("duration").remove("used")
                .remove("setupName").remove("session.apps").remove("session.tools").remove("session.videoApps").apply();
        preview=null;
        loadSelection();
        return true;
    }
    int available() { return PARACHUTES - file.getInt("used",0); }
    long breakRemaining() {
        return Math.max(0,Math.min(remaining(),file.getLong("breakEnd",0)-SystemClock.elapsedRealtime()));
    }
    boolean onBreak() { return breakRemaining()>0; }
    boolean useParachute() {
        if (!timed() || expired() || onBreak() || available()<=0) return false;
        long end = Math.min(file.getLong("endElapsed",0), SystemClock.elapsedRealtime()+BREAK_MS);
        file.edit().putLong("breakEnd",end).putInt("used",file.getInt("used",0)+1).apply();
        return true;
    }
    void endBreak() { file.edit().remove("breakEnd").apply(); }

    // Keep this choice independent of the ten personal shortcuts. A break can open
    // apps that are not on Home. The choices are immutable throughout a session.
    Set<String> videoApps() {
        return new HashSet<>(preview!=null ? preview.feeds : file.getStringSet(key("videoApps"), Collections.emptySet()));
    }
    boolean setVideoApps(Set<String> packages) {
        if(timed()) return false;
        Set<String> selected=new HashSet<>();
        for(VideoFeed feed:VideoFeed.values()) if(packages.contains(feed.pkg)) selected.add(feed.pkg);
        if(preview!=null) {
            preview.feeds.clear();
            preview.feeds.addAll(selected);
        } else file.edit().putStringSet(key("videoApps"),selected).apply();
        return true;
    }
    Set<String> activeFeeds() {
        if(paused() || expired()) return Collections.emptySet();
        return file.getStringSet(timed()?key("videoApps"):"untimedFeeds", Collections.emptySet());
    }
    boolean blocksVideos(String pkg) {
        return VideoFeed.forPackage(pkg)!=null && activeFeeds().contains(pkg);
    }
    void stopUntimedFilter() {
        if(startedUntimed()) file.edit().putStringSet("untimedFeeds",Collections.emptySet())
                .putStringSet(key("videoApps"),Collections.emptySet()).apply();
    }
    boolean answeredHomePrompt() { return file.getBoolean("homePromptAnswered",false); }
    void answerHomePrompt() { file.edit().putBoolean("homePromptAnswered",true).apply(); }

    boolean cover() { return file.getBoolean("cover", true); }
    void cover(boolean enabled) { file.edit().putBoolean("cover", enabled).apply(); }
}
