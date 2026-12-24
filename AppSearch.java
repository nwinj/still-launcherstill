package dev.still.home;

import android.text.Editable;
import android.text.TextWatcher;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.view.View;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Index the names once. Android only asks the adapter to draw visible rows. */
abstract class AppSearch extends BaseAdapter {
    private static final Pattern ACCENTS=Pattern.compile("\\p{M}+");
    private final List<String> order;
    private final Map<String,String> index=new HashMap<>();
    private final List<String> matches=new ArrayList<>();

    AppSearch(Map<String,String> labels,List<String> pinned) {
        order=new ArrayList<>(labels.keySet());
        order.sort((a,b)->labels.get(a).compareToIgnoreCase(labels.get(b)));
        order.removeAll(pinned);
        order.addAll(0,pinned);
        for(String pkg:order) index.put(pkg,normalize(labels.getOrDefault(pkg,pkg)));
    }

    private static String normalize(String value) {
        String lower=value.toLowerCase(Locale.ROOT);
        return ACCENTS.matcher(Normalizer.normalize(lower,Normalizer.Form.NFD)).replaceAll("");
    }

    @Override public int getCount() { return matches.size(); }
    @Override public String getItem(int position) { return matches.get(position); }
    @Override public long getItemId(int position) { return position; }

    void bind(EditText search,ListView results,TextView message,boolean limited) {
        results.setAdapter(this);
        Runnable filter=()->{
            String query=normalize(search.getText().toString().trim());
            matches.clear();
            for(String pkg:order) if(index.get(pkg).contains(query)) matches.add(pkg);
            message.setText(limited && order.isEmpty()?"No personal apps selected for this session.":"No apps found");
            message.setVisibility(matches.isEmpty()?View.VISIBLE:View.GONE);
            notifyDataSetChanged();
            results.setSelection(0);
        };
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(Editable e) { filter.run(); }
        });
        filter.run();
    }
}
