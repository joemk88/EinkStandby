package io.github.joemk88.einkstandby;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.Log;
import android.util.Size;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Standby pictures from three sources, used together as one list:
 *  - imported: copied into app storage and pre-scaled (fastest)
 *  - linked files: content URIs read fresh every time (picks up files other apps rewrite, e.g. KOReader)
 *  - linked folder: every image in a folder, re-listed every time (new files appear automatically)
 */
final class Pictures {
    static final int IMPORTED = 0;
    static final int LINKED = 1;
    static final int FOLDER = 2;

    private Pictures() {}

    static final class Ref {
        final File file;
        final Uri uri;
        final int kind;

        Ref(File f) { file = f; uri = null; kind = IMPORTED; }
        Ref(Uri u, int k) { file = null; uri = u; kind = k; }

        String key() { return file != null ? "f:" + file.getAbsolutePath() : "u:" + uri; }

        @Override public boolean equals(Object o) { return o instanceof Ref && ((Ref) o).key().equals(key()); }
        @Override public int hashCode() { return key().hashCode(); }
    }

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "pictures");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static List<Ref> list(Context c) {
        List<Ref> out = new ArrayList<>();
        File[] fs = dir(c).listFiles((d, name) -> name.endsWith(".jpg") || name.endsWith(".png"));
        if (fs != null) {
            Arrays.sort(fs, (a, b) -> a.getName().compareTo(b.getName()));
            for (File f : fs) out.add(new Ref(f));
        }
        for (String s : Prefs.picLinks(c)) out.add(new Ref(Uri.parse(s), LINKED));
        String tree = Prefs.picFolder(c);
        if (tree != null) out.addAll(folderItems(c, Uri.parse(tree)));
        return out;
    }

    private static List<Ref> folderItems(Context c, Uri tree) {
        List<Ref> out = new ArrayList<>();
        List<String[]> rows = new ArrayList<>();
        try {
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                    DocumentsContract.getTreeDocumentId(tree));
            try (Cursor cur = c.getContentResolver().query(children, new String[]{
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
                while (cur != null && cur.moveToNext()) {
                    String mime = cur.getString(1);
                    if (mime != null && mime.startsWith("image/")) {
                        rows.add(new String[]{cur.getString(0), cur.getString(2) == null ? "" : cur.getString(2)});
                    }
                }
            }
        } catch (Exception e) {
            Log.e(Prefs.TAG, "could not list linked folder " + tree, e);
        }
        rows.sort((a, b) -> a[1].compareToIgnoreCase(b[1]));
        for (String[] r : rows) out.add(new Ref(DocumentsContract.buildDocumentUriUsingTree(tree, r[0]), FOLDER));
        return out;
    }

    static String folderName(Context c) {
        String tree = Prefs.picFolder(c);
        if (tree == null) return null;
        Uri t = Uri.parse(tree);
        try {
            Uri doc = DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t));
            try (Cursor cur = c.getContentResolver().query(doc,
                    new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
                if (cur != null && cur.moveToFirst()) return cur.getString(0);
            }
        } catch (Exception ignored) {}
        return t.getLastPathSegment();
    }

    /** Copies and downscales the given images. Runs on a background thread. Returns how many worked. */
    static int importUris(Context c, List<Uri> uris) {
        int[] scr = screenPx(c);
        int ok = 0;
        long base = System.currentTimeMillis();
        for (int i = 0; i < uris.size(); i++) {
            Uri uri = uris.get(i);
            try {
                Bitmap bmp = decodeUri(c, uri, scr[0], scr[1]);
                File out = new File(dir(c), String.format(Locale.ROOT, "%013d_%03d.jpg", base, i));
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos);
                }
                bmp.recycle();
                ok++;
            } catch (Exception e) {
                Log.e(Prefs.TAG, "import failed for " + uri, e);
            }
        }
        return ok;
    }

    static void addLinks(Context c, List<Uri> uris) {
        List<String> links = Prefs.picLinks(c);
        for (Uri u : uris) {
            String s = u.toString();
            if (!links.contains(s)) links.add(s);
        }
        Prefs.setPicLinks(c, links);
    }

    static void setFolder(Context c, Uri tree) {
        unlinkFolder(c);
        Prefs.setPicFolder(c, tree.toString());
    }

    static void unlinkFolder(Context c) {
        String old = Prefs.picFolder(c);
        if (old != null) release(c, Uri.parse(old));
        Prefs.setPicFolder(c, null);
    }

    static void remove(Context c, Ref r) {
        if (r.kind == IMPORTED) {
            r.file.delete();
        } else if (r.kind == LINKED) {
            List<String> links = Prefs.picLinks(c);
            links.remove(r.uri.toString());
            Prefs.setPicLinks(c, links);
            release(c, r.uri);
        } else {
            unlinkFolder(c);
        }
    }

    static void clear(Context c) {
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f : fs) f.delete();
        for (String s : Prefs.picLinks(c)) release(c, Uri.parse(s));
        Prefs.setPicLinks(c, new ArrayList<>());
        unlinkFolder(c);
        Prefs.setPicIndex(c, 0, System.currentTimeMillis());
    }

    private static void release(Context c, Uri u) {
        try {
            c.getContentResolver().releasePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {}
    }

    static Ref current(Context c) {
        List<Ref> l = list(c);
        if (l.isEmpty()) return null;
        return l.get(Math.floorMod(Prefs.picIndex(c), l.size()));
    }

    static void advance(Context c) {
        List<Ref> l = list(c);
        if (l.size() < 2) return;
        int cur = Math.floorMod(Prefs.picIndex(c), l.size());
        int next;
        if (Prefs.picShuffle(c)) {
            next = new Random().nextInt(l.size() - 1);
            if (next >= cur) next++;
        } else {
            next = (cur + 1) % l.size();
        }
        Prefs.setPicIndex(c, next, System.currentTimeMillis());
        Log.d(Prefs.TAG, "picture -> " + next + " of " + l.size());
    }

    /** For "every N minutes": advance if the interval has passed. */
    static void maybeAdvanceForTime(Context c) {
        int min = Prefs.picIntervalMin(c);
        if (min <= 0) return;
        if (System.currentTimeMillis() - Prefs.picChangedAt(c) >= min * 60_000L - 5_000L) advance(c);
    }

    /** When the next timed picture change is due, or -1 if none. */
    static long nextChangeAt(Context c) {
        int min = Prefs.picIntervalMin(c);
        if (Prefs.mode(c) != Prefs.MODE_PICTURE || min <= 0 || list(c).size() < 2) return -1;
        return Prefs.picChangedAt(c) + min * 60_000L;
    }

    /** Loads a picture fresh from its source, scaled to roughly cover reqW x reqH. Null on failure. */
    // ---- decoded-picture cache: decode again only when the file itself changes ----
    private static String cachedSig;
    private static Bitmap cachedBmp;

    /**
     * Identity of the picture's current contents (path + last-modified time + size + target size),
     * or null if the source can't say when it last changed.
     */
    static String signature(Context c, Ref r, int reqW, int reqH) {
        String stamp = null;
        try {
            if (r.file != null) {
                if (r.file.exists()) stamp = r.file.lastModified() + ":" + r.file.length();
            } else {
                try (Cursor cur = c.getContentResolver().query(r.uri, new String[]{
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                        DocumentsContract.Document.COLUMN_SIZE}, null, null, null)) {
                    if (cur != null && cur.moveToFirst() && !cur.isNull(0)) {
                        long mod = cur.getLong(0);
                        long size = cur.isNull(1) ? -1 : cur.getLong(1);
                        if (mod > 0) stamp = mod + ":" + size;
                    }
                }
            }
        } catch (Exception e) {
            Log.w(Prefs.TAG, "could not read modified time of " + r.key(), e);
        }
        return stamp == null ? null : r.key() + "|" + stamp + "|" + reqW + "x" + reqH;
    }

    /**
     * Like load(), but reuses the last decoded bitmap while the file is unchanged. Checking the
     * modified time is a tiny lookup; decoding a full-screen picture is the expensive part.
     */
    static Bitmap loadCached(Context c, Ref r, int reqW, int reqH) {
        String sig = signature(c, r, reqW, reqH);
        if (sig != null && sig.equals(cachedSig) && cachedBmp != null) {
            Log.d(Prefs.TAG, "picture unchanged - reusing decoded copy");
            return cachedBmp;
        }
        long t0 = System.currentTimeMillis();
        Bitmap b = load(c, r, reqW, reqH);
        Log.d(Prefs.TAG, "picture decoded in " + (System.currentTimeMillis() - t0) + " ms"
                + (sig == null ? " (source has no modified time - decoding every refresh)" : ""));
        if (b != null && sig != null) {
            cachedSig = sig;
            cachedBmp = b;
        } else {
            cachedSig = null;
            cachedBmp = null;
        }
        return b;
    }

    static Bitmap load(Context c, Ref r, int reqW, int reqH) {
        try {
            if (r.file != null) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(r.file.getAbsolutePath(), o);
                int sample = 1;
                while (o.outWidth / (sample * 2) >= reqW && o.outHeight / (sample * 2) >= reqH) sample *= 2;
                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = sample;
                return BitmapFactory.decodeFile(r.file.getAbsolutePath(), o2);
            }
            return decodeUri(c, r.uri, reqW, reqH);
        } catch (Exception e) {
            Log.e(Prefs.TAG, "could not load picture " + r.key(), e);
            return null;
        }
    }

    private static Bitmap decodeUri(Context c, Uri uri, int reqW, int reqH) throws java.io.IOException {
        ContentResolver cr = c.getContentResolver();
        ImageDecoder.Source src = ImageDecoder.createSource(cr, uri);
        return ImageDecoder.decodeBitmap(src, (decoder, info, s) -> {
            Size sz = info.getSize();
            // Scale so the image still covers the target (never upscale).
            float scale = Math.min(1f, Math.max(reqW / (float) sz.getWidth(), reqH / (float) sz.getHeight()));
            decoder.setTargetSize(Math.max(1, Math.round(sz.getWidth() * scale)),
                    Math.max(1, Math.round(sz.getHeight() * scale)));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
    }

    static int[] screenPx(Context c) {
        int[] scr = WidgetLayout.screenDp(c);
        float d = WidgetLayout.density(c);
        return new int[]{Math.round(scr[0] * d), Math.round(scr[1] * d)};
    }
}
