package com.a18.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.text.Editable;
import android.text.TextWatcher;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class EdgeService extends Service {
    private WindowManager manager;
    private View left, right, panel;
    private boolean split = false;
    private int dp(float n) {return (int)(n * getResources().getDisplayMetrics().density + 0.5f);}
    private GradientDrawable bg(int color) {GradientDrawable d = new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(16));return d;}
    private TextView text(String s, int size) {TextView v = new TextView(this);v.setText(s);v.setTextColor(-1);v.setTextSize(size);v.setGravity(Gravity.CENTER);return v;}
    private WindowManager.LayoutParams params(int width, int height, int gravity) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(width,height,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        p.gravity = gravity;
        return p;
    }
    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("edge", "A18 Edge Sidebar", NotificationManager.IMPORTANCE_LOW));
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification note = new Notification.Builder(this,"edge")
            .setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("A18 Edge Sidebar running")
            .setContentText("Tap to return to A18 and stop sidebar").setContentIntent(pi).setOngoing(true).build();
        startForeground(100, note);
        if (!Settings.canDrawOverlays(this)) {stopSelf(); return;}
        manager = (WindowManager)getSystemService(WINDOW_SERVICE);
        left = handle(Gravity.LEFT, "❯");
        right = handle(Gravity.RIGHT, "❮");
    }
    private View handle(int side, String arrow) {
        TextView v = text(arrow, 22);v.setBackground(bg(0xef7c3aed));
        manager.addView(v,params(dp(26),dp(95),side|Gravity.CENTER_VERTICAL));
        v.setOnTouchListener((view,event)->{
            if (event.getAction()==MotionEvent.ACTION_UP){showSidebar(side);return true;}
            return true;
        });return v;
    }
    private void removePanel() {if (manager!=null && panel!=null) {manager.removeView(panel);panel=null;}}
    private void showSidebar(int side) {
        removePanel();
        LinearLayout body = new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(13),dp(25),dp(13),dp(15));body.setBackground(bg(0xf5211b4a));
        TextView title = text("A18 Apps   ✕",18);body.addView(title,new LinearLayout.LayoutParams(-1,dp(51)));title.setOnClickListener(v->removePanel());
        TextView mode = text("Normal launch  |  Tap for split",13);mode.setBackground(bg(0xff6d28d9));body.addView(mode,new LinearLayout.LayoutParams(-1,dp(45)));
        mode.setOnClickListener(v->{split=!split;mode.setText(split?"Try adjacent split":"Normal launch  |  Tap for split");});
        EditText search = new EditText(this);search.setSingleLine(true);search.setHint("Search apps");search.setHintTextColor(0xffdddddd);search.setTextColor(-1);body.addView(search,new LinearLayout.LayoutParams(-1,dp(50)));
        ScrollView scroll = new ScrollView(this);body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout rows = new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);scroll.addView(rows);
        PackageManager pm = getPackageManager();Intent f = new Intent(Intent.ACTION_MAIN);f.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = new ArrayList<>(pm.queryIntentActivities(f,0));
        Collections.sort(apps,Comparator.comparing(a->a.loadLabel(pm).toString().toLowerCase(Locale.ROOT)));
        Runnable render = () -> {
            rows.removeAllViews();String keyword=search.getText().toString().toLowerCase(Locale.ROOT);
            for(ResolveInfo app:apps){if(app.activityInfo==null || getPackageName().equals(app.activityInfo.packageName))continue;
                String label = app.loadLabel(pm).toString();if(!label.toLowerCase(Locale.ROOT).contains(keyword))continue;
                LinearLayout row = new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(5),dp(5),dp(5),dp(5));
                ImageView icon = new ImageView(this);icon.setImageDrawable(app.loadIcon(pm));row.addView(icon,new LinearLayout.LayoutParams(dp(39),dp(39)));
                TextView name=text(label,14);name.setGravity(Gravity.CENTER_VERTICAL);name.setPadding(dp(12),0,0,0);name.setSingleLine(true);
                row.addView(name,new LinearLayout.LayoutParams(-1,dp(45)));rows.addView(row);
                row.setOnClickListener(v->{
                    try{Intent open=new Intent(Intent.ACTION_MAIN);open.addCategory(Intent.CATEGORY_LAUNCHER);open.setClassName(app.activityInfo.packageName,app.activityInfo.name);
                        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);if(split)open.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
                        startActivity(open);
                    }catch(Exception e){Toast.makeText(this,"App couldn't open",Toast.LENGTH_SHORT).show();}
                    removePanel();
                });
            }
        };
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){render.run();}public void afterTextChanged(Editable e){}});
        render.run();panel=body;
        int width=Math.min(dp(310),getResources().getDisplayMetrics().widthPixels*85/100);
        WindowManager.LayoutParams overlay = params(width,-1,side|Gravity.TOP);
        overlay.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        overlay.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        manager.addView(panel,overlay);
    }
    @Override public void onDestroy(){removePanel();if(manager!=null){if(left!=null)manager.removeView(left);if(right!=null)manager.removeView(right);}super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}
