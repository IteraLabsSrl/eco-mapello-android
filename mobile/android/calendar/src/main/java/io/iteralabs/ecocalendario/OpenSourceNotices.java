package io.iteralabs.ecocalendario;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class OpenSourceNotices {
    private static final int CHUNK_LENGTH = 1000;

    private OpenSourceNotices() {}

    static ListView view(Context context, int color, int textSize, int margin) {
        ListView list = new ListView(context);
        list.setDivider(null);
        list.setPadding(margin, 0, margin, margin);
        list.setAdapter(new BaseAdapter() {
            private final List<String> chunks = readChunks(context);

            @Override public int getCount() { return chunks.size(); }
            @Override public String getItem(int position) { return chunks.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public boolean areAllItemsEnabled() { return false; }
            @Override public boolean isEnabled(int position) { return false; }

            @Override public View getView(int position, View recycled, ViewGroup container) {
                TextView text = recycled instanceof TextView ? (TextView) recycled : new TextView(context);
                text.setTextColor(color);
                text.setTextSize(textSize);
                text.setText(getItem(position));
                return text;
            }
        });
        return list;
    }

    private static List<String> readChunks(Context context) {
        try {
            String notices = PrivacyPolicy.readAsset(context, PrivacyPolicy.NOTICES_ASSET);
            List<String> chunks = new ArrayList<>();
            int start = 0;
            while (start < notices.length()) {
                int end = Math.min(start + CHUNK_LENGTH, notices.length());
                if (end < notices.length()) {
                    int line = notices.lastIndexOf('\n', end - 1);
                    if (line > start) end = line + 1;
                    else if (Character.isHighSurrogate(notices.charAt(end - 1))) end--;
                }
                chunks.add(notices.substring(start, end));
                start = end;
            }
            return chunks;
        } catch (IOException e) {
            return Collections.singletonList("Avvisi open source non disponibili in questa installazione.");
        }
    }
}
