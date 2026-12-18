package io.github.joemk88.einkstandby;

import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

/** Settings: permissions, display mode, pictures, refresh, widgets. All UI is built in code. */
public class SettingsActivity extends WidgetFlowActivity {
    private static final int REQ_PICTURES = 201;
    private static final int REQ_LINK = 202;
    private static final int REQ_FOLDER = 203;
    private static final int REQ_FONT = 204;

    private static final int ID_WHITE = 2000, ID_BLACK = 2001, ID_OTHER = 2002;

    private TextView permHeader;
    private LinearLayout permBox;
    private boolean permOpen;
    private LinearLayout widgetBox;
    private RadioGroup fontGroup;
    private LinearLayout fontFileRow;
    private TextView fontFileName;
    private boolean suppressFontEvents;
    /** Live widget previews in the widget list, so the settings button can tap them. */
    private final java.util.Map<Integer, AppWidgetHostView> previews = new java.util.HashMap<>();
    private LinearLayout pictureBox;
    private LinearLayout transparentBox;
    private LinearLayout thumbs;
    private TextView picCount;
    private RadioGroup colors;
    private RadioButton otherColor;
    private boolean suppressColorEvents;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        col.setPadding(pad, pad, pad, pad);
        scroll.addView(col);

        // ---- permissions (collapsed unless something is missing) ----
        permHeader = new TextView(this);
        permHeader.setTextSize(15);
        permHeader.setPadding(0, dp(4), 0, dp(4));
        permHeader.setOnClickListener(v -> {
            permOpen = !permOpen;
            refreshPermissions();
        });
        col.addView(permHeader);
        permBox = new LinearLayout(this);
        permBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(permBox);

        // ---- notification settings (collapsed by default) ----
        final LinearLayout notifBox = buildNotifSettings();
        notifBox.setVisibility(View.GONE);
        final TextView notifHeader = new TextView(this);
        notifHeader.setText("Notification settings");
        Icons.around(notifHeader, 0, R.drawable.ic_collapsed);
        notifHeader.setTextSize(18);
        notifHeader.setTypeface(Typeface.DEFAULT_BOLD);
        notifHeader.setTextColor(Color.BLACK);
        notifHeader.setPadding(0, dp(16), 0, dp(8));
        notifHeader.setOnClickListener(v -> {
            boolean open = notifBox.getVisibility() != View.VISIBLE;
            notifBox.setVisibility(open ? View.VISIBLE : View.GONE);
            Icons.around(notifHeader, 0, open ? R.drawable.ic_expand : R.drawable.ic_collapsed);
        });
        col.addView(notifHeader);
        col.addView(notifBox);

        // ---- mode ----
        col.addView(header("Standby screen"));
        RadioGroup modes = new RadioGroup(this);
        modes.addView(radio(1000, "Blank background"));
        modes.addView(radio(1001, "Picture"));
        modes.addView(radio(1002, "Transparent"));
        modes.check(1000 + Prefs.mode(this));
        modes.setOnCheckedChangeListener((g, checked) -> {
            Prefs.setMode(this, checked - 1000);
            updateModePanels();
            RefreshReceiver.scheduleNext(this);
        });
        col.addView(modes);

        transparentBox = new LinearLayout(this);
        transparentBox.setOrientation(LinearLayout.VERTICAL);
        transparentBox.addView(seekRow("Background colour over the last screen", 0, 100,
                Prefs.transparentPct(this), v -> v + "%", v -> Prefs.setTransparentPct(this, v)));
        TextView tn = new TextView(this);
        tn.setText("0% shows the last screen as it was; 100% covers it completely with the background colour. "
                + "Refreshing is off in this mode, because a refresh would show the lock screen behind "
                + "the widgets instead of the last screen.");
        transparentBox.addView(tn);
        col.addView(transparentBox);

        pictureBox = buildPicturePanel();
        col.addView(pictureBox);

        // ---- background colour (all modes) ----
        TextView cl = new TextView(this);
        cl.setText("Background colour");
        cl.setTextSize(15);
        cl.setTypeface(Typeface.DEFAULT_BOLD);
        cl.setPadding(0, dp(12), 0, 0);
        col.addView(cl);
        colors = new RadioGroup(this);
        colors.setOrientation(RadioGroup.HORIZONTAL);
        colors.addView(radio(ID_WHITE, "White"));
        colors.addView(radio(ID_BLACK, "Black"));
        otherColor = radio(ID_OTHER, "Other…");
        colors.addView(otherColor);
        syncColorRadios();
        colors.setOnCheckedChangeListener((g, checked) -> {
            if (suppressColorEvents) return;
            if (checked == ID_WHITE) Prefs.setBgColor(this, Color.WHITE);
            else if (checked == ID_BLACK) Prefs.setBgColor(this, Color.BLACK);
            else if (checked == ID_OTHER) pickOtherColor();
            syncColorRadios();
        });
        // Tapping "Other" again (already selected) reopens the wheel.
        otherColor.setOnClickListener(v -> { if (isOtherColor()) pickOtherColor(); });
        col.addView(colors);

        // ---- refresh ----
        col.addView(header("Refresh while asleep"));
        col.addView(seekRow("Refresh every", 0, 60, Prefs.refreshMinutes(this),
                v -> v == 0 ? "Never" : (v == 1 ? "1 minute" : v + " minutes"),
                v -> Prefs.setRefreshMinutes(this, v)));
        col.addView(seekRow("Wait for widgets", 1, 8, Prefs.settleSeconds(this),
                v -> v + " s",
                v -> Prefs.setSettleSeconds(this, v)));
        col.addView(switchRow("Ask widgets to update on every refresh", Prefs.nudgeWidgets(this),
                v -> Prefs.setNudgeWidgets(this, v)));
        col.addView(switchRow("Show last refresh time", Prefs.showStamp(this),
                v -> Prefs.setShowStamp(this, v)));

        // Quiet hours: no refreshes at all inside a daily window.
        final LinearLayout quietBox = new LinearLayout(this);
        quietBox.setOrientation(LinearLayout.VERTICAL);
        TextView quietHint = new TextView(this);
        quietHint.setText("No timed refreshes, picture changes or notification wakes in this window. "
                + "The screen catches up when it ends.");
        quietHint.setTextSize(13);
        quietHint.setTextColor(Color.DKGRAY);
        quietBox.addView(quietHint);
        LinearLayout quietTimes = new LinearLayout(this);
        quietTimes.setOrientation(LinearLayout.HORIZONTAL);
        final Button quietFrom = new Button(this);
        final Button quietTo = new Button(this);
        quietFrom.setAllCaps(false);
        quietTo.setAllCaps(false);
        final Runnable quietLabels = () -> {
            quietFrom.setText("From " + QuietHours.label(this, Prefs.quietFrom(this)));
            quietTo.setText("To " + QuietHours.label(this, Prefs.quietTo(this)));
        };
        quietLabels.run();
        quietFrom.setOnClickListener(v -> pickTime(Prefs.quietFrom(this), m -> {
            Prefs.setQuietFrom(this, m);
            quietLabels.run();
        }));
        quietTo.setOnClickListener(v -> pickTime(Prefs.quietTo(this), m -> {
            Prefs.setQuietTo(this, m);
            quietLabels.run();
        }));
        quietTimes.addView(quietFrom, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        quietTimes.addView(quietTo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        quietBox.addView(quietTimes);
        quietBox.setVisibility(Prefs.quietOn(this) ? View.VISIBLE : View.GONE);
        col.addView(switchRow("Quiet hours", Prefs.quietOn(this), v -> {
            Prefs.setQuietOn(this, v);
            quietBox.setVisibility(v ? View.VISIBLE : View.GONE);
        }));
        col.addView(quietBox);

        // ---- widgets ----
        col.addView(header("Widgets"));
        Button add = new Button(this);
        add.setText("Add widget");
        add.setAllCaps(false);
        add.setOnClickListener(v -> pickWidget());
        col.addView(add);
        widgetBox = new LinearLayout(this);
        widgetBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(widgetBox);

        col.addView(header("Test"));
        Button preview = new Button(this);
        preview.setText("Preview standby screen (tap background to close)");
        preview.setAllCaps(false);
        preview.setOnClickListener(v -> StandbyActivity.launch(this, true));
        col.addView(preview);

        // Version, and a link to the releases page to check for a newer one.
        TextView ver = new TextView(this);
        ver.setText("Eink Standby v" + versionName() + "  ·  check for updates");
        ver.setTextSize(13);
        ver.setTextColor(Color.DKGRAY);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, dp(24), 0, dp(16));
        ver.setOnClickListener(v -> startSafely(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://github.com/joemk88/EinkStandby/releases"))));
        col.addView(ver);

        setContentView(scroll);
        setupHeaderButton();
        updateModePanels();
    }

    /** Bold black EDIT LAYOUT button pinned at the right of the title bar, so it never scrolls away. */
    private void setupHeaderButton() {
        android.app.ActionBar ab = getActionBar();
        if (ab == null) return;
        Button edit = new Button(this);
        edit.setText("EDIT LAYOUT");
        edit.setAllCaps(false);
        edit.setTextSize(15);
        edit.setTypeface(Typeface.DEFAULT_BOLD);
        edit.setTextColor(Color.WHITE);
        edit.setMinHeight(0);
        edit.setMinimumHeight(0);
        edit.setPadding(dp(16), 0, dp(16), 0);
        GradientDrawable eb = new GradientDrawable();
        eb.setColor(Color.BLACK);
        eb.setCornerRadius(dp(8));
        edit.setBackground(eb);
        edit.setOnClickListener(v -> startActivity(new Intent(this, LayoutEditorActivity.class)));
        android.app.ActionBar.LayoutParams lp = new android.app.ActionBar.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40), Gravity.END | Gravity.CENTER_VERTICAL);
        lp.rightMargin = dp(12);
        ab.setDisplayShowCustomEnabled(true);
        ab.setCustomView(edit, lp);
        ab.setSubtitle("v" + versionName());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissions();
        refreshWidgetList();
        refreshPictures();
    }

    @Override
    protected void onWidgetsChanged() {
        refreshWidgetList();
        widgetBox.postDelayed(this::refreshWidgetList, 1500);
    }

    /** Contents of the collapsible "Notification settings" section. */
    private LinearLayout buildNotifSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(8), 0, 0, dp(8));
        box.addView(switchRow("Show notifications on the standby screen", Prefs.notifEnabled(this), v -> {
            Prefs.setNotifEnabled(this, v);
            refreshPermissions();
        }));
        RadioGroup which = new RadioGroup(this);
        which.addView(radio(4000, "Only new ones since it went to sleep"));
        which.addView(radio(4001, "All notifications"));
        which.check(Prefs.notifOnlyNew(this) ? 4000 : 4001);
        which.setOnCheckedChangeListener((g, checked) -> Prefs.setNotifOnlyNew(this, checked == 4000));
        box.addView(which);
        TextView gl = new TextView(this);
        gl.setText("Group notifications");
        gl.setTextSize(15);
        gl.setTypeface(Typeface.DEFAULT_BOLD);
        gl.setPadding(0, dp(10), 0, 0);
        box.addView(gl);
        RadioGroup grouping = new RadioGroup(this);
        grouping.addView(radio(5000 + Prefs.GROUP_MESSAGE, "No grouping \u2014 one card per message"));
        grouping.addView(radio(5000 + Prefs.GROUP_SENDER, "By sender \u2014 one card per person or chat"));
        grouping.addView(radio(5000 + Prefs.GROUP_APP, "By app \u2014 one card per app"));
        grouping.check(5000 + Prefs.notifGroup(this));
        grouping.setOnCheckedChangeListener((g, checked) -> Prefs.setNotifGroup(this, checked - 5000));
        box.addView(grouping);
        buildFontChoice(box);
        box.addView(switchRow("Wake the screen to show a new notification", Prefs.notifWake(this),
                v -> Prefs.setNotifWake(this, v)));
        box.addView(switchRow("Show message text (off = app and sender only)", Prefs.notifShowText(this),
                v -> Prefs.setNotifShowText(this, v)));
        box.addView(seekRow("Show up to", 1, 12, Prefs.notifMax(this),
                v -> v == 1 ? "1 card" : v + " cards", v -> Prefs.setNotifMax(this, v)));
        TextView nn = new TextView(this);
        nn.setText("Calls, music/ongoing and silent notifications are left out. "
                + "Move and resize the notification panel with EDIT LAYOUT.");
        box.addView(nn);
        return box;
    }

    /** Font for the notification cards: the phone's font, a built-in one, or a font file. */
    private void buildFontChoice(LinearLayout box) {
        TextView fl = new TextView(this);
        fl.setText("Font");
        fl.setTextSize(15);
        fl.setTypeface(Typeface.DEFAULT_BOLD);
        fl.setPadding(0, dp(10), 0, 0);
        box.addView(fl);
        fontGroup = new RadioGroup(this);
        fontGroup.addView(radio(6000 + NotifFont.SYSTEM, "Phone's font"));
        fontGroup.addView(radio(6000 + NotifFont.SANS, "Roboto"));
        fontGroup.addView(radio(6000 + NotifFont.SERIF, "Serif"));
        fontGroup.addView(radio(6000 + NotifFont.MONO, "Monospace"));
        fontGroup.addView(radio(6000 + NotifFont.CUSTOM, "Font file (.ttf or .otf)"));
        fontGroup.check(6000 + Prefs.notifFont(this));
        fontGroup.setOnCheckedChangeListener((g, checked) -> {
            if (suppressFontEvents) return;
            int choice = checked - 6000;
            if (choice == NotifFont.CUSTOM && !NotifFont.customFile(this).isFile()) {
                pickFont(); // becomes the choice once a font file has been picked
            } else {
                Prefs.setNotifFont(this, choice);
            }
            syncFontRow();
        });
        box.addView(fontGroup);

        fontFileRow = new LinearLayout(this);
        fontFileRow.setOrientation(LinearLayout.HORIZONTAL);
        fontFileRow.setGravity(Gravity.CENTER_VERTICAL);
        fontFileRow.setPadding(dp(32), 0, 0, 0);
        fontFileName = new TextView(this);
        fontFileName.setTextSize(14);
        fontFileRow.addView(fontFileName, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button change = new Button(this);
        change.setText("Choose file…");
        change.setAllCaps(false);
        change.setOnClickListener(v -> pickFont());
        fontFileRow.addView(change);
        box.addView(fontFileRow);

        TextView fh = new TextView(this);
        fh.setText("Emoji always use the phone's colour emoji font, so they show even with a custom system font.");
        fh.setTextSize(13);
        fh.setTextColor(Color.DKGRAY);
        box.addView(fh);
        syncFontRow();
    }

    private void syncFontRow() {
        boolean custom = Prefs.notifFont(this) == NotifFont.CUSTOM;
        fontFileRow.setVisibility(custom ? View.VISIBLE : View.GONE);
        String name = Prefs.notifFontName(this);
        fontFileName.setText(name != null ? name : "No file chosen");
    }

    private void pickFont() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*");
        try {
            startActivityForResult(i, REQ_FONT);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No file picker available.", Toast.LENGTH_LONG).show();
            showSavedFontChoice();
        }
    }

    /** Puts the radio buttons back on the saved choice (e.g. after the file picker was cancelled). */
    private void showSavedFontChoice() {
        suppressFontEvents = true;
        fontGroup.check(6000 + Prefs.notifFont(this));
        suppressFontEvents = false;
        syncFontRow();
    }

    /** Copies a picked font file into the app (the original may move) and checks it is usable. */
    private void importFont(Uri uri) {
        java.io.File tmp = new java.io.File(getFilesDir(), "notif_font.tmp");
        try (java.io.InputStream in = getContentResolver().openInputStream(uri);
             java.io.OutputStream out = new java.io.FileOutputStream(tmp)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } catch (Exception e) {
            Log.e(TAG, "could not copy font " + uri, e);
            tmp.delete();
            Toast.makeText(this, "Couldn't read that file.", Toast.LENGTH_LONG).show();
            return;
        }
        if (NotifFont.load(tmp) == null) {
            tmp.delete();
            Toast.makeText(this, "That file isn't a font Android can use. Pick a .ttf or .otf file.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (!tmp.renameTo(NotifFont.customFile(this))) {
            tmp.delete();
            Toast.makeText(this, "Couldn't save the font.", Toast.LENGTH_LONG).show();
            return;
        }
        String name = null;
        try (android.database.Cursor cur = getContentResolver().query(uri,
                new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) name = cur.getString(0);
        } catch (Exception ignored) {}
        Prefs.setNotifFontName(this, name != null ? name : "Font file");
        Prefs.setNotifFont(this, NotifFont.CUSTOM);
        Toast.makeText(this, "Notification font set.", Toast.LENGTH_SHORT).show();
    }

    private void updateModePanels() {
        int m = Prefs.mode(this);
        pictureBox.setVisibility(m == Prefs.MODE_PICTURE ? View.VISIBLE : View.GONE);
        transparentBox.setVisibility(m == Prefs.MODE_TRANSPARENT ? View.VISIBLE : View.GONE);
    }

    // ---------- background colour ----------

    private boolean isOtherColor() {
        int c = Prefs.bgColor(this);
        return c != Color.WHITE && c != Color.BLACK;
    }

    private void syncColorRadios() {
        suppressColorEvents = true;
        int c = Prefs.bgColor(this);
        colors.check(c == Color.WHITE ? ID_WHITE : c == Color.BLACK ? ID_BLACK : ID_OTHER);
        otherColor.setText(isOtherColor()
                ? String.format(Locale.ROOT, "Other #%06X", c & 0xFFFFFF) : "Other…");
        if (isOtherColor()) {
            GradientDrawable sw = new GradientDrawable();
            sw.setColor(c);
            sw.setStroke(dp(1), Color.BLACK);
            sw.setSize(dp(20), dp(20));
            otherColor.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, sw, null);
            otherColor.setCompoundDrawablePadding(dp(6));
        } else {
            otherColor.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null);
        }
        suppressColorEvents = false;
    }

    private void pickOtherColor() {
        int start = isOtherColor() ? Prefs.bgColor(this) : 0xFF3F7FBF;
        ColorPickerDialog.show(this, start, color -> {
            Prefs.setBgColor(this, 0xFF000000 | color);
            syncColorRadios();
            refreshWidgetList();
        });
    }

    // ---------- pictures ----------

    private LinearLayout buildPicturePanel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(8), 0, 0);

        picCount = new TextView(this);
        picCount.setTextSize(15);
        box.addView(picCount);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        thumbs = new LinearLayout(this);
        thumbs.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(thumbs);
        box.addView(hs);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button addPics = new Button(this);
        addPics.setText("Add pictures");
        addPics.setAllCaps(false);
        addPics.setOnClickListener(v -> openDocs(REQ_LINK));
        btns.addView(addPics);
        Button clear = new Button(this);
        clear.setText("Remove all");
        clear.setAllCaps(false);
        clear.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage("Remove all standby pictures and links?")
                .setPositiveButton("Remove", (d, w) -> { Pictures.clear(this); refreshPictures(); })
                .setNegativeButton("Cancel", null)
                .show());
        btns.addView(clear);
        box.addView(btns);

        TextView sl = new TextView(this);
        sl.setText("Picture fit");
        box.addView(sl);
        RadioGroup scale = new RadioGroup(this);
        scale.setOrientation(RadioGroup.HORIZONTAL);
        scale.addView(radio(3000, "Fill screen (crop)"));
        scale.addView(radio(3001, "Fit whole picture"));
        scale.check(3000 + Prefs.picScale(this));
        scale.setOnCheckedChangeListener((g, checked) -> Prefs.setPicScale(this, checked - 3000));
        box.addView(scale);

        box.addView(seekRow("Change picture", 0, 240, Prefs.picIntervalMin(this),
                v -> v == 0 ? "each time it goes to sleep" : "every " + (v == 1 ? "minute" : v + " minutes"),
                v -> { Prefs.setPicIntervalMin(this, v); RefreshReceiver.scheduleNext(this); }));
        box.addView(switchRow("Shuffle", Prefs.picShuffle(this), v -> Prefs.setPicShuffle(this, v)));
        return box;
    }

    private void openDocs(int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(i, req);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No file picker available.", Toast.LENGTH_LONG).show();
        }
    }

    private void openFolder() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(i, REQ_FOLDER);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No folder picker available.", Toast.LENGTH_LONG).show();
        }
    }

    private void refreshPictures() {
        final List<Pictures.Ref> pics = Pictures.list(this);
        Pictures.Ref cur = Pictures.current(this);
        String folder = Pictures.folderName(this);
        StringBuilder t = new StringBuilder();
        if (pics.isEmpty()) t.append("No pictures yet.");
        else t.append(pics.size()).append(pics.size() == 1 ? " picture (single image)" : " pictures (carousel)");
        if (folder != null) t.append("\nLinked folder: ").append(folder);
        if (!pics.isEmpty()) t.append("\nRead fresh from the file every time. Tap a picture to remove it.");
        picCount.setText(t);
        thumbs.removeAllViews();
        for (final Pictures.Ref r : pics) {
            FrameLayout cell = new FrameLayout(this);
            ImageView iv = new ImageView(this);
            Bitmap b = Pictures.load(this, r, dp(70), dp(120));
            iv.setImageBitmap(b);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cell.addView(iv, new FrameLayout.LayoutParams(dp(70), dp(120)));
            if (r.kind != Pictures.IMPORTED) {
                TextView badge = new TextView(this);
                badge.setText(r.kind == Pictures.FOLDER ? "↗ folder" : "↗");
                badge.setTextColor(Color.WHITE);
                badge.setBackgroundColor(Color.BLACK);
                badge.setPadding(dp(3), 0, dp(3), 0);
                cell.addView(badge, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));
            }
            if (r.equals(cur)) {
                GradientDrawable g = new GradientDrawable();
                g.setStroke(dp(3), Color.BLACK);
                cell.setForeground(g);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(70), dp(120));
            lp.rightMargin = dp(6);
            cell.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setMessage(r.kind == Pictures.FOLDER
                            ? "This picture comes from the linked folder. Unlink the whole folder?"
                            : r.kind == Pictures.LINKED ? "Remove this link? (The file itself is not deleted.)"
                            : "Remove this picture?")
                    .setPositiveButton("Remove", (d, w) -> { Pictures.remove(this, r); refreshPictures(); })
                    .setNegativeButton("Cancel", null)
                    .show());
            thumbs.addView(cell, lp);
        }
    }

    @Override
    protected void onOtherResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FONT) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) importFont(data.getData());
            showSavedFontChoice();
            return;
        }
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == REQ_FOLDER) {
            Uri tree = data.getData();
            if (tree == null) return;
            try {
                getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception e) {
                Log.w(TAG, "could not keep folder permission", e);
            }
            Pictures.setFolder(this, tree);
            refreshPictures();
            RefreshReceiver.scheduleNext(this);
            return;
        }
        if (requestCode != REQ_PICTURES && requestCode != REQ_LINK) return;
        final List<Uri> uris = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) return;
        if (requestCode == REQ_LINK) {
            List<Uri> kept = new ArrayList<>();
            for (Uri u : uris) {
                try {
                    getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    kept.add(u);
                } catch (Exception e) {
                    Log.w(TAG, "could not keep permission for " + u, e);
                }
            }
            Pictures.addLinks(this, kept);
            if (kept.size() < uris.size()) {
                Toast.makeText(this, (uris.size() - kept.size()) + " picture(s) couldn't be linked; try copying them instead.",
                        Toast.LENGTH_LONG).show();
            }
            refreshPictures();
            RefreshReceiver.scheduleNext(this);
            return;
        }
        Toast.makeText(this, "Importing " + uris.size() + " picture(s)…", Toast.LENGTH_SHORT).show();
        Executors.newSingleThreadExecutor().execute(() -> {
            int ok = Pictures.importUris(getApplicationContext(), uris);
            runOnUiThread(() -> {
                Toast.makeText(this, "Imported " + ok + " of " + uris.size(), Toast.LENGTH_SHORT).show();
                refreshPictures();
                RefreshReceiver.scheduleNext(this);
            });
        });
    }

    // ---------- permissions ----------

    private void refreshPermissions() {
        permBox.removeAllViews();
        SleepService.ensureEnabled(this);
        boolean overlay = Settings.canDrawOverlays(this);
        boolean screenOff = SleepService.isEnabled(this);
        DevicePolicyManager dpm = getSystemService(DevicePolicyManager.class);
        ComponentName admin = new ComponentName(this, AdminReceiver.class);
        boolean isAdmin = dpm.isAdminActive(admin);
        boolean exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || getSystemService(AlarmManager.class).canScheduleExactAlarms();
        boolean notifNeeded = Prefs.notifEnabled(this);
        boolean notifOk = !notifNeeded || NotifyService.hasAccess(this);
        boolean allOk = overlay && screenOff && exact && notifOk;
        if (!allOk) permOpen = true;

        permHeader.setText(allOk ? "Permissions: all granted" : "Permissions need attention");
        Icons.around(permHeader, allOk ? R.drawable.ic_check : R.drawable.ic_warning,
                permOpen ? R.drawable.ic_expand : R.drawable.ic_collapsed);
        permHeader.setTextColor(allOk ? Color.DKGRAY : Color.BLACK);
        permHeader.setTypeface(allOk ? Typeface.DEFAULT : Typeface.DEFAULT_BOLD);
        permBox.setVisibility(permOpen ? View.VISIBLE : View.GONE);
        if (!permOpen) return;

        permBox.addView(permRow("Display over other apps (start standby from background)", overlay,
                () -> startSafely(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())))));
        permBox.addView(permRow("Screen off after refresh (accessibility: \"Eink Standby screen off\"). "
                + "Works like the power button, so fingerprint unlock keeps working.", screenOff,
                () -> {
                    Toast.makeText(this, "Turn on \"Eink Standby screen off\" under Downloaded apps.",
                            Toast.LENGTH_LONG).show();
                    startSafely(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                }));
        if (notifNeeded) {
            permBox.addView(permRow("Notification access (show notifications on standby)", notifOk, () -> {
                Intent i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                                NotifyService.component(this).flattenToString());
                try {
                    startActivity(i);
                } catch (ActivityNotFoundException e) {
                    startSafely(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                }
            }));
        }
        permBox.addView(permRow("Exact alarms", exact, null));

        // Device admin is only a fallback now: its lockNow() makes the next unlock need the PIN.
        if (isAdmin) {
            TextView note = new TextView(this);
            note.setText(screenOff
                    ? "Device admin is still on but no longer needed. Remove it so Android never asks for the PIN instead of your fingerprint."
                    : "Device admin is used as a fallback. Its lock makes the next unlock need your PIN; turn on the screen-off helper above to avoid that.");
            note.setPadding(dp(8), dp(6), 0, 0);
            permBox.addView(note);
            Button remove = new Button(this);
            remove.setText("Remove device admin");
            remove.setAllCaps(false);
            remove.setOnClickListener(v -> {
                dpm.removeActiveAdmin(admin);
                v.postDelayed(this::refreshPermissions, 500);
            });
            permBox.addView(remove);
        }
    }

    private View permRow(String label, boolean ok, Runnable fix) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText(label);
        Icons.around(t, ok ? R.drawable.ic_check : R.drawable.ic_close, 0);
        t.setTextSize(15);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (!ok && fix != null) {
            Button b = new Button(this);
            b.setText("Grant");
            b.setOnClickListener(v -> fix.run());
            row.addView(b);
        }
        row.setPadding(dp(8), dp(6), 0, dp(6));
        return row;
    }

    // ---------- widget list ----------

    private void refreshWidgetList() {
        widgetBox.removeAllViews();
        previews.clear();
        WidgetLayout.ensureRects(this);
        List<Integer> ids = Prefs.widgetIds(this);
        if (ids.isEmpty()) {
            TextView t = new TextView(this);
            t.setText("No widgets yet.");
            widgetBox.addView(t);
            return;
        }
        for (final int id : ids) {
            AppWidgetProviderInfo info = awm.getAppWidgetInfo(id);
            String name = info != null
                    ? WidgetPickerActivity.appLabel(getPackageManager(), info.provider.getPackageName())
                    + " — " + info.loadLabel(getPackageManager())
                    : "(missing widget " + id + ")";
            int[] r = Prefs.widgetRect(this, id);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(0, dp(10), 0, dp(10));
            TextView title = new TextView(this);
            title.setText(name);
            title.setTextSize(15);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            card.addView(title);
            TextView meta = new TextView(this);
            meta.setTextSize(11);
            meta.setText((info != null ? info.provider.flattenToShortString() : "")
                    + "  (id " + id + ")" + (r != null ? "  " + r[2] + "×" + r[3] + " dp" : ""));
            card.addView(meta);
            if (info != null && r != null) card.addView(livePreview(id, info, r[2], r[3]));

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            if (info != null) {
                row.addView(iconButton(R.drawable.ic_settings, "Widget settings", v -> openWidgetSettings(id)));
            }
            row.addView(iconButton(R.drawable.ic_refresh, "Ask the widget to redraw", v -> {
                WidgetUpdater.requestUpdate(this, id);
                widgetBox.postDelayed(this::refreshWidgetList, 1500);
            }));
            row.addView(iconButton(R.drawable.ic_close, "Remove widget", v -> new AlertDialog.Builder(this)
                    .setMessage("Remove this widget?")
                    .setPositiveButton("Remove", (d, w) -> removeWidget(id))
                    .setNegativeButton("Cancel", null)
                    .show()));
            card.addView(row);
            widgetBox.addView(card);
        }
    }

    /** Snapshot of the widget at its standby size, scaled down to fit the settings page. */
    private View livePreview(int id, AppWidgetProviderInfo info, int wDp, int hDp) {
        int availW = getResources().getDisplayMetrics().widthPixels - dp(32);
        float scale = Math.min(1f, availW / (float) dp(wDp));
        scale = Math.min(scale, dp(300) / (float) dp(hDp));
        FrameLayout outer = new WidgetPickerActivity.TouchBlocker(this);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                Math.round(dp(wDp) * scale), Math.round(dp(hDp) * scale));
        olp.topMargin = dp(6);
        outer.setLayoutParams(olp);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Prefs.mode(this) == Prefs.MODE_TRANSPARENT ? 0xFFDDDDDD : Prefs.bgColor(this));
        g.setStroke(dp(1), Color.LTGRAY);
        outer.setBackground(g);
        try {
            AppWidgetHostView v = host.createView(this, id, info);
            previews.put(id, v);
            WidgetLayout.applySize(v, wDp, hDp);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(wDp), dp(hDp));
            v.setPivotX(0);
            v.setPivotY(0);
            v.setScaleX(scale);
            v.setScaleY(scale);
            outer.addView(v, lp);
            if (!EinkWidgetHost.hasContent(v)) {
                TextView warn = new TextView(this);
                warn.setText("No content from this app yet.\nTap its settings button to set it up, or refresh to ask it to draw.");
                warn.setTextColor(Color.BLACK);
                warn.setBackgroundColor(0xFFEEEEEE);
                warn.setPadding(dp(8), dp(8), dp(8), dp(8));
                outer.addView(warn, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        } catch (Exception e) {
            Log.e(TAG, "live preview failed for " + id, e);
        }
        return outer;
    }

    // ---------- small UI helpers ----------

    interface IntFormat { String fmt(int v); }
    interface IntSink { void put(int v); }
    interface BoolSink { void put(boolean v); }

    private RadioButton radio(int id, String text) {
        RadioButton r = new RadioButton(this);
        r.setId(id);
        r.setText(text);
        r.setTextSize(15);
        return r;
    }

    private View header(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(18);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Color.BLACK);
        t.setPadding(0, dp(20), 0, dp(6));
        return t;
    }

    private View seekRow(String label, int min, int max, int value, IntFormat fmt, IntSink sink) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final TextView t = new TextView(this);
        t.setTextSize(15);
        t.setText(label + ": " + fmt.fmt(value));
        SeekBar sb = new SeekBar(this);
        sb.setMin(min);
        sb.setMax(max);
        sb.setProgress(value);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean fromUser) {
                t.setText(label + ": " + fmt.fmt(v));
                if (fromUser) sink.put(v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(t);
        box.addView(sb);
        box.setPadding(0, dp(4), 0, dp(8));
        return box;
    }

    private View switchRow(String label, boolean value, BoolSink sink) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(15);
        s.setChecked(value);
        s.setOnCheckedChangeListener((b, v) -> sink.put(v));
        s.setPadding(0, dp(6), 0, dp(6));
        return s;
    }

    private void pickTime(int minutes, IntSink sink) {
        new android.app.TimePickerDialog(this, (tp, h, m) -> sink.put(h * 60 + m),
                minutes / 60, minutes % 60, android.text.format.DateFormat.is24HourFormat(this)).show();
    }

    private View iconButton(int res, String description, View.OnClickListener l) {
        View b = Icons.button(this, res, description, l);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }

    @Override
    protected AppWidgetHostView hostViewFor(int id) {
        return previews.get(id);
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private void startSafely(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Log.e(TAG, "no activity for " + i, e);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
