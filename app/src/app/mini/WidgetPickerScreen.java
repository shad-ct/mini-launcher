 
package app.mini;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.UserHandle;
import android.os.UserManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Searchable picker listing all installed Android app widgets (including Google Tasks, WhatsApp, etc.). */
final class WidgetPickerScreen extends Screen {
    static final class Item {
        final AppWidgetProviderInfo info;
        final String appLabel, widgetLabel, low, size;
        Item(AppWidgetProviderInfo info, String appLabel, String widgetLabel, String size) {
            this.info = info;
            this.appLabel = appLabel;
            this.widgetLabel = widgetLabel;
            this.low = App.fold(appLabel + " " + widgetLabel);
            this.size = size;
        }
    }

    final List<Item> all = new ArrayList<>();
    final List<Item> shown = new ArrayList<>();
    final ListView lv;
    final TextView empty;
    final BaseAdapter ad;
    String query = "";

    WidgetPickerScreen(MainActivity a) {
        super(a, S.w_add);
        removeView(sv);

        EditText q = UI.search(a, S.w_search);
        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int i, int c, int n) { }
            public void onTextChanged(CharSequence s, int i, int b, int c) { }
            public void afterTextChanged(Editable e) { query = App.fold(e.toString().trim()); filter(); }
        });
        LinearLayout.LayoutParams qp = UI.lp(-1, -2);
        qp.setMargins(UI.dp(UI.SEARCH_M), UI.dp(UI.BODY_TOP), UI.dp(UI.SEARCH_M), UI.dp(UI.SP_1));
        addView(q, qp);

        FrameLayout fl = new FrameLayout(a);
        lv = new ListView(a);
        lv.setDivider(null);
        lv.setScrollingCacheEnabled(false);
        lv.setClipToPadding(false);
        lv.setPadding(0, UI.dp(4), 0, UI.dp(UI.BODY_BOTTOM));
        fade(lv);
        ad = new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View v, ViewGroup p) { return row(shown.get(i)); }
        };
        lv.setAdapter(ad);
        fl.addView(lv, -1, -1);

        empty = UI.tv(a, S.g(S.w_none), UI.TS_ROW, Pal.dim);
        empty.setGravity(Gravity.CENTER);
        empty.setVisibility(GONE);
        fl.addView(empty, new FrameLayout.LayoutParams(-1, -1));

        addView(fl, UI.lp(-1, 0));
        ((LinearLayout.LayoutParams) fl.getLayoutParams()).weight = 1;
        load();
    }

    private void load() {
        Apps.io.execute(() -> {
            ArrayList<Item> list = new ArrayList<>();
            try {
                AppWidgetManager awm = AppWidgetManager.getInstance(a.getApplicationContext());
                PackageManager pm = a.getPackageManager();
                UserManager um = (UserManager) a.getSystemService(Context.USER_SERVICE);
                List<AppWidgetProviderInfo> providers = new ArrayList<>();
                if (Build.VERSION.SDK_INT >= 21 && um != null) {
                    for (UserHandle u : um.getUserProfiles()) {
                        try { providers.addAll(awm.getInstalledProvidersForProfile(u)); } catch (Exception ignored) { }
                    }
                } else {
                    providers.addAll(awm.getInstalledProviders());
                }
                for (AppWidgetProviderInfo info : providers) {
                    String pkg = info.provider.getPackageName();
                    String appLbl = pkg;
                    try { appLbl = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); } catch (Exception ignored) { }
                    String wLbl = info.loadLabel(pm);
                    if (wLbl == null || wLbl.isEmpty()) wLbl = appLbl;
                    int cols = Math.max(1, (Math.round(info.minWidth / UI.dens) + 30) / 70);
                    int rows = Math.max(1, (Math.round(info.minHeight / UI.dens) + 30) / 70);
                    list.add(new Item(info, appLbl, wLbl, cols + "\u00d7" + rows));
                }
                Collections.sort(list, (x, y) -> {
                    int c = x.appLabel.compareToIgnoreCase(y.appLabel);
                    return c != 0 ? c : x.widgetLabel.compareToIgnoreCase(y.widgetLabel);
                });
            } catch (Throwable ignored) { }
            Apps.post(a, () -> {
                all.clear();
                all.addAll(list);
                filter();
            });
        });
    }

    private void filter() {
        shown.clear();
        for (Item it : all) {
            if (query.isEmpty() || it.low.contains(query)) shown.add(it);
        }
        ad.notifyDataSetChanged();
        empty.setVisibility(shown.isEmpty() ? VISIBLE : GONE);
    }

    private View row(Item it) {
        LinearLayout card = UI.row(a);
        card.setBackground(UI.round(Pal.surf, UI.R_CARD));
        card.setPadding(UI.dp(12), UI.dp(10), UI.dp(14), UI.dp(10));
        card.setMinimumHeight(UI.dp(64));

        ImageView img = new ImageView(a);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Drawable d = null;
        try {
            d = it.info.loadPreviewImage(a, 0);
            if (d == null) d = it.info.loadIcon(a, 0);
        } catch (Throwable ignored) { }
        if (d != null) img.setImageDrawable(d);
        card.addView(img, UI.lp(UI.dp(56), UI.dp(44)));

        LinearLayout txt = UI.col(a);
        txt.setPaddingRelative(UI.dp(12), 0, UI.dp(8), 0);
        TextView wl = UI.tv(a, it.widgetLabel, UI.TS_ROW, Pal.fg);
        wl.setSingleLine();
        wl.setEllipsize(android.text.TextUtils.TruncateAt.END);
        txt.addView(wl);
        TextView al = UI.tv(a, it.appLabel + " \u2022 " + it.size, UI.TS_CAPTION, Pal.dim);
        al.setSingleLine();
        al.setEllipsize(android.text.TextUtils.TruncateAt.END);
        txt.addView(al);
        card.addView(txt, UI.lpw());

        UI.press(card);
        UI.clk(card, v -> {
            a.pager.hideKeys();
            a.pop(false);
            a.pager.ensureWidgets().beginAdd(it.info);
        });

        FrameLayout wrap = new FrameLayout(a);
        FrameLayout.LayoutParams wp = new FrameLayout.LayoutParams(-1, -2);
        wp.setMargins(UI.dp(UI.CARD_M), UI.dp(4), UI.dp(UI.CARD_M), UI.dp(4));
        wrap.addView(card, wp);
        return wrap;
    }
}

