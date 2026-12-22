package io.iteralabs.ecocalendario;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.text.Html;
import android.text.SpannableString;
import android.text.method.LinkMovementMethod;
import android.text.style.URLSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;

public final class PrivacyActivity extends Activity {
    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(ReadableMode.apply(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        boolean notices = getIntent().getBooleanExtra(PrivacyPolicy.SHOW_NOTICES, false);
        setTitle(notices ? "Avvisi open source" : "Informativa sulla privacy");

        LinearLayout root = MainActivity.readableColumn(this);
        setContentView(root, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER_HORIZONTAL));
        MainActivity.fitSafeArea(this, root);

        Button back = new Button(this, null, android.R.attr.borderlessButtonStyle);
        back.setText("Torna ad Altro");
        back.setAllCaps(false);
        back.setTextColor(getColor(R.color.petrol));
        back.setOnClickListener(v -> finish());
        back.setForeground(MainActivity.withFocusRing(this, null));
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(-2, -2);
        backParams.gravity = Gravity.START;
        backParams.setMarginStart(dp(10));
        root.addView(back, backParams);

        if (notices) {
            Button model = new Button(this, null, android.R.attr.borderlessButtonStyle);
            model.setAllCaps(false);
            model.setText("Licenze della fotocamera");
            model.setOnClickListener(v -> {
                try {
                    String license = PrivacyPolicy.readAsset(this, "MOBILENET_LICENSE.txt");
                    new android.app.AlertDialog.Builder(this).setTitle("Oggetti ed etichette")
                        .setMessage(license).setPositiveButton("Chiudi",null).show();
                } catch (IOException missing) {
                    android.widget.Toast.makeText(this,"Licenza non disponibile", android.widget.Toast.LENGTH_LONG).show();
                }
            });
            root.addView(model);
            root.addView(OpenSourceNotices.view(this, 0xFF152F2C, 16, dp(20)), new LinearLayout.LayoutParams(-1, 0, 1));
            return;
        }

        ScrollView scroll = new ScrollView(this);
        TextView text = new TextView(this);
        text.setPadding(dp(20), 0, dp(20), dp(28));
        text.setTextColor(0xFF152F2C);
        text.setTextSize(16);
        text.setLineSpacing(0, 1.15f);
        text.setLinkTextColor(getColor(R.color.petrol));
        text.setText(readPolicy());
        text.setMovementMethod(LinkMovementMethod.getInstance());
        // On TV the D-pad scrolls the page instead of hopping between links; keyboards elsewhere keep the links.
        if (getSystemService(android.app.UiModeManager.class).getCurrentModeType() == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION) {
            text.setFocusable(false);
        }
        scroll.addView(text);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private CharSequence readPolicy() {
        try {
            String article = PrivacyPolicy.readArticle(this);
            SpannableString formatted = SpannableString.valueOf(Html.fromHtml(article, Html.FROM_HTML_MODE_LEGACY));
            for (URLSpan link : formatted.getSpans(0, formatted.length(), URLSpan.class)) {
                formatted.setSpan(new URLSpan(link.getURL()) {
                    @Override public void onClick(View widget) {
                        MainActivity.openExternal(PrivacyActivity.this, getURL());
                    }
                }, formatted.getSpanStart(link), formatted.getSpanEnd(link), formatted.getSpanFlags(link));
                formatted.removeSpan(link);
            }
            return formatted;
        } catch (IOException | IllegalArgumentException e) {
            return "Informativa non disponibile in questa installazione.";
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
