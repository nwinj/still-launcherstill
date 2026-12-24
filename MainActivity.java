package dev.still.home;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.text.format.DateFormat;
import android.view.*;
import android.widget.*;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import static dev.still.home.Glyph.Shape.*;

public class MainActivity extends Surface {
    enum Screen { HOME, CLOCK, SETTINGS, APPS, TOOLS, FOCUS, COVER, NOTES, EDIT, EXIT, WALLPAPER, CONFIRM, PARACHUTE_CONFIRM, BREAK, VIDEOS, GRAYSCALE, WELCOME, MODES, BROWSE, SETUPS, SAVE_SETUP, BLOCKING }
    Screen screen;
    Preferences prefs;
    Toolbox toolbox;
    int page;
    // -1 means Settings, 0 means untimed review, positive values are minutes.
    private int pages,reviewMinutes=-1,grayscaleReview=-1;
    private boolean visible, resumed, watching, ignoreGesture, requestingHome;
    private float x0,y0;
    private TextView time,date,batteryText,remaining,finishTime;
    private long displayedMinute=Long.MIN_VALUE;
    private EditText setupName,hoursInput,minutesInput,appQuery;
    private String customHours="",customMinutes="";
    private Glyph battery;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Runnable pulse = new Runnable() {
        @Override public void run() {
            if (!resumed) return;
            if (prefs.expired()) endSession();
            if (screen==Screen.BREAK && !prefs.onBreak()) home();
            tick();
            long untilMinute = 60000 - System.currentTimeMillis()%60000;
            long delay=untilMinute;
            if(prefs.timed()) {
                // Only the visible countdown needs a one-second refresh.
                long left=screen==Screen.BREAK?prefs.breakRemaining():prefs.remaining();
                delay=Math.min(delay,Math.max(1,left));
                if(remaining!=null) delay=Math.min(delay,1000);
            }
            handler.removeCallbacks(this);
            handler.postDelayed(this,delay);
        }
    };
    private final BroadcastReceiver sleep = new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction()) && visible && !prefs.paused()
                    && screen==Screen.HOME && prefs.cover()) clock();
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=new Preferences(this);
        toolbox=new Toolbox(this);
        createRoot();
        rememberHome();
        IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if(Build.VERSION.SDK_INT>=33) registerReceiver(sleep,filter,RECEIVER_NOT_EXPORTED);
        else registerReceiver(sleep,filter);
        watching=true;
        if(state!=null && !prefs.inSession() && state.containsKey("preview")) {
            prefs.preview(SessionSetup.decode(state.getString("preview")));
        }
        if(state!=null) {
            customHours=state.getString("hours","");
            customMinutes=state.getString("minutes","");
        }
        if(state!=null && !prefs.paused() && state.getBoolean("clock")) {
            clock();
        } else if(state!=null && state.containsKey("blockingReview")) {
            blockSetup(state.getInt("blockingReview"));
        } else if(state!=null && !prefs.timed() && state.containsKey("grayscaleReview")) {
            grayscale(state.getInt("grayscaleReview"));
        } else if(state!=null && !prefs.timed() && state.containsKey("reviewMinutes")) {
            reviewMinutes=state.getInt("reviewMinutes");
            switch(state.getString("reviewScreen","")) {
                case "SAVE_SETUP": saveSetup(state.getString("name",""));break;
                case "VIDEOS": videoPicker(reviewMinutes);break;
                case "APPS": apps();break;
                case "TOOLS": tools();break;
                default: confirmSession(reviewMinutes);
            }
        } else if(state!=null && !prefs.timed() && state.getBoolean("modes")) modes();
        else if(state!=null && state.getBoolean("setups") && !prefs.inSession()) savedSetups();
        else if(state!=null && state.getBoolean("focus")) focus();
        else if(state!=null && state.getBoolean("browse")) browse();
        else if(state!=null && state.getBoolean("picker") && !prefs.timed()) apps();
        else if(state!=null && state.containsKey("noteId") && prefs.tools.contains("Notes")) {
            editNote(state.getString("noteId"));
            editor.setSelection(Math.max(0,Math.min(editor.length(),state.getInt("cursor"))));
        }
        else open(getIntent());
        if(state!=null && appQuery!=null && state.containsKey("query")) {
            appQuery.setText(state.getString("query"));
            appQuery.setSelection(appQuery.length());
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if(appQuery!=null) {
            state.putString("query",appQuery.getText().toString());
            state.putBoolean("browse",screen==Screen.BROWSE);
            state.putBoolean("picker",screen==Screen.APPS);
        }
        if(screen==Screen.SETUPS) state.putBoolean("setups",true);
        if(screen==Screen.SAVE_SETUP) state.putString("name",setupName.getText().toString());
        if(screen==Screen.FOCUS) {
            state.putBoolean("focus",true);
            rememberDuration();
        }
        state.putString("hours",customHours);
        state.putString("minutes",customMinutes);
        if(prefs.previewName()!=null) {
            state.putString("preview",prefs.snapshot(prefs.previewName(),reviewMinutes).encode());
        }
        if(screen==Screen.EDIT) {
            saveNote();
            state.putString("noteId",noteId);
            state.putInt("cursor",editor.getSelectionStart());
        }
        if(screen==Screen.CLOCK) state.putBoolean("clock",true);
        if(screen==Screen.BLOCKING) state.putInt("blockingReview",reviewMinutes);
        if(screen==Screen.GRAYSCALE) state.putInt("grayscaleReview",grayscaleReview);
        if(screen==Screen.MODES) state.putBoolean("modes",true);
        if(reviewMinutes>=0 && (screen==Screen.VIDEOS || screen==Screen.CONFIRM
                || screen==Screen.APPS || screen==Screen.TOOLS || screen==Screen.SAVE_SETUP)) {
            state.putInt("reviewMinutes",reviewMinutes);
            state.putString("reviewScreen",screen.name());
        }
    }

    private void open(Intent intent) {
        if(screen==Screen.CLOCK && locked()) return;
        if (prefs.paused() && intent.hasCategory(Intent.CATEGORY_HOME)) { delegate(); return; }
        if(prefs.paused()) prefs.setPaused(false);
        if(!prefs.timed() && !prefs.answeredHomePrompt()) {
            if(!isHome()) {welcome();return;}
            prefs.answerHomePrompt();
        }
        // Android may dispatch a Home intent while granting the launcher role.
        if(requestingHome && intent.hasCategory(Intent.CATEGORY_HOME) && !prefs.timed()) return;
        page=0;
        if(prefs.onBreak()) appList(true); else home();
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if(screen==Screen.EDIT) saveNote();
        setIntent(intent);
        open(intent);
    }
    @Override protected void onStart() { super.onStart(); visible=true; }
    @Override protected void onResume() {
        super.onResume();
        resumed=true;
        requestingHome=false;
        if (screen==Screen.HOME && !prefs.paused()) home();
        else if(screen==Screen.CLOCK) clockBars(true);
        else if(screen==Screen.GRAYSCALE) grayscale(grayscaleReview);
        else if(screen==Screen.BLOCKING) blockSetup(reviewMinutes);
        else if(screen==Screen.SETTINGS) settings();
        else if(screen==Screen.VIDEOS) videoPicker(reviewMinutes);
        else if(screen==Screen.CONFIRM) confirmSession(reviewMinutes);
        else if(screen==Screen.FOCUS && prefs.timed()) focus();
        displayedMinute=Long.MIN_VALUE;
        handler.removeCallbacks(pulse);
        pulse.run();
    }
    @Override protected void onPause() {
        if(screen==Screen.EDIT) saveNote();
        resumed=false;
        handler.removeCallbacks(pulse);
        super.onPause();
    }
    @Override protected void onStop() {
        // Some phones deliver SCREEN_OFF after onStop.
        if (!getSystemService(PowerManager.class).isInteractive() && screen==Screen.HOME
                && prefs.cover() && !prefs.paused()) clock();
        visible=false;
        super.onStop();
    }
    @Override protected void onDestroy() {
        if(watching) unregisterReceiver(sleep);
        handler.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        super.onDestroy();
    }
    boolean launch(Intent i) {
        if(i==null) return false;
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
        catch(ActivityNotFoundException | SecurityException e) { return false; }
    }
    private Intent homeIntent() {
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
    }
    private ComponentName currentHome() {
        ResolveInfo r=getPackageManager().resolveActivity(homeIntent(),PackageManager.MATCH_DEFAULT_ONLY);
        if (r==null || r.activityInfo==null || "android".equals(r.activityInfo.packageName)) return null;
        return new ComponentName(r.activityInfo.packageName,r.activityInfo.name);
    }
    private boolean isHome() {
        ComponentName current=currentHome();
        return current!=null && getPackageName().equals(current.getPackageName());
    }
    private void rememberHome() {
        ComponentName current=currentHome();
        if(current!=null && !getPackageName().equals(current.getPackageName()))
            prefs.file.edit().putString("previous",current.flattenToString()).apply();
    }
    private void endSession() {
        if(!prefs.endSession()) return;
        if(screen==Screen.EDIT) saveNote();
        page=0;
        if(screen!=Screen.CLOCK) home();
    }
    void leave() {
        if(screen==Screen.EDIT) saveNote();
        if (!prefs.setPaused(true)) { focus(); return; }
        delegate();
    }
    private void delegate() {
        reset(Screen.EXIT);
        LinearLayout v=box(true);
        v.addView(text("Still is off",29));
        v.addView(button("Choose home app",this::chooseHome));
        v.addView(button("Return to Still",()->{prefs.setPaused(false);home();}));
        present(v);
        ComponentName target=ComponentName.unflattenFromString(prefs.file.getString("previous",""));
        ComponentName current=currentHome();
        if(current!=null && !current.getPackageName().equals(getPackageName())) target=current;
        if(target==null) {
            for(ResolveInfo r:getPackageManager().queryIntentActivities(homeIntent(),PackageManager.MATCH_DEFAULT_ONLY)) {
                String pkg=r.activityInfo.packageName;
                if(pkg.equals(getPackageName())||pkg.equals("android")||!r.activityInfo.exported) continue;
                if(target!=null) { target=null; break; }
                target=new ComponentName(pkg,r.activityInfo.name);
            }
        }
        if(target!=null && !target.getPackageName().equals(getPackageName())
                && launch(homeIntent().setComponent(target))) finish();
        else chooseHome();
    }
    private static final int REQUEST_HOME=14;

    private void welcome() {
        reset(Screen.WELCOME);
        LinearLayout body=box(true);
        body.setPadding(dp(28),dp(30),dp(28),dp(30));
        body.addView(new Glyph(this,RING),params(dp(52),dp(52)));
        TextView title=text("Welcome to Still",32);
        title.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));
        title.setPadding(0,dp(26),0,dp(22));
        body.addView(title,params(FILL,WRAP));
        TextView intro=text("Make Still your default Home app?",22);
        body.addView(intro,params(FILL,WRAP));
        TextView help=text("Pressing Home will open Still. You can switch back in Android settings at any time.",17);
        help.setPadding(dp(6),dp(14),dp(6),dp(38));
        body.addView(help,params(FILL,WRAP));
        body.addView(whiteButton("Set as default Home",()->finishWelcome(true)),params(FILL,WRAP));
        body.addView(button("Not now",()->finishWelcome(false)),params(FILL,WRAP));
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(body,new ScrollView.LayoutParams(FILL,WRAP));
        present(scroll);
    }
    private void finishWelcome(boolean request) {
        prefs.answerHomePrompt();
        modes();
        if(request) requestHome();
    }
    private void modes() {
        reset(Screen.MODES);
        LinearLayout layout=header("Get started",null), body=box(true);
        scroll(layout,body);
        body.addView(row("Use without a timer","Choose your apps and video filters. Change them or leave at any time.",NEXT,()->confirmSession(0)));
        rule(body);
        body.addView(row("Set a timer","Keep a fixed selection and get three 5-minute breaks.",NEXT,this::focus));
        rule(body);
        body.addView(button("Go to home screen",this::home));
    }
    private void requestHome() {
        if(prefs.timed() || isHome()) return;
        requestingHome=true;
        rememberHome();
        if(Build.VERSION.SDK_INT>=29) {
            android.app.role.RoleManager manager=getSystemService(android.app.role.RoleManager.class);
            if(manager!=null && manager.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) {
                try {
                    startActivityForResult(manager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME),REQUEST_HOME);
                    return;
                } catch(ActivityNotFoundException | SecurityException unavailable) {
                    // Some vendor builds expose only the Home settings panel.
                }
            }
        }
        chooseHome();
    }
    void chooseHome() {
        if(prefs.timed()) return;
        rememberHome();
        if(!launch(new Intent(Settings.ACTION_HOME_SETTINGS))) launch(new Intent(Settings.ACTION_SETTINGS));
    }
    private void tool(String name) {
        if(name.equals("Notes")) { notes(); return; }
        if(!launch(toolbox.intent(name)) && !launch(toolbox.fallback(name)))
            note("No compatible app for "+name+". Check Settings › Tools.");
    }
    private boolean locked() { return getSystemService(KeyguardManager.class).isKeyguardLocked(); }
    private void unlock() {
        if(!locked()) { home(); return; }
        getSystemService(KeyguardManager.class).requestDismissKeyguard(this,
            new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() {
                    if(!isDestroyed() && screen==Screen.CLOCK) home();
                }
                @Override public void onDismissError() { setShowWhenLocked(false); }
            });
    }
    private void reset(Screen next) {
        if(screen==Screen.CLOCK && next!=Screen.CLOCK) clockBars(false);
        screen=next;
        if(next!=Screen.CLOCK) setShowWhenLocked(false);
        // Coming back from a screen without a timer must restart the visible countdown.
        if(resumed && prefs.timed()) {
            handler.removeCallbacks(pulse);
            handler.post(pulse);
        }
        time=date=batteryText=remaining=finishTime=null;
        displayedMinute=Long.MIN_VALUE;
        hoursInput=minutesInput=setupName=appQuery=null;
        battery=null;
    }
    private void tick() { tick(new Date()); }
    String endLabel(Date now,long duration) {
        Date end=new Date(now.getTime()+duration);
        Calendar today=Calendar.getInstance(), then=Calendar.getInstance();
        today.setTime(now);
        then.setTime(end);
        String clock=DateFormat.getTimeFormat(this).format(end);
        if(today.get(Calendar.YEAR)==then.get(Calendar.YEAR)
                && today.get(Calendar.DAY_OF_YEAR)==then.get(Calendar.DAY_OF_YEAR)) return "Ends at "+clock;
        return "Ends "+DateFormat.getMediumDateFormat(this).format(end)+" at "+clock;
    }
    private void updateMinute(Date now) {
        if(finishTime!=null) {
            long left=prefs.timed()?prefs.remaining():reviewMinutes*60_000L;
            finishTime.setText(endLabel(now,left));
        }
        if(time!=null) {
            String pattern=DateFormat.is24HourFormat(this)?"HH:mm":"h:mm";
            time.setText(new SimpleDateFormat(pattern,Locale.getDefault()).format(now));
        }
        if(date!=null) date.setText(new SimpleDateFormat("EEEE, MMMM d",Locale.getDefault()).format(now));
        if(battery!=null) {
            int pct=getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            if(pct>=0 && pct<=100) {
                battery.value=pct;
                battery.invalidate();
                batteryText.setText(getString(R.string.battery_level,pct));
            } else batteryText.setText("");
        }
    }
    void tick(Date now) {
        long minute=now.getTime()/60_000L;
        if(displayedMinute!=minute) {
            displayedMinute=minute;
            updateMinute(now);
        }
        if(remaining!=null && prefs.deadline()>0) {
            long ms=screen==Screen.BREAK ? prefs.breakRemaining() : prefs.remaining();
            long seconds=(ms+999)/1000;
            String value=seconds>=3600?String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60):
                    String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
            remaining.setText(value);
        }
    }
    private void countdownStyle(int min,int max) {
        remaining.setMaxLines(1);
        remaining.setAutoSizeTextTypeUniformWithConfiguration(min,max,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    }
    private LinearLayout status(boolean cover) {
        LinearLayout s=box(false);
        s.setPadding(dp(25),cover?0:dp(12),cover?dp(25):dp(13),0);
        if(!cover) {
            time=text("",16);
            s.addView(time,params(WRAP,WRAP));
        }
        s.addView(new Space(this),new LinearLayout.LayoutParams(0,1,1));
        batteryText=text("",cover?16:15);
        batteryText.setPadding(0,0,dp(6),0);
        s.addView(batteryText);
        battery=new Glyph(this,BATTERY);
        int size=dp(cover?26:25);
        s.addView(battery,params(size,size));
        if(!cover) {
            s.addView(new Space(this),params(dp(6),1));
            s.addView(icon(SEARCH,27,"Search apps",this::browse),params(dp(48),dp(48)));
        }
        return s;
    }
    void clock() {
        reset(Screen.CLOCK);
        FrameLayout cover=new FrameLayout(this);
        cover.setBackgroundColor(Color.BLACK);
        cover.addView(status(true),new FrameLayout.LayoutParams(FILL,dp(60),Gravity.TOP));

        LinearLayout center=box(true);
        Typeface light=Typeface.create("sans-serif-light",Typeface.NORMAL);
        int width=getResources().getConfiguration().screenWidthDp;
        float size=Math.min(108f,Math.max(48f,(width-48)/2.55f));
        time=text("",96);
        time.setTypeface(light);
        time.setLetterSpacing(-.045f);
        time.setMaxLines(1);
        time.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP,size);
        center.addView(time,params(FILL,dp(size*1.24f)));
        date=text("",21);
        date.setTypeface(light);
        date.setMaxLines(1);
        date.setLetterSpacing(.006f);
        date.setAutoSizeTextTypeUniformWithConfiguration(12,21,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        center.addView(date,params(FILL,dp(48)));
        center.setPadding(dp(20),0,dp(20),dp(4));
        cover.addView(center,new FrameLayout.LayoutParams(FILL,WRAP,Gravity.CENTER));

        // Keep the entire surface tappable without adding a visual control.
        cover.setContentDescription("Open toolbox");
        cover.setFocusable(true);
        cover.setOnClickListener(view->unlock());
        tick();
        present(cover);
        clockBars(true);
        setShowWhenLocked(prefs.cover());
    }
    void home() {
        prefs.cancelPreview();
        customHours=customMinutes="";
        reviewMinutes=-1;
        reset(Screen.HOME);
        LinearLayout v=box(true);
        v.addView(status(false),params(FILL,dp(62)));
        boolean session=prefs.inSession();
        List<String> names=new ArrayList<>();
        List<Runnable> actions=new ArrayList<>();
        for(String name:prefs.tools) {
            if(session && !name.equals("Phone")) continue;
            names.add(name);
            actions.add(()->tool(name));
        }
        int beforeApps=names.size();
        for(String pkg:prefs.apps) {
            String label=toolbox.label(pkg);
            if(label==null) continue;
            names.add(label);
            actions.add(()->launchApp(pkg));
        }
        // Keep Phone pinned and fit the personal choices ahead of optional tools.
        int desiredRows=session?Math.max(6,1+names.size()-beforeApps):6;
        if(session) for(String name:prefs.tools) {
            if(name.equals("Phone")) continue;
            names.add(name);
            actions.add(()->tool(name));
        }
        int height=getResources().getConfiguration().screenHeightDp;
        int perPage=Math.min(desiredRows,Math.max(2,(height-168)/54));
        pages=(names.size()+perPage-1)/perPage;
        page=Math.min(page,pages-1);
        FrameLayout area=new FrameLayout(this);
        LinearLayout list=box(true);
        list.setPadding(dp(40),0,dp(40),0);
        int rowHeight=Math.min(81,Math.max(54,(height-202)/perPage));
        for(int i=page*perPage;i<Math.min((page+1)*perPage,names.size());i++) {
            TextView t=text(names.get(i),31);
            t.setMaxLines(1);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setAutoSizeTextTypeUniformWithConfiguration(16,31,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            action(t,null,actions.get(i));
            list.addView(t,new LinearLayout.LayoutParams(FILL,0,1));
        }
        int preferred=list.getChildCount()*dp(rowHeight);
        area.addView(list,new FrameLayout.LayoutParams(FILL,preferred,Gravity.CENTER));
        area.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
            int h=Math.min(preferred,b-t);
            if(h>0 && list.getLayoutParams().height!=h) {
                list.getLayoutParams().height=h;
                list.requestLayout();
            }
        });
        if(pages>1) {
            Glyph dots=new Glyph(this,PAGES);
            dots.value=page; dots.count=pages;
            FrameLayout target=new FrameLayout(this);
            target.addView(dots,new FrameLayout.LayoutParams(dp(27),dp(18*pages+10),Gravity.CENTER));
            action(target,"Page "+(page+1)+" of "+pages+". Next page",()->turn(1));
            area.addView(target,new FrameLayout.LayoutParams(dp(48),dp(30*pages),Gravity.CENTER_VERTICAL|Gravity.END));
        }
        v.addView(area,weight());
        LinearLayout foot=box(false);
        foot.setPadding(dp(8),0,dp(8),dp(6));
        View timer;
        if(prefs.startedUntimed()) {
            timer=icon(SIGN_OUT,30,"Exit untimed mode",this::endSession);
        } else if(prefs.timed()) {
            remaining=text("",15);
            countdownStyle(10,15);
            action(remaining,"Session timer",this::focus);
            timer=remaining;
        } else timer=icon(HOURGLASS,28,"Session timer",this::focus);
        foot.addView(timer,params(dp(78),dp(68)));
        foot.addView(new Space(this),new LinearLayout.LayoutParams(0,1,1));
        foot.addView(icon(RING,34,"Show clock",this::clock),params(dp(80),dp(68)));
        foot.addView(new Space(this),new LinearLayout.LayoutParams(0,1,1));
        View options=prefs.timed() ? icon(PARACHUTE,32,"Parachutes",this::focus)
                : icon(SLIDERS,30,"Settings",this::settings);
        foot.addView(options,params(dp(78),dp(68)));
        v.addView(foot,params(FILL,dp(88)));
        tick();
        present(v);
    }
    void turn(int by) {
        if(pages<2) return;
        page=(page+by+pages)%pages;
        home();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int a=e.getActionMasked();
        if(a==MotionEvent.ACTION_DOWN) {
            ignoreGesture=false; x0=e.getX(); y0=e.getY();
        }
        if(ignoreGesture) return true;
        if(a==MotionEvent.ACTION_MOVE || a==MotionEvent.ACTION_UP) {
            float dx=e.getX()-x0,dy=e.getY()-y0;
            boolean cover=screen==Screen.CLOCK && dy < -dp(55);
            boolean swipe=screen==Screen.HOME && Math.max(Math.abs(dx),Math.abs(dy))>dp(52);
            if(cover || swipe) {
                MotionEvent cancel=MotionEvent.obtain(e);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel); cancel.recycle();
                ignoreGesture=true;
                if(cover) unlock();
                else turn((Math.abs(dx)>Math.abs(dy)?dx:dy)<0?1:-1);
                return true;
            }
        }
        return super.dispatchTouchEvent(e);
    }

    void settings() {
        if(prefs.timed()) {focus(); return;}
        reviewMinutes=-1;
        reset(Screen.SETTINGS);
        LinearLayout layout=header("Settings",null), content=box(true);
        scroll(layout,content);
        content.addView(row("Tools",null,NEXT,this::tools));
        content.addView(row("My apps",prefs.apps.size()+" of 10 selected",NEXT,this::apps));
        content.addView(row("Session timer",prefs.startedUntimed()?"No timer":"Choose a mode",NEXT,this::focus));
        if(prefs.startedUntimed()) {
            content.addView(row("Untimed setup","Review apps and short videos",NEXT,()->confirmSession(0)));
            if(!prefs.activeFeeds().isEmpty()) {
                content.addView(row("Stop video blocking",ShortVideoService.ready()
                        ?videoSummary(prefs.activeFeeds()):"Accessibility disconnected",NEXT,()->{
                    prefs.stopUntimedFilter(); settings();
                }));
            }
        }
        content.addView(appBlockingRow(-1));
        content.addView(grayscaleRow(-1));
        content.addView(row("Lock screen",null,NEXT,this::coverSettings));
        rule(content);
        content.addView(row(isHome()?"Change home app":"Set as home app",null,NEXT,isHome()?this::chooseHome:this::requestHome));
        content.addView(row("Android settings",null,NEXT,()->launch(new Intent(Settings.ACTION_SETTINGS))));
        content.addView(row("Leave Still","Return to your usual launcher",NEXT,this::leave));
    }

    // Android owns display transforms. Read the public-to-apps status when
    // available, and let the user choose the transform in the system UI.
    static final String COLOR_SETTINGS="com.android.settings.ACCESSIBILITY_COLOR_SPACE_SETTINGS";
    static final String COLOR_MOTION="android.settings.ACCESSIBILITY_COLOR_MOTION_SETTINGS";
    String colorStatus() {
        try {
            int active=Settings.Secure.getInt(getContentResolver(),"accessibility_display_daltonizer_enabled",-1);
            int mode=Settings.Secure.getInt(getContentResolver(),"accessibility_display_daltonizer",-1);
            if(active==1 && mode==0) return "Grayscale is on";
            if(active==1 && mode>0) return "Another correction is on";
            if(active==0) return "Color correction is off";
        } catch(SecurityException ignored) {
            // Some manufacturers do not expose the selected correction.
        }
        return "Check Android settings";
    }
    private LinearLayout grayscaleRow(int minutes) {
        return row("Grayscale for all apps",colorStatus(),NEXT,()->grayscale(minutes));
    }
    void openColorSettings() {
        if(launch(new Intent(COLOR_SETTINGS))) return;
        if(launch(new Intent(COLOR_MOTION))) return;
        if(launch(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) return;
        if(!launch(new Intent(Settings.ACTION_SETTINGS))) note("Search for Color correction in Android settings.");
    }
    void grayscale(int minutes) {
        if(prefs.timed()) {focus();return;}
        grayscaleReview=minutes;
        reset(Screen.GRAYSCALE);
        LinearLayout layout=header("Grayscale",null), body=box(true);
        scroll(layout,body);
        body.addView(row(colorStatus(),"Android color correction changes the whole display, including other apps, photos and videos.",null,null));
        rule(body);
        body.addView(row("1. Open color correction","If Accessibility opens, choose Color and motion, then Color correction.",null,null));
        body.addView(row("2. Choose Grayscale","Turn on Use color correction to apply it to all apps.",null,null));
        body.addView(row("3. Return to Still","Grayscale stays on after your session. To restore color, switch off Use color correction in Android settings.",null,null));
        body.addView(whiteButton("Open color correction",this::openColorSettings),params(FILL,WRAP));
        body.addView(button(minutes>=0?"Back to session":"Done",this::onBackPressed));
        rule(body);
        body.addView(row("No Grayscale option?","Search Android settings for Grayscale or Bedtime mode. Available options depend on your phone.",null,null));
    }

    void coverSettings() {
        reset(Screen.COVER);
        LinearLayout layout=header("Lock screen",null), content=box(true);
        scroll(layout,content);
        content.addView(row("Clock cover","Show the clock when the screen turns off on Still’s home page.",
                prefs.cover()?CHECK:EMPTY,()->{ prefs.cover(!prefs.cover()); coverSettings(); }));
        content.addView(row("Preview clock","Tap anywhere or swipe up to return.",NEXT,this::clock));
        content.addView(row("Black wallpaper","Set a solid black background for the Android lock screen.",NEXT,()->{
            reset(Screen.WALLPAPER);
            LinearLayout confirm=header("Black wallpaper",null), body=box(true);
            scroll(confirm,body);
            body.addView(row("Replace wallpaper?","This replaces your current lock screen wallpaper. "
                    +"Restore it manually in Android settings, even after leaving Still.",null,null));
            body.addView(whiteButton("Apply to lock screen",this::applyWallpaper),params(FILL,WRAP));
            body.addView(button("Cancel",this::coverSettings));
        }));
        rule(content);
        content.addView(row("Android unlock","Android still handles security, notifications and emergency access. "
                +"If another app is open, you’ll see the system lock screen.",null,null));
    }

    private void applyWallpaper() {
        coverSettings();
        worker.execute(()->{
            try {
                WallpaperManager wm=getSystemService(WallpaperManager.class);
                Bitmap black=Bitmap.createBitmap(128,256,Bitmap.Config.ARGB_8888);
                black.eraseColor(Color.BLACK);
                int id=wm.setBitmap(black,null,false,WallpaperManager.FLAG_LOCK);
                black.recycle();
                runOnUiThread(()->note(id>0?"Lock screen wallpaper set":"Wallpaper unavailable"));
            } catch(java.io.IOException | RuntimeException ex) {
                runOnUiThread(()->note("Set your lock wallpaper in Android settings."));
            }
        });
    }

    void tools() {
        if(prefs.timed()) {focus(); return;}
        reset(Screen.TOOLS);
        LinearLayout layout=header("Tools",null), content=box(true);
        scroll(layout,content);
        if(reviewMinutes>=0) layout.addView(button("Done",this::onBackPressed),params(FILL,WRAP));
        TextView intro=text(prefs.startedUntimed()?"Only selected tools are shown. Tap to remove one. Exit this session to add more."
                :"Selected tools appear in the order you add them. Most open compatible Android apps.",16);
        intro.setGravity(Gravity.START);
        intro.setPadding(0,0,0,dp(16));
        content.addView(intro,params(FILL,WRAP));
        rule(content);
        for(String tool:prefs.startedUntimed()?prefs.tools:Toolbox.ALL) {
            String detail=tool.equals("Phone")?"Always on":tool.equals("Notes")?"Saved on this device":null;
            LinearLayout line=row(tool,detail,prefs.tools.contains(tool)?CHECK:EMPTY,null);
            if(!tool.equals("Phone")) toggleRow(line,tool,tool,prefs.tools,null);
            content.addView(line,params(FILL,WRAP));
        }
    }

    private void toggleRow(LinearLayout line,String name,String key,List<String> list,TextView count) {
        action(line,name+(list.contains(key)?", selected":", unselected"),()->{
            if(!prefs.toggle(list,key)) {note("Choose up to 10 apps. Remove one first."); return;}
            page=0;
            if(prefs.startedUntimed()) {
                if(list==prefs.apps) apps(); else tools();
                return;
            }
            line.removeViewAt(1);
            line.addView(new Glyph(this,list.contains(key)?CHECK:EMPTY),params(dp(25),dp(25)));
            line.setContentDescription(name+(list.contains(key)?", selected":", unselected"));
            if(count!=null) count.setText(getString(R.string.app_count,prefs.apps.size(),Preferences.LIMIT));
        });
    }
    private void launchApp(String pkg) {
        // Validate again at tap time, including taps from an expired break.
        if(prefs.inSession() && !prefs.onBreak() && !prefs.apps.contains(pkg)) {
            home();
            return;
        }
        keyboardOff();
        if(!launch(getPackageManager().getLaunchIntentForPackage(pkg))) note("App unavailable");
    }

    private Map<String,String> selectedApps() {
        Map<String,String> labels=new LinkedHashMap<>();
        for(String pkg:prefs.apps) {
            String label=toolbox.label(pkg);
            if(label!=null) labels.put(pkg,label);
        }
        return labels;
    }

    private void browse() {
        if(prefs.onBreak()) {appList(true);return;}
        showApps(Screen.BROWSE);
    }
    void apps() {
        if(prefs.timed()) {focus(); return;}
        appList(false);
    }
    private void appList(boolean temporary) {
        if(temporary && !prefs.onBreak()) {home();return;}
        showApps(temporary?Screen.BREAK:Screen.APPS);
    }

    private void showApps(Screen mode) {
        boolean temporary=mode==Screen.BREAK;
        boolean picking=mode==Screen.APPS;
        boolean limited=!temporary && prefs.inSession();
        reset(mode);
        TextView count=text(getString(R.string.app_count,prefs.apps.size(),Preferences.LIMIT),15);
        LinearLayout layout=header(picking || limited?"My apps":"All apps",mode==Screen.BROWSE?null:count);
        if(temporary) {
            remaining=count;
            countdownStyle(11,15);
            tick();
            layout.addView(button("End break",()->{prefs.endBreak();home();}),params(FILL,WRAP));
        } else if(limited && picking) {
            TextView hint=text("Tap an app to remove it. Exit the session to add more.",16);
            hint.setPadding(dp(24),dp(10),dp(24),dp(10));
            hint.setGravity(Gravity.START);
            layout.addView(hint,params(FILL,WRAP));
        }
        LinearLayout searchBar=box(false);
        EditText search=field("Search apps",18);
        appQuery=search;
        View clear=icon(CLEAR,24,"Clear search",()->search.setText(""));
        clear.setVisibility(View.INVISIBLE);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {
                clear.setVisibility(s.length()==0?View.INVISIBLE:View.VISIBLE);
            }
            public void afterTextChanged(Editable e) {}
        });
        search.setImeOptions(picking?android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                :android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchBar.addView(search,new LinearLayout.LayoutParams(0,WRAP,1));
        searchBar.addView(clear,params(dp(60),dp(52)));
        layout.addView(searchBar,params(FILL,WRAP));
        rule(layout);
        TextView message=text("Loading apps…",17);
        message.setPadding(dp(24),dp(24),dp(24),dp(24));
        layout.addView(message,params(FILL,WRAP));
        ListView results=new ListView(this);
        results.setDivider(null);
        results.setFastScrollEnabled(!limited);
        results.setOverScrollMode(View.OVER_SCROLL_NEVER);
        results.setPadding(dp(24),0,dp(24),0);
        results.setItemsCanFocus(picking || temporary);
        layout.addView(results,weight());
        if(picking && reviewMinutes>=0)
            layout.addView(button("Done",this::onBackPressed),params(FILL,WRAP));

        java.util.function.Consumer<Map<String,String>> populate=labels->{
            if(isDestroyed() || screen!=mode || layout.getParent()!=root) return;
            if(temporary && !prefs.onBreak()) {home();return;}
            if(!temporary && limited!=prefs.inSession()) return;
            AppSearch adapter=new AppSearch(labels,picking?prefs.apps:Collections.emptyList()) {
                @Override public View getView(int position,View recycled,ViewGroup parent) {
                    String pkg=getItem(position);
                    String name=labels.getOrDefault(pkg,pkg);
                    if(picking) {
                        LinearLayout line=row(name,labels.containsKey(pkg)?null:"Unavailable · tap to remove",
                                prefs.apps.contains(pkg)?CHECK:EMPTY,null);
                        if(labels.containsKey(pkg)) toggleRow(line,name,pkg,prefs.apps,count);
                        else action(line,name+", unavailable, tap to remove",()->{
                            if(screen==Screen.APPS && prefs.apps.contains(pkg) && prefs.toggle(prefs.apps,pkg)) apps();
                        });
                        return line;
                    }
                    if(temporary) return row(name,null,NEXT,()->{
                        if(screen!=Screen.BREAK || !prefs.onBreak()) {home();return;}
                        launchApp(pkg);
                    });
                    TextView item=recycled==null?text("",21):(TextView)recycled;
                    item.setMinHeight(dp(60));
                    item.setPadding(dp(2),dp(10),dp(2),dp(10));
                    item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                    item.setText(name);
                    return item;
                }
            };
            adapter.bind(search,results,message,limited);
            if(picking) return;
            if(!temporary) results.setOnItemClickListener((parent,v,pos,id)->{
                if(screen==Screen.BROWSE && pos>=0 && pos<adapter.getCount()) launchApp(adapter.getItem(pos));
            });
            search.setOnEditorActionListener((v,id,event)->{
                if(id!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) return false;
                if(screen==mode && adapter.getCount()==1 && (!temporary || prefs.onBreak()))
                    launchApp(adapter.getItem(0));
                else keyboardOff();
                return true;
            });
        };
        // Session views read the selection only. Never request the full installed list.
        if(limited) populate.accept(selectedApps());
        else worker.execute(()->{
            Map<String,String> installed=toolbox.installed(getPackageName());
            runOnUiThread(()->populate.accept(installed));
        });
    }

    private void savedSetups() {
        if(prefs.inSession()) {home();return;}
        prefs.cancelPreview();
        reviewMinutes=-1;
        reset(Screen.SETUPS);
        LinearLayout layout=header("Saved setups",null), content=box(true);
        scroll(layout,content);
        content.addView(row("Choose a setup","Review it before starting. When it ends, your regular shortcuts return.",null,null));
        rule(content);
        for(SessionSetup setup:prefs.setups()) {
            String detail=(setup.minutes==0?"No timer":duration(setup.minutes))
                    +" · "+setup.apps.size()+(setup.apps.size()==1?" app":" apps")
                    +" · "+setup.feeds.size()+(setup.feeds.size()==1?" feed":" feeds");
            content.addView(row(setup.name,detail,NEXT,()->{
                if(prefs.preview(setup)) confirmSession(setup.minutes);
            }),params(FILL,WRAP));
        }
    }

    private void saveSetup(String initial) {
        if(prefs.inSession() || reviewMinutes<0) {home();return;}
        reset(Screen.SAVE_SETUP);
        LinearLayout layout=header("Save setup",null), content=box(true);
        scroll(layout,content);
        content.addView(row(reviewMinutes==0?"No timer":duration(reviewMinutes),
                "Save this duration, your apps, tools and short-video choices on this phone.",null,null));
        rule(content);
        setupName=field("Name, e.g. Study",21);
        setupName.setPadding(dp(2),dp(14),dp(2),dp(14));
        setupName.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        setupName.setText(initial);
        setupName.setSelection(setupName.length());
        content.addView(setupName,params(FILL,WRAP));
        rule(content);
        content.addView(new Space(this),params(FILL,dp(28)));
        Runnable commit=()->{
            String name=setupName.getText().toString().trim();
            if(name.isEmpty()) {setupName.setError("Enter a name");return;}
            Runnable save=()->{
                if(screen!=Screen.SAVE_SETUP || !prefs.saveSetup(name,reviewMinutes)) return;
                confirmSession(reviewMinutes);
                note("Saved to Session timer");
            };
            if(prefs.hasSetup(name)) {
                new AlertDialog.Builder(this).setTitle("Replace “"+name+"”?")
                        .setNegativeButton("Cancel",null).setPositiveButton("Replace",(d,w)->save.run()).show();
            } else save.run();
        };
        setupName.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        setupName.setOnEditorActionListener((v,action,event)->{
            if(action!=android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
            commit.run();
            return true;
        });
        content.addView(whiteButton("Save",commit),params(FILL,WRAP));
        content.addView(button("Cancel",this::onBackPressed));
    }

    private void deleteSetup(String name) {
        new AlertDialog.Builder(this).setTitle("Delete “"+name+"”?")
                .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
            if(screen!=Screen.CONFIRM || prefs.inSession()) return;
            prefs.deleteSetup(name);
            if(prefs.setups().isEmpty()) focus(); else savedSetups();
        }).show();
    }

    private void cancelReview() {
        if(prefs.previewName()!=null) savedSetups(); else focus();
    }

    private void rememberDuration() {
        if(hoursInput==null) return;
        customHours=hoursInput.getText().toString();
        customMinutes=minutesInput.getText().toString();
    }
    void focus() {
        prefs.cancelPreview();
        if(prefs.onBreak()) {appList(true);return;}
        reviewMinutes=-1;
        reset(Screen.FOCUS);
        LinearLayout layout=header("Session timer",null), body=box(true);
        scroll(layout,body);
        if(prefs.timed()) {
            remaining=text("",56);
            countdownStyle(20,56);
            remaining.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));
            body.addView(remaining,params(FILL,dp(101)));
            finishTime=text("",17);
            body.addView(finishTime,params(FILL,WRAP));
            tick();
            LinearLayout icons=box(false);
            for(int i=0;i<Preferences.PARACHUTES;i++) {
                icons.addView(new Glyph(this,i<prefs.available()?PARACHUTE:EMPTY),params(dp(54),dp(36)));
            }
            body.addView(icons,params(FILL,dp(94)));
            int n=prefs.available();
            body.addView(text(n==0?"No parachutes left":n==1?"1 parachute left":n+" parachutes left",24));
            TextView info=text(n==0?"Your selection stays fixed until the timer ends.":
                    "Each one opens all apps for 5 minutes. Your session keeps running.",17);
            info.setPadding(dp(12),dp(14),dp(12),dp(30));
            body.addView(info,params(FILL,WRAP));
            if(n>0) body.addView(whiteButton("Use a parachute",this::confirmBreak),params(FILL,WRAP));
            body.addView(appBlockingRow(-1));
            if(!prefs.videoApps().isEmpty()) {
                boolean ready=ShortVideoService.ready();
                body.addView(row(ready?"Short videos blocked":"Video blocking is off",
                        ready?videoSummary()+" · Includes breaks":"Reconnect Still in Accessibility",
                        ready?LOCK:NEXT,ready?null:this::openAccess));
            }
            body.addView(button("Back to home",this::home));
            return;
        }
        if(!prefs.inSession() && !prefs.setups().isEmpty()) {
            body.addView(row("Saved setups",null,NEXT,this::savedSetups));
            rule(body);
        }
        body.addView(button("Use without a timer",()->confirmSession(0)),params(FILL,WRAP));
        rule(body);
        body.addView(row("Choose a duration","Your apps and tools stay fixed until time is up. You get three 5-minute breaks.",null,null));
        rule(body);
        for(int m:new int[]{15,30,60,120}) {
            body.addView(row(duration(m),null,NEXT,()->confirmSession(m)),params(FILL,WRAP));
        }
        rule(body);
        TextView label=text("Custom time",21);
        label.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        body.addView(label,params(FILL,dp(55)));
        LinearLayout custom=box(false);
        EditText hours=numberField("Hours",4), minutes=numberField("Minutes",5);
        hoursInput=hours; minutesInput=minutes;
        hours.setText(customHours); minutes.setText(customMinutes);
        custom.addView(hours,new LinearLayout.LayoutParams(0,WRAP,1));
        custom.addView(text("hr",17));
        custom.addView(minutes,new LinearLayout.LayoutParams(0,WRAP,1));
        custom.addView(text("min",17));
        custom.addView(new Space(this),params(dp(12),1));
        custom.addView(button("Next",()->{
            int h=number(hours), m=number(minutes);
            if(h<0 || m<0 || (h==0 && m==0)) {note("Enter at least one minute."); return;}
            confirmSession(h*60+m);
        }));
        body.addView(custom,params(FILL,WRAP));
        rule(body);

    }

    private EditText numberField(String name,int maxLength) {
        EditText e=field("00",22);
        e.setContentDescription(name);
        e.setPadding(dp(4),0,dp(8),0);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setHorizontallyScrolling(false);
        e.setMaxLines(1);
        e.setGravity(Gravity.CENTER);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
        return e;
    }
    private int number(EditText e) {
        if(e.length()==0) return 0;
        try { return Integer.parseInt(e.getText().toString()); }
        catch(NumberFormatException ex) { return -1; }
    }
    private String duration(int total) {
        int h=total/60, m=total%60;
        if(h>0 && m>0) return h+" hr "+m+" min";
        if(h>0) return h==1?"1 hour":h+" hours";
        return m==1?"1 minute":m+" minutes";
    }

    private String videoSummary() {return videoSummary(prefs.videoApps());}
    private String videoSummary(Set<String> chosen) {
        List<String> names=new ArrayList<>();
        for(VideoFeed feed:VideoFeed.values()) if(chosen.contains(feed.pkg)) names.add(feed.app);
        if(names.isEmpty()) return "Off · Choose apps";
        return String.join(", ",names);
    }
    private void openAccess() {
        if(!launch(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
            note("Open Android Settings → Accessibility → Still • Short videos.");
    }
    void videoPicker(int minutes) {
        if(prefs.timed()) {focus();return;}
        reviewMinutes=minutes;
        reset(Screen.VIDEOS);
        Set<String> chosen=prefs.videoApps();
        boolean all=chosen.size()==VideoFeed.values().length;
        LinearLayout layout=header("Short videos",null), body=box(true);
        scroll(layout,body);
        TextView intro=text(minutes==0?"Choose feeds to block until you end this session. You can stop blocking in Still settings at any time."
                :"Choose which video feeds to block during this session, including breaks.",17);
        intro.setGravity(Gravity.START);
        intro.setPadding(0,0,0,dp(10));
        body.addView(intro,params(FILL,WRAP));
        LinearLayout actions=box(false);
        TextView number=text(chosen.size()+" of "+VideoFeed.values().length+" selected",15);
        number.setGravity(Gravity.START);
        actions.addView(number,new LinearLayout.LayoutParams(0,WRAP,1));
        actions.addView(button(all?"Clear all":"Select all",()->{
            chosen.clear();
            if(!all) for(VideoFeed feed:VideoFeed.values()) chosen.add(feed.pkg);
            prefs.setVideoApps(chosen);
            videoPicker(minutes);
        }));
        body.addView(actions,params(FILL,WRAP));
        rule(body);
        for(VideoFeed feed:VideoFeed.values()) {
            boolean selected=chosen.contains(feed.pkg);
            body.addView(row(feed.app,feed.feature,selected?CHECK:EMPTY,()->{
                if(selected) chosen.remove(feed.pkg); else chosen.add(feed.pkg);
                prefs.setVideoApps(chosen);
                videoPicker(minutes);
            }),params(FILL,WRAP));
        }
        rule(body);
        boolean needsAccess=!chosen.isEmpty() && !ShortVideoService.ready();
        String label=chosen.isEmpty()?"Optional access":needsAccess?"Accessibility needed":"Accessibility connected";
        body.addView(row(label,"Still uses Android Accessibility to read interface labels and controls in selected apps and press Back on recognized video feeds. Nothing from the screen is saved or shared. Detection varies by app version and language.",null,null));
        if(needsAccess) {
            body.addView(whiteButton("Open Accessibility settings",this::openAccess),params(FILL,WRAP));
            body.addView(button("Continue without blocking",()->{
                prefs.setVideoApps(Collections.emptySet());
                confirmSession(minutes);
            }));
        } else body.addView(whiteButton("Done",()->confirmSession(minutes)),params(FILL,WRAP));
    }

    private LinearLayout appBlockingRow(int minutes) {
        String state=AppBlockService.ready()
                ?"On · Applies to Recents and sidebars"
                :"Off · Other apps can open outside Still";
        return row("Block other apps",state,NEXT,()->blockSetup(minutes));
    }

    private void blockSetup(int minutes) {
        reviewMinutes=minutes;
        reset(Screen.BLOCKING);
        boolean ready=AppBlockService.ready();
        LinearLayout layout=header("App blocking",null), body=box(true);
        scroll(layout,body);
        body.addView(row(ready?"App blocking is on":"App blocking is off",
                ready?"Still checks which app is active during sessions. Parachute breaks pause this check."
                :"Hiding apps in Still leaves them accessible from Recents, notifications and sidebars.",null,null));
        rule(body);
        body.addView(row("How it works","Still presses Home when an unselected app takes focus. Your apps, tools, calls and Android Settings stay available. A blocked app may flash briefly. Some floating windows may stay visible.",null,null));
        body.addView(row("Accessibility access","Android grants screen access and navigation control. This service checks only the active app’s identifier. It saves no activity history. Short-video filtering is separate.",null,null));
        rule(body);
        body.addView(row("Still • App blocking",ready?"To turn this off, disable the service in Android Accessibility."
                :"In Android Accessibility, open Installed apps or Downloaded apps and enable Still • App blocking. Return here to check the status.",null,null));
        if(ready) {
            body.addView(whiteButton(minutes>=0?"Back to session":"Done",this::onBackPressed),params(FILL,WRAP));
            body.addView(button("Open Accessibility settings",this::openBlockAccess));
        } else {
            body.addView(whiteButton("Open Accessibility settings",this::openBlockAccess),params(FILL,WRAP));
            if(minutes>=0) body.addView(button("Use launcher only",()->{
                prefs.file.edit().putBoolean("launcherOnly",true).apply();
                confirmSession(minutes);
            }));
            else body.addView(button("Back",this::onBackPressed));
            handler.postDelayed(()->{
                if(screen==Screen.BLOCKING && layout.getParent()==root && AppBlockService.ready()) blockSetup(minutes);
            },900);
        }
    }

    private void openBlockAccess() {
        if(!launch(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
            note("Open Android Settings → Accessibility → Still • App blocking.");
    }

    private void confirmSession(int minutes) {
        if(prefs.timed()) {focus(); return;}
        rememberDuration();
        reviewMinutes=minutes;
        reset(Screen.CONFIRM);
        boolean untimed=minutes==0;
        LinearLayout layout=header(untimed?"Untimed setup":"Review session",null), body=box(true);
        scroll(layout,body);
        String preset=prefs.previewName();
        if(preset!=null) {
            body.addView(row(preset,"Edits apply to this session. Choose Save setup to keep them.",null,null));
        }
        if(untimed) {
            TextView intro=text("Choose up to 10 apps to show alongside your tools. Other apps stay off Still’s home screen.",17);
            intro.setGravity(Gravity.START);
            intro.setPadding(0,dp(8),0,dp(20));
            body.addView(intro,params(FILL,WRAP));
        } else {
            TextView duration=text(duration(minutes),32);
            duration.setPadding(0,dp(10),0,dp(6));
            body.addView(duration,params(FILL,WRAP));
            finishTime=text("",17);
            finishTime.setPadding(0,0,0,dp(20));
            body.addView(finishTime,params(FILL,WRAP));
            tick();
        }
        rule(body);
        List<String> labels=new ArrayList<>();
        for(String pkg:prefs.apps) {
            String label=toolbox.label(pkg);
            labels.add(label==null?pkg+" (unavailable)":label);
        }
        body.addView(row("My apps",labels.isEmpty()?(prefs.startedUntimed()?"None selected":"Choose apps"):String.join(", ",labels),NEXT,this::apps));
        body.addView(row("Tools",String.join(", ",prefs.tools),NEXT,this::tools));
        body.addView(appBlockingRow(minutes));
        body.addView(row("Block short videos",videoSummary(),NEXT,()->videoPicker(minutes)));
        body.addView(grayscaleRow(minutes));
        rule(body);
        if(untimed) {
            String detail=prefs.videoApps().isEmpty()
                    ?"Tap the exit arrow at the bottom left to end the session and browse all apps again."
                    :"The exit arrow ends the session and stops video blocking. You can also stop blocking in Settings.";
            body.addView(row("Until you leave",detail,null,null));
        } else body.addView(row("Once you start","Your choices stay fixed until time is up. You get three 5-minute breaks. When the timer ends, Still returns to its regular home screen.",null,null));
        boolean setup=!prefs.videoApps().isEmpty() && !ShortVideoService.ready();
        body.addView(whiteButton(setup?"Set up video blocking":untimed?"Start without a timer":"Start session",()->startSession(minutes)),params(FILL,WRAP));
        if(!prefs.inSession()) body.addView(button("Save setup",()->saveSetup(preset==null?"":preset)));
        body.addView(button("Cancel",this::cancelReview));
        if(preset!=null) body.addView(button("Delete setup",()->deleteSetup(preset)));
    }

    void startSession(int minutes) {
        if(prefs.timed()) {focus();return;}
        if(!prefs.videoApps().isEmpty() && !ShortVideoService.ready()) {
            videoPicker(minutes);
            return;
        }
        if(!AppBlockService.ready() && !prefs.file.getBoolean("launcherOnly",false)) {
            blockSetup(minutes);
            return;
        }
        if((minutes>0 || AppBlockService.ready()) && !isHome()) {
            note("Select Still as your Home app first, then tap Start session again.");
            requestHome();
            return;
        }
        if(!prefs.start(minutes)) return;
        page=0;
        home();
        handler.removeCallbacks(pulse);
        if(resumed) pulse.run();
    }

    private void confirmBreak() {
        if(prefs.available()==0 || !prefs.timed() || prefs.onBreak()) {focus();return;}
        reset(Screen.PARACHUTE_CONFIRM);
        LinearLayout layout=header("Parachute",null), body=box(true);
        scroll(layout,body);
        body.addView(new Glyph(this,PARACHUTE),params(FILL,dp(70)));
        body.addView(text("Use one parachute?",25),params(FILL,dp(84)));
        TextView info=text("Open all apps for 5 minutes or until the session ends. Ending a break early won’t return the parachute.",18);
        info.setPadding(dp(8),0,dp(8),dp(34));
        body.addView(info,params(FILL,WRAP));
        body.addView(whiteButton("Start break",()->{
            if(screen==Screen.PARACHUTE_CONFIRM && prefs.useParachute()) appList(true);
            else focus();
        }),params(FILL,WRAP));
        body.addView(button("Cancel",this::focus));
    }

    private SharedPreferences notesFile() { return getSharedPreferences("notes",MODE_PRIVATE); }
    private EditText editor;
    private String noteId;
    void notes() {
        reset(Screen.NOTES);
        LinearLayout layout=header("Notes",icon(PLUS,25,"New note",()->editNote(null))), body=box(true);
        scroll(layout,body);
        List<String> ids=new ArrayList<>(notesFile().getAll().keySet());
        ids.sort(Collections.reverseOrder());
        if(ids.isEmpty()) body.addView(button("Write a note",()->editNote(null)));
        for(String id:ids) {
            String title=notesFile().getString(id,"").trim().split("\n",2)[0];
            if(title.length()>42) title=title.substring(0,42)+"…";
            body.addView(row(title,DateFormat.getMediumDateFormat(this).format(new Date(Long.parseLong(id))),
                    NEXT,()->editNote(id)),params(FILL,WRAP));
        }
    }
    private void editNote(String id) {
        reset(Screen.EDIT);
        noteId=id==null?Long.toString(System.currentTimeMillis()):id;
        LinearLayout layout=header("Note",icon(CHECK,28,"Save",()->{saveNote();notes();}));
        editor=field("Write a note",21);
        editor.setSingleLine(false);
        editor.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE
                |InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editor.setGravity(Gravity.START|Gravity.TOP);
        editor.setText(notesFile().getString(noteId,""));
        layout.addView(editor,weight());
        if(id!=null) layout.addView(button("Delete note",()->new AlertDialog.Builder(this)
            .setTitle("Delete this note?").setNegativeButton("Cancel",null)
            .setPositiveButton("Delete",(d,w)->{notesFile().edit().remove(id).apply();notes();}).show()));
    }
    private void saveNote() {
        if(editor==null) return;
        String s=editor.getText().toString();
        if(!s.trim().isEmpty()) notesFile().edit().putString(noteId,s).apply();
    }
    @Override public void onBackPressed() {
        switch(screen) {
            case HOME:
                if(page!=0) {page=0; home();}
                else if(!prefs.inSession() && !isHome()) { prefs.setPaused(true); finish(); }
                break;
            case CLOCK: if(locked()) setShowWhenLocked(false); else home(); break;
            case EDIT: saveNote();notes();break;
            case WELCOME: finishWelcome(false);break;
            case APPS: case TOOLS: if(reviewMinutes>=0) confirmSession(reviewMinutes); else settings();break;
            case COVER: settings();break;
            case GRAYSCALE: if(grayscaleReview>=0) confirmSession(grayscaleReview); else settings(); break;
            case BLOCKING:
                if(prefs.timed()) focus(); else if(reviewMinutes>=0) confirmSession(reviewMinutes); else settings();
                break;
            case VIDEOS: confirmSession(reviewMinutes);break;
            case SAVE_SETUP: confirmSession(reviewMinutes);break;
            case CONFIRM: cancelReview();break;
            case SETUPS: case PARACHUTE_CONFIRM: focus();break;
            case WALLPAPER: coverSettings();break;
            case EXIT: finish();break;
            default: home();
        }
    }
}
