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
        Intent intent = new Intent(ctx, MainActivity.class).putExtra("town","mapello").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, 0, intent, PendingIntent.FLAG_IMMUTABLE);
    }

    @Override public void onDeleted(Context ctx, int[] ids) {
        var changes = Towns.prefs(ctx).edit();
        for (int id : ids) changes.remove("mode"+id).remove("toggle"+id).remove("rotation"+id);
        changes.apply();
    }

    @Override public void onReceive(Context ctx, Intent intent) {
        if ("eco.transition".equals(intent.getAction())) { refresh(ctx); return; }
        if ("eco.swap".equals(intent.getAction())) {
            int id = intent.getIntExtra("widget",0);
            var prefs = Towns.prefs(ctx);
            if (mode(ctx,id) != 3) return;
            var choices = rotation(ctx);
            int i = choices.indexOf(rotating(ctx,id));
            String next = choices.get((i+1)%choices.size());
            prefs.edit().putString("rotation"+id,next).apply();
            onUpdate(ctx, AppWidgetManager.getInstance(ctx),new int[]{id});
        } else super.onReceive(ctx,intent);
    }

    private static void scheduleTransition(Context ctx, java.time.ZonedDateTime now) {
        var next = AciSchedule.nextTransition(now);
        Intent update = new Intent(ctx,WasteWidget.class).setAction("eco.transition");
        var alarm = PendingIntent.getBroadcast(ctx,0,update,PendingIntent.FLAG_IMMUTABLE);
        ctx.getSystemService(android.app.AlarmManager.class).set(android.app.AlarmManager.RTC_WAKEUP,
            next.atZone(ROME).toInstant().toEpochMilli(),alarm);
    }

    static void refresh(Context ctx) {
        AppWidgetManager manager = AppWidgetManager.getInstance(ctx);
        if (manager == null) return;
        for (WasteWidget provider : new WasteWidget[]{new WasteWidget(), new CompactWidget(), new WeekWidget()}) {
            ComponentName name = new ComponentName(ctx, provider.getClass());
            provider.onUpdate(ctx, manager, manager.getAppWidgetIds(name));
        }
    }

    static java.util.List<String> rotation(Context ctx) {
        var pins = Towns.favorites(ctx);
        if (pins.size() >= 2) return pins;
        boolean second = "ron2".equals(Towns.prefs(ctx).getString("zone","ron1"));
        return java.util.Arrays.asList("mapello","acireale",second?"ron2":"ron1",second?"ron1":"ron2","mascali");
    }

    // Some launchers skip the configuration activity when pinning from the app.
    // Preserve explicit choices, including "Segui l’app", across favourite edits.
    static int mode(Context ctx,int id) {
        var prefs = Towns.prefs(ctx);
        return prefs.contains("mode"+id) ? prefs.getInt("mode"+id,0)
            : Towns.favorites(ctx).size() >= 2 ? 3 : 0;
    }

    static String rotating(Context ctx,int id) {
        var prefs = Towns.prefs(ctx);
        var choices = rotation(ctx);
        String first = Towns.favorites(ctx).size() >= 2 ? choices.get(0) : Towns.selected(ctx);
        var current = prefs.getString("rotation"+id,prefs.contains("toggle"+id)
            ? (prefs.getBoolean("toggle"+id,false) ? "acireale" : "mapello") : first);
        return choices.contains(current) ? current : choices.get(0);
    }

    private static String nextLabel(Context ctx,int id) {
        var choices = rotation(ctx);
        int next = (choices.indexOf(rotating(ctx,id))+1)%choices.size();
        return Towns.label(choices.get(next));
    }

    @Override public void onUpdate(Context ctx, AppWidgetManager manager, int[] ids) {
        if (ids.length == 0) return;
        var now = java.time.ZonedDateTime.now(ROME);
        LocalDate tonight = now.toLocalDate();
        scheduleTransition(ctx,now);
        for (int id : ids) {
            int mode = mode(ctx,id);
            String town = switch (mode) {
                case 1 -> "mapello";
                case 2 -> "acireale";
                case 3 -> rotating(ctx,id);
                case 4 -> "ron1";
                case 5 -> "ron2";
                case 6 -> "mascali";
                default -> Towns.selected(ctx);
            };
            boolean aci = !town.equals("mapello");
            CalendarData data = mode == 0 ? CalendarData.get(ctx) : CalendarData.bundled(ctx);
            WidgetContent content = new WidgetContent(data, tonight,
                !aci && Reminder.isDone(ctx, tonight.plusDays(1), data),aci ? AciSchedule.load(ctx,town) : null,id,mode==3,now.toLocalTime());
            if (Build.VERSION.SDK_INT >= 31) {
                manager.updateAppWidget(id,responsive(ctx,content));
            } else {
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
        // Also offer regular layouts at strip width. On wide tablets One UI can
        // otherwise choose 260x64 even for a 541x270 slot and hide the date.
        int[][] bounds = this instanceof WeekWidget
                ? new int[][]{{110,90},{260,64},{220,100},{220,150},{220,210},{220,260},
                    {260,100},{260,150},{260,210},{260,260}}
                : new int[][]{{110,90},{260,64},{220,100},{220,150},
                    {260,100},{260,150},{320,180}};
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
                String heading = card.heading().replace(" · Zona "," Z");
                view.setTextViewText(R.id.heading, heading + " · " + card.detail().replace("Stasera ","").replace("Domani ",""));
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
        String city = content.label();
        String shortCity = city.replace(" · Zona "," Z");
        if (width < 220) view.setTextViewText(R.id.heading,shortCity);
        if (content.rotate) {
            Intent swap = new Intent(ctx,getClass()).setAction("eco.swap").putExtra("widget",content.id);
            String caption = width < 220 || height < 90 ? shortCity : city;
            if (width >= 260 && height >= 100 && !(this instanceof WeekWidget))
                caption = content.card(false).heading();
            if (width >= 260 && height < 100 && !(this instanceof WeekWidget)) {
                // In the two-line strip the heading is also the only place for time.
                caption += " · " + content.card(true).detail().replace("Stasera ","").replace("Domani ","");
            }
            view.setTextViewText(R.id.heading,"↔ "+caption);
            // Make the entire coloured band a switch, including the space around the name.
            int band = height < 90 ? 28 : height < 100 ? 34 : height < 150 ? 40
                : height >= 180 && width >= 260 ? 60 : 48;
            view.setInt(R.id.heading,"setBackgroundResource",R.drawable.widget_switch);
            view.setInt(R.id.heading,"setGravity",android.view.Gravity.CENTER);
            if (Build.VERSION.SDK_INT >= 31) view.setViewLayoutHeight(R.id.heading,band,android.util.TypedValue.COMPLEX_UNIT_DIP);
            view.setOnClickPendingIntent(R.id.heading,PendingIntent.getBroadcast(ctx,content.id,swap,PendingIntent.FLAG_IMMUTABLE));
        }
        // Keep the date spoken in regular layouts. Clear a previous widget's swap action.
        if (!content.rotate) {
            view.setInt(R.id.heading,"setBackgroundResource",0);
            view.setInt(R.id.heading,"setGravity",android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
            if (Build.VERSION.SDK_INT >= 31) view.setViewLayoutHeight(R.id.heading,19,android.util.TypedValue.COMPLEX_UNIT_DIP);
            view.setContentDescription(R.id.heading,width < 220 ? city : null);
        } else {
            String description = width >= 260 && height >= 100 && !(this instanceof WeekWidget)
                ? content.card(false).heading() : city;
            view.setContentDescription(R.id.heading,description+", tocca per passare a "+nextLabel(ctx,content.id));
        }
        Intent open = new Intent(ctx,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("town",content.town());
        if (mode(ctx,content.id) != 0 && !content.acireale()) open.putExtra("town","bundled");
        PendingIntent showTown = PendingIntent.getActivity(ctx,content.id,open,
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        view.setOnClickPendingIntent(R.id.tile,showTown);
        if (!content.rotate) view.setOnClickPendingIntent(R.id.heading,showTown);
        return view;
    }
}
