package com.eziel.hy320launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(5, 5, 7);
    private static final int CARD = Color.rgb(25, 25, 30);
    private GridLayout grid;
    private TextView clock;
    private final List<ResolveInfo> installedApps = new ArrayList<>();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        createUi();
        refreshApps();
        updateClock();
    }

    @Override protected void onResume() {
        super.onResume();
        if (grid != null) refreshApps();
        updateClock();
    }

    private void createUi() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(30), dp(22), dp(30), dp(18));
        page.setBackgroundColor(BG);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = new TextView(this);
        logo.setText("HY320");
        logo.setTextColor(Color.WHITE);
        logo.setTextSize(26);
        logo.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        top.addView(logo, new LinearLayout.LayoutParams(0, -2, 1));
        clock = new TextView(this);
        clock.setTextColor(Color.LTGRAY);
        clock.setTextSize(15);
        top.addView(clock);
        page.addView(top);

        TextView title = new TextView(this);
        title.setText("Seus aplicativos");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.topMargin = dp(28);
        titleParams.bottomMargin = dp(14);
        page.addView(title, titleParams);

        ScrollView scroll = new ScrollView(this);
        grid = new GridLayout(this);
        grid.setColumnCount(4);
        scroll.addView(grid);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        TextView refresh = actionButton("↻  Atualizar");
        refresh.setOnClickListener(v -> refreshApps());
        actions.addView(refresh);
        TextView settings = actionButton("⚙  Configurações");
        LinearLayout.LayoutParams settingsParams = new LinearLayout.LayoutParams(-2, dp(48));
        settingsParams.leftMargin = dp(12);
        actions.addView(settings, settingsParams);
        settings.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (Exception ignored) { }
        });
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(-1, dp(54));
        actionsParams.topMargin = dp(10);
        page.addView(actions, actionsParams);
        setContentView(page);
    }

    private TextView actionButton(String text) {
        TextView button = new TextView(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTextSize(14);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(16), 0, dp(16), 0);
        button.setFocusable(true);
        button.setBackground(tileBackground(CARD, false));
        button.setOnFocusChangeListener((v, focused) ->
            v.setBackground(tileBackground(focused ? Color.rgb(58,58,66) : CARD, focused)));
        return button;
    }

    private void refreshApps() {
        if (grid == null) return;
        grid.removeAllViews();
        installedApps.clear();
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager pm = getPackageManager();
        installedApps.addAll(pm.queryIntentActivities(query, 0));
        for (int i = installedApps.size() - 1; i >= 0; i--) {
            if (getPackageName().equals(installedApps.get(i).activityInfo.packageName))
                installedApps.remove(i);
        }
        Collections.sort(installedApps, (a, b) ->
            a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));

        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        grid.setColumnCount(screenWidth >= dp(1000) ? 5 : 4);

        for (ResolveInfo info : installedApps) {
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setFocusable(true);
            tile.setClickable(true);
            tile.setPadding(dp(7), dp(12), dp(7), dp(10));
            tile.setBackground(tileBackground(CARD, false));

            TextView icon = new TextView(this);
            icon.setGravity(Gravity.CENTER);
            try { icon.setCompoundDrawablesWithIntrinsicBounds(null, info.loadIcon(pm), null, null); }
            catch (Exception ignored) { icon.setText("●"); }
            tile.addView(icon, new LinearLayout.LayoutParams(-1, dp(62)));

            TextView label = new TextView(this);
            label.setText(info.loadLabel(pm));
            label.setTextColor(Color.WHITE);
            label.setTextSize(13);
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(2);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-1, -2);
            labelParams.topMargin = dp(7);
            tile.addView(label, labelParams);

            tile.setOnFocusChangeListener((v, focused) ->
                v.setBackground(tileBackground(focused ? Color.rgb(58,58,66) : CARD, focused)));
            tile.setOnClickListener(v -> openApp(info.activityInfo.packageName));
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.height = dp(130);
            params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            params.setMargins(dp(6), dp(6), dp(6), dp(6));
            grid.addView(tile, params);
        }

        if (installedApps.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Nenhum aplicativo encontrado.");
            empty.setTextColor(Color.LTGRAY);
            empty.setTextSize(16);
            grid.addView(empty);
        } else {
            grid.getChildAt(0).requestFocus();
        }
    }

    private void openApp(String packageName) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(packageName);
        if (intent != null) startActivity(intent);
    }

    private void updateClock() {
        if (clock != null) clock.setText(new SimpleDateFormat(
            "EEE, dd MMM  •  HH:mm", new Locale("pt", "BR")).format(new Date()));
    }

    private GradientDrawable tileBackground(int color, boolean focused) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(17));
        if (focused) shape.setStroke(dp(2), Color.WHITE);
        return shape;
    }

    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
