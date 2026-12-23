package io.iteralabs.ecoacireale;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowInsets;
import android.webkit.*;
import android.widget.Toast;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    protected String town() { return "acireale"; }
    protected void alerts() {}
    protected boolean favorite() { return false; }
    protected void toggleFavorite() {}
    protected void swipe(boolean forward) {}
    @Override protected void onResume() {
        super.onResume();
        if (page != null && unified()) page.evaluateJavascript("window.refreshFavorite?.()",null);
    }
    protected void addAlertBar(android.widget.LinearLayout container) {}
    private String home;
    private WebView page;
    private String pending;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String city = town();
        home = "file:///android_asset/" + (city.equals("acireale") ? "Eco-Acireale-offline.html" :
            city.equals("mascali") ? "Eco-Mascali-offline.html" : "Eco-Roncadelle-" + city.substring(3) + ".html");
        boolean editor = unified() && getIntent().hasExtra("reminderTown");
        page = new WebView(this);
        var container = new android.widget.LinearLayout(this);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        if (editor) addAlertBar(container);
        // Render the static document without GPU tile reuse on older Android WebViews.
        page.setLayerType(android.view.View.LAYER_TYPE_SOFTWARE,null);
        container.addView(page,new android.widget.LinearLayout.LayoutParams(-1,0,1));
        setContentView(container);
        container.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                var pad = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(pad.left, pad.top, pad.right, pad.bottom);
            }
            return insets;
        });
        if (android.os.Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) {
            int light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                      | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(light,light);
        }
        container.requestApplyInsets();
        WebSettings settings = page.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        settings.setDomStorageEnabled(true);
        settings.setJavaScriptEnabled(true);
        page.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (home.equals(uri.toString()) || uri.toString().startsWith(home + "#")) return false;
                if (request.isForMainFrame() && ("https".equals(uri.getScheme()) || "mailto".equals(uri.getScheme()))) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); }
                    catch (android.content.ActivityNotFoundException e) { message("Nessuna app per aprire il collegamento"); }
                }
                return true;
            }
        });
        page.addJavascriptInterface(new CalendarExport(), "EcoCalendar");
        if (state != null) pending = state.getString("pending");
        String day = getIntent().getStringExtra("pickupDay");
        String hash = day != null && day.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") ? "#/ritiro/"+day : "";
        if (state == null || page.restoreState(state) == null) page.loadUrl(home+(editor ? "#/promemoria" : hash));
    }

    private void message(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        page.saveState(state);
        state.putString("pending",pending);
    }
    private String requested;
    private void updateQueue(String list) {
        boolean ok = Reminders.replace(this,town(),list);
        page.evaluateJavascript("window.ecoReminderResult?.("+ok+")",null);
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==2 && requested!=null){updateQueue(requested);requested=null;}
    }
    protected boolean unified() { return false; }
    protected void pickTown() {}
    protected void updateEdits(String json) {}
    public final class CalendarExport {
        @JavascriptInterface public boolean pinned() { return favorite(); }
        @JavascriptInterface public void pin() { toggleFavorite(); }
        @JavascriptInterface public void cycle(boolean forward) { runOnUiThread(() -> swipe(forward)); }
        @JavascriptInterface public boolean canChoose() { return unified(); }
        @JavascriptInterface public void alerts() { runOnUiThread(() -> MainActivity.this.alerts()); }
        @JavascriptInterface public void choose() { runOnUiThread(() -> pickTown()); }
        @JavascriptInterface public void cityEdits(String json) {
            if (json != null && json.length() < 150000) runOnUiThread(() -> updateEdits(json));
        }
        @JavascriptInterface public void reminders(String list,boolean manual) {
            if(list==null || list.length()>300000) return;
            runOnUiThread(() -> {
                String permission = "android.permission.POST_NOTIFICATIONS";
                if(manual && !list.equals("[]") && android.os.Build.VERSION.SDK_INT>=33
                    && checkSelfPermission(permission)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
                    requested=list;
                    requestPermissions(new String[]{permission},2);
                } else updateQueue(list);
            });
        }

        @JavascriptInterface public void share(String ics) {
            if (ics == null || ics.length() > 300000 || !ics.startsWith("BEGIN:VCALENDAR")) return;
            runOnUiThread(() -> {
                if (pending != null) return;
                pending = ics;
                Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/calendar")
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"Eco-"+town()+".ics");
                try { startActivityForResult(save,1); }
                catch (android.content.ActivityNotFoundException e) { pending = null; message("Salvataggio non disponibile"); }
            });
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request != 1) return;
        String text = pending;
        pending = null;
        if (result != RESULT_OK || data == null || data.getData() == null || text == null) return;
        try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
            if (out == null) throw new IOException();
            out.write(text.getBytes(StandardCharsets.UTF_8));
            message("File salvato. Importalo nel tuo calendario.");
        } catch (IOException | SecurityException e) { message("Impossibile salvare il calendario"); }
    }
}
