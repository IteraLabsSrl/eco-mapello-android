package io.iteralabs.ecocalendario;

import android.app.*;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.Context;
import android.os.Bundle;

public final class WidgetConfigActivity extends Activity {
    static String[] options(Context context) {
        boolean favorites = Towns.favorites(context).size() >= 2;
        return new String[]{"Segui il comune aperto nell’app","Mapello","Acireale",
            favorites ? "↔ Alterna i preferiti" : "↔ Alterna tutti i comuni",Towns.LABELS[2],Towns.LABELS[3],Towns.LABELS[4]};
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setResult(RESULT_CANCELED);
        int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,0);
        var info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id);
        if (info == null || !getPackageName().equals(info.provider.getPackageName())) { finish(); return; }
        var prefs = Towns.prefs(this);
        new AlertDialog.Builder(this).setTitle("Comune del widget")
            .setSingleChoiceItems(options(this),WasteWidget.mode(this,id), (dialog,mode) -> {
                    var pins = Towns.favorites(this);
                    String first = mode == 3 && pins.size() >= 2 ? pins.get(0) : Towns.selected(this);
                    prefs.edit().putInt("mode"+id,mode).putString("rotation"+id,first).apply();
                    WasteWidget.refresh(this);
                    setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));
                    finish();
                }).setOnCancelListener(d->finish()).setNegativeButton("Annulla",(d,i)->finish()).show();
    }
}
