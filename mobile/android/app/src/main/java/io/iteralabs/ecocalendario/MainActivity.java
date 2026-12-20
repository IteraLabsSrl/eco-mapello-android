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
import android.provider.Settings;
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

public final class MainActivity extends Activity {
    private static final int PAPER=0xFFFAF9F3, INK=0xFF152F2C, MUTED=0xFF546E68,
        GREEN=0xFF075E54, LIME=0xFFD8F68C, MIST=0xFFE6F1EC, WHITE=Color.WHITE, BORDER=0xFFE1E7DE;
    private static final String[] TABS = {"Oggi", "Calendario", "Guida", "Altro"};
    private static final int[] NAV = {R.drawable.home, R.drawable.calendar, R.drawable.book, R.drawable.more};
    private static final String QUERY_ACTION = "io.iteralabs.ecocalendario.";
    private static final String SUPPORT_EMAIL = "info@iteralabs.io";
    private static final String CORRECTION_EMAIL = "support@iteralabs.io";
    private static final String EXPOSURE = "Esposizione consigliata dalle 20:00 della sera prima alle 05:30 del ritiro.";
    private static final int EXPORT_CALENDAR = 2;
    private static final int MAX_WIDTH = 640;
    private CalendarData data;
    private LocalDate today, selected;
    private int tab;
    private CalendarQuery shortcut;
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
        data = CalendarData.get(this);
        today = LocalDate.now(ROME);
        selected = today;
        if (state != null) {
            tab = state.getInt("tab");
            selected = LocalDate.parse(state.getString("date"));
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
        }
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

    private CalendarQuery shortcutFrom(Intent intent) {
        String action = intent.getAction();
        return action != null && action.startsWith(QUERY_ACTION)
            ? CalendarQuery.fromId(action.substring(QUERY_ACTION.length()))
            : null;
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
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
        out.putString("date", selected.toString());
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
        }
    }
    private void watchMidnight() {
        handler.removeCallbacks(rollover);
        handler.postDelayed(rollover, Math.max(1000, Duration.between(Instant.now(), today.plusDays(1).atStartOfDay(ROME)).toMillis()+100));
    }
    @Override protected void onResume() {
        super.onResume();
        PhoneCorrectionSync.publish(this);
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
    private void header() {
        LinearLayout h=row(); padding(h,20,14);
        ImageView mark=image(R.drawable.icon); mark.setBackground(bg(GREEN,12)); mark.setClipToOutline(true);
        h.addView(mark,dp(40),dp(40)); space(h,10);
        LinearLayout name=column(); name.addView(text("Eco Mapello",21,INK,true));
        if (tab == 0) { gap(name,2); name.addView(text("App non ufficiale",12,MUTED,false)); }
        flex(h,name);
        root.addView(h);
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
        int max = Math.round(MAX_WIDTH * context.getResources().getDisplayMetrics().density);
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
        LinearLayout column=readableColumn(this);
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
    private void render() {
        String focus = focusTarget != null ? focusTarget : focusKey(root.findFocus());
        focusTarget = null;
        notificationsAllowed = Reminder.notificationsAllowed(this);
        root.removeAllViews(); header();
        // Tablets and TVs get a side rail; the widest windows also get two panes that scroll on their own.
        boolean rail = getResources().getBoolean(R.bool.rail);
        LinearLayout area = root, navigation = column();
        if (rail) {
            area = new LinearLayout(this) {
                @Override public View focusSearch(View focused, int direction) {
                    return columnFocus(this, focused, direction, super.focusSearch(focused, direction));
                }
            };
            root.addView(area, new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
            ScrollView scroll = new ScrollView(this); // Large fonts on short windows.
            scroll.addView(navigation);
            area.addView(scroll, WRAP_CONTENT, MATCH_PARENT);
            View line=new View(this); line.setBackgroundColor(BORDER); area.addView(line,dp(1),MATCH_PARENT);
        }
        body = pane(area);
        second = getResources().getBoolean(R.bool.two_panes) ? pane(area) : null;
        switch (tab) {
            case 0 -> home();
            case 1 -> calendar();
            case 2 -> guide();
            case 3 -> settings();
        }
        if (!rail) {
            View line=new View(this); line.setBackgroundColor(BORDER); root.addView(line,MATCH_PARENT,dp(1));
            root.addView(navigation);
        }
        View tabItem = null;
        LinearLayout nav = rail ? column() : row();
        padding(nav,rail?12:5,rail?8:4);
        navigation.addView(nav);
        for (int i=0;i<TABS.length;i++) {
            if (!rail && largeLayout() && i == 2) {
                nav = row();
                padding(nav,5,4);
                navigation.addView(nav);
            }
            final int page=i;
            LinearLayout item=column(); item.setGravity(Gravity.CENTER); padding(item,rail?10:0,6);
            int color=tab==i?GREEN:MUTED;
            if (tab==i) item.setBackground(bg(MIST,18));
            ImageView icon=image(NAV[i]); icon.setColorFilter(color);
            item.addView(icon,dp(23),dp(23)); gap(item,4);
            item.addView(text(TABS[i],12,color,tab==i),WRAP_CONTENT,WRAP_CONTENT); item.setSelected(tab==i);
            item.setContentDescription(TABS[i]);
            if (tab == i) tabItem = item;
            action(item,()->{tab=page; shortcut=null; render();});
            if (rail) {
                // Margins, not spacers: a wrapping column sizes to its match-parent children only if all are.
                LinearLayout.LayoutParams stacked=new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
                stacked.bottomMargin=dp(8); nav.addView(item,stacked);
            } else flex(nav,item);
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
    private void home() {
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
        String title=has?data.names(tomorrow):"Stasera riposo";
        if (!data.covers(tomorrow)) title="Date da verificare";
        TextView big=text(title,29,WHITE,true); big.setMaxWidth(dp(246));
        info.addView(big,WRAP_CONTENT,WRAP_CONTENT); gap(info,7);
        TextView sub=text(has?"Esponi stasera. Ritiro\n"+DAY.format(tomorrow)+".":data.covers(tomorrow)?"Niente da esporre per domani.":"Consulta la fonte ufficiale.",15,WHITE,false);
        sub.setMaxWidth(dp(210)); info.addView(sub,WRAP_CONTENT,WRAP_CONTENT);
        if (data.isCorrected(tomorrow)) {
            gap(info,8);
            info.addView(small("Correzione personale",LIME));
        }
        info.setMinimumHeight(dp(218)); hero.addView(info,MATCH_PARENT,WRAP_CONTENT); body.addView(hero);
        LinearLayout first = body;
        secondPane();
        heading("Prossime esposizioni");
        LinearLayout group=card(); padding(group,9,7);
        LocalDate next=tomorrow;
        for(int i=0;i<4;i++) {
            next=data.after(next);
            if(next==null) {
                TextView end=note("Non ci sono altri ritiri pubblicati. Consulta Silea per gli aggiornamenti."); padding(end,8,8);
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
            action(line,()->{selected=evening;tab=1;render();});group.addView(line);
        }
        body.addView(group); gap(body,14);
        boolean hasReminders = !Reminder.rules(this).isEmpty();
        body.addView(button(hasReminders ? "Gestisci promemoria" : "Attiva un promemoria", () -> { tab=3; render(); }));
        gap(body,16); body.addView(note("Le date indicano la sera in cui esporre. Il ritiro è il giorno dopo."));
        body = first;
        heading("Raccolta ed esposizione");
        LinearLayout queries = card();
        for (CalendarQuery query : CalendarQuery.values()) {
            if (query != CalendarQuery.PICKUP_TODAY) gap(queries, 6);
            queries.addView(button(query.title, () -> {
                shortcut = query;
                focusTarget = query.resolve(data, today).answer();
                render();
            }));
        }
        body.addView(queries);
        gap(body,14);
        LinearLayout voice = card();
        voice.addView(text("Assistenti vocali",16,INK,true));
        gap(voice,6);
        voice.addView(note("Aggiungi l’esposizione al tuo calendario Google principale e attiva i risultati personali su Google Nest. Poi chiedi «Hey Google, quali sono i miei impegni di oggi?»."));
        gap(voice,6);
        voice.addView(note("Le modifiche nell’app non aggiornano gli eventi già creati. La skill Alexa per Eco Mapello è in preparazione."));
        voice.setFocusable(true);
        voice.setForeground(withFocusRing(this, null));
        body.addView(voice);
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
    private void calendar() {
        LinearLayout grid=card(); YearMonth month=YearMonth.from(selected);
        LinearLayout header=row();
        TextView previous=button("‹",()->{selected=selected.minusMonths(1);render();});
        previous.setContentDescription("Mese precedente"); previous.setTextSize(25);
        header.addView(previous,dp(46),dp(48));
        TextView title=text(capital(MONTH.format(selected)),19,INK,true); title.setGravity(Gravity.CENTER);
        flex(header,title);
        TextView following=button("›",()->{selected=selected.plusMonths(1);render();});
        following.setContentDescription("Mese successivo"); following.setTextSize(25);
        header.addView(following,dp(46),dp(48)); grid.addView(header); gap(grid,16);
        LinearLayout weekdays=row();
        for (String label:new String[]{"L","M","M","G","V","S","D"}) {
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
                LinearLayout cell=column(); cell.setGravity(Gravity.CENTER); cell.setMinimumHeight(dp(48));
                if(active) cell.setBackground(bg(GREEN,14));
                else if(date.equals(today)) cell.setBackground(bg(MIST,14));
                cell.addView(text(""+n,16,active?WHITE:INK,active||date.equals(today)),WRAP_CONTENT,WRAP_CONTENT);
                gap(cell,5); LinearLayout dots=row(); dots.setGravity(Gravity.CENTER);
                for (Kind kind:data.on(date.plusDays(1))) {
                    View dot=new View(this); dot.setBackground(bg(active?LIME:kind.color,4));
                    space(dots,1); dots.addView(dot,dp(7),dp(7)); space(dots,1);
                }
                cell.addView(dots,MATCH_PARENT,dp(7));
                LocalDate pickup = date.plusDays(1);
                cell.setContentDescription(capital(DAY.format(date))+" sera, "+data.names(pickup)
                    + (data.isCorrected(pickup) ? ", Correzione personale" : ""));
                cell.setSelected(active); action(cell,()->{selected=date;render();}); flex(cells,cell);
            }
            grid.addView(cells);
        }
        body.addView(grid); gap(body,12);
        secondPane();
        LinearLayout detail=card();
        detail.addView(small(DAY.format(selected)+" sera",GREEN)); gap(detail,9);
        LocalDate pickup=selected.plusDays(1);
        if (data.isCorrected(pickup)) {
            detail.addView(small("Correzione personale",GREEN));
            gap(detail,8);
        }
        if(data.on(pickup).isEmpty()) detail.addView(text(data.covers(pickup)?"Niente da esporre":"Calendario non disponibile",18,INK,true));
        else {
            LinearLayout badges=badges(); chips(badges,pickup); detail.addView(badges); gap(detail,8);
            detail.addView(note("Ritiro "+DAY.format(pickup)+". " + EXPOSURE));
        }
        body.addView(detail); gap(body,12);
        if (data.covers(pickup)) {
            body.addView(button("Correggi sul mio dispositivo", () -> chooseCorrection(pickup)));
            gap(body,8);
            if (data.isCorrected(pickup)) {
                body.addView(button("Ripristina il calendario originale", () -> confirmRestore(pickup)));
                gap(body,8);
                body.addView(button("Segnala l’errore via email  ↗", () -> reportCorrection(pickup)));
                gap(body,8);
            }
        }
        body.addView(button("Torna a oggi",()->{selected=today;render();}));
        gap(body,12); body.addView(note("I punti colorati indicano cosa esporre la sera. Tocca un giorno per leggere il dettaglio."));
        gap(body,12); source(selected.getYear());
        gap(body,12); body.addView(button("Salva le date 2027 per il calendario", this::exportCalendar));
        gap(body,8); body.addView(note("Salva il file, poi aprilo per aggiungere le date al calendario del dispositivo."));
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
        String details = "Data ritiro: " + pickup + "\nCalendario originale: " + materialNames(data.originalOn(pickup))
            + "\nCorrezione personale: " + materialNames(data.on(pickup)) + "\n\nMotivo della segnalazione: ";
        Uri draft = Uri.parse("mailto:" + CORRECTION_EMAIL + "?subject=" + Uri.encode(subject) + "&body=" + Uri.encode(details));
        try { startActivity(new Intent(Intent.ACTION_SENDTO,draft)); }
        catch (ActivityNotFoundException e) {
            Toast.makeText(this,"Nessuna app email trovata. Scrivi a " + CORRECTION_EMAIL + ".",Toast.LENGTH_LONG).show();
        }
    }

    private void exportCalendar() {
        Intent pickFile = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/calendar").putExtra(Intent.EXTRA_TITLE, "Eco-Mapello-2027.ics");
        try { startActivityForResult(pickFile, EXPORT_CALENDAR); }
        catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Nessuna app trovata per salvare il file.", Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent result) {
        super.onActivityResult(requestCode, resultCode, result);
        if (requestCode != EXPORT_CALENDAR || resultCode != RESULT_OK || result == null || result.getData() == null) return;
        try (var stream = getContentResolver().openOutputStream(result.getData(), "wt")) {
            if (stream == null) throw new IOException("File non disponibile");
            try (var writer = new OutputStreamWriter(stream, StandardCharsets.UTF_8)) {
                CalendarExport.write(writer, data, 2027, Instant.now());
            }
            Toast.makeText(this, "Date salvate. Apri il file per aggiungerle al calendario.", Toast.LENGTH_LONG).show();
        } catch (IOException | SecurityException e) {
            Toast.makeText(this, "Date non salvate. Riprova scegliendo un’altra cartella.", Toast.LENGTH_LONG).show();
        }
    }
    private void source(int year) {
        if(year==2026 || year==2027) {
            String url="https://www.sileaspa.it/wp-content/uploads/"+(year-1)+"/12/Mapello-ecocalendario"+(year%100)+"_web.pdf";
            body.addView(button("PDF ufficiale Silea "+year+" · link esterno  ↗",()->open(url)));
        } else {
            body.addView(button("Calendari Silea · link esterno  ↗",()->open("https://www.sileaspa.it/raccolte-differenziate/calendario-raccolta-rifiuti/")));
        }
    }
    private void open(String url) {
        openExternal(this, url);
    }
    static void openExternal(Context context, String url) {
        try { context.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))); }
        catch(ActivityNotFoundException e) {Toast.makeText(context,"Nessuna app disponibile per aprire il link.",Toast.LENGTH_LONG).show();}
    }
    private void guide() {
        body.addView(text("Dove lo butto?",27,INK,true)); gap(body,6); body.addView(note("Tocca un materiale per vedere cosa puoi conferire.")); gap(body,16);
        if (guideItems == null) guideItems = GuideSearch.load(this);
        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("Cerca un oggetto, per esempio vasetto");
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        search.setText(guideQuery);
        body.addView(search,MATCH_PARENT,WRAP_CONTENT);
        LinearLayout results = column();
        results.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(results);
        updateGuideResults(results);
        secondPane();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                guideQuery = value.toString();
                updateGuideResults(results);
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        gap(body,12);
        for(Kind kind:Kind.values()) {
            LinearLayout panel=card(); LinearLayout line=row();
            View mark=new View(this); mark.setBackground(bg(kind.color,8)); line.addView(mark,dp(15),dp(15));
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
        heading("Centro di raccolta");
        body.addView(note("Via Giulio Natta, Mapello. Per le famiglie serve la tessera sanitaria. Consulta il calendario Silea per gli orari e le eccezioni festive."));
        gap(body,14); source(2027);
    }

    private void updateGuideResults(LinearLayout results) {
        results.removeAllViews();
        if (guideQuery.trim().isEmpty()) return;
        List<GuideSearch.Item> matches = GuideSearch.matches(guideItems, guideQuery);
        if (matches.isEmpty()) results.addView(note("Nessun oggetto trovato. Prova con un altro nome."));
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
        boolean widgets = getPackageManager().hasSystemFeature(PackageManager.FEATURE_APP_WIDGETS);
        body.addView(text(widgets ? "Promemoria e widget" : "Promemoria",25,INK,true)); gap(body,12);
        List<ReminderRules.Rule> rules = Reminder.rules(this);
        if (rules.isEmpty()) body.addView(text("Promemoria disattivati",17,INK,true));
        if (!rules.isEmpty() && !notificationsAllowed) {
            body.addView(button("Notifiche bloccate · Impostazioni",this::openNotificationSettings));
        }
        gap(body,8);
        body.addView(note("Scegli a che ora ricevere il promemoria il giorno prima del ritiro, in ora italiana. La notifica può arrivare con un po’ di ritardo."));
        gap(body,8);
        body.addView(note("Puoi avere più promemoria al giorno, per tutti i materiali o per uno solo. Se scegli un orario per un materiale, per quel materiale vale solo quello."));
        gap(body,8); body.addView(note(EXPOSURE));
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
        AppWidgetManager manager=AppWidgetManager.getInstance(this);
        if (widgets && manager != null) {
            gap(body,12);
            if(manager.isRequestPinAppWidgetSupported()) {
                body.addView(button("Aggiungi widget alla Home",()->manager.requestPinAppWidget(new ComponentName(this,WasteWidget.class),null,null)));
            } else body.addView(note("Tieni premuta la schermata Home, scegli Widget e cerca Eco Mapello."));
        }
        secondPane();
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
        heading("Privacy");
        body.addView(button("Leggi l’informativa sulla privacy", () -> startActivity(new Intent(this, PrivacyActivity.class))));
        gap(body,10); body.addView(note("L’informativa si legge anche senza Internet. I link alle fonti e ai contatti sono facoltativi e aprono il browser o l’app email."));
        gap(body,10); body.addView(button("Avvisi open source", () -> startActivity(
            new Intent(this, PrivacyActivity.class).putExtra(PrivacyPolicy.SHOW_NOTICES, true))));
        heading("Eco Mapello · " + BuildConfig.VERSION_NAME);
        body.addView(note("Un’app di Itera Labs SRL.")); gap(body,8);
        body.addView(note("Contiene i calendari dal 2025 al 2027. Fonte 2027: Silea. Per eventuali variazioni consulta sempre la fonte ufficiale. Le nuove date arrivano quando aggiorni l’app."));
        gap(body,12); source(2027); gap(body,10);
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
        try { startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())); }
        catch (ActivityNotFoundException e) { Toast.makeText(this,"Apri le impostazioni del dispositivo e consenti le notifiche di Eco Mapello.",Toast.LENGTH_LONG).show(); }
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
        if(code==1) saveRequested();
    }
}
