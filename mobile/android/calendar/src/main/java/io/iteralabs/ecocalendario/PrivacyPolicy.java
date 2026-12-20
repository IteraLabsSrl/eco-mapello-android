package io.iteralabs.ecocalendario;

import android.content.Context;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

final class PrivacyPolicy {
    static final String SHOW_NOTICES = "show_open_source_notices";
    static final String NOTICES_ASSET = "OPEN_SOURCE_NOTICES.txt";
    private PrivacyPolicy() {}

    static String readArticle(Context context) throws IOException {
        return articleFrom(readAsset(context, "privacy.html"));
    }

    static String readAsset(Context context, String name) throws IOException {
        try (var source = new InputStreamReader(context.getAssets().open(name), StandardCharsets.UTF_8)) {
            StringBuilder page = new StringBuilder();
            char[] buffer = new char[2048];
            int count;
            while ((count = source.read(buffer)) != -1) page.append(buffer, 0, count);
            return page.toString();
        }
    }

    static String articleFrom(String page) {
        String opening = "<main>";
        int start = page.indexOf(opening);
        int end = page.indexOf("</main>", start + opening.length());
        if (start < 0 || end < 0) {
            throw new IllegalArgumentException("Informativa priva del contenuto principale");
        }
        return page.substring(start + opening.length(), end)
            .replace("<aside>", "<p>")
            .replace("</aside>", "</p>")
            .replace("<small>", "<p><small>")
            .replace("</small>", "</small></p>");
    }
}
