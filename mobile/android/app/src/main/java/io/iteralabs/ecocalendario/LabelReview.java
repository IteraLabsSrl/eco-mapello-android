package io.iteralabs.ecocalendario;

import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** A label remains an editable draft until the user asks to verify its materials. */
final class LabelReview {
    private LabelReview() {}

    private static void show(AlertDialog dialog) {
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }

    private static LinearLayout panel(Context context) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(context.getResources().getDisplayMetrics().density * 20);
        box.setPadding(padding,padding/2,padding,padding/2);
        return box;
    }

    private static void note(LinearLayout box, String text, boolean heading) {
        TextView row = new TextView(box.getContext());
        row.setText(text);
        row.setTextSize(heading ? 17 : 15);
        row.setPadding(0,box.getPaddingTop(),0,0);
        if (heading) row.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        box.addView(row);
    }

    static void edit(MainActivity app, String draft, String feedback, Consumer<String> scan) {
        LinearLayout box = panel(app);
        if (feedback != null) note(box,feedback,true);
        note(box,"Un componente per riga o separato da «;». Scrivi un codice o un materiale e tocca un suggerimento per inserirlo.",false);
        Button scanner = new Button(app);
        if (scan != null) {
            scanner.setAllCaps(false);
            scanner.setText("Fotografa un codice");
            box.addView(scanner);
        }
        LinearLayout completions = new LinearLayout(app);
        completions.setOrientation(LinearLayout.VERTICAL);
        completions.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        List<Packaging.Rule> dictionary = new ArrayList<>();
        try {
            dictionary.addAll(Packaging.rules(app));
        } catch (IOException missing) {
            note(box,"Dizionario non disponibile.",false);
        }
        EditText text = new EditText(app) {
            @Override protected void onSelectionChanged(int start,int end) {
                super.onSelectionChanged(start,end);
                if (isAttachedToWindow()) suggest(this,completions,dictionary);
            }
        };
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        text.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        text.setSaveEnabled(false);
        text.setImportantForAutofill(EditText.IMPORTANT_FOR_AUTOFILL_NO);
        text.setMinLines(2);
        text.setHint("Bottiglia PET 01; tappo HDPE 2");
        text.setText(draft);
        text.setSelection(text.length());
        box.addView(text);
        box.addView(completions);
        suggest(text,completions,dictionary);
        note(box,Packaging.DRAFT_WARNING,false);
        ScrollView scroll = new ScrollView(app);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(app).setTitle("Etichetta dell’imballaggio").setView(scroll)
                .setNegativeButton("Annulla",null).setPositiveButton("Verifica i materiali",null).create();
        if (scan != null) {
            scanner.setOnClickListener(v -> {
                dialog.dismiss();
                scan.accept(text.getText().toString().trim());
            });
        }
        show(dialog);
        Button verify = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        verify.setTextColor(app.getColor(R.color.petrol));
        verify.setAllCaps(false);
        text.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) {}
            @Override public void afterTextChanged(android.text.Editable s) { suggest(text,completions,dictionary); }
        });
        verify.setOnClickListener(v -> {
            String input = text.getText().toString().trim();
            if (input.isEmpty()) { text.setError("Scrivi il codice o il materiale."); return; }
            if (input.length() > Packaging.LIMIT) { text.setError("Massimo 500 caratteri."); return; }
            dialog.dismiss();
            results(app,input,scan);
        });
    }

    private static void suggest(EditText editor,LinearLayout options,List<Packaging.Rule> rules) {
        options.removeAllViews();
        if (editor.getSelectionStart() != editor.getSelectionEnd()) return;
        String draft = editor.getText().toString();
        for (var option : LabelSuggestions.find(rules,draft,editor.getSelectionEnd())) {
            Button button = new Button(editor.getContext(),null,android.R.attr.borderlessButtonStyle);
            button.setAllCaps(false);
            button.setText(option.title());
            button.setOnClickListener(v -> {
                if (!draft.contentEquals(editor.getText())) return;
                editor.clearComposingText();
                editor.getText().replace(option.start(),option.end(),option.value());
                editor.setSelection(option.start()+option.value().length());
                editor.requestFocus();
            });
            options.addView(button);
        }
    }

    static GuideSearch.Item example(List<GuideSearch.Item> guide, Packaging.Rule rule) {
        for (var item : GuideSearch.matches(guide,rule.query()))
            if (item.type().equals(rule.type())) return item;
        return null;
    }

    // Keep the draft independent of OCR, user input and results.
    private static void feedback(MainActivity app, LinearLayout box) {
        if (app.isTelevision()) {
            note(box,"Per segnalare un errore scrivi a " + MainActivity.SUPPORT_EMAIL + ".",false);
            return;
        }
        Button report = new Button(app,null,android.R.attr.borderlessButtonStyle);
        report.setAllCaps(false);
        report.setText("Segnala un errore");
        report.setMinHeight(Math.round(48 * app.getResources().getDisplayMetrics().density));
        report.setContentDescription("Segnala un errore. Apre l’app email senza includere foto o testo dell’etichetta.");
        report.setOnClickListener(v -> app.composeSupportEmail("Eco Mapello · Segnalazione etichetta",
            "Ho notato un errore nella verifica dei materiali.\r\n\r\nDescrizione dell’errore"));
        box.addView(report);
        note(box,"Si apre l’app email. Foto e testo dell’etichetta restano sul dispositivo.",false);
    }

    private static void results(MainActivity app,String input,Consumer<String> scan) {
        LinearLayout box = panel(app);
        ScrollView scroll = new ScrollView(app);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(app).setTitle("Componenti a Mapello").setView(scroll)
                .setNegativeButton("Modifica",(v,i) -> edit(app,input,null,scan)).setPositiveButton("Chiudi",null).create();
        try {
            var guide = GuideSearch.load(app);
            for (var part : Packaging.review(Packaging.rules(app),input)) {
                note(box,part.name(),true);
                if (part.problem() != null) { note(box,part.problem(),false); continue; }
                var item = example(guide,part.rule());
                if (item == null) { note(box,"Nessun esempio verificato nella guida.",false); continue; }
                String material = part.rule().it();
                note(box,material.equals(item.destination()) ? "Raccolta " + item.destination() : material + " · " + item.destination(),false);
                Button button = new Button(app);
                button.setAllCaps(false);
                button.setText("Esempio nella guida · "+item.title());
                button.setContentDescription(button.getText()+" · "+part.name());
                button.setOnClickListener(v -> { dialog.dismiss(); app.openGuideItem(item); });
                box.addView(button);
            }
            note(box,"Verifica materiale, condizioni e disposizioni locali. L’esempio può essere diverso dal tuo oggetto.",false);
        } catch (IOException error) {
            note(box,"Guida non disponibile. Consulta le istruzioni ufficiali.",false);
        }
        feedback(app,box);
        show(dialog);
    }
}
