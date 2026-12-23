package com.a18.launcher;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private WebView web;
    private boolean loaded = false;
    private final HashMap<String, String[]> appIds = new HashMap<>();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(true);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setAllowFileAccessFromFileURLs(false);
        web.getSettings().setAllowUniversalAccessFromFileURLs(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) {
                return !"file".equals(request.getUrl().getScheme());
            }
            @Override public void onPageFinished(WebView view, String url) {
                loaded = true;
                sync();
            }
        });
        // Only packaged, local trusted HTML is loaded; external pages are never loaded in this WebView.
        web.addJavascriptInterface(new Bridge(), "AndroidLauncher");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    private void js(String code) {
        if (loaded && web != null) runOnUiThread(() -> web.evaluateJavascript(code, null));
    }

    private void sync() {
        if (!loaded) return;
        js("if(window.A18)window.A18.onResume()");
    }

    @Override protected void onResume() {
        super.onResume();
        sync();
    }

    private void sendPermissions() {
        RoleManager roles = getSystemService(RoleManager.class);
        boolean home = roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME) && roles.isRoleHeld(RoleManager.ROLE_HOME);
        boolean overlay = Settings.canDrawOverlays(this);
        JSONObject json = new JSONObject();
        try {json.put("home", home); json.put("overlay", overlay);} catch (Exception e) {return;}
        js("if(window.A18)window.A18.permissions(" + json.toString() + ")");
    }

    private String iconBase64(Drawable icon) {
        int size = 72;
        try {
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            icon.setBounds(0, 0, size, size);
            icon.draw(c);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.PNG, 100, bytes);
            bmp.recycle();
            return "data:image/png;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP);
        } catch (Exception ex) { return ""; }
    }

    private void sendApps() {
        PackageManager pm = getPackageManager();
        Intent finder = new Intent(Intent.ACTION_MAIN);
        finder.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = new ArrayList<>(pm.queryIntentActivities(finder, 0));
        Collections.sort(found, Comparator.comparing(x -> x.loadLabel(pm).toString().toLowerCase(Locale.ROOT)));
        JSONArray arr = new JSONArray();
        appIds.clear();
        int n = 0;
        for (ResolveInfo item : found) {
            if (item.activityInfo == null) continue;
            try {
                String id = "a" + n++;
                appIds.put(id, new String[]{item.activityInfo.packageName, item.activityInfo.name});
                JSONObject one = new JSONObject();
                one.put("id", id);
                one.put("label", item.loadLabel(pm).toString());
                one.put("icon", iconBase64(item.loadIcon(pm)));
                arr.put(one);
            } catch (Exception ignored) {}
        }
        // Deliver chunks, avoiding one giant WebView evaluateJavascript call on phones with many apps.
        js("window.A18 && window.A18.appsStart()");
        for (int start = 0; start < arr.length(); start += 8) {
            JSONArray batch = new JSONArray();
            for (int k = start; k < Math.min(start + 8, arr.length()); k++) {
                try { batch.put(arr.getJSONObject(k)); } catch (Exception ignored) {}
            }
            js("window.A18 && window.A18.appsBatch(" + batch.toString() + ")");
        }
        js("window.A18 && window.A18.appsEnd()");
    }

    private void selectHome() {
        RoleManager role = getSystemService(RoleManager.class);
        if (role != null && role.isRoleAvailable(RoleManager.ROLE_HOME) && !role.isRoleHeld(RoleManager.ROLE_HOME)) {
            startActivityForResult(role.createRequestRoleIntent(RoleManager.ROLE_HOME), 42);
        } else if (role == null || !role.isRoleAvailable(RoleManager.ROLE_HOME)) {
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } else sendPermissions();
    }

    private void chooseOverlay() {
        if (Settings.canDrawOverlays(this)) { sendPermissions(); return; }
        Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
        try { startActivity(i); } catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }

    private void launchApp(String id, boolean adjacent) {
        String[] component = appIds.get(id);
        if (component == null) return;
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        i.setClassName(component[0], component[1]);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (adjacent) i.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
        try { startActivity(i); }
        catch (Exception ex) {android.widget.Toast.makeText(this, "Can't launch app", android.widget.Toast.LENGTH_SHORT).show();}
    }

    private final class Bridge {
        @JavascriptInterface public void getApps() { runOnUiThread(() -> sendApps()); }
        @JavascriptInterface public void checkPermissions() {runOnUiThread(() -> sendPermissions());}
        @JavascriptInterface public void chooseHome() {runOnUiThread(() -> selectHome());}
        @JavascriptInterface public void requestOverlay() {runOnUiThread(() -> chooseOverlay());}
        @JavascriptInterface public void launch(String id, boolean adjacent) {runOnUiThread(() -> launchApp(id, adjacent));}
        @JavascriptInterface public void startSidebar() {runOnUiThread(() -> {
            if (!Settings.canDrawOverlays(MainActivity.this)) {chooseOverlay(); return;}
            try {startForegroundService(new Intent(MainActivity.this, EdgeService.class));}
            catch (Exception ex) {android.widget.Toast.makeText(MainActivity.this,"Unable to start sidebar",android.widget.Toast.LENGTH_SHORT).show();}
        });}
        @JavascriptInterface public void stopSidebar() {runOnUiThread(() -> stopService(new Intent(MainActivity.this, EdgeService.class)));}
    }
    @Override protected void onDestroy() {if(web != null){web.removeJavascriptInterface("AndroidLauncher");web.destroy();}super.onDestroy();}
}
