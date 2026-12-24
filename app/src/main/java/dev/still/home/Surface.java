package dev.still.home;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import static android.view.ViewGroup.LayoutParams.*;
import static dev.still.home.Glyph.Shape.*;

abstract class Surface extends Activity {
    static final int FILL = MATCH_PARENT, WRAP = WRAP_CONTENT;
    FrameLayout root;
    int dp(float x) { return Math.round(x*getResources().getDisplayMetrics().density); }
    LinearLayout.LayoutParams params(int w,int h) { return new LinearLayout.LayoutParams(w,h); }
    LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(FILL,0,1); }

    void createRoot() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.displayCutout()
                    |WindowInsets.Type.navigationBars()|WindowInsets.Type.ime());
                v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
                return insets;
            });
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        setContentView(root);
        hideStatus();
    }

    void hideStatus() {
        if (Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController()!=null) {
            WindowInsetsController bars = getWindow().getInsetsController();
            bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            bars.hide(WindowInsets.Type.statusBars());
        }
    }
    // Keep navigation available everywhere except on the edge-to-edge clock.
    void clockBars(boolean clock) {
        if (Build.VERSION.SDK_INT>=30) {
            WindowInsetsController bars=getWindow().getInsetsController();
            if(bars==null) return;
            if(clock) {
                bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                bars.hide(WindowInsets.Type.systemBars());
            } else bars.show(WindowInsets.Type.navigationBars());
        } else {
            getWindow().getDecorView().setSystemUiVisibility(clock
                    ? View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN : View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }
    void keyboardOff() {
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(),0);
    }
    void present(View v) {
        keyboardOff();
        root.removeAllViews();
        root.addView(v,new FrameLayout.LayoutParams(FILL,FILL));
        hideStatus();
    }
    LinearLayout box(boolean vertical) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        b.setGravity(Gravity.CENTER);
        return b;
    }
    TextView text(String label,float sp) {
        TextView t=new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setTextSize(sp);
        t.setText(label);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        return t;
    }
    void action(View v, String description, Runnable click) {
        if (description!=null) v.setContentDescription(description);
        v.setFocusable(true);
        v.setOnClickListener(x->click.run());
        StateListDrawable bg=new StateListDrawable();
        GradientDrawable border=new GradientDrawable();
        border.setStroke(dp(1),Color.WHITE);
        border.setCornerRadius(dp(4));
        bg.addState(new int[]{android.R.attr.state_pressed},border);
        bg.addState(new int[]{android.R.attr.state_focused},border);
        v.setBackground(bg);
    }
    View icon(Glyph.Shape shape,int size,String desc,Runnable click) {
        FrameLayout target=new FrameLayout(this);
        target.addView(new Glyph(this,shape),new FrameLayout.LayoutParams(dp(size),dp(size),Gravity.CENTER));
        action(target,desc,click);
        return target;
    }
    TextView button(String name,Runnable fn) {
        TextView v=text(name,19);
        v.setMinHeight(dp(55));
        v.setPadding(dp(14),dp(8),dp(14),dp(8));
        action(v,null,fn);
        return v;
    }
    TextView whiteButton(String name,Runnable fn) {
        TextView t=button(name,fn);
        t.setTextColor(Color.BLACK);
        t.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(Color.BLACK),
            new ColorDrawable(Color.WHITE),null));
        return t;
    }
    void rule(LinearLayout parent) {
        View v=new View(this); v.setBackgroundColor(Color.WHITE);
        parent.addView(v,params(FILL,Math.max(1,dp(.65f))));
    }
    LinearLayout header(String title,View right) {
        LinearLayout layout=box(true);
        layout.setGravity(Gravity.TOP);
        LinearLayout bar=box(false);
        bar.setPadding(dp(6),dp(12),dp(6),dp(6));
        bar.addView(icon(BACK,26,"Back",this::onBackPressed),params(dp(60),dp(55)));
        TextView heading=text(title,21);
        heading.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        bar.addView(heading,new LinearLayout.LayoutParams(0,WRAP,1));
        bar.addView(right==null ? new Space(this):right, params(dp(60),dp(55)));
        layout.addView(bar,params(FILL,WRAP));
        present(layout);
        return layout;
    }
    ScrollView scroll(LinearLayout layout,LinearLayout content) {
        ScrollView s=new ScrollView(this);
        s.setVerticalScrollBarEnabled(false);
        s.setOverScrollMode(View.OVER_SCROLL_NEVER);
        content.setPadding(dp(24),dp(12),dp(24),dp(24));
        s.addView(content,new ScrollView.LayoutParams(FILL,WRAP));
        layout.addView(s,weight());
        return s;
    }
    LinearLayout row(String name,String detail,Glyph.Shape symbol,Runnable click) {
        LinearLayout line=box(false);
        line.setMinimumHeight(dp(60));
        line.setPadding(dp(2),dp(10),dp(2),dp(10));
        LinearLayout labels=box(true);
        TextView t=text(name,21); t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        labels.addView(t,params(FILL,WRAP));
        if(detail!=null){
            TextView sub=text(detail,14); sub.setGravity(Gravity.START);
            sub.setPadding(0,dp(5),dp(9),0);
            labels.addView(sub,params(FILL,WRAP));
        }
        line.addView(labels,new LinearLayout.LayoutParams(0,WRAP,1));
        if(symbol!=null) line.addView(new Glyph(this,symbol),params(dp(25),dp(25)));
        if(click!=null) {
            String state=symbol==CHECK?", selected":symbol==EMPTY?", unselected":"";
            action(line,name+state+(detail==null?"":", "+detail),click);
        }
        return line;
    }
    EditText field(String hint,int size) {
        EditText e=new EditText(this);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.WHITE);
        e.setHint(hint); e.setTextSize(size); e.setSingleLine();
        e.setBackgroundColor(Color.BLACK);
        e.setPadding(dp(24),dp(10),dp(24),dp(10));
        e.setMinHeight(dp(52));
        return e;
    }
    void note(String message) { Toast.makeText(this,message,Toast.LENGTH_SHORT).show(); }
}
