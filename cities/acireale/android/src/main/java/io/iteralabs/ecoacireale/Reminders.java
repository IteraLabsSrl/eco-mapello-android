package io.iteralabs.ecoacireale;

import android.app.*;
import android.content.*;
import org.json.*;

public final class Reminders extends BroadcastReceiver {
    static final String CHANNEL = "collections";
    static final int LIMIT = 56;
    public static String channel(String town) { return town.equals("acireale") ? CHANNEL : CHANNEL+"."+town; }
    private static PendingIntent action(Context context,String town,int index) {
        Intent open = new Intent(context,Reminders.class).putExtra("index",index);
        // Preserve the original Acireale PendingIntent when upgrading.
        if (!town.equals("acireale")) open.setAction(town);
        return PendingIntent.getBroadcast(context,index,open,PendingIntent.FLAG_IMMUTABLE);
    }
    private static SharedPreferences queue(Context c,String town) {
        return c.getSharedPreferences(channel(town),Context.MODE_PRIVATE);
    }
    public static boolean hasPlan(Context context,String town) {
        var state=queue(context,town);
        return !"[]".equals(state.getString("plan",state.getString("list","[]")));
    }
    public static long next(Context context,String town) {
        try {
            var items = new JSONArray(queue(context,town).getString("list","[]"));
            for (int i=0;i<items.length();i++) {
                long time = items.getJSONObject(i).getLong("at");
                if (time > System.currentTimeMillis()) return time;
            }
        } catch (JSONException ignored) {}
        return 0;
    }
    public static long last(Context context,String town) {
        try {
            var list = new JSONArray(queue(context,town).getString("list","[]"));
            if (list.length()>0) return list.getJSONObject(list.length()-1).getLong("at");
        } catch (JSONException ignored) {}
        return 0;
    }

    // Only the next LIMIT alarms are live. The remaining dates are an offline reserve.
    public static synchronized void renew(Context context,boolean restore) {
        for (String id : new String[]{"acireale","ron1","ron2","mascali"}) {
            var prefs = queue(context,id);
            String saved = prefs.getString("plan",prefs.getString("list","[]"));
            if (!saved.equals("[]")) replace(context,id,saved,restore);
        }
    }
    static boolean replace(Context context,String town,String json) {
        return replace(context,town,json,false);
    }
    private static synchronized boolean replace(Context context,String town,String json,boolean restore) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        manager.createNotificationChannel(new NotificationChannel(channel(town),town.equals("acireale") ? "Acireale" : town.equals("mascali") ? "Mascali" : "Roncadelle · Zona "+town.substring(3),NotificationManager.IMPORTANCE_DEFAULT));
        var state=queue(context,town);
        String previous=state.getString("list","[]");
        String oldPlan=state.getString("plan",previous);
        try {
            JSONArray plan=new JSONArray(json), active=new JSONArray();
            if(plan.length()>731) return false;
            long now=System.currentTimeMillis(), prior=0;
            for(int i=0;i<plan.length();i++){
                JSONObject item=plan.getJSONObject(i);
                long at=item.getLong("at");
                if(at<=prior || item.getString("title").isEmpty() || item.getString("note").isEmpty())return false;
                prior=at;
                String day=java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.of("Europe/Rome")).toLocalDate().plusDays(1).toString();
                if(!day.equals(item.optString("day",day))) return false;
                item.put("day",day);
                if(at>now && active.length()<LIMIT) active.put(item);
            }
            if (active.length()>0 && (!manager.areNotificationsEnabled()
                || manager.getNotificationChannel(channel(town)).getImportance()==NotificationManager.IMPORTANCE_NONE)) {
                // A restart clears Android alarms. The saved plan still needs to be installed
                // after permission is restored, even if none of its dates have changed.
                if (restore) state.edit().putBoolean("restorePending",true).apply();
                return false;
            }
            String list=active.toString();
            if(!restore && !state.getBoolean("restorePending",false) && previous.equals(list) && oldPlan.equals(json)) return true;
            try {
                install(context,town,alarms,active,new JSONArray(previous).length());
                if (state.edit().putString("list",list).putString("plan",json).remove("restorePending").commit()) return true;
            } catch (SecurityException | IllegalStateException failure) { /* Restore the previous plan below. */ }
            state.edit().putString("list",previous).putString("plan",oldPlan).apply();
            install(context,town,alarms,new JSONArray(previous),active.length());
        } catch(JSONException | SecurityException | IllegalStateException failure) { return false; }
        return false;
    }
    private static void install(Context context,String town,AlarmManager alarms,JSONArray list,int oldLength) throws JSONException {
        for(int i=0;i<list.length();i++){
            long time=list.getJSONObject(i).getLong("at");
            if(time>System.currentTimeMillis()) alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,time,action(context,town,i));
            else alarms.cancel(action(context,town,i));
        }
        for(int i=list.length();i<oldLength;i++) alarms.cancel(action(context,town,i));
    }
    @Override public void onReceive(Context context, Intent intent) {

        if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())){
            renew(context,true);
            return;
        }
        try {
            String town = intent.getAction() == null ? "acireale" : intent.getAction();
            if (!town.equals("acireale") && !town.equals("ron1") && !town.equals("ron2") && !town.equals("mascali")) return;
            String list = queue(context,town).getString("list","[]");
            int index=intent.getIntExtra("index",-1);
            JSONObject item=new JSONArray(list).getJSONObject(index);
            long delay=System.currentTimeMillis()-item.getLong("at");
            if(delay<0 || delay>4*3600000L)return;
            Intent open = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
            if (open == null) return;
            if (!open.getComponent().getClassName().equals(MainActivity.class.getName())) {
                open.setClassName(context,"io.iteralabs.ecocalendario.MainActivity");
            }
            String day=item.optString("day",java.time.Instant.ofEpochMilli(item.getLong("at"))
                .atZone(java.time.ZoneId.of("Europe/Rome")).toLocalDate().plusDays(1).toString());
            open.setAction("pickup."+town+"."+day).putExtra("town",town).putExtra("pickupDay",day);
            PendingIntent launch=PendingIntent.getActivity(context,5018,open,PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification notice=new Notification.Builder(context,channel(town))
                .setSmallIcon(context.getResources().getIdentifier("notify_leaf","drawable",context.getPackageName()))
                .setContentTitle(item.getString("title")).setContentText(item.getString("note"))
                .setStyle(new Notification.BigTextStyle().bigText(item.getString("note")))
                .setContentIntent(launch).setAutoCancel(true).build();
            context.getSystemService(NotificationManager.class).notify(town+"."+day,0,notice);
        } catch(JSONException | SecurityException ignored) { /* Stale event or access revoked. */ }
    }
}
