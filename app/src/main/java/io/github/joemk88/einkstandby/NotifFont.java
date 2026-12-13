package io.github.joemk88.einkstandby;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontFamily;
import android.graphics.fonts.SystemFonts;
import android.icu.text.BreakIterator;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.TypefaceSpan;
import android.util.Log;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Font for the notification cards, and colour emoji that keep working with a custom system font.
 *
 * A custom system font (Bigme's font option) can replace the font Android falls back to for
 * emoji, so they show up as striped boxes. Here every emoji is drawn with the phone's own colour
 * emoji font explicitly, while the rest of the text keeps the chosen font.
 */
final class NotifFont {
    static final int SYSTEM = 0, SANS = 1, SERIF = 2, MONO = 3, CUSTOM = 4;

    private static String cachedKey;
    private static Typeface cachedRegular, cachedBold;
    private static Typeface emoji;
    private static boolean emojiLoaded;

    private NotifFont() {}

    static File customFile(Context c) {
        return new File(c.getFilesDir(), "notif_font");
    }

    /** Typeface for the user's font choice. */
    static Typeface typeface(Context c, boolean bold) {
        int choice = Prefs.notifFont(c);
        File custom = customFile(c);
        String key = choice + ":" + (choice == CUSTOM ? custom.lastModified() : 0);
        if (!key.equals(cachedKey)) {
            Typeface base = base(choice, custom);
            cachedRegular = base;
            cachedBold = Typeface.create(base, Typeface.BOLD);
            cachedKey = key;
        }
        return bold ? cachedBold : cachedRegular;
    }

    private static Typeface base(int choice, File custom) {
        Typeface t;
        switch (choice) {
            case SANS:
                // The real Roboto file, so it stays Roboto even when the system font is replaced.
                t = load(firstExisting("Roboto-Regular.ttf", "Roboto.ttf"));
                return t != null ? t : Typeface.SANS_SERIF;
            case SERIF:
                t = load(firstExisting("NotoSerif-Regular.ttf", "NotoSerif.ttf"));
                return t != null ? t : Typeface.SERIF;
            case MONO:
                t = load(firstExisting("DroidSansMono.ttf", "CutiveMono.ttf"));
                return t != null ? t : Typeface.MONOSPACE;
            case CUSTOM:
                t = load(custom);
                return t != null ? t : Typeface.DEFAULT;
            default:
                return Typeface.DEFAULT;
        }
    }

    private static File firstExisting(String... names) {
        for (String n : names) {
            File f = new File("/system/fonts", n);
            if (f.isFile()) return f;
        }
        return null;
    }

    /** A font file as a typeface, or null if it isn't a font Android can use. */
    static Typeface load(File f) {
        if (f == null || !f.isFile()) return null;
        try {
            Font font = new Font.Builder(f).build();
            return new Typeface.CustomFallbackBuilder(new FontFamily.Builder(font).build())
                    .setSystemFallback("sans-serif")
                    .build();
        } catch (Exception e) {
            Log.w(Prefs.TAG, "not a usable font: " + f, e);
            return null;
        }
    }

    /** The phone's colour emoji font(s), main font first, then flags, then the legacy one. */
    private static synchronized Typeface emoji() {
        if (emojiLoaded) return emoji;
        emojiLoaded = true;
        Map<String, Font> found = new LinkedHashMap<>();
        try {
            for (Font f : SystemFonts.getAvailableFonts()) {
                File file = f.getFile();
                if (file != null && file.getName().toLowerCase(Locale.ROOT).contains("emoji")) {
                    found.put(file.getAbsolutePath(), f);
                }
            }
        } catch (Exception e) {
            Log.w(Prefs.TAG, "system font list unavailable", e);
        }
        if (found.isEmpty()) {
            File[] files = new File("/system/fonts").listFiles(
                    (d, n) -> n.toLowerCase(Locale.ROOT).contains("emoji"));
            if (files != null) {
                for (File file : files) {
                    try {
                        found.put(file.getAbsolutePath(), new Font.Builder(file).build());
                    } catch (Exception ignored) {}
                }
            }
        }
        List<Font> ordered = new ArrayList<>(found.values());
        ordered.sort((a, b) -> rank(a) - rank(b));
        Typeface.CustomFallbackBuilder builder = null;
        for (Font f : ordered) {
            FontFamily family = new FontFamily.Builder(f).build();
            if (builder == null) builder = new Typeface.CustomFallbackBuilder(family);
            else builder.addCustomFallback(family);
        }
        emoji = builder != null ? builder.build() : null;
        Log.d(Prefs.TAG, "emoji fonts: " + found.keySet());
        return emoji;
    }

    private static int rank(Font f) {
        String n = f.getFile() != null ? f.getFile().getName().toLowerCase(Locale.ROOT) : "";
        if (n.contains("legacy")) return 2;
        if (n.contains("flag")) return 1;
        return 0;
    }

    /**
     * Marks every emoji in the text to be drawn with the emoji font: anything that is emoji by
     * nature (pictographs, emoji sequences, keycaps) and any symbol the chosen font can't draw.
     */
    static CharSequence withEmoji(CharSequence s, Typeface base) {
        if (TextUtils.isEmpty(s)) return s;
        Typeface em = emoji();
        if (em == null) return s;
        String str = s.toString();
        Paint basePaint = null, emojiPaint = null;
        SpannableStringBuilder out = null;
        BreakIterator it = BreakIterator.getCharacterInstance();
        it.setText(str);
        int start = it.first();
        for (int end = it.next(); end != BreakIterator.DONE; start = end, end = it.next()) {
            int cp = str.codePointAt(start);
            String g = str.substring(start, end);
            boolean sequence = g.indexOf('️') >= 0 || g.indexOf('‍') >= 0 || g.indexOf('⃣') >= 0;
            if (cp < 0x203C && !sequence) continue; // ordinary letters, digits and punctuation
            if (basePaint == null) {
                basePaint = new Paint();
                basePaint.setTypeface(base);
                emojiPaint = new Paint();
                emojiPaint.setTypeface(em);
            }
            boolean emojiByNature = sequence || cp >= 0x1F000;
            if ((emojiByNature || !basePaint.hasGlyph(g)) && emojiPaint.hasGlyph(g)) {
                if (out == null) out = new SpannableStringBuilder(s);
                out.setSpan(new TypefaceSpan(em), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return out != null ? out : s;
    }
}
