package io.iteralabs.ecocalendario;

import android.annotation.TargetApi;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import static io.iteralabs.ecocalendario.CalendarData.ROME;

public class WasteWidget extends AppWidgetProvider {
    static PendingIntent open(Context ctx) {
        Intent intent = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, 0, intent, PendingIntent.FLAG_IMMUTABLE);
    }

    static void refresh(Context ctx) {
        AppWidgetManager manager = AppWidgetManager.getInstance(ctx);
        if (manager == null) return;
        for (WasteWidget provider : new WasteWidget[]{new WasteWidget(), new CompactWidget(), new WeekWidget()}) {
            ComponentName name = new ComponentName(ctx, provider.getClass());
            provider.onUpdate(ctx, manager, manager.getAppWidgetIds(name));
        }
    }

    @Override public void onUpdate(Context ctx, AppWidgetManager manager, int[] ids) {
        if (ids.length == 0) return;
        LocalDate tonight = LocalDate.now(ROME);
        WidgetContent content = new WidgetContent(CalendarData.get(ctx), tonight,
                Reminder.isDone(ctx, tonight.plusDays(1)));
        if (Build.VERSION.SDK_INT >= 31) {
            manager.updateAppWidget(ids, responsive(ctx, content));
        } else {
            for (int id : ids) {
                Bundle sizes = manager.getAppWidgetOptions(id);
                int width = sizes.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
                        this instanceof CompactWidget ? 110 : 250);
                int height = sizes.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 170);
                manager.updateAppWidget(id, render(ctx, content, width, height));
            }
        }
    }

    @Override public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager manager,
            int id, Bundle options) {
        if (Build.VERSION.SDK_INT < 31) onUpdate(ctx, manager, new int[]{id});
    }

    // Android 12+ chooses the closest fit for the actual host, including non-phone grids.
    @TargetApi(31)
    RemoteViews responsive(Context ctx, WidgetContent content) {
        LinkedHashMap<SizeF, RemoteViews> sizes = new LinkedHashMap<>();
        int[][] bounds = this instanceof WeekWidget
                ? new int[][]{{110, 90}, {260, 64}, {220, 100}, {220, 150}, {220, 210}, {220, 260}}
                : new int[][]{{110, 90}, {260, 64}, {220, 100}};
        for (int[] size : bounds) sizes.put(new SizeF(size[0], size[1]),
                render(ctx, content, size[0], size[1]));
        return new RemoteViews(sizes);
    }

    private static final int[] ROWS = {R.id.evening0, R.id.evening1, R.id.evening2, R.id.evening3,
            R.id.evening4, R.id.evening5, R.id.evening6};

    RemoteViews render(Context ctx, WidgetContent content, int width, int height) {
        boolean narrow = width < 220 || height < 100;
        RemoteViews view;
        if (width >= 260 && height < 100) {
            // A short horizontal slot gets two lines, with no scrolling or secondary actions.
            view = new RemoteViews(ctx.getPackageName(), R.layout.widget_strip);
            if (this instanceof WeekWidget) {
                WidgetContent.Week week = content.week(1);
                String more = week.footer().isEmpty() ? "" : " · " + week.footer();
                view.setTextViewText(R.id.heading, week.heading() + more);
                view.setTextViewText(R.id.what, week.rows().get(0));
            } else {
                WidgetContent.Card card = content.card(true);
                view.setTextViewText(R.id.heading, card.heading() + " · " + card.detail());
                view.setTextViewText(R.id.what, card.title());
            }
        } else if (this instanceof WeekWidget) {
            int capacity = narrow ? 1 : height >= 260 ? 7 : height >= 210 ? 5 : height >= 150 ? 3 : 2;
            WidgetContent.Week week = content.week(capacity);
            view = new RemoteViews(ctx.getPackageName(), R.layout.widget_week);
            view.setTextViewText(R.id.heading, week.heading());
            for (int i = 0; i < ROWS.length; i++) {
                boolean visible = i < week.rows().size();
                view.setViewVisibility(ROWS[i], visible ? View.VISIBLE : View.GONE);
                if (visible) view.setTextViewText(ROWS[i], week.rows().get(i));
            }
            view.setTextViewText(R.id.when, week.footer());
            view.setViewVisibility(R.id.when, week.footer().isEmpty() ? View.GONE : View.VISIBLE);
        } else {
            WidgetContent.Card card = content.card(narrow);
            view = new RemoteViews(ctx.getPackageName(), narrow ? R.layout.widget_compact : R.layout.widget);
            view.setTextViewText(R.id.heading, card.heading());
            view.setTextViewText(R.id.what, card.title());
            view.setTextViewText(R.id.when, card.detail());
        }
        view.setOnClickPendingIntent(R.id.tile, open(ctx));
        return view;
    }
}
