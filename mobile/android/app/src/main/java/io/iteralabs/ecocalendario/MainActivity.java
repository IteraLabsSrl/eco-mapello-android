package io.iteralabs.ecocalendario;

import android.Manifest;
import android.app.*;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import static android.view.ViewGroup.LayoutParams.*;
import static io.iteralabs.ecocalendario.CalendarData.*;

public class MainActivity extends Activity {
    private static final int PAPER=0xFFFAF9F3, INK=0xFF152F2C, MUTED=0xFF546E68,
        GREEN=0xFF075E54, LIME=0xFFD8F68C, MIST=0xFFE6F1EC, WHITE=Color.WHITE, BORDER=0xFFE1E7DE;
    private static final String[] TABS = {"Oggi", "Calendario", "Guida", "Altro"};
    private static final int[] NAV = {R.drawable.home, R.drawable.calendar, R.drawable.book, R.drawable.more};
    private static final String QUERY_ACTION = "io.iteralabs.ecocalendario.";
    static final String SUPPORT_EMAIL = "eco@iteralabs.io";
    private static final String EXPOSURE = "Esposizione consigliata dalle 20:00 della sera prima alle 05:30 del ritiro.";
    private static final int EXPORT_CALENDAR = 2, SEARCH_VOICE = 3, SEARCH_CAMERA = 4;
    static final int SEARCH_LABEL = 5;
    private String labelDraft = "";
    private static final int MAX_WIDTH = 640;
    private CalendarData data;
    private LocalDate today, selected;
    private int tab;
    private CalendarQuery shortcut;
    private int exportYear;
    private String exportProfile;
    private LinearLayout root, body, second;
    private LocalTime requestedTime;
    private LocalTime requestedPrevious;
    private Kind requestedMaterial;
    private List<GuideSearch.Item> guideItems;
    private String guideQuery = "";
    private boolean notificationsAllowed;
    private String focusTarget; // Focus key for the next render; null keeps the focused control.
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable rollover = () -> { updateDate(); watchMidnight(); };

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(ReadableMode.apply(base));
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state == null && Intent.ACTION_MAIN.equals(getIntent().getAction()) &&
                !television() && !getIntent().hasExtra("town") && !(this instanceof AlertsActivity)) {
            var ids = Towns.favorites(this);
            if (!ids.isEmpty()) Towns.remember(this,ids.get(0));
        }
        if (routeTown(getIntent())) return;
        data = CalendarData.get(this);
        today = LocalDate.now(ROME);
        selected = today;
        if (state != null) {
            tab = state.getInt("tab");
            if (state.containsKey("tvDay")) tvDay = LocalDate.parse(state.getString("tvDay"));
            selected = LocalDate.parse(state.getString("date"));
            exportYear = state.getInt("exportYear");
            exportProfile = state.getString("exportProfile");
            String pending = state.getString("requested");
            if (pending != null) requestedTime = LocalTime.parse(pending);
            String previous = state.getString("requestedPrevious");
            if (previous != null) requestedPrevious = LocalTime.parse(previous);
            String material = state.getString("requestedMaterial");
            if (material != null) requestedMaterial = Kind.valueOf(material);
            guideQuery = state.getString("guideQuery", "");
            shortcut = CalendarQuery.fromId(state.getString("shortcut"));
        } else {
            shortcut = shortcutFrom(getIntent());
            openPickup(getIntent());
        }
        if (this instanceof AlertsActivity) tab = 3;
        root = column();
        root.setBackgroundColor(PAPER);
        setContentView(root);
        fitSafeArea(this, root);
        render();
        WasteWidget.refresh(this);
    }

    /** Pads to the system bars, or to the TV overscan margins when those are larger. */
    static void fitSafeArea(Activity activity, View root) {
        int x = activity.getResources().getDimensionPixelSize(R.dimen.safe_horizontal);
        int y = activity.getResources().getDimensionPixelSize(R.dimen.safe_vertical);
        root.setPadding(x, y, x, y);
        if (Build.VERSION.SDK_INT < 30) return;
        activity.getWindow().setDecorFitsSystemWindows(false);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(Math.max(x, safe.left), Math.max(y, safe.top), Math.max(x, safe.right), Math.max(y, safe.bottom));
            return insets;
        });
    }

    /** A D-pad focus ring readable at TV distance on white and on green; {@code normal} shows otherwise. */
    static Drawable withFocusRing(Context context, Drawable normal) {
        float density = context.getResources().getDisplayMetrics().density;
        GradientDrawable outer = new GradientDrawable(), inner = new GradientDrawable();
        outer.setCornerRadius(16 * density); outer.setStroke(Math.round(3 * density), INK);
        inner.setCornerRadius(13 * density); inner.setStroke(Math.round(2 * density), LIME);
        LayerDrawable ring = new LayerDrawable(new Drawable[]{outer, inner});
        int inset = Math.round(3 * density);
        ring.setLayerInset(1, inset, inset, inset, inset);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, ring);
        if (normal != null) states.addState(new int[0], normal);
        return states;
    }

    private boolean television() {
        return getSystemService(UiModeManager.class).getCurrentModeType() == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION;
    }
    private boolean routeTown(Intent intent) {
        if (this instanceof AlertsActivity || television()) return false;
        String requested = intent.getStringExtra("town");
        if (requested != null && (java.util.Arrays.asList(Towns.IDS).contains(requested) || requested.equals("bundled"))) {
            intent.removeExtra("town");
            if ("bundled".equals(requested) && CalendarData.get(this).imported()) {
                Towns.choose(this,"mapello");
                return true;
            }
            Towns.remember(this,"bundled".equals(requested) ? "mapello" : requested);
        }
        if (Towns.selected(this).equals("mapello")) return false;
        Intent destination = new Intent(this,AcirealeActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (shortcutFrom(intent) != null) destination.putExtra("query",shortcutFrom(intent).id);
        destination.putExtra("pickupDay",intent.getStringExtra("pickupDay"));
        startActivity(destination);
        finish();
        return true;
    }

    private boolean openPickup(Intent intent) {
        String day = intent.getStringExtra("pickupDay");
        if (day == null) return false;
        if (!data.profileKey().equals(intent.getStringExtra("profile"))) {
            android.widget.Toast.makeText(this,"Questo avviso riguarda un altro calendario. Selezionalo in Altro.",android.widget.Toast.LENGTH_LONG).show();
            return false;
        }
        try {
            LocalDate pickup = LocalDate.parse(day);
            if (!data.covers(pickup)) return false;
            selected = pickup.minusDays(1); // The Mapello month displays set-out evenings.
            shortcut = null;
            tab = 1;
            return true;
        } catch (java.time.DateTimeException invalid) { return false; }
    }

    private CalendarQuery shortcutFrom(Intent intent) {
        String action = intent.getAction();
        return action != null && action.startsWith(QUERY_ACTION)
            ? CalendarQuery.fromId(action.substring(QUERY_ACTION.length()))
            : null;
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (routeTown(intent)) return;
        data = CalendarData.get(this);
        if (openPickup(intent)) { render(); return; }
        CalendarQuery requestedQuery = shortcutFrom(intent);
        if (requestedQuery != null) {
            shortcut = requestedQuery;
            today = LocalDate.now(ROME);
            selected = today;
            tab = 0;
            render();
            watchMidnight();
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
        if (tvDay != null) out.putString("tvDay",tvDay.toString());
        out.putString("date", selected.toString());
        out.putInt("exportYear", exportYear);
        out.putString("exportProfile", exportProfile);
        if (shortcut != null) out.putString("shortcut", shortcut.id);
        if (requestedTime != null) out.putString("requested", requestedTime.toString());
        if (requestedPrevious != null) out.putString("requestedPrevious", requestedPrevious.toString());
        if (requestedMaterial != null) out.putString("requestedMaterial", requestedMaterial.name());
        out.putString("guideQuery", guideQuery);
    }
    private void updateDate() {
        LocalDate now = LocalDate.now(ROME);
        if (!now.equals(today)) {
            if (selected.equals(today)) selected = now;
            today = now;
            render();
        } else if (television() && tvCalendar != null && tvDay == null && !Towns.selected(this).equals("mapello")) {
            render();
        }
    }
    private void watchMidnight() {
        handler.removeCallbacks(rollover);
        var next = television() ? AciSchedule.nextTransition(ZonedDateTime.now(ROME)).atZone(ROME)
            : today.plusDays(1).atStartOfDay(ROME);
        handler.postDelayed(rollover, Math.max(1000, Duration.between(Instant.now(), next).toMillis()+100));
    }
    @Override protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        PhoneCorrectionSync.publish(this);
        updateFavorite();
        updateDate();
        if ((tab == 0 || tab == 3) && notificationsAllowed != Reminder.notificationsAllowed(this)) render();
        watchMidnight();
    }
    @Override protected void onPause() { handler.removeCallbacks(rollover); super.onPause(); }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void padding(View v, int x, int y) { v.setPadding(dp(x),dp(y),dp(x),dp(y)); }
    private LinearLayout column() { LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { LinearLayout l=new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private void gap(LinearLayout l, int h) { l.addView(new Space(this), 1, dp(h)); }
    private void space(LinearLayout l, int w) { l.addView(new Space(this), dp(w), 1); }
    private void flex(LinearLayout l, View v) { l.addView(v, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1)); }
    private GradientDrawable bg(int color, int radius) {
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(radius)); return g;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextColor(color); t.setTextSize(size); t.setIncludeFontPadding(false);
        if (bold) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        return t;
    }
    private TextView small(String value, int color) {
        TextView t=text(value.toUpperCase(IT),11,color,true); t.setLetterSpacing(0.09f); return t;
    }
    private TextView note(String value) {
        TextView t=text(value,14,MUTED,false); t.setLineSpacing(0,1.2f); return t;
    }
    private ImageView image(int id) { ImageView i=new ImageView(this); i.setImageResource(id); return i; }
    private void action(View v, Runnable run) {
        v.setFocusable(true);
        v.setOnClickListener(clicked -> run.run());
        v.setForeground(withFocusRing(this, new RippleDrawable(android.content.res.ColorStateList.valueOf(0x22075E54),null,bg(WHITE,16))));
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
    }
    private TextView button(String title, Runnable run) {
        TextView t=text(title,15,GREEN,true); t.setBackground(bg(MIST,16)); t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48)); padding(t,10,9); action(t,run); return t;
    }
    private LinearLayout card() {
        LinearLayout l=column(); GradientDrawable g=bg(WHITE,22); g.setStroke(dp(1),BORDER);
        l.setBackground(g); padding(l,17,15); return l;
    }
    private void heading(String title) {
        gap(body,20);
        TextView heading = text(title,21,INK,true);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        body.addView(heading);
        gap(body,12);
    }
    private boolean largeLayout() { return getResources().getConfiguration().fontScale >= 1.6f; }
    private LinearLayout badges() { return largeLayout() ? column() : row(); }
    private Button favorite;
    private void updateFavorite() {
        if (favorite == null) return;
        boolean pinned = Towns.favorites(this).contains("mapello");
        favorite.setTextColor(pinned ? WHITE : GREEN);
        favorite.setBackground(withFocusRing(this,bg(pinned ? GREEN : WHITE,24)));
        favorite.setText(pinned ? "★" : "☆");
        favorite.setContentDescription(pinned ? "Rimuovi Mapello dai preferiti" : "Aggiungi Mapello ai preferiti");
    }
    private boolean tabletNavigation() {
        return getResources().getBoolean(R.bool.rail) && !television();
    }

    private void header(LinearLayout navigation, boolean inlineNavigation) {
        boolean tablet = tabletNavigation();
        var config = getResources().getConfiguration();
        // Keep the title readable when the user expands both the font and the display scale.
        boolean inlineActions = tablet && config.screenWidthDp >= 260 + 320 * config.fontScale;
        LinearLayout h=row(); padding(h,tablet ? 24 : 20,tablet ? 10 : 14);
        ImageView mark=image(R.drawable.icon); mark.setBackground(bg(GREEN,12)); mark.setClipToOutline(true);
        h.addView(mark,dp(40),dp(40)); space(h,10);
        LinearLayout name=column(); name.addView(text("Eco Mapello",tablet ? 18 : 21,INK,true));
        if (tab == 0 || data.imported()) {
            gap(name,2);
            name.addView(text(data.imported() ? data.municipality() + " · File importato" : "App non ufficiale",12,MUTED,false));
        }
        flex(h,name);
        if (!television()) {
            Button change = new Button(this);
            change.setAllCaps(false);
            change.setText("Comune ⌄");
            change.setTextColor(GREEN);
            change.setMinHeight(dp(48));
            change.setPadding(dp(12),0,dp(12),0);
            change.setBackground(withFocusRing(this,bg(MIST,16)));
            change.setContentDescription("Cambia comune");
            change.setOnClickListener(v -> Towns.pick(this));
            space(h,12);
            h.addView(change);
            space(h,12);
            favorite = new Button(this);
            favorite.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP,26);
            favorite.setMinWidth(0);
            favorite.setMinHeight(0);
            favorite.setGravity(Gravity.CENTER);
            favorite.setPadding(0,0,0,0);
            favorite.setOnClickListener(v -> { Towns.pin(this,"mapello",false); updateFavorite(); });
            updateFavorite();
            h.addView(favorite,dp(48),dp(48));
            h.setOnTouchListener(new View.OnTouchListener() {
                float x,y;
                @Override public boolean onTouch(View v,android.view.MotionEvent e) {
                    if (e.getActionMasked()==0) { x=e.getX(); y=e.getY(); }
                    if (e.getActionMasked()==1) {
                        float dx=e.getX()-x;
                        if (Math.abs(dx)>dp(55) && Math.abs(dx)>2*Math.abs(e.getY()-y)) Towns.swipe(MainActivity.this,dx<0);
                        else v.performClick();
                    }
                    return true;
                }
            });
        } else {
            tvTownButton = button("Cambia comune",this::pickTvTown);
            tvTownButton.setId(View.generateViewId());
            h.addView(tvTownButton);
        }
        root.addView(h);
        if (tablet) {
            LinearLayout actions = inlineActions ? h : row();
            if (!inlineActions) {
                actions.setGravity(Gravity.CENTER);
                root.addView(actions);
            } else space(actions,12);
            var alerts = button("Promemoria", () -> Towns.center(this));
            var reading = button("AA", () -> {
                ReadableMode.set(this,!ReadableMode.enabled(this));
                recreate();
            });
            reading.setMinWidth(dp(48));
            reading.setContentDescription(ReadableMode.enabled(this)
                ? "Disattiva modalità leggibile" : "Attiva modalità leggibile");
            for (var control : new TextView[]{alerts, reading}) {
                var outline = bg(WHITE,16);
                outline.setStroke(dp(1),BORDER);
                control.setBackground(outline);
                actions.addView(control,WRAP_CONTENT,WRAP_CONTENT);
                if (control==alerts) {
                    space(actions,12);
                    if (inlineNavigation) {
                        actions.addView(navigation,WRAP_CONTENT,WRAP_CONTENT);
                        space(actions,12);
                    }
                }
            }
        } else if (!television() && tab != 0) {
            var alerts = button("Promemoria", () -> Towns.center(this));
            var params = new LinearLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT);
            params.gravity = Gravity.CENTER_HORIZONTAL;
            root.addView(alerts,params);
        }
    }
    /** The text, or else the description, that identifies a control across {@link #render()}. */
    private static String focusKey(View view) {
        if (view == null) return null;
        CharSequence key = view.getContentDescription();
        if (key == null && view instanceof TextView label) key = label.getText();
        return key == null ? null : key.toString();
    }
    /** Keeps D-pad focus on the same control after the screen is rebuilt, else on the current tab. */
    private void restoreFocus(String key, View tabItem) {
        if (root.isInTouchMode()) return;
        ArrayList<View> found = new ArrayList<>();
        if (key != null) root.findViewsWithText(found, key, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION | View.FIND_VIEWS_WITH_TEXT);
        for (View view : found) {
            if (view.isFocusable() && key.equals(focusKey(view))) { view.requestFocus(); return; }
        }
        tabItem.requestFocus();
    }
    /** A vertical column capped at a readable line length plus its padding; centre it in its parent. */
    static LinearLayout readableColumn(Context context) {
        return readableColumn(context, MAX_WIDTH);
    }
    private static LinearLayout readableColumn(Context context, int widthDp) {
        int max = Math.round(widthDp * context.getResources().getDisplayMetrics().density);
        LinearLayout column = new LinearLayout(context) {
            @Override protected void onMeasure(int width, int height) {
                int limit = max + getPaddingLeft() + getPaddingRight();
                if (MeasureSpec.getSize(width) > limit) width = MeasureSpec.makeMeasureSpec(limit, MeasureSpec.EXACTLY);
                super.onMeasure(width, height);
            }
        };
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }
    /** A scrolling column with a readable line length, filling the rest of {@code parent}. */
    private LinearLayout pane(LinearLayout parent) {
        ScrollView scroll=new ScrollView(this);
        LinearLayout column=readableColumn(this, tab == 1 ? 1140 : MAX_WIDTH);
        column.setPadding(dp(18),dp(5),dp(18),dp(26));
        column.setClipToPadding(false); // Focus rings may reach into the padding.
        scroll.addView(column, new FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        boolean across = parent.getOrientation() == LinearLayout.HORIZONTAL;
        parent.addView(scroll, across ? new LinearLayout.LayoutParams(0,MATCH_PARENT,1) : new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        return column;
    }
    /** The child of {@code columns} that holds {@code view}, or null. */
    private static View columnOf(ViewGroup columns, View view) {
        while (view != null && view.getParent() != columns) view = view.getParent() instanceof View parent ? parent : null;
        return view;
    }
    /**
     * D-pad beside the rail: the rail and the panes act as columns. Up and down stay in the column;
     * sideways moves reach the nearest control of the next column even when nothing is level with the focus.
     */
    private static View columnFocus(ViewGroup columns, View focused, int direction, View next) {
        View column = columnOf(columns, focused);
        if (column == null || columnOf(columns, next) == column) return next;
        // Leave the rail at the top so remote controls without a Menu key can reach the town picker.
        if (direction == View.FOCUS_UP && columnOf(columns,next) == null) return next;
        if (direction == View.FOCUS_UP || direction == View.FOCUS_DOWN) return null;
        if (direction != View.FOCUS_LEFT && direction != View.FOCUS_RIGHT) return next;
        Rect from = new Rect();
        focused.getDrawingRect(from);
        columns.offsetDescendantRectToMyCoords(focused, from);
        int step = direction == View.FOCUS_RIGHT ? 1 : -1;
        for (int i = columns.indexOfChild(column) + step; i >= 0 && i < columns.getChildCount(); i += step) {
            if (!(columns.getChildAt(i) instanceof ViewGroup target)) continue; // The divider.
            Rect rect = new Rect(from);
            columns.offsetRectIntoDescendantCoords(target, rect);
            View found = FocusFinder.getInstance().findNextFocusFromRect(target, rect, direction);
            if (found != null) return found;
        }
        return null;
    }
    /** Continues in the right pane when there is one. */
    private void secondPane() { if (second != null) body = second; }
    // Fire TV and Android TV don't route to the touch WebView. Keep this selector usable
    // with a D-pad alone, with an explicit row for each of Roncadelle's collection zones.
    private View tvTownButton;
    private LocalDate tvDay;
    private AciSchedule tvCalendar;

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU && television()) {
            if (event.getRepeatCount() == 0) pickTvTown();
            return true;
        }
        return super.onKeyDown(keyCode,event);
    }

    private void pickTvTown() {
        int current = Arrays.asList(Towns.IDS).indexOf(Towns.selected(this));
        var dialog = new AlertDialog.Builder(this).setTitle("Scegli il comune")
            .setSingleChoiceItems(Towns.LABELS,current,(d,index) -> {
                d.dismiss();
                if (index == current) return;
                Towns.remember(this,Towns.IDS[index]);
                tab = 0;
                shortcut = null;
                tvDay = null;
                selected = today;
                render();
            }).setNegativeButton("Annulla",null).show();
        dialog.getListView().requestFocus();
        dialog.getListView().setSelection(current);
    }

    private static final LocalDate TV_START = LocalDate.of(2026,1,1), TV_END = LocalDate.of(2027,12,31);

    private TextView tvMove(String title, LocalDate destination) {
        var control = button(title, () -> { tvDay = destination; render(); });
        if (destination.isBefore(TV_START) || destination.isAfter(TV_END)) {
            control.setEnabled(false);
            control.setFocusable(false);
            control.setAlpha(.45f);
        }
        return control;
    }

    private void tvSchedule(String town, String focus) {
        if (tvCalendar == null || !tvCalendar.town.equals(town)) tvCalendar = AciSchedule.load(this,town);
        var schedule = tvCalendar;
        var day = tvDay == null ? schedule.featured(today,LocalTime.now(ROME)) : tvDay;
        var full = java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM yyyy",IT);
        var compact = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM",IT);
        var top = row();
        padding(top,12,10);
        top.addView(image(switch(town) {
            case "mascali" -> R.drawable.town_mascali;
            case "acireale" -> R.drawable.town_acireale;
            default -> R.drawable.town_roncadelle;
        }),dp(48),dp(48));
        space(top,12);
        flex(top,text(schedule.label(),24,INK,true));
        var change = button("Cambia comune",this::pickTvTown);
        top.addView(change);
        root.addView(top);

        var scroll = new ScrollView(this);
        var content = column();
        padding(content,12,8);
        scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        var panels = row();
        panels.setGravity(Gravity.TOP);
        var left = column();
        flex(panels,left);
        var hero = card();
        hero.setBackground(bg(GREEN,22));
        hero.addView(small("Ritiro di " + day.format(full),LIME));
        gap(hero,12);
        hero.addView(text(schedule.summary(day),23,WHITE,true));
        var materials = schedule.materials(day);
        if (materials != null && !materials.isEmpty()) {
            gap(hero,12);
            var exposure = schedule.overnight() ? day.minusDays(1) : day;
            var hint = schedule.overnight() ? " dalle " + schedule.hours(" alle ") + " del giorno dopo"
                : " dalle " + schedule.hours(" alle ");
            hero.addView(text("Esponi " + exposure.format(compact) + hint,16,WHITE,false));
        }
        left.addView(hero);
        gap(left,14);
        var days = row();
        flex(days,tvMove("‹ Giorno",day.minusDays(1)));
        space(days,8);
        flex(days,button("Oggi",() -> { tvDay = today; render(); }));
        space(days,8);
        var tomorrow = tvMove("Giorno ›",day.plusDays(1));
        flex(days,tomorrow);
        left.addView(days);
        gap(left,8);
        var months = row();
        flex(months,tvMove("‹ Mese precedente",day.minusMonths(1)));
        space(months,8);
        flex(months,tvMove("Mese successivo ›",day.plusMonths(1)));
        left.addView(months);
        space(panels,16);
        var next = card();
        next.addView(small("Giorni successivi",GREEN));
        for (int i=1;i<=5 && !day.plusDays(i).isAfter(TV_END);i++) {
            var date = day.plusDays(i);
            gap(next,9);
            var entry = row();
            entry.addView(text(date.format(compact),15,GREEN,true),dp(94),WRAP_CONTENT);
            flex(entry,text(schedule.summary(date),16,INK,false));
            next.addView(entry);
        }
        if (!day.isBefore(TV_END)) next.addView(note("Non ci sono altre date in calendario."));
        flex(panels,next);
        content.addView(panels);
        gap(content,14);
        var footer = row();
        flex(footer,note("App non ufficiale di Itera Labs. Verifica le variazioni sul calendario del Comune o del gestore."));
        space(footer,16);
        footer.addView(button("Privacy",() -> startActivity(new Intent(this,PrivacyActivity.class))));
        content.addView(footer);
        restoreFocus(focus,tomorrow.isEnabled() ? tomorrow : change);
    }

    private void render() {
        String focus = focusTarget != null ? focusTarget : focusKey(root.findFocus());
        focusTarget = null;
        notificationsAllowed = Reminder.notificationsAllowed(this);
        selectedDetail=null;
        root.removeAllViews();
        if (this instanceof AlertsActivity) {
            Towns.alertBar(this,root,"mapello");
            body = pane(root);
            settings();
            return;
        }
        if (television() && !Towns.selected(this).equals("mapello")) {
            tvSchedule(Towns.selected(this),focus);
            return;
        }
        // Match the other towns' top navigation on tablets. Preserve the D-pad rail on TV.
        boolean tablet = tabletNavigation();
        boolean rail = getResources().getBoolean(R.bool.rail) && television();
        boolean twoPanes = tab != 1 && getResources().getBoolean(R.bool.two_panes);
        LinearLayout area = root, navigation = column();
        var config = getResources().getConfiguration();
        boolean inlineNavigation = tablet && config.screenWidthDp > 1120
            && config.screenWidthDp >= 420 + 690 * config.fontScale;
        header(navigation,inlineNavigation);
        if (tablet && !inlineNavigation) {
            var centered = new LinearLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT);
            centered.gravity = Gravity.CENTER_HORIZONTAL;
            root.addView(navigation,centered);
        }
        if (tablet) {
            View line = new View(this); line.setBackgroundColor(BORDER); root.addView(line,MATCH_PARENT,dp(1));
        }
        if (rail || twoPanes) {
            area = new LinearLayout(this) {
                @Override public View focusSearch(View focused, int direction) {
                    var next = super.focusSearch(focused,direction);
                    return rail ? columnFocus(this, focused, direction, next) : next;
                }
            };
            root.addView(area, new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        }
        if (rail) {
            ScrollView scroll = new ScrollView(this); // Large fonts on short windows.
            scroll.addView(navigation);
            area.addView(scroll, WRAP_CONTENT, MATCH_PARENT);
            View line=new View(this); line.setBackgroundColor(BORDER); area.addView(line,dp(1),MATCH_PARENT);
        }
        body = pane(area);
        // Reserve the full scrollable width for all seven days of the month.
        second = twoPanes ? pane(area) : null;
        switch (tab) {
            case 0 -> home();
            case 1 -> calendar();
            case 2 -> guide();
            case 3 -> settings();
        }
        footer();
        if (!rail && !tablet) {
            View line=new View(this); line.setBackgroundColor(BORDER); root.addView(line,MATCH_PARENT,dp(1));
            root.addView(navigation);
        }
        View tabItem = null;
        LinearLayout nav = rail ? column() : row();
        padding(nav,rail?12:5,rail?8:4);
        navigation.addView(nav);
        for (int i=0;i<TABS.length;i++) {
            if (!rail && largeLayout() && (!tablet || config.screenWidthDp < 250 + 230 * config.fontScale) && i == 2) {
                nav = row();
                padding(nav,5,4);
                navigation.addView(nav);
            }
            final int page=i;
            LinearLayout item=tablet ? row() : column();
            item.setGravity(Gravity.CENTER); padding(item,tablet ? 12 : rail ? 10 : 0,6);
            if (tablet) item.setMinimumHeight(dp(48));
            int color=tab==i?GREEN:MUTED;
            if (tab==i) item.setBackground(bg(MIST,18));
            ImageView icon=image(NAV[i]); icon.setColorFilter(color);
            int iconSize=dp(tablet ? 18 : 23);
            item.addView(icon,iconSize,iconSize);
            if (tablet) space(item,6); else gap(item,4);
            item.addView(text(TABS[i],tablet ? 15 : 12,color,tab==i),WRAP_CONTENT,WRAP_CONTENT); item.setSelected(tab==i);
            item.setContentDescription(TABS[i]);
            if (tab == i) tabItem = item;
            action(item,()->{tab=page; shortcut=null; render();});
            if (rail) {
                if (i == 0) {
                    item.setId(View.generateViewId());
                    item.setNextFocusUpId(tvTownButton.getId());
                    tvTownButton.setNextFocusDownId(item.getId());
                }
                // Margins, not spacers: a wrapping column sizes to its match-parent children only if all are.
                LinearLayout.LayoutParams stacked=new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
                stacked.bottomMargin=dp(8); nav.addView(item,stacked);
            } else if (tablet) nav.addView(item,WRAP_CONTENT,WRAP_CONTENT);
            else flex(nav,item);
        }
        restoreFocus(focus, tabItem);
    }
    private void chips(LinearLayout line, LocalDate day) {
        for (Kind kind : data.on(day)) {
            TextView t=text(kind.label,13,kind.color,true);
            t.setBackground(bg((kind.color & 0xFFFFFF) | 0x16000000,12)); padding(t,9,5);
            line.addView(t,WRAP_CONTENT,WRAP_CONTENT);
            if (line.getOrientation() == LinearLayout.VERTICAL) gap(line,4);
            else space(line,5);
        }
    }
    private View homeLink(int icon, String title, String subtitle, String description, Runnable open) {
        LinearLayout box = column();
        padding(box,8,14);
        box.setGravity(Gravity.CENTER);
        GradientDrawable surface = bg(WHITE,18);
        surface.setStroke(dp(1),BORDER);
        box.setBackground(surface);
        box.addView(image(icon),dp(26),dp(26));
        gap(box,7);
        TextView name = text(title,16,GREEN,true);
        name.setGravity(Gravity.CENTER);
        box.addView(name);
        gap(box,3);
        TextView detail = text(subtitle,13,MUTED,false);
        detail.setGravity(Gravity.CENTER);
        box.addView(detail);
        box.setContentDescription(description);
        action(box,open);
        return box;
    }

    boolean isTelevision() {
        return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_TYPE_MASK)
            == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION;
    }

    // The scanner deliberately never switches to a selfie camera.
    @android.annotation.SuppressLint("UnsupportedChromeOsCameraSystemFeature")
    private boolean hasRearCamera() {
        return !isTelevision() && getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA);
    }

    private void homeLinks() {
        boolean camera = hasRearCamera();
        String search = camera ? "Foto o ricerca" : "Prodotto o etichetta";
        View month = homeLink(R.drawable.calendar,"Calendario","Tutto il mese","Apri il calendario",
            () -> { selected=today; tab=1; shortcut=null; render(); });
        View guide = homeLink(camera ? R.drawable.camera : R.drawable.book,"Dove lo butto?",search,
            "Dove lo butto? " + search, () -> { tab=2; shortcut=null; guideQuery=""; render(); });
        gap(body,14);
        if (largeLayout() || getResources().getConfiguration().screenWidthDp < 350) {
            body.addView(month);
            gap(body,10);
            body.addView(guide);
        } else {
            LinearLayout links = row();
            links.addView(month,new LinearLayout.LayoutParams(0,MATCH_PARENT,1));
            LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0,MATCH_PARENT,1);
            right.setMarginStart(dp(10));
            links.addView(guide,right);
            body.addView(links);
        }
    }

    private void offerNearbyTowns() {
        var prefs=Towns.prefs(this);
        if (television() || shortcut!=null || data.imported() || !Intent.ACTION_MAIN.equals(getIntent().getAction())
                || !getIntent().hasCategory(Intent.CATEGORY_LAUNCHER) || prefs.contains("city") || prefs.contains("aci")
                || prefs.getBoolean("townOfferSeen",false) || !Towns.favorites(this).isEmpty()
                || !Reminder.rules(this).isEmpty()) return;
        LinearLayout offer=card();
        var title=row();
        flex(title,text("Il tuo comune è Mapello?",18,INK,true));
        var close=button("×",()->{
            prefs.edit().putBoolean("townOfferSeen",true).apply();
            offer.setVisibility(View.GONE);
        });
        close.setMinWidth(dp(48));
        close.setContentDescription("Chiudi suggerimento comune");
        title.addView(close);
        offer.addView(title);
        gap(offer,6);
        offer.addView(text("Acireale, Mapello, Mascali e Roncadelle. Ordina per distanza senza salvare la posizione.",14,MUTED,false));
        gap(offer,10);
        var nearby=button("Usa la mia posizione",()->TownPicker.show(this,true));
        var all=button("Tutti i comuni",()->Towns.pick(this));
        var actions=getResources().getConfiguration().screenWidthDp>=420 && !largeLayout()?row():column();
        if (actions.getOrientation()==LinearLayout.HORIZONTAL) {
            flex(actions,nearby);
            space(actions,8);
            flex(actions,all);
        } else {
            actions.addView(nearby);
            gap(actions,6);
            actions.addView(all);
        }
        offer.addView(actions);
        body.addView(offer);
        gap(body,10);
    }

    private void home() {
        offerNearbyTowns();
        if (shortcut != null) {
            body.addView(queryCard(shortcut.resolve(data, today)));
            gap(body, 12);
        }
        LocalDate tomorrow=today.plusDays(1);
        boolean has=!data.on(tomorrow).isEmpty();
        FrameLayout hero=new FrameLayout(this);
        hero.setBackground(bg(GREEN,26)); hero.setClipToOutline(true);
        ImageView banner=new ImageView(this) {
            @Override protected void onMeasure(int width, int height) {
                // Let the overlay's content determine the card height, not the artwork.
                super.onMeasure(width, MeasureSpec.getMode(height)==MeasureSpec.EXACTLY ? height : MeasureSpec.makeMeasureSpec(0,MeasureSpec.EXACTLY));
            }
        };
        banner.setImageResource(R.drawable.mapello);
        banner.setScaleType(ImageView.ScaleType.CENTER_CROP);
        hero.addView(banner,MATCH_PARENT,MATCH_PARENT);
        View shade=new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xC0023833,0xB0023833,0x09023833}));
        hero.addView(shade,MATCH_PARENT,MATCH_PARENT);
        LinearLayout info=column(); padding(info,20,20);
        info.addView(small(DAY.format(today),LIME)); gap(info,20);
        boolean done = has && Reminder.isDone(this, tomorrow);
        if (has) {
            TextView status = text(done ? "Già esposto" : "Esponi stasera", 21, LIME, true);
            info.addView(status,WRAP_CONTENT,WRAP_CONTENT);
            gap(info,5);
        }
        String title=has?data.names(tomorrow):"Stasera riposo";
        if (!data.covers(tomorrow)) title="Date da verificare";
        TextView big=text(title,29,WHITE,true); big.setMaxWidth(dp(246));
        info.addView(big,WRAP_CONTENT,WRAP_CONTENT); gap(info,7);
        TextView sub=text(has?"Ritiro "+DAY.format(tomorrow)+".":data.covers(tomorrow)?"Niente da esporre per domani.":"Consulta la fonte ufficiale.",15,WHITE,false);
        sub.setMaxWidth(dp(210)); info.addView(sub,WRAP_CONTENT,WRAP_CONTENT);
        if (data.isCorrected(tomorrow)) {
            gap(info,8);
            info.addView(small("Correzione personale",LIME));
        }
        info.setMinimumHeight(dp(218)); hero.addView(info,MATCH_PARENT,WRAP_CONTENT); body.addView(hero);
        homeLinks();
        if (has) {
            gap(body,10);
            body.addView(button(done ? "Annulla «Già esposto»" : "Già esposto", () -> {
                Reminder.setDone(this, tomorrow, !done);
                render();
            }));
            if (done) {
                gap(body,6);
                body.addView(note("Promemoria sospesi solo per il ritiro di " + DAY.format(tomorrow) + "."));
            }
        }
        gap(body,14);
        boolean hasReminders = !Reminder.rules(this).isEmpty();
        TextView reminder = button(!television() ? "Promemoria e preferiti" : hasReminders ? "Gestisci promemoria" : "Crea un promemoria", () -> {
            if (!television()) Towns.center(this);
            else if (hasReminders) { tab = 3; render(); }
            else chooseReminder();
        });
        reminder.setTextColor(WHITE);
        reminder.setBackground(bg(GREEN,16));
        body.addView(reminder);
        gap(body,8);
        body.addView(note("Scegli un orario per tutti i ritiri o solo per alcuni materiali. L’avviso arriva sul dispositivo anche senza Internet."));
        secondPane();
        heading("Prossime esposizioni");
        LinearLayout group=card(); padding(group,9,7);
        LocalDate next=tomorrow;
        for(int i=0;i<4;i++) {
            next=data.after(next);
            if(next==null) {
                TextView end=note("Nessun altro ritiro in calendario. Controlla gli avvisi del tuo Comune."); padding(end,8,8);
                group.addView(end); break;
            }
            if(i!=0) {
                gap(group,4); View divider=new View(this); divider.setBackgroundColor(BORDER);
                LinearLayout.LayoutParams inset=new LinearLayout.LayoutParams(MATCH_PARENT,1); inset.setMargins(dp(8),0,dp(8),0);
                group.addView(divider,inset); gap(group,4);
            }
            LocalDate evening=next.minusDays(1);
            LinearLayout line=row(); padding(line,8,8); // Room for the focus ring.
            LinearLayout day=column(); day.setGravity(Gravity.CENTER);
            day.addView(small(evening.getMonth().getDisplayName(java.time.format.TextStyle.SHORT, IT),GREEN));
            day.addView(text(String.valueOf(evening.getDayOfMonth()),23,INK,true));
            line.addView(day,dp(largeLayout()?66:44),WRAP_CONTENT); space(line,12);
            LinearLayout content=column();
            String when=evening.equals(tomorrow)?"Domani sera":capital(evening.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, IT))+" sera";
            content.addView(text(when,15,INK,true)); gap(content,5);
            LinearLayout badges=badges(); chips(badges,next); content.addView(badges); flex(line,content);
            if (data.isCorrected(next)) content.addView(small("Correzione personale",GREEN));
            TextView arrow=text("›",24,MUTED,false); line.addView(arrow);
            line.setContentDescription(capital(DAY.format(evening)) + " sera, " + data.names(next)
                + (data.isCorrected(next) ? ", Correzione personale" : ""));
            action(line,()->selectEvening(evening));group.addView(line);
        }
        body.addView(group); gap(body,14);
        body.addView(note("Le date indicano la sera in cui esporre. Il ritiro è il giorno dopo."));
    }
    private LinearLayout queryCard(CalendarQuery.Result result) {
        LinearLayout card = card();
        card.setFocusable(true);
        card.setForeground(withFocusRing(this, null));
        card.setContentDescription(result.answer());
        card.addView(small(result.query().title, GREEN));
        gap(card, 6);
        card.addView(note(capital(DAY.format(result.day()))));
        gap(card, 8);
        if (result.kinds().isEmpty()) {
            card.addView(text(result.summary(), 20, INK, true));
        } else {
            LinearLayout badges = badges();
            chips(badges, result.pickup());
            card.addView(badges);
            if (!result.day().equals(result.pickup())) {
                gap(card, 8);
                card.addView(note("Ritiro " + DAY.format(result.pickup()) + "."));
            }
        }
        return card;
    }
    private String exposureNote() {
        return data.isMapello() ? EXPOSURE : "Verifica con il Comune gli orari di esposizione.";
    }

    private void calendarChanged() {
        data = CalendarData.get(this);
        Reminder.profileChanged(this);
        WasteWidget.refresh(this);
        PhoneCorrectionSync.publish(this);
        selected = today;
        shortcut = null;
        tab = 0;
        render();
    }

    private ImageView materialIcon(Kind kind, int color) {
        ImageView icon = image(switch (kind) {
            case CARTA -> R.drawable.material_paper;
            case ORGANICO -> R.drawable.leaf;
            case PLASTICA -> R.drawable.material_bottle;
            case VETRO -> R.drawable.material_glass;
            case RSU -> R.drawable.trash;
        });
        icon.setColorFilter(color);
        return icon;
    }

    /** Size against the measured day column, accounting for the rail, insets and system font scale. */
    private View materials(List<Kind> kinds, boolean active) {
        LinearLayout full = column(), compact = column();
        full.setGravity(Gravity.CENTER_HORIZONTAL);
        compact.setGravity(Gravity.CENTER_HORIZONTAL);
        int longestWord = 0;
        LinearLayout icons = null;
        for (int i = 0; i < kinds.size(); i++) {
            Kind kind = kinds.get(i);
            int color = active ? WHITE : kind.color;
            LinearLayout label = row();
            label.setGravity(Gravity.CENTER);
            padding(label,0,2);
            label.addView(materialIcon(kind,color),dp(16),dp(16));
            label.addView(new Space(this),dp(3),dp(3));
            TextView name = text(kind.label,13,color,true);
            name.setGravity(Gravity.CENTER);
            for (String word : kind.label.split(" ")) {
                longestWord = Math.max(longestWord, (int)Math.ceil(name.getPaint().measureText(word)));
            }
            label.addView(name, WRAP_CONTENT, WRAP_CONTENT);
            full.addView(label,WRAP_CONTENT,WRAP_CONTENT);
            if (i % 2 == 0) {
                icons = row();
                compact.addView(icons,WRAP_CONTENT,WRAP_CONTENT);
            }
            icons.addView(materialIcon(kind,color),dp(15),dp(15));
        }
        // Let names wrap at spaces. Stack the icon above the text before resorting to icons alone.
        final int minTextWidth = longestWord + dp(2);
        final int inlineWidth = minTextWidth + dp(16) + dp(3);
        return new FrameLayout(this) {
            {
                addView(full, new LayoutParams(MATCH_PARENT,WRAP_CONTENT));
                addView(compact, new LayoutParams(MATCH_PARENT,WRAP_CONTENT));
                setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            }
            @Override protected void onMeasure(int width, int height) {
                int available = MeasureSpec.getSize(width);
                boolean labels = available >= minTextWidth;
                int orientation = available >= inlineWidth ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL;
                for (int i=0; i<full.getChildCount(); i++) {
                    ((LinearLayout)full.getChildAt(i)).setOrientation(orientation);
                }
                full.setVisibility(labels ? VISIBLE : GONE);
                compact.setVisibility(labels ? GONE : VISIBLE);
                super.onMeasure(width, height);
            }
        };
    }

    private String eveningDescription(LocalDate date) {
        LocalDate pickup = date.plusDays(1);
        return capital(DAY.format(date)) + " sera, " + data.names(pickup)
            + (data.isCorrected(pickup) ? ", Correzione personale" : "");
    }

    private LinearLayout selectedDetail;
    private void selectEvening(LocalDate date) {
        selected=date;
        focusTarget=eveningDescription(date);
        tab=1;
        shortcut=null;
        render();
        LinearLayout detail=selectedDetail;
        if (root.isInTouchMode()) {
            detail.post(() -> detail.requestRectangleOnScreen(new Rect(0,0,detail.getWidth(),detail.getHeight())));
        }
    }

    private void calendar() {
        LinearLayout grid=card(); YearMonth month=YearMonth.from(selected);
        boolean wide = getResources().getBoolean(R.bool.rail);
        padding(grid,wide ? 12 : 4,12);
        LinearLayout header=row();
        TextView previous=button("‹",()->{selected=selected.minusMonths(1);render();});
        previous.setContentDescription("Mese precedente"); previous.setTextSize(25);
        header.addView(previous,dp(48),WRAP_CONTENT);
        TextView title=text(capital(MONTH.format(selected)),wide ? 24 : 19,INK,true); title.setGravity(Gravity.CENTER);
        flex(header,title);
        TextView following=button("›",()->{selected=selected.plusMonths(1);render();});
        following.setContentDescription("Mese successivo"); following.setTextSize(25);
        header.addView(following,dp(48),WRAP_CONTENT);
        grid.addView(header);
        TextView hint=note("Cosa esporre la sera · Seleziona un giorno per i dettagli");
        hint.setGravity(Gravity.CENTER);
        padding(hint,8,10);
        grid.addView(hint);
        int detailPosition = grid.getChildCount();
        LinearLayout weekdays=row();
        String[] labels = wide && !largeLayout() ? new String[]{"Lun","Mar","Mer","Gio","Ven","Sab","Dom"}
            : new String[]{"L","M","M","G","V","S","D"};
        for (String label: labels) {
            TextView t=small(label,MUTED); t.setGravity(Gravity.CENTER); flex(weekdays,t);
        }
        grid.addView(weekdays); gap(grid,6);
        int start=month.atDay(1).getDayOfWeek().getValue()-1;
        for(int week=0;week<start+month.lengthOfMonth();week+=7) {
            LinearLayout cells=row();
            for(int col=0;col<7;col++) {
                int n=week+col-start+1;
                if(n<1||n>month.lengthOfMonth()) { flex(cells,new Space(this)); continue; }
                LocalDate date=month.atDay(n); boolean active=selected.equals(date);
                LocalDate pickup = date.plusDays(1);
                LinearLayout cell=column();
                cell.setGravity(Gravity.CENTER);
                cell.setMinimumHeight(dp(wide ? 72 : 54));
                padding(cell,0,4);
                boolean isToday = date.equals(today);
                List<Kind> kinds = data.on(pickup);
                if (active) cell.setBackground(bg(GREEN,12));
                else if (isToday) cell.setBackground(bg(MIST,12));
                cell.addView(text(""+n,wide ? 19 : 16,active?WHITE:INK,active||isToday||!kinds.isEmpty()),WRAP_CONTENT,WRAP_CONTENT);
                if (!kinds.isEmpty()) {
                    gap(cell,3);
                    cell.addView(materials(kinds,active));
                }
                cell.setContentDescription(eveningDescription(date));
                cell.setSelected(active);
                action(cell,()->selectEvening(date));
                flex(cells,cell);
            }
            grid.addView(cells);
            if (week+7 < start+month.lengthOfMonth()) {
                View line=new View(this);
                line.setBackgroundColor(BORDER);
                grid.addView(line,MATCH_PARENT,dp(1));
            }
        }
        LinearLayout detail=card();
        selectedDetail=detail;
        LocalDate pickup=selected.plusDays(1);
        boolean acrossYears = pickup.getYear()!=selected.getYear();
        String evening = DAY.format(selected) + (acrossYears ? " " + selected.getYear() : "") + " sera";
        String morning = DAY.format(pickup) + (acrossYears ? " " + pickup.getYear() : "");
        detail.addView(text(capital(evening),16,GREEN,true));
        gap(detail,4);
        boolean empty = data.on(pickup).isEmpty();
        String outcome = !data.covers(pickup) ? "Calendario non disponibile per "
            : empty ? "Nessun ritiro " : "Ritiro ";
        detail.addView(note(outcome + morning));
        gap(detail,8);
        if (data.isCorrected(pickup)) {
            detail.addView(small("Correzione personale",GREEN));
            gap(detail,8);
        }
        if (empty && data.covers(pickup)) detail.addView(text("Niente da esporre",18,INK,true));
        if (!empty) {
            LinearLayout badges=badges(); chips(badges,pickup); detail.addView(badges); gap(detail,8);
            detail.addView(note(exposureNote()));
        }
        boolean tablet = tabletNavigation();
        TextView correct = data.covers(pickup)
            ? button("Correggi sul mio dispositivo", () -> chooseCorrection(pickup)) : null;
        TextView back = !selected.equals(today) ? button("Torna a oggi", () -> selectEvening(today)) : null;
        if (tablet) {
            detail.setBackground(bg(MIST,16));
            if (correct != null || back != null) {
                var controls = row();
                controls.setGravity(Gravity.CENTER);
                for (var control : new TextView[]{back,correct}) {
                    if (control == null) continue;
                    if (controls.getChildCount()>0) space(controls,10);
                    control.setBackground(bg(WHITE,16));
                    flex(controls,control);
                }
                gap(detail,10);
                detail.addView(controls);
            }
            grid.addView(detail,detailPosition);
        }
        body.addView(grid); gap(body,12);
        if (!tablet) {
            body.addView(detail); gap(body,12);
            if (correct != null) { body.addView(correct); gap(body,8); }
        }
        if (data.isCorrected(pickup)) {
            body.addView(button("Ripristina il calendario originale", () -> confirmRestore(pickup)));
            gap(body,8);
            body.addView(button("Segnala l’errore via email  ↗", () -> reportCorrection(pickup)));
            gap(body,8);
        }
        if (!tablet && back != null) body.addView(back);
        int year = CalendarExport.yearOfPickup(selected);
        gap(body,12);
        if (CalendarExport.hasPickups(data, year)) {
            body.addView(button("Salva le esposizioni per i ritiri del " + year, () -> exportCalendar(year)));
            gap(body,8);
            body.addView(note("Apri il file per aggiungere al calendario le sere prima dei ritiri del " + year + "."));
        } else {
            body.addView(note("Nessun ritiro disponibile per il " + year + ". Scegli un altro anno per esportare le date."));
        }
    }

    private String pickupLabel(LocalDate pickup) {
        return DAY.format(pickup) + " " + pickup.getYear();
    }

    private void chooseCorrection(LocalDate pickup) {
        Kind[] kinds = Kind.values();
        String[] options = new String[kinds.length + 1];
        boolean[] chosen = new boolean[options.length];
        for (int i = 0; i < kinds.length; i++) {
            options[i] = kinds[i].label;
            chosen[i] = data.on(pickup).contains(kinds[i]);
        }
        int noCollection = kinds.length;
        options[noCollection] = "Nessun ritiro";
        chosen[noCollection] = data.on(pickup).isEmpty();

        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("Data ritiro · " + pickupLabel(pickup))
            .setMultiChoiceItems(options, chosen, (list, choice, checked) -> {
                if (!checked) return;
                ListView checks = ((AlertDialog) list).getListView();
                if (choice == noCollection) {
                    for (int i = 0; i < kinds.length; i++) {
                        chosen[i] = false;
                        checks.setItemChecked(i, false);
                    }
                } else {
                    chosen[noCollection] = false;
                    checks.setItemChecked(noCollection, false);
                }
            })
            .setNegativeButton("Annulla", null)
            .setPositiveButton("Continua", null)
            .show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            List<Kind> materials = new ArrayList<>();
            for (int i = 0; i < kinds.length; i++) if (chosen[i]) materials.add(kinds[i]);
            if (materials.isEmpty() && !chosen[noCollection]) {
                Toast.makeText(this, "Scegli un materiale oppure Nessun ritiro.", Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.dismiss();
            confirmCorrection(pickup, materials);
        });
    }

    private void confirmCorrection(LocalDate pickup, List<Kind> materials) {
        String details = "Data ritiro: " + pickupLabel(pickup)
            + "\nSera di esposizione: " + pickupLabel(pickup.minusDays(1))
            + "\n\nPrima: " + materialNames(data.on(pickup))
            + "\nDopo: " + materialNames(materials)
            + "\n\n" + PhoneCorrectionSync.SAVE_NOTE;
        new AlertDialog.Builder(this).setTitle("Salvare la correzione personale?").setMessage(details)
            .setNegativeButton("Annulla", null)
            .setPositiveButton("Salva sul dispositivo", (dialog, button) -> applyCorrection(pickup, materials)).show();
    }

    private void confirmRestore(LocalDate pickup) {
        new AlertDialog.Builder(this).setTitle("Ripristinare il calendario originale?")
            .setMessage("Data ritiro: " + pickupLabel(pickup) + "\n" + materialNames(data.originalOn(pickup))
                + "\n\n" + PhoneCorrectionSync.RESTORE_NOTE)
            .setNegativeButton("Annulla", null)
            .setPositiveButton("Ripristina", (dialog, button) -> applyCorrection(pickup, null)).show();
    }

    private void applyCorrection(LocalDate pickup, List<Kind> materials) {
        data = CalendarData.saveCorrection(this, pickup, materials);
        Reminder.calendarChanged(this, pickup);
        WasteWidget.refresh(this);
        PhoneCorrectionSync.publish(this);
        render();
    }

    private void reportCorrection(LocalDate pickup) {
        String subject = "Eco Mapello · segnalazione ritiro " + pickup;
        String details = "Comune: " + data.municipality() + "\nData ritiro: " + pickup + "\nCalendario originale: " + materialNames(data.originalOn(pickup))
            + "\nCorrezione personale: " + materialNames(data.on(pickup)) + "\n\nMotivo della segnalazione: ";
        composeSupportEmail(subject,details);
    }

    void composeSupportEmail(String subject,String details) {
        Uri draft = Uri.parse("mailto:" + SUPPORT_EMAIL + "?subject=" + Uri.encode(subject) + "&body=" + Uri.encode(details));
        try { startActivity(new Intent(Intent.ACTION_SENDTO,draft)); }
        catch (ActivityNotFoundException | SecurityException e) {
            new AlertDialog.Builder(this).setTitle("App email non disponibile")
                .setMessage("Puoi inviare la segnalazione a " + SUPPORT_EMAIL + ".")
                .setPositiveButton("Chiudi",null).show();
        }
    }

    private void exportCalendar(int year) {
        // Keep the requested year even if the date changes while the system picker is open.
        exportYear = year;
        exportProfile = data.profileKey();
        Intent pickFile = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/calendar").putExtra(Intent.EXTRA_TITLE, CalendarExport.fileName(data, year));
        try { startActivityForResult(pickFile, EXPORT_CALENDAR); }
        catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Nessuna app trovata per salvare il file.", Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent result) {
        super.onActivityResult(requestCode, resultCode, result);
        if (Calendars.handleResult(this, requestCode, resultCode, result, this::calendarChanged)) return;
        if (requestCode == SEARCH_LABEL) {
            String code = resultCode == RESULT_OK && result != null
                    ? result.getStringExtra(ObjectCameraActivity.QUERY) : null;
            String feedback = resultCode == RESULT_CANCELED ? null : "Testo non leggibile. Avvicinati ai codici o scrivili qui.";
            if (resultCode == ObjectCameraActivity.UNAVAILABLE) feedback = "Fotocamera non disponibile. Scrivi il codice.";
            String draft = labelDraft;
            labelDraft = "";
            if (code != null) {
                draft += (draft.isEmpty() ? "" : "\n") + code;
                feedback = "Verifica ogni codice e le avvertenze sull’etichetta. La fotocamera legge un solo codice alla volta.";
            }
            reviewLabel(draft,feedback);
            return;
        }
        if (requestCode == SEARCH_CAMERA) {
            if (resultCode == ObjectCameraActivity.UNAVAILABLE) {
                cameraMessage("Fotocamera non disponibile. Puoi cercare per nome.");
            } else if (resultCode == RESULT_OK && result != null) {
                confirmObject(result.getStringExtra(ObjectCameraActivity.QUERY));
            }
            return;
        }
        if (requestCode == SEARCH_VOICE) {
            if (resultCode != RESULT_OK || result == null) return;
            var phrases = result.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            String spoken = GuideSearch.spokenQuery(phrases == null || phrases.isEmpty() ? null : phrases.get(0));
            if (spoken.isEmpty()) {
                Toast.makeText(this, "Non ho capito. Prova a dire il nome dell’oggetto.", Toast.LENGTH_SHORT).show();
                return;
            }
            guideQuery = spoken;
            tab = 2;
            render();
            return;
        }
        if (requestCode != EXPORT_CALENDAR || resultCode != RESULT_OK || result == null || result.getData() == null) return;
        if (!data.profileKey().equals(exportProfile) || !CalendarExport.hasPickups(data,exportYear)) {
            Toast.makeText(this, "Calendario cambiato. Seleziona di nuovo le date da salvare.", Toast.LENGTH_LONG).show();
            return;
        }
        try (var stream = getContentResolver().openOutputStream(result.getData(), "wt")) {
            if (stream == null) throw new IOException("File non disponibile");
            try (var writer = new OutputStreamWriter(stream, StandardCharsets.UTF_8)) {
                CalendarExport.write(writer, data, exportYear, Instant.now());
            }
            Toast.makeText(this, "Date salvate. Apri il file per aggiungerle al calendario.", Toast.LENGTH_LONG).show();
        } catch (IOException | SecurityException e) {
            Toast.makeText(this, "Date non salvate. Riprova scegliendo un’altra cartella.", Toast.LENGTH_LONG).show();
        }
    }
    private void footer() {
        secondPane();
        gap(body,22);
        View divider = new View(this);
        divider.setBackgroundColor(BORDER);
        body.addView(divider, MATCH_PARENT, dp(1));
        gap(body,14);
        LinearLayout footer=readableColumn(this);
        footer.addView(text("App non ufficiale",13,INK,true));
        gap(footer,4);
        footer.addView(text("Progetto di Itera Labs, senza affiliazione con il Comune di Mapello o Silea. "
            + "I dati hanno solo scopo informativo. Per festività, scioperi e variazioni straordinarie fa fede il calendario ufficiale. "
            + "Itera Labs non si assume responsabilità per mancate raccolte o eventuali sanzioni.",13,MUTED,false));
        if (data.imported()) {
            gap(footer,6);
            footer.addView(text("Date importate per " + data.municipality() + ". Verifica le variazioni con il tuo Comune.",13,MUTED,false));
        } else {
            int year = CalendarExport.yearOfPickup(tab == 1 ? selected : today);
            String url = switch (year) {
                case 2025 -> "https://www.comune.mapello.bg.it/export/sites/default/.galleries/documenti/Notiziari/EcoCalendario-2025.pdf";
                case 2026, 2027 -> "https://www.sileaspa.it/wp-content/uploads/"+(year-1)+"/12/Mapello-ecocalendario"+(year%100)+"_web.pdf";
                default -> "https://www.sileaspa.it/raccolte-differenziate/calendario-raccolta-rifiuti/";
            };
            String source = year == 2025 ? "Comune di Mapello" : "Silea";
            String title = url.endsWith(".pdf") ? "PDF ufficiale "+source+" "+year+" ↗" : "Calendari Silea ↗";
            TextView link = button(title, () -> open(url));
            link.setTextSize(14);
            link.setBackground(null);
            footer.addView(link);
        }
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
        params.gravity=Gravity.CENTER_HORIZONTAL;
        body.addView(footer,params);
    }
    private void open(String url) {
        openExternal(this, url);
    }
    static void openExternal(Context context, String url) {
        try { context.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))); }
        catch(ActivityNotFoundException e) {Toast.makeText(context,"Nessuna app disponibile per aprire il link.",Toast.LENGTH_LONG).show();}
    }
    private void dictate() {
        Intent voice = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT")
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Quale oggetto devi buttare?");
        try { startActivityForResult(voice, SEARCH_VOICE); }
        catch (ActivityNotFoundException | SecurityException ex) {
            Toast.makeText(this, "Dettatura non disponibile. Scrivi il nome dell’oggetto.", Toast.LENGTH_LONG).show();
        }
    }

    private void cameraMessage(String message) {
        Toast.makeText(this,message,Toast.LENGTH_LONG).show();
    }

    private void reviewLabel(String draft,String feedback) {
        LabelReview.edit(this,draft,feedback,hasRearCamera() ? text -> {
            labelDraft = text;
            startScanner(SEARCH_LABEL);
        } : null);
    }

    private void scanObject() { startScanner(SEARCH_CAMERA); }
    private void startScanner(int request) {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA},request);
            return;
        }
        startActivityForResult(new Intent(this,ObjectCameraActivity.class)
                .putExtra(ObjectCameraActivity.LABEL,request==SEARCH_LABEL),request);
    }

    void confirmObject(String query) {
        if (guideItems == null) guideItems = GuideSearch.load(this);
        List<GuideSearch.Item> items = query == null ? Collections.emptyList() : GuideSearch.matches(guideItems,query);
        if (items.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("Oggetto non riconosciuto")
                .setMessage("Prova con un solo oggetto ben illuminato o cercalo per nome.")
                .setPositiveButton("Riprova",(d,i) -> scanObject())
                .setNegativeButton("Cerca per nome",null).show();
            return;
        }
        String[] titles = new String[items.size()];
        for (int i=0; i<items.size(); i++) titles[i]=items.get(i).title();
        new AlertDialog.Builder(this).setTitle("Verifica il suggerimento dell’IA. Quale oggetto hai?")
            .setItems(titles,(d,i) -> openGuideItem(items.get(i)))
            .setNegativeButton("Nessuno di questi",null).show();
    }

    void openGuideItem(GuideSearch.Item item) {
        guideQuery = item.title();
        tab = 2;
        render();
    }

    private void guide() {
        if (!data.isMapello()) {
            body.addView(note("La guida riguarda Mapello. Per " + data.municipality() + " verifica le indicazioni locali."));
            gap(body,8);
        }
        body.addView(text("Dove lo butto?",27,INK,true)); gap(body,6); body.addView(note("Cerca in italiano o in inglese. Per esempio, «Dove butto il vasetto di yogurt?»")); gap(body,16);
        if (guideItems == null) guideItems = GuideSearch.load(this);
        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setMinHeight(dp(48));
        search.setHint("Cerca un oggetto");
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        search.setText(guideQuery);
        body.addView(search,MATCH_PARENT,WRAP_CONTENT);
        gap(body,8);
        body.addView(button("Cerca con la voce", this::dictate));
        gap(body,5);
        body.addView(note("La dettatura usa il servizio del dispositivo, che potrebbe elaborare la voce online."));
        if (hasRearCamera()) {
            gap(body,10);
            body.addView(button("Riconosci con la fotocamera",this::scanObject));
            gap(body,5);
            body.addView(note("L’IA analizza un’immagine sul dispositivo, senza salvarla o inviarla. Può sbagliare. Verifica materiale e condizioni."));
        }
        gap(body,10);
        body.addView(button(hasRearCamera() ? "Leggi l’etichetta" : "Cerca per etichetta",() -> reviewLabel("",null)));
        gap(body,5);
        body.addView(note(hasRearCamera() ? "Fotografa un codice alla volta o scrivi i codici. Controlla il testo per sapere dove buttare ogni parte a Mapello, anche offline."
                : "Scrivi i codici o i materiali e controlla i suggerimenti per ogni componente."));
        LinearLayout results = column();
        results.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(results);
        updateGuideResults(results,search);
        secondPane();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                guideQuery = value.toString();
                updateGuideResults(results,search);
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        gap(body,12);
        for(Kind kind:Kind.values()) {
            LinearLayout panel=card(); LinearLayout line=row();
            line.addView(materialIcon(kind,kind.color),dp(22),dp(22));
            space(line,12); flex(line,text(kind.title,17,INK,true));
            TextView indicator=text("+",23,GREEN,false); line.addView(indicator); panel.addView(line);
            LinearLayout content=column(); gap(content,12); content.addView(note(kind.yes)); gap(content,12);
            content.addView(small("Da separare",kind.color)); gap(content,5); content.addView(note(kind.no)); content.setVisibility(View.GONE);
            panel.addView(content);
            line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            panel.setContentDescription(kind.title + ", Mostra indicazioni");
            action(panel,()->{
                boolean expand=content.getVisibility()==View.GONE;
                indicator.setText(expand?"−":"+");
                content.setVisibility(expand?View.VISIBLE:View.GONE);
                panel.setContentDescription(kind.title + (expand ? ", Nascondi indicazioni" : ", Mostra indicazioni"));
            });
            body.addView(panel); gap(body,9);
        }
        if (!data.isMapello()) return;
        heading("Centro di raccolta");
        body.addView(note("Via Giulio Natta, Mapello. Per le famiglie serve la tessera sanitaria. Consulta il calendario Silea per gli orari e le eccezioni festive."));
    }

    private void updateGuideResults(LinearLayout results, EditText search) {
        results.removeAllViews();
        if (guideQuery.trim().isEmpty()) return;
        GuideSearch.Result found = GuideSearch.search(guideItems, guideQuery);
        if (!found.suggestions().isEmpty()) {
            gap(results,12);
            results.addView(text("Intendevi questo?",16,INK,true));
            for (GuideSearch.Item suggestion : found.suggestions()) {
                gap(results,8);
                results.addView(button(suggestion.title(), () -> {
                    search.setText(suggestion.title());
                    search.setSelection(search.length());
                }));
            }
            return;
        }
        List<GuideSearch.Item> matches = found.matches();
        gap(results,12);
        if (matches.isEmpty()) {
            results.addView(note("Nessuna corrispondenza. Prova con un altro nome o verifica le indicazioni del Comune."));
            return;
        }
        if (matches.size() > 1) results.addView(note("Più oggetti possibili. Controlla il materiale e le condizioni."));
        for (GuideSearch.Item item : matches) {
            gap(results,8);
            LinearLayout result = card();
            result.addView(text(item.title(),17,INK,true));
            gap(result,5);
            result.addView(note("Dove va: " + item.destination()));
            results.addView(result);
        }
    }

    private void settings() {
        boolean widgets = !(this instanceof AlertsActivity) && getPackageManager().hasSystemFeature(PackageManager.FEATURE_APP_WIDGETS);
        body.addView(text(widgets ? "Promemoria e widget" : "Promemoria",25,INK,true)); gap(body,12);
        List<ReminderRules.Rule> rules = Reminder.rules(this);
        if (rules.isEmpty()) body.addView(text("Promemoria disattivati",17,INK,true));
        if (!notificationsAllowed) {
            body.addView(button("Notifiche bloccate · Impostazioni",this::openNotificationSettings));
        }
        gap(body,8);
        body.addView(note("Scegli a che ora ricevere il promemoria il giorno prima del ritiro, in ora italiana. La notifica può arrivare con un po’ di ritardo."));
        gap(body,8);
        body.addView(note("Puoi avere più promemoria al giorno, per tutti i materiali o per uno solo. Se scegli un orario per un materiale, per quel materiale vale solo quello."));
        gap(body,8); body.addView(note(exposureNote()));
        for (ReminderRules.Rule rule : rules) {
            gap(body,12);
            LinearLayout reminder = card();
            reminder.addView(text(rule.label() + " · " + rule.time(),17,INK,true));
            gap(reminder,8);
            LinearLayout actions = row();
            TextView edit = button("Cambia orario", () -> pickTime(rule.material(), rule.time()));
            edit.setContentDescription("Cambia le " + rule.time() + " per " + rule.label());
            actions.addView(edit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            ImageView remove = image(R.drawable.trash);
            remove.setScaleType(ImageView.ScaleType.CENTER);
            remove.setBackground(bg(MIST,16));
            action(remove, () -> {
                Reminder.set(this, rule.material(), rule.time(), null);
                focusTarget = "+ Aggiungi promemoria"; // The removed row is gone; keep D-pad focus in the list.
                render();
            });
            remove.setContentDescription("Rimuovi le " + rule.time() + " per " + rule.label());
            LinearLayout.LayoutParams square = new LinearLayout.LayoutParams(dp(48), dp(48));
            square.leftMargin = dp(8);
            actions.addView(remove, square);
            reminder.addView(actions);
            body.addView(reminder);
        }
        gap(body,12); body.addView(button("+ Aggiungi promemoria", this::chooseReminder));
        if (this instanceof AlertsActivity) return;
        AppWidgetManager manager=AppWidgetManager.getInstance(this);
        if (widgets && manager != null) {
            gap(body,12);
            if(manager.isRequestPinAppWidgetSupported()) {
                body.addView(button("Aggiungi widget alla Home", () -> {
                    Class<?>[] providers = {WasteWidget.class, CompactWidget.class, WeekWidget.class};
                    new AlertDialog.Builder(this).setTitle("Scegli il widget")
                        .setItems(new String[]{"Stasera · 4 × 2", "Compatto · 2 × 2", "Settimana · 4 × 3"},
                            (dialog, index) -> {
                                if (!manager.requestPinAppWidget(new ComponentName(this, providers[index]),null,null))
                                    Toast.makeText(this,"Aggiungi il widget dal menu della Home.",Toast.LENGTH_LONG).show();
                            }).setNegativeButton("Annulla", null).show();
                }));
            } else body.addView(note("Tieni premuta la schermata Home, scegli Widget e cerca Eco Calendario."));
        }
        secondPane();
        heading("Calendario attivo");
        body.addView(note(data.municipality() + (data.imported() ? " · File importato" : " · Incluso nell’app")));
        gap(body,10);
        body.addView(button("Gestisci calendari", () -> Calendars.show(this, this::calendarChanged)));
        gap(body,10);
        body.addView(button("Scarica calendario di Mapello ↗", () -> open("https://eco.iteralabs.io/download/eco-mapello.csv")));
        gap(body,6);
        body.addView(note("Dopo il download scegli Gestisci calendari e importa il file CSV. Puoi sempre tornare al calendario incluso."));
        heading("Accessibilità");
        Switch readable = new Switch(this);
        readable.setText("Modalità leggibile");
        readable.setMinHeight(dp(48));
        readable.setForeground(withFocusRing(this, null));
        readable.setChecked(ReadableMode.enabled(this));
        readable.setOnCheckedChangeListener((control, enabled) -> { ReadableMode.set(this, enabled); recreate(); });
        // Padding clears the focus ring off the text; negative margins keep the text aligned.
        padding(readable,8,0);
        LinearLayout.LayoutParams outset=new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
        outset.setMargins(-dp(8),0,-dp(8),0);
        body.addView(readable,outset);
        body.addView(note("Ingrandisce i testi dell’app. Se nelle impostazioni hai già scelto testi più grandi, restano così."));
        if (!television()) {
            heading("Assistenti IA");
            body.addView(note("Per ricevere avvisi da Dot, Muse o altri assistenti servono attività programmate. La richiesta usa solo i calendari pubblici."));
            body.addView(button("Prepara la richiesta sul sito ↗", () -> open("https://eco.iteralabs.io/assistenti/#" + Towns.selected(this))));
        }
        heading("Privacy");
        body.addView(button("Leggi l’informativa sulla privacy", () -> startActivity(new Intent(this, PrivacyActivity.class))));
        gap(body,10); body.addView(note("L’informativa si legge anche senza Internet. I link alle fonti e ai contatti sono facoltativi e aprono il browser o l’app email."));
        gap(body,10); body.addView(button("Avvisi open source", () -> startActivity(
            new Intent(this, PrivacyActivity.class).putExtra(PrivacyPolicy.SHOW_NOTICES, true))));
        heading("Eco Calendario · " + BuildConfig.VERSION_NAME);
        body.addView(note("Itera Labs Srl · Via Torquato Tasso 21, 95024 Acireale (CT) · P. IVA 06206550870")); gap(body,8);
        body.addView(note("Contiene i calendari dal 2025 al 2027. Fonte 2027: Silea. Per eventuali variazioni consulta sempre la fonte ufficiale. Puoi importare nuovi calendari da un file CSV."));
        gap(body,12);
        body.addView(button(SUPPORT_EMAIL + " · app email  ↗", () -> open("mailto:" + SUPPORT_EMAIL)));
    }
    private void chooseReminder() {
        List<Kind> options = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        options.add(null); labels.add("Tutti i materiali");
        for (Kind kind : Kind.values()) {
            options.add(kind);
            labels.add(kind.label);
        }
        new AlertDialog.Builder(this).setTitle("Per quale materiale?")
            .setItems(labels.toArray(new String[0]), (dialog, selected) -> pickTime(options.get(selected), null))
            .setNegativeButton("Annulla", null).show();
    }
    private void pickTime(Kind material, LocalTime previous) {
        LocalTime initial=previous == null ? LocalTime.of(20,0) : previous;
        new TimePickerDialog(new ContextThemeWrapper(this, R.style.TimeInput),(view,h,m)->{
            requestedTime=LocalTime.of(h,m);
            requestedPrevious=previous;
            requestedMaterial=material;
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1);
            } else saveRequested();
        },initial.getHour(), initial.getMinute(),true).show();
    }
    private void openNotificationSettings() {
        ReminderCenterActivity.notificationSettings(this, Reminder.CHANNEL);
    }
    private void saveRequested() {
        if(!Reminder.notificationsAllowed(this)) {
            new AlertDialog.Builder(this).setTitle("Notifiche bloccate").setMessage("Consenti le notifiche nelle impostazioni del dispositivo, poi scegli di nuovo l’orario.")
                .setNegativeButton("Chiudi",null).setPositiveButton("Impostazioni",(d,i)->openNotificationSettings()).show();
        } else if(requestedTime!=null) {
            Reminder.set(this,requestedMaterial,requestedPrevious,requestedTime); render();
        }
        requestedTime=null;
        requestedPrevious=null;
        requestedMaterial=null;
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if (code == TownPicker.LOCATION) { TownPicker.permissionResult(this); return; }
        if (code == SEARCH_CAMERA || code == SEARCH_LABEL) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) startScanner(code);
            else if (code == SEARCH_LABEL) {
                reviewLabel(labelDraft,"Accesso negato. Scrivi il codice.");
                labelDraft = "";
            } else cameraMessage("Accesso negato. Cerca per nome.");
        }
        if(code==1) saveRequested();
    }
}
