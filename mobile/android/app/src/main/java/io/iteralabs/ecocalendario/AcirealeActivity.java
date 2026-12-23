package io.iteralabs.ecocalendario;

public final class AcirealeActivity extends io.iteralabs.ecoacireale.MainActivity {
    private String city;
    @Override public void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        var query = CalendarQuery.fromId(getIntent().getStringExtra("query"));
        if (state == null && query != null) {
            String answer = query.localAnswer(AciSchedule.load(this,town()),java.time.LocalDate.now(CalendarData.ROME));
            new android.app.AlertDialog.Builder(this).setTitle(query.title).setMessage(answer)
                .setPositiveButton("Chiudi",null).show();
        }
    }
    @Override protected String town() {
        if (city == null) city = getIntent().hasExtra("reminderTown") ? getIntent().getStringExtra("reminderTown") : Towns.selected(this);
        return city;
    }
    @Override protected void alerts() { Towns.center(this); }
    @Override protected boolean favorite() { return Towns.favorites(this).contains(town()); }
    @Override protected void toggleFavorite() { Towns.pin(this,town(),false); }
    @Override protected void swipe(boolean forward) { Towns.swipe(this,forward); }
    @Override protected void addAlertBar(android.widget.LinearLayout root) { Towns.alertBar(this,root,town()); }
    @Override protected boolean unified() { return true; }
    @Override protected void pickTown() { Towns.pick(this); }
    @Override protected void updateEdits(String json) {
        var prefs = Towns.prefs(this);
        if (!json.equals(prefs.getString(Towns.edits(town()),"{}"))) {
            prefs.edit().putString(Towns.edits(town()),json).apply();
            WasteWidget.refresh(this);
            PhoneCorrectionSync.publish(this);
        }
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if (code == TownPicker.LOCATION) TownPicker.permissionResult(this);
    }
}
