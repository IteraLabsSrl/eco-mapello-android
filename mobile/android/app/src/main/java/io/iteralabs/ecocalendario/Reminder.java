package io.iteralabs.ecocalendario;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;
import java.util.TreeSet;
import static io.iteralabs.ecocalendario.CalendarData.*;

public final class Reminder extends BroadcastReceiver {
    static final String CHANNEL = "evening";
    private static final String ACTION = "io.iteralabs.ecocalendario.EVENING";
    private static final String SCHEDULED_AT = "scheduled_at";
    private static final String PICKUP_DATE = "io.iteralabs.ecocalendario.reminder_pickup";
    private static final int ALARM_ID = 1;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("reminders", Context.MODE_PRIVATE);
    }
    private static String timeKey(Kind kind) {
        return "time." + (kind == null ? "ALL" : kind.name());
    }
    static List<LocalTime> times(Context context, Kind kind) {
        String saved = prefs(context).getString(timeKey(kind), null);
        List<LocalTime> times = new ArrayList<>();
        if (saved != null) for (String value : saved.split(",")) {
            try { times.add(LocalTime.parse(value)); } catch (RuntimeException ignored) { /* Skip a damaged time. */ }
        }
        return times;
    }

    static void migrate(Context context) {
        SharedPreferences preferences = prefs(context);
        String legacy = preferences.getString("time", null);
        if (legacy != null) {
            preferences.edit().putString(timeKey(null), legacy).remove("time").apply();
        }
    }

    static List<ReminderRules.Rule> rules(Context context) {
        migrate(context);
        List<ReminderRules.Rule> rules = new ArrayList<>();
        for (LocalTime time : times(context, null)) rules.add(new ReminderRules.Rule(null, time));
        for (Kind kind : Kind.values()) {
            for (LocalTime time : times(context, kind)) rules.add(new ReminderRules.Rule(kind, time));
        }
        return rules;
    }

    static boolean blocked(NotificationManager manager, String id) {
        NotificationChannel channel = manager.getNotificationChannel(id);
        return channel != null && channel.getImportance() == NotificationManager.IMPORTANCE_NONE;
    }

    static boolean notificationsAllowed(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        return manager.areNotificationsEnabled() && !blocked(manager,CHANNEL);
    }

    static void set(Context context, Kind kind, LocalTime previous, LocalTime time) {
        migrate(context);
        var times = new TreeSet<>(times(context, kind));
        if (previous != null) times.remove(previous);
        if (time != null) times.add(time);
        StringJoiner saved = new StringJoiner(",");
        for (LocalTime value : times) saved.add(value.toString());
        prefs(context).edit().putString(timeKey(kind), times.isEmpty() ? null : saved.toString()).apply();
        scheduleNext(context, Instant.now());
        if (time == null && rules(context).isEmpty()) clearDelivered(context);
    }

    // A check applies to one collection date in one profile, never to the recurring rules.
    private static String doneKey(CalendarData data) { return "done." + data.profileKey(); }

    private static LocalDate doneDate(Context context, CalendarData data) {
        String saved = prefs(context).getString(doneKey(data), null);
        if (saved == null) return null;
        try { return LocalDate.parse(saved); }
        catch (DateTimeException badDate) { return null; }
    }

    static boolean isDone(Context context, LocalDate pickup, CalendarData data) {
        return pickup.equals(doneDate(context,data));
    }

    static boolean isDone(Context context, LocalDate pickup) {
        return pickup.equals(doneDate(context, CalendarData.get(context)));
    }

    static void setDone(Context context, LocalDate pickup, boolean done) {
        CalendarData data = CalendarData.get(context);
        if (done && (data.on(pickup).isEmpty() || !pickup.equals(LocalDate.now(ROME).plusDays(1)))) return;
        prefs(context).edit().putString(doneKey(data), done ? pickup.toString() : null).apply();
        reschedulePickup(context, pickup);
        WasteWidget.refresh(context);
    }

    static void forgetImported(Context context, String id) {
        prefs(context).edit().remove("done.import-" + id).apply();
    }

    private static void clearDelivered(Context context) {
        NotificationManager m = context.getSystemService(NotificationManager.class);
        for (var item : m.getActiveNotifications()) {
            if (CHANNEL.equals(item.getNotification().getChannelId())) m.cancel(item.getId());
        }
    }

    static void profileChanged(Context context) {
        clearDelivered(context);
        scheduleNext(context, Instant.now());
    }

    static void calendarChanged(Context context, LocalDate pickup) {
        if (isDone(context, pickup)) prefs(context).edit().remove(doneKey(CalendarData.get(context))).apply();
        reschedulePickup(context, pickup);
    }

    private static void reschedulePickup(Context context, LocalDate pickup) {
        scheduleNext(context, Instant.now());
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        for (var notification : manager.getActiveNotifications()) {
            if (pickup.toString().equals(notification.getNotification().extras.getString(PICKUP_DATE))) {
                manager.cancel(notification.getId());
            }
        }
    }

    static Instant scheduledAt(Context context) {
        long millis = prefs(context).getLong(SCHEDULED_AT, 0);
        return millis == 0 ? null : Instant.ofEpochMilli(millis);
    }

    private static void scheduleNext(Context context, Instant now) {
        CalendarData data = CalendarData.get(context);
        replaceAlarm(context, ReminderRules.next(data, rules(context), now, doneDate(context, data)));
    }

    private static void replaceAlarm(Context context, Instant scheduled) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        Intent intent = new Intent(context, Reminder.class).setAction(ACTION);
        if (scheduled == null) {
            prefs(context).edit().remove(SCHEDULED_AT).apply();
            PendingIntent alarm = PendingIntent.getBroadcast(context, ALARM_ID, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_NO_CREATE);
            if (alarm != null) alarms.cancel(alarm);
            return;
        }
        prefs(context).edit().putLong(SCHEDULED_AT, scheduled.toEpochMilli()).apply();
        PendingIntent alarm = PendingIntent.getBroadcast(context, ALARM_ID, intent, PendingIntent.FLAG_IMMUTABLE);
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, scheduled.toEpochMilli(), alarm);
    }

    @Override public void onReceive(Context context, Intent intent) {
        Instant now = Instant.now();
        if (ACTION.equals(intent.getAction())) {
            deliver(context, now);
        } else if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())
                || Intent.ACTION_TIME_CHANGED.equals(intent.getAction())) {
            restore(context, now);
        }
        WasteWidget.refresh(context);
    }

    private static void restore(Context context, Instant now) {
        Instant scheduled = scheduledAt(context);
        CalendarData data = CalendarData.get(context);
        if (scheduled != null && !ReminderRules.due(data, rules(context), scheduled, now, doneDate(context, data)).isEmpty()) {
            replaceAlarm(context, scheduled);
        } else {
            scheduleNext(context, now);
        }
    }

    private static void deliver(Context context, Instant now) {
        Instant scheduled = scheduledAt(context);
        if (scheduled == null || scheduled.isAfter(now)) return;
        CalendarData data = CalendarData.get(context);
        List<Kind> due = ReminderRules.due(data, rules(context), scheduled, now, doneDate(context, data));
        scheduleNext(context, now);
        if (due.isEmpty()) return;
        LocalDate pickup = scheduled.atZone(ROME).toLocalDate().plusDays(1);
        boolean afterMidnight = now.atZone(ROME).toLocalDate().equals(pickup);
        if (afterMidnight && !data.isMapello()) return;

        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Promemoria raccolta", NotificationManager.IMPORTANCE_DEFAULT));
        if (!notificationsAllowed(context)) return;
        StringJoiner names = new StringJoiner(" e ");
        for (Kind material : due) names.add(material.label);
        String materials = names.toString();
        String pickupLine = data.municipality() + " · Ritiro " + DAY.format(pickup);
        Bundle details = new Bundle();
        details.putString(PICKUP_DATE, pickup.toString());
        Intent destination = new Intent(context, MainActivity.class).setAction("pickup.mapello."+data.profileKey()+"."+pickup)
            .putExtra("town","mapello").putExtra("pickupDay",pickup.toString()).putExtra("profile",data.profileKey())
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        Notification notification = new Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.leaf).setColor(0xFF075E54)
            .setContentTitle((afterMidnight ? "Esponi entro le 05:30 · " : "Stasera esponi · ") + materials)
            .setContentText(pickupLine)
            .setExtras(details)
            .setStyle(new Notification.BigTextStyle().setBigContentTitle(afterMidnight ? "Esponi entro le 05:30" : "Stasera esponi")
                .bigText(materials + "\n" + pickupLine))
            .setContentIntent(PendingIntent.getActivity(context,0,destination,PendingIntent.FLAG_IMMUTABLE)).setAutoCancel(true)
            .setTimeoutAfter(Duration.between(now, CalendarData.exposureEnd(pickup)).toMillis())
            .build();
        int minute = scheduled.atZone(ROME).toLocalTime().toSecondOfDay() / 60;
        manager.notify(1 + minute, notification);
    }
}
