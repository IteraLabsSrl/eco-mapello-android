package io.iteralabs.ecocalendario;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
import java.time.LocalDate;
import static io.iteralabs.ecocalendario.CalendarData.*;

public final class WasteWidget extends AppWidgetProvider {
    static PendingIntent open(Context ctx) {
        Intent intent = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, 0, intent, PendingIntent.FLAG_IMMUTABLE);
    }
    static void refresh(Context ctx) {
        AppWidgetManager manager = AppWidgetManager.getInstance(ctx);
        if (manager == null) return; // Devices without home-screen widgets may lack the service.
        new WasteWidget().onUpdate(ctx, manager, manager.getAppWidgetIds(new ComponentName(ctx, WasteWidget.class)));
    }
    @Override public void onUpdate(Context ctx, AppWidgetManager manager, int[] ids) {
        if (ids.length == 0) return;
        CalendarData data = CalendarData.get(ctx);
        LocalDate tonight = LocalDate.now(ROME);
        LocalDate tomorrow = tonight.plusDays(1);
        LocalDate next = data.after(tomorrow);
        RemoteViews view = new RemoteViews(ctx.getPackageName(), R.layout.widget);
        view.setTextViewText(R.id.heading, "ECO MAPELLO  ·  " + SHORT.format(tonight).toUpperCase(IT));
        String title = data.names(tomorrow);
        String detail = "Da esporre stasera per " + SHORT.format(tomorrow);
        if (!data.covers(tomorrow)) {
            detail = "Verifica le date sul sito di Silea";
        } else if (data.on(tomorrow).isEmpty()) {
            title = "Stasera niente";
            detail = next == null ? "Nessun altro ritiro pubblicato" : capital(SHORT.format(next.minusDays(1))) + " sera · " + data.names(next);
        }
        if (data.isCorrected(tomorrow)) detail += "\nCorrezione personale";
        view.setTextViewText(R.id.what, title);
        view.setTextViewText(R.id.when, detail);
        view.setOnClickPendingIntent(R.id.tile, open(ctx));
        manager.updateAppWidget(ids, view);
    }
}
