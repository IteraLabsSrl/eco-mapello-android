package io.iteralabs.ecocalendario;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.widget.Toast;
import static android.content.pm.PackageManager.*;

final class Towns {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("towns", Context.MODE_PRIVATE); }
    static final String[] IDS = {"mapello","acireale","ron1","ron2","mascali"};
    static final String[] LABELS = {"Mapello","Acireale","Roncadelle · Zona 1","Roncadelle · Zona 2","Mascali"};
    static String selected(Context c) {
        return prefs(c).getString("city",prefs(c).getBoolean("aci",false) ? "acireale" : "mapello");
    }
    static String edits(String id) { return id.equals("acireale") ? "edits" : id+".edits"; }
    static String label(String id) { return LABELS[java.util.Arrays.asList(IDS).indexOf(id)]; }
    static void alerts(Activity a, String town) {
        a.startActivity(new Intent(a, town.equals("mapello") ? AlertsActivity.class : AcirealeActivity.class)
            .putExtra("reminderTown",town));
        if (a instanceof AlertsActivity || a instanceof AcirealeActivity && a.getIntent().hasExtra("reminderTown")) a.finish();
    }
    static void alertBar(Activity a, android.widget.LinearLayout root, String town) {
        var row = new android.widget.LinearLayout(a);
        var select = new android.widget.Button(a);
        select.setText("Promemoria · "+label(town)+" ⌄");
        select.setAllCaps(false);
        select.setOnClickListener(v -> new AlertDialog.Builder(a).setTitle("Avvisi per")
            .setItems(LABELS,(d,index)->{ if (!IDS[index].equals(town)) alerts(a,IDS[index]); })
            .setNegativeButton("Annulla",null).show());
        row.addView(select,new android.widget.LinearLayout.LayoutParams(0,-2,1));
        var done = new android.widget.Button(a);
        done.setText("Chiudi");
        done.setAllCaps(false);
        done.setOnClickListener(v->a.finish());
        row.addView(done);
        root.addView(row);
    }
    static java.util.List<String> favorites(Context context) {
        var result = new java.util.ArrayList<String>();
        for (String id : prefs(context).getString("favorites","").split(",")) {
            if (java.util.Arrays.asList(IDS).contains(id) && !result.contains(id)) result.add(id);
        }
        return result;
    }
    static void pin(Context c,String town,boolean first) {
        var ids = favorites(c);
        boolean removed = ids.remove(town);
        if (first) ids.add(0,town);
        else if (!removed) ids.add(town);
        prefs(c).edit().putString("favorites",String.join(",",ids)).apply();
        WasteWidget.refresh(c);
    }
    static void swipe(Activity a,boolean forward) {
        var ids = favorites(a);
        if (ids.size() < 2) ids = java.util.Arrays.asList("mapello","acireale",prefs(a).getString("zone","ron"),"mascali");
        int i = ids.indexOf(selected(a));
        String next = ids.get(i<0 ? 0 : (i+ids.size()+(forward?1:-1))%ids.size());
        if (next.equals("ron")) zones(a); else choose(a,next);
    }
    static void center(Activity a) {
        a.startActivity(new Intent(a,ReminderCenterActivity.class));
    }
    static void zones(Activity a) {
        new AlertDialog.Builder(a).setTitle("Roncadelle").setIcon(R.mipmap.ron_launcher)
            .setItems(new String[]{"Zona 1 · Carta il venerdì","Zona 2 · Carta il sabato","Controlla la tua via su Aprica"},(d,index)->{
                if(index<2) choose(a,IDS[index+2]);
                else {
                    try { a.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.apricaspa.it/it/roncadelle/servizi/raccolta-differenziata"))); }
                    catch (ActivityNotFoundException e) { Toast.makeText(a,"Browser non disponibile",Toast.LENGTH_LONG).show(); }
                }
            }).setNegativeButton("‹ Tutti i comuni",(dialog,index)->pick(a)).show();
    }
    static void pick(Activity a) { TownPicker.show(a,false); }

    static void remember(Activity a, String town) {
        if (!java.util.Arrays.asList(IDS).contains(town) || town.equals(selected(a))) return;
        var changes = prefs(a).edit().putString("city",town);
        if (town.startsWith("ron")) changes.putString("zone",town);
        changes.apply();
        WasteWidget.refresh(a);
        PhoneCorrectionSync.publish(a);
    }

    // Some launchers finish the foreground task when its current alias is disabled.
    static void applyIcon(Context a) {
        String town = selected(a);
        PackageManager pm = a.getPackageManager();
        String prefix = Towns.class.getPackage().getName();
        ComponentName enable = new ComponentName(a,prefix+(town.equals("mapello") ? ".MapelloIcon" :
            town.equals("acireale") ? ".AcirealeIcon" : town.equals("mascali") ? ".MascaliIcon" : ".RoncadelleIcon"));
        if (prefs(a).getString("appliedIcon","").equals(enable.getClassName())) return;
        var aliases = new java.util.ArrayList<ComponentName>();
        aliases.add(enable);
        for (String name : new String[]{".MapelloIcon",".AcirealeIcon",".RoncadelleIcon",".MascaliIcon"}) {
            var alias = new ComponentName(a,prefix+name);
            if (!alias.equals(enable)) aliases.add(alias);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            var batch = new java.util.ArrayList<PackageManager.ComponentEnabledSetting>();
            for (var alias:aliases) batch.add(new PackageManager.ComponentEnabledSetting(alias,
                alias.equals(enable) ? COMPONENT_ENABLED_STATE_ENABLED : COMPONENT_ENABLED_STATE_DISABLED,DONT_KILL_APP));
            pm.setComponentEnabledSettings(batch);
        } else {
            for (var alias:aliases) pm.setComponentEnabledSetting(alias,
                alias.equals(enable) ? COMPONENT_ENABLED_STATE_ENABLED : COMPONENT_ENABLED_STATE_DISABLED,DONT_KILL_APP);
        }
        prefs(a).edit().putString("appliedIcon",enable.getClassName()).apply();
    }

    static void choose(Activity a, String town) {
        prefs(a).edit().putBoolean("townOfferSeen",true).apply();
        remember(a,town);
        if (town.equals("mapello") && CalendarData.get(a).imported()) {
            if (new CalendarProfiles(a).select(null)) {
                CalendarData.profilesChanged();
                Reminder.profileChanged(a);
                WasteWidget.refresh(a);
            }
        }
        a.startActivity(new Intent(a, !town.equals("mapello") ? AcirealeActivity.class : MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }
}
