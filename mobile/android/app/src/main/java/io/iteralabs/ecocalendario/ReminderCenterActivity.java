package io.iteralabs.ecocalendario;

import android.app.*;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import io.iteralabs.ecoacireale.Reminders;

/** Read the same rules and queues as the schedulers. Editing never selects a town. */
public final class ReminderCenterActivity extends Activity {
    private static final int GREEN=0xff07695b, INK=0xff132f2c, WHITE=0xffffffff;
    private LinearLayout root;
    private int dp(int d) { return Math.round(d * getResources().getDisplayMetrics().density); }
    private GradientDrawable background(int color) {
        var shape=new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(16));
        return shape;
    }
    private TextView text(String title,int size,boolean bold) {
        TextView v=new TextView(this);
        v.setText(title);
        v.setTextSize(size);
        v.setTextColor(INK);
        v.setPadding(dp(8),dp(10),dp(8),dp(10));
        if (bold) v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return v;
    }
    private Button action(String title,Runnable run) {
        Button b=new Button(this);
        b.setAllCaps(false);
        b.setText(title);
        b.setTextSize(16);
        b.setTextColor(GREEN);
        b.setMinHeight(dp(52));
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        b.setOnClickListener(v -> run.run());
        b.setBackgroundResource(android.R.drawable.list_selector_background);
        b.setPadding(dp(12),dp(8),dp(12),dp(8));
        return b;
    }
    private LinearLayout block() {
        var card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(background(WHITE));
        card.setPadding(dp(8),dp(8),dp(8),dp(8));
        var params=new LinearLayout.LayoutParams(-1,-2);
        params.bottomMargin=dp(16);
        root.addView(card,params);
        return card;
    }
    @Override protected void attachBaseContext(Context base) { super.attachBaseContext(ReadableMode.apply(base)); }
    @Override protected void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        var scroll=new ScrollView(this);
        scroll.setBackgroundColor(0xfff4f8f5);
        var frame=new FrameLayout(this);
        frame.setFitsSystemWindows(true);
        frame.addView(scroll);
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16),dp(18),dp(16),dp(30));
        int width=Math.min(getResources().getDisplayMetrics().widthPixels,dp(650));
        scroll.addView(root,new FrameLayout.LayoutParams(width,-2,Gravity.CENTER_HORIZONTAL));
        setContentView(frame);
    }
    @Override protected void onResume() { super.onResume(); draw(); }

    static void notificationSettings(Activity activity,String channel) {
        var manager = activity.getSystemService(NotificationManager.class);
        if (channel != null && manager.areNotificationsEnabled() && manager.getNotificationChannel(channel) != null) {
            try {
                activity.startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,activity.getPackageName())
                    .putExtra(Settings.EXTRA_CHANNEL_ID,channel));
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) { /* Fall back to the app page. */ }
        }
        try {
            activity.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE,activity.getPackageName()));
        } catch (ActivityNotFoundException | SecurityException ignored) {
            Toast.makeText(activity,"Apri le impostazioni del dispositivo e consenti le notifiche di Eco Calendario.",Toast.LENGTH_LONG).show();
        }
    }

    private void showPermission(NotificationManager manager,boolean enabled) {
        var card=block();
        var blocked=new java.util.ArrayList<String>();
        for (String id:Towns.IDS) if (Reminder.blocked(manager,channel(id))) blocked.add(id);
        var status = text(!enabled ? "Notifiche disattivate" : blocked.isEmpty()
            ? "Notifiche consentite" : "Notifiche limitate",18,true);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        card.addView(status);
        if (!enabled) card.addView(text("Consenti le notifiche di Eco Calendario per ricevere gli avvisi. Gli orari salvati restano disponibili.",15,false));
        for (String id:blocked) {
            String label = Towns.label(id)+" · Categoria disattivata";
            if (enabled) card.addView(action(label+" · Impostazioni",()->notificationSettings(this,channel(id))));
            else card.addView(text(label,15,false));
        }
        card.addView(action("Impostazioni notifiche",()->notificationSettings(this,null)));
    }

    private String channel(String id) { return id.equals("mapello") ? Reminder.CHANNEL : Reminders.channel(id); }

    private void draw() {
        root.removeAllViews();
        var bar=new LinearLayout(this);
        bar.addView(text("Promemoria",24,true),new LinearLayout.LayoutParams(0,-2,1));
        bar.addView(action("Chiudi",this::finish));
        root.addView(bar);
        var manager=getSystemService(NotificationManager.class);
        boolean enabled=manager.areNotificationsEnabled();
        showPermission(manager,enabled);
        var reminders=block();
        var format=DateTimeFormatter.ofPattern("d MMM · HH:mm",Locale.ITALIAN).withZone(CalendarData.ROME);
        for (String id : Towns.IDS) {
            var lines=new java.util.ArrayList<String>();
            boolean allowed=enabled && !Reminder.blocked(manager,channel(id));
            if (id.equals("mapello")) {
                for (var rule: Reminder.rules(this)) lines.add(rule.time()+" · "+rule.label());
                if (!lines.isEmpty() && allowed) {
                    Instant next = Reminder.scheduledAt(this);
                    lines.add(next != null && next.isAfter(Instant.now()) ? "Prossimo avviso · "+format.format(next)
                        : "Nessun prossimo avviso programmato");
                }
            } else if (Reminders.hasPlan(this,id)) {
                long time=Reminders.next(this,id);
                if (time>0) {
                    lines.add((allowed ? "Prossimo avviso · " : "Orario salvato · ")+format.format(Instant.ofEpochMilli(time)));
                    if (allowed) lines.add("Avvisi fino al "+format.format(Instant.ofEpochMilli(Reminders.last(this,id))));
                } else lines.add("Nessun prossimo avviso programmato");
            }
            if (!lines.isEmpty()) {
                if (!allowed) lines.add("Avvisi sospesi");
                reminders.addView(action(Towns.label(id)+"\n"+String.join("\n",lines),()->Towns.alerts(this,id)));
            }
        }
        if (reminders.getChildCount()==0) reminders.addView(text("Scegli un comune per aggiungere il primo promemoria.",16,false));
        Button add=action("＋ Aggiungi promemoria",()->new AlertDialog.Builder(this).setTitle("Avvisi per")
            .setItems(Towns.LABELS,(d,index)->Towns.alerts(this,Towns.IDS[index]))
            .setNegativeButton("Annulla",null).show());
        add.setGravity(Gravity.CENTER);
        add.setBackground(background(GREEN));
        add.setTextColor(WHITE);
        reminders.addView(add);
        var card=block();
        card.addView(text("Comuni preferiti",20,true));
        card.addView(text("All’avvio si apre il primo preferito. Scorri sulla barra in alto per cambiare comune.",15,false));
        var pins=Towns.favorites(this);
        var ids=new java.util.ArrayList<>(pins);
        for (String id:Towns.IDS) if (!pins.contains(id)) ids.add(id);
        for (String id:ids) {
            var row=new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            boolean pinned=pins.contains(id);
            Button button=action((pinned?"★  ":"☆  ")+Towns.label(id),()->{ Towns.pin(this,id,false); draw(); });
            button.setContentDescription(Towns.label(id)+(pinned?", rimuovi dai preferiti":", aggiungi ai preferiti"));
            row.addView(button,new LinearLayout.LayoutParams(0,-2,1));
            if (pinned && id.equals(pins.get(0))) row.addView(text("Home",14,true));
            else if (pinned) row.addView(action("Metti primo",()->{ Towns.pin(this,id,true); draw(); }));
            card.addView(row);
        }
        showWidgets();
    }

    private void showWidgets() {
        var manager = android.appwidget.AppWidgetManager.getInstance(this);
        if (manager == null) return;
        LinearLayout panel = null;
        for (Class<?> provider : new Class<?>[]{WasteWidget.class, CompactWidget.class, WeekWidget.class}) {
            int[] widgets = manager.getAppWidgetIds(new ComponentName(this,provider));
            for (int i=0; i<widgets.length; i++) {
                if (panel == null) {
                    panel = block();
                    panel.addView(text("Widget sulla Home",20,true));
                    panel.addView(text("Scegli un widget e seleziona «Alterna». Tocca la fascia ↔ sul widget per cambiare comune. Con almeno due preferiti scorri solo tra quelli.",15,false));
                }
                int id = widgets[i];
                String name = provider == WeekWidget.class ? "Settimana" : provider == CompactWidget.class ? "Compatto" : "Stasera";
                if (widgets.length > 1) name += " " + (i+1);
                int mode = WasteWidget.mode(this,id);
                String choice = WidgetConfigActivity.options(this)[mode];
                if (mode == 3) choice += " · " + Towns.label(WasteWidget.rotating(this,id));
                panel.addView(action(name+"\n"+choice,()->startActivity(new Intent(this,WidgetConfigActivity.class)
                    .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,id))));
            }
        }
    }
}
