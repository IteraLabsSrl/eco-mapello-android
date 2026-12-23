package io.iteralabs.ecocalendario;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.*;
import android.text.style.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.HashMap;
import java.util.Map;

/** One transient search. Never store a fix, infer a zone or change the Home without a tap. */
final class TownPicker implements LocationListener {
    static final int LOCATION = 518;
    private static final int GREEN=0xFF075E54, INK=0xFF152F2C, MUTED=0xFF48645D;
    private final Activity host;
    private final AlertDialog dialog;
    private final Button locate;
    private final TextView message, count;
    private final EditText search;
    private final LinearLayout rows;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String,Double> distances = new HashMap<>();
    private LocationManager pending;

    static void show(Activity host, boolean near) {
        if (active(host) != null || host.isDestroyed() || host.isFinishing()) return;
        TownPicker picker = new TownPicker(host);
        host.getWindow().getDecorView().setTag(R.id.town_picker,picker);
        picker.dialog.show();
        if (near) picker.request();
    }
    private static TownPicker active(Activity host) {
        return (TownPicker)host.getWindow().getDecorView().getTag(R.id.town_picker);
    }
    static void permissionResult(Activity host) {
        TownPicker picker = active(host);
        if (picker != null && picker.dialog.isShowing()) picker.locateOnce();
    }
    static void close(Activity host) {
        TownPicker picker = active(host);
        if (picker != null) picker.dialog.dismiss();
    }

    private TownPicker(Activity a) {
        host = a;
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20),dp(10),dp(20),0);
        body.setFocusableInTouchMode(true);
        var scroll = new ScrollView(a);
        scroll.addView(body);
        dialog = new AlertDialog.Builder(a).setTitle("Scegli il comune").setView(scroll)
            .setNegativeButton("Chiudi",null).create();
        dialog.setOnDismissListener(d -> {
            stop();
            distances.clear();
            host.getWindow().getDecorView().setTag(R.id.town_picker,null);
        });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        locate = button("Usa la mia posizione",true);
        locate.setOnClickListener(v -> request());
        body.addView(locate);
        message = note("Ordina per distanza. La posizione resta sul dispositivo e non viene salvata.");
        body.addView(message);
        search = new EditText(a);
        search.setHint("Cerca comune o provincia");
        search.setTextSize(16);
        search.setMinHeight(dp(48));
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(48)});
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        search.setSaveEnabled(false);
        body.addView(search);
        count = note("");
        body.addView(count);
        rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        body.addView(rows);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int before,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(Editable s) { render(); }
        });
        search.setOnEditorActionListener((v,action,event)->{
            if (action!=EditorInfo.IME_ACTION_SEARCH || rows.getChildCount()!=1) return false;
            return rows.getChildAt(0).performClick();
        });
        render();
    }

    private int dp(int size) { return Math.round(size*host.getResources().getDisplayMetrics().density); }
    private TextView note(String label) {
        var view = new TextView(host);
        view.setText(label);
        view.setTextColor(MUTED);
        view.setTextSize(14);
        view.setPadding(0,dp(7),0,dp(8));
        view.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        return view;
    }
    private Button button(CharSequence label, boolean primary) {
        Button view = new Button(host);
        view.setText(label);
        view.setAllCaps(false);
        view.setTextSize(16);
        view.setMinHeight(dp(48));
        view.setTextColor(primary ? Color.WHITE : INK);
        view.setPadding(dp(12),dp(9),dp(12),dp(9));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(primary ? GREEN : 0xFFEAF3EF);
        shape.setCornerRadius(dp(14));
        view.setBackground(MainActivity.withFocusRing(host,shape));
        return view;
    }
    private static void highlight(SpannableStringBuilder text,String label,int mask) {
        int base=text.length();
        text.append(label);
        for (int i=0;i<label.length();i++) if ((mask & (1<<i)) != 0) {
            text.setSpan(new BackgroundColorSpan(0xFFFFDE81),base+i,base+i+1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }
    private void render() {
        var result=TownSearch.search(search.getText().toString(),distances);
        count.setText(result.isEmpty() ? "Nessun risultato. Prova il nome o la provincia."
            : result.size()==1 ? "1 comune" : result.size()+" comuni");
        rows.removeAllViews();
        var pins=Towns.favorites(host);
        String selected=Towns.selected(host);
        for (var hit:result) {
            var town=hit.town();
            String id=town.id();
            boolean zone=id.equals("ron");
            boolean favorite=zone ? pins.contains("ron1") || pins.contains("ron2") : pins.contains(id);
            boolean current=zone ? selected.startsWith("ron") : selected.equals(id);
            var label=new SpannableStringBuilder();
            highlight(label,town.name(),hit.nameMask());
            label.setSpan(new StyleSpan(Typeface.BOLD),0,label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (favorite) label.append(" ★");
            if (current) label.append(" · In uso");
            label.append("\n");
            int sub=label.length();
            highlight(label,town.province(),hit.provinceMask());
            if (distances.containsKey(id)) {
                long km=Math.round(distances.get(id));
                label.append(km==0?" · < 1 km":" · "+km+" km");
            }
            if (zone) label.append(" · Scegli zona");
            label.setSpan(new RelativeSizeSpan(.875f),sub,label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            label.setSpan(new ForegroundColorSpan(MUTED),sub,label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            var row=button(label,false);
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            row.setContentDescription(label.toString().replace("★",", preferito").replace("< 1 km","meno di un chilometro"));
            int icon=switch(id) {
                case "mascali" -> R.drawable.town_mascali;
                case "acireale" -> R.drawable.town_acireale;
                case "ron" -> R.drawable.town_roncadelle;
                case "mapello" -> R.drawable.town_mapello;
                default -> 0;
            };
            if (icon != 0) {
                var art=host.getDrawable(icon);
                art.setBounds(0,0,dp(40),dp(40));
                row.setCompoundDrawablesRelative(art,null,null,null);
                row.setCompoundDrawablePadding(dp(12));
            }
            row.setOnClickListener(v -> {
                dialog.dismiss();
                if (zone) Towns.zones(host); else Towns.choose(host,id);
            });
            var params=new LinearLayout.LayoutParams(-1,-2);
            params.bottomMargin=dp(7);
            rows.addView(row,params);
        }
    }

    private void request() {
        distances.clear();
        render();
        if (host.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) locateOnce();
        else host.requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION},LOCATION);
    }
    private void locateOnce() {
        if (host.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            message.setText("Posizione non autorizzata. Scegli il comune dall’elenco.");
            return;
        }
        try {
            LocationManager manager=host.getSystemService(LocationManager.class);
            if (manager==null || !manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) { unavailable(); return; }
            pending=manager;
            locate.setEnabled(false);
            message.setText("Cerco i comuni vicini… Puoi già scegliere dall’elenco.");
            manager.requestSingleUpdate(LocationManager.NETWORK_PROVIDER,this,Looper.getMainLooper());
            main.postDelayed(this::unavailable,10000);
        } catch (IllegalArgumentException | SecurityException e) { unavailable(); }
    }
    private void stop() {
        main.removeCallbacksAndMessages(null);
        if (pending!=null) {
            try { pending.removeUpdates(this); } catch (SecurityException ignored) {}
            pending=null;
        }
        locate.setEnabled(true);
    }
    private void unavailable() {
        stop();
        message.setText("Posizione non disponibile. Scegli il comune dall’elenco.");
    }
    @Override public void onLocationChanged(Location location) {
        if (pending==null || !dialog.isShowing()) return;
        stop();
        long age=SystemClock.elapsedRealtimeNanos()-location.getElapsedRealtimeNanos();
        if (!location.hasAccuracy() || age<0 || age>120_000_000_000L) { unavailable(); return; }
        orderByDistance(location);
    }
    void orderByDistance(Location location) {
        float[] meters=new float[1];
        for (var town:TownSearch.TOWNS) {
            Location.distanceBetween(location.getLatitude(),location.getLongitude(),town.latitude(),town.longitude(),meters);
            distances.put(town.id(),meters[0]/1000.0);
        }
        search.setText("");
        message.setText("Dal più vicino al più lontano. Distanze indicative dal centro. Scegli il comune.");
        render();
    }
    @Override public void onProviderDisabled(String provider) { unavailable(); }
    @Override public void onProviderEnabled(String provider) {}
    @Override public void onStatusChanged(String provider,int status,Bundle extras) {}
}
