 
package app.mini;

import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Built-in system fonts, SAF .ttf/.otf/.zip installer, Google Fonts link opener, live preview, and sources. */
final class FontScreen extends Screen {
    static final int REQ_FONT = 10;
    private static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final String[] SYS_IDS = {"sys:default", "sys:light", "sys:condensed", "sys:serif", "sys:mono"};
    private static final int[] SYS_NAMES = {S.font_def, S.font_light, S.font_cond, S.font_serif, S.font_mono};
    private static final String[][] SOURCES = {
        {"Google Fonts", "fonts.google.com", "https://fonts.google.com"},
        {"Fontshare", "fontshare.com", "https://www.fontshare.com"},
        {"Open Foundry", "open-foundry.com", "https://open-foundry.com"},
        {"Nerd Fonts", "nerdfonts.com", "https://www.nerdfonts.com/font-downloads"}
    };

    FontScreen(MainActivity a) {
        super(a, S.set_fonts);
        build();
    }

    static File dir(Context c) {
        return new File(c.getFilesDir(), "fonts");
    }

    static Typeface load(Context c) {
        return resolve(c, Prefs.s(Prefs.FONT_ID));
    }

    static Typeface resolve(Context c, String id) {
        if (id == null || id.equals("sys:default")) return Typeface.DEFAULT;
        if (id.equals("sys:light")) return Typeface.create("sans-serif-light", Typeface.NORMAL);
        if (id.equals("sys:condensed")) return Typeface.create("sans-serif-condensed", Typeface.NORMAL);
        if (id.equals("sys:serif")) return Typeface.SERIF;
        if (id.equals("sys:mono")) return Typeface.MONOSPACE;
        if (id.startsWith("file:")) {
            File f = new File(dir(c), id.substring(5));
            if (f.isFile() && f.length() > 0) {
                try { return Typeface.createFromFile(f); } catch (Exception ignored) { }
            }
        }
        return Typeface.DEFAULT;
    }

    /** Copies a user-selected .ttf/.otf (or extracts the best font from a Google Fonts .zip) and validates it. */
    static String install(Context c, Uri uri) {
        String name = queryName(c, uri);
        if (name == null) name = "font_" + System.currentTimeMillis() + ".ttf";
        String low = name.toLowerCase(Locale.ROOT);
        File d = dir(c);
        if (!d.exists() && !d.mkdirs()) return null;
        if (low.endsWith(".zip")) return installZip(c, uri, d);
        if (!low.endsWith(".ttf") && !low.endsWith(".otf")) return null;
        String safe = safeName(name);
        File out = new File(d, safe);
        try (InputStream in = c.getContentResolver().openInputStream(uri);
             FileOutputStream fos = new FileOutputStream(out)) {
            if (in == null) return null;
            byte[] buf = new byte[8192];
            long total = 0;
            int n;
            while ((n = in.read(buf)) >= 0) {
                total += n;
                if (total > MAX_BYTES) { fos.close(); out.delete(); return null; }
                fos.write(buf, 0, n);
            }
            if (total == 0) { out.delete(); return null; }
            Typeface.createFromFile(out);
            return "file:" + safe;
        } catch (Exception e) {
            out.delete();
            return null;
        }
    }

    private static String installZip(Context c, Uri uri, File d) {
        String bestName = null;
        File bestFile = null;
        int bestScore = -1;
        try (InputStream raw = c.getContentResolver().openInputStream(uri);
             ZipInputStream zis = raw == null ? null : new ZipInputStream(raw)) {
            if (zis == null) return null;
            byte[] buf = new byte[8192];
            ZipEntry ze;
            while ((ze = zis.getNextEntry()) != null) {
                String n = ze.getName();
                if (ze.isDirectory() || n.contains("__MACOSX")) continue;
                String low = n.toLowerCase(Locale.ROOT);
                if (!low.endsWith(".ttf") && !low.endsWith(".otf")) continue;
                int score = low.contains("regular") ? 3 : (!low.contains("italic") && !low.contains("bold") ? 2 : 1);
                if (score <= bestScore) continue;
                String base = n.substring(n.lastIndexOf('/') + 1);
                File tmp = new File(d, safeName(base));
                long total = 0;
                int read;
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    while ((read = zis.read(buf)) >= 0) {
                        total += read;
                        if (total > MAX_BYTES) { total = -1; break; }
                        fos.write(buf, 0, read);
                    }
                }
                if (total <= 0) { tmp.delete(); continue; }
                try {
                    Typeface.createFromFile(tmp);
                    if (bestFile != null && !bestFile.equals(tmp)) bestFile.delete();
                    bestFile = tmp;
                    bestName = tmp.getName();
                    bestScore = score;
                } catch (Exception ignored) {
                    tmp.delete();
                }
            }
            return bestName != null ? "file:" + bestName : null;
        } catch (Exception e) {
            if (bestFile != null) bestFile.delete();
            return null;
        }
    }

    private static String safeName(String name) {
        String safe = name.replaceAll("[^A-Za-z0-9._-]", "_");
        return safe.length() > 64 ? safe.substring(safe.length() - 64) : safe;
    }

    private static String queryName(Context c, Uri uri) {
        try (Cursor cur = c.getContentResolver().query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) return cur.getString(0);
        } catch (Exception ignored) { }
        return uri.getLastPathSegment();
    }

    /** Converts Google Fonts specimen/CSS links to direct download URLs (zero INTERNET permission needed). */
    static String resolveFontLink(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (!s.startsWith("http://") && !s.startsWith("https://")) return null;
        int sp = s.indexOf("fonts.google.com/specimen/");
        if (sp >= 0) {
            String fam = s.substring(sp + 26);
            int q = fam.indexOf('?'); if (q >= 0) fam = fam.substring(0, q);
            int sl = fam.indexOf('/'); if (sl >= 0) fam = fam.substring(0, sl);
            if (!fam.isEmpty()) return "https://fonts.google.com/download?family=" + Uri.encode(fam.replace('+', ' '));
        }
        if (s.contains("fonts.googleapis.com/css")) {
            Uri u = Uri.parse(s);
            String fam = u.getQueryParameter("family");
            if (fam != null && !fam.isEmpty()) {
                int colon = fam.indexOf(':');
                if (colon > 0) fam = fam.substring(0, colon);
                return "https://fonts.google.com/download?family=" + Uri.encode(fam.replace('+', ' '));
            }
        }
        return s;
    }

    private void pasteLinkDialog() {
        EditText e = new EditText(a);
        e.setSingleLine();
        e.setHint(S.g(S.font_paste_hint));
        e.setTypeface(UI.tf);
        e.setTextColor(Pal.fg);
        e.setHintTextColor(Pal.dim);
        e.setPadding(UI.dp(24), UI.dp(8), UI.dp(24), UI.dp(8));
        Runnable paste = () -> {
            ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(a);
                if (t != null) e.setText(t.toString().trim());
            }
        };
        paste.run();
        Runnable go = () -> {
            String url = resolveFontLink(e.getText().toString());
            if (url == null) BottomSheet.info(a, S.g(S.font_paste), S.g(S.font_link_bad));
            else Links.open(a, url);
        };
        new BottomSheet(a).title(S.font_paste).view(e)
                .buttons(new CharSequence[] {S.g(S.cancel), S.g(S.font_paste_btn), S.g(S.open)},
                        new Runnable[] {null, paste, go}).show();
    }

    static void pick(MainActivity a) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
                    "font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-opentype",
                    "application/zip", "application/octet-stream"
                });
        try { a.startActivityForResult(i, REQ_FONT); } catch (Exception ignored) { }
    }

    void build() {
        body.removeAllViews();
        String cur = Prefs.s(Prefs.FONT_ID);
        if (cur == null) cur = "sys:default";

        LinearLayout prev = newCard();
        prev.setPadding(UI.dp(UI.CARD_PAD), UI.dp(UI.SP_2), UI.dp(UI.CARD_PAD), UI.dp(UI.SP_2));
        prev.addView(UI.tv(a, S.g(S.font_preview), UI.TS_CAPTION, Pal.dim));
        TextView pClock = UI.tv(a, "12:34", 28, Pal.fg);
        pClock.setPadding(0, UI.dp(6), 0, 0);
        prev.addView(pClock);
        TextView pDate = UI.tv(a, "Fri, Dec 25", UI.TS_ROW, Pal.dim);
        pDate.setPadding(0, UI.dp(2), 0, UI.dp(10));
        prev.addView(pDate);
        TextView pSample = UI.tv(a, S.g(S.font_sample), UI.TS_ROW, Pal.fg);
        pSample.setLineSpacing(0, 1.25f);
        prev.addView(pSample);

        // Merged Font size slider right beneath the live preview.
        int curPct = Prefs.fontPct();
        LinearLayout szCard = newCard();
        LinearLayout szRow = UI.col(a);
        szRow.setPadding(UI.dp(UI.CARD_PAD), UI.dp(UI.ROW_PY), UI.dp(UI.CARD_PAD), UI.dp(UI.SP_1));
        LinearLayout szHead = UI.row(a);
        szHead.addView(UI.tv(a, S.g(S.set_font), UI.TS_ROW, Pal.fg), UI.lpw());
        TextView szVal = UI.tv(a, curPct + "%", UI.TS_ROW, Pal.dim);
        szHead.addView(szVal);
        szRow.addView(szHead);
        SeekBar sb = new SeekBar(a);
        sb.setMax(15);
        sb.setProgress((curPct - 75) / 5);
        sb.setMinimumHeight(UI.dp(UI.ICON_TOUCH));
        sb.setPadding(0, 0, 0, 0);
        sb.setProgressTintList(ColorStateList.valueOf(Pal.fg));
        sb.setThumbTintList(ColorStateList.valueOf(Pal.fg));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(Pal.track));
        sb.setContentDescription(S.g(S.set_font));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { szVal.setText((75 + p * 5) + "%"); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) {
                int v = 75 + s.getProgress() * 5;
                if (v == Prefs.fontPct()) return;
                Prefs.put(Prefs.FONT_PCT, v);
                MainActivity.reopen = "fonts";
                a.recreate();
            }
        });
        szRow.addView(sb, UI.lp(-1, -2));
        szCard.addView(szRow);

        LinearLayout instCard = newCard();
        LinearLayout inst = UI.item(a, S.g(S.font_install), S.g(S.font_install_d), UI.TS_OPTION, UI.CARD_PAD);
        UI.chev(inst, false);
        UI.press(inst);
        UI.clk(inst, v -> pick(a));
        instCard.addView(inst);
        LinearLayout paste = UI.item(a, S.g(S.font_paste), S.g(S.font_paste_d), UI.TS_OPTION, UI.CARD_PAD);
        UI.chev(paste, false);
        UI.press(paste);
        UI.clk(paste, v -> pasteLinkDialog());
        instCard.addView(paste);

        File[] files = dir(a).listFiles();
        if (files != null && files.length > 0) {
            Arrays.sort(files);
            header(S.g(S.font_custom));
            LinearLayout cc = newCard();
            for (File f : files) {
                String name = f.getName();
                String low = name.toLowerCase(Locale.ROOT);
                if (!f.isFile() || (!low.endsWith(".ttf") && !low.endsWith(".otf"))) continue;
                String id = "file:" + name;
                String label = name.substring(0, name.length() - 4).replace('_', ' ');
                cc.addView(fontRow(label, id, resolve(a, id), id.equals(cur), f));
            }
        }

        header(S.g(S.font_builtin));
        LinearLayout sc = newCard();
        for (int i = 0; i < SYS_IDS.length; i++) {
            sc.addView(fontRow(S.g(SYS_NAMES[i]), SYS_IDS[i], resolve(a, SYS_IDS[i]), SYS_IDS[i].equals(cur), null));
        }

        header(S.g(S.font_sources));
        note(S.g(S.font_sources_d));
        LinearLayout srcCard = newCard();
        for (String[] s : SOURCES) srcCard.addView(Links.row(a, s[0], s[1], s[2]));
    }

    private void header(String title) {
        TextView t = UI.tv(a, title, UI.TS_CAPTION, Pal.dim);
        t.setPadding(UI.dp(UI.EDGE), UI.dp(14), UI.dp(UI.EDGE), UI.dp(4));
        body.addView(t);
    }

    private LinearLayout newCard() {
        LinearLayout c = UI.col(a);
        c.setBackground(UI.round(Pal.surf, UI.R_CARD));
        LinearLayout.LayoutParams p = UI.lp(-1, -2);
        p.setMargins(UI.dp(UI.CARD_M), UI.dp(4), UI.dp(UI.CARD_M), UI.dp(4));
        body.addView(c, p);
        return c;
    }

    private View fontRow(String label, String id, Typeface tf, boolean sel, File customFile) {
        LinearLayout r = UI.row(a);
        r.setMinimumHeight(UI.dp(56));
        r.setPaddingRelative(UI.dp(UI.CARD_PAD), UI.dp(8), UI.dp(customFile != null ? 4 : UI.CARD_PAD), UI.dp(8));
        LinearLayout col = UI.col(a);
        TextView n = UI.tv(a, label, UI.TS_OPTION, Pal.fg);
        n.setTypeface(tf);
        n.setSingleLine();
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(n);
        TextView sub = UI.tv(a, "Aa Bb 123", UI.TS_CAPTION, Pal.dim);
        sub.setTypeface(tf);
        col.addView(sub);
        r.addView(col, UI.lpw());
        if (sel) {
            ImageView ck = UI.icon(a, Ic.CHECK, Pal.fg, UI.ICON);
            ck.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams cp = UI.lp(UI.dp(UI.ICON), UI.dp(UI.ICON));
            cp.setMarginEnd(UI.dp(customFile != null ? 4 : 0));
            r.addView(ck, cp);
        }
        if (customFile != null) {
            FrameLayout del = new FrameLayout(a);
            del.addView(UI.icon(a, Ic.X, Pal.dim, 20), new FrameLayout.LayoutParams(UI.dp(20), UI.dp(20), Gravity.CENTER));
            del.setContentDescription(S.g(S.cd_remove));
            UI.iconPress(del);
            UI.clk(del, v -> {
                customFile.delete();
                if (sel) {
                    Prefs.put(Prefs.FONT_ID, "sys:default");
                    MainActivity.reopen = "fonts";
                    a.recreate();
                } else build();
            });
            r.addView(del, UI.lp(UI.dp(44), UI.dp(44)));
        }
        UI.press(r);
        UI.clk(r, v -> {
            if (sel) return;
            Prefs.put(Prefs.FONT_ID, id);
            MainActivity.reopen = "fonts";
            a.recreate();
        });
        return r;
    }
}
