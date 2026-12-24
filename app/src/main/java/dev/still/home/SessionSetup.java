package dev.still.home;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.*;

/** A local, reusable selection. Never includes a running deadline, break or permission. */
final class SessionSetup {
    final String name;
    final int minutes;
    final List<String> apps, tools;
    final Set<String> feeds;

    SessionSetup(String name,int minutes,List<String> apps,List<String> tools,Set<String> feeds) {
        this.name=name.trim();
        this.minutes=minutes;
        this.apps=new ArrayList<>(apps);
        this.tools=new ArrayList<>(tools);
        this.feeds=new HashSet<>(feeds);
    }

    String encode() {
        try {
            return new JSONObject().put("name",name).put("minutes",minutes)
                    .put("apps",new JSONArray(apps)).put("tools",new JSONArray(tools))
                    .put("feeds",new JSONArray(feeds)).toString();
        } catch(JSONException impossible) { throw new IllegalStateException(impossible); }
    }

    private static List<String> list(JSONArray items) throws JSONException {
        List<String> result=new ArrayList<>();
        for(int i=0;i<items.length();i++) {
            String value=items.getString(i);
            if(value.isEmpty() || value.contains(",") || result.contains(value)) throw new JSONException("Invalid entry");
            result.add(value);
        }
        return result;
    }

    static SessionSetup decode(String encoded) {
        if(encoded==null) return null;
        try {
            JSONObject o=new JSONObject(encoded);
            SessionSetup setup=new SessionSetup(o.getString("name"),o.getInt("minutes"),
                    list(o.getJSONArray("apps")),list(o.getJSONArray("tools")),
                    new HashSet<>(list(o.getJSONArray("feeds"))));
            if(setup.name.isEmpty() || setup.minutes<0 || setup.apps.size()>Preferences.LIMIT
                    || setup.tools.isEmpty() || !"Phone".equals(setup.tools.get(0))
                    || !Toolbox.ALL.containsAll(setup.tools)) return null;
            for(String pkg:setup.feeds) if(VideoFeed.forPackage(pkg)==null) return null;
            return setup;
        } catch(JSONException badData) { return null; }
    }
}
