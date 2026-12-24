package com.eziel.hy320launcher;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int BLACK = Color.rgb(0, 0, 0);
    private static final int SURFACE = Color.rgb(19, 20, 24);
    private static final int BLUE = Color.rgb(0, 153, 255);
    private TextView clock;
    private TextView selectedAppName;
    private TextView wifiStatus;
    private TextView bluetoothStatus;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = new Runnable() { public void run() { updateClock(); handler.postDelayed(this, 1000); } };
    private final BroadcastReceiver connectionReceiver = new BroadcastReceiver() { public void onReceive(Context context, Intent intent) { updateConnectionIndicators(); } };
    private LinearLayout favoritesRow;
    private LinearLayout appsGrid;
    private final List<ResolveInfo> installedApps = new ArrayList<>();
    private final List<ResolveInfo> favorites = new ArrayList<>();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BLACK);
        getWindow().setNavigationBarColor(BLACK);
        getWindow().getDecorView().setSystemUiVisibility(0);
        createUi();
        refreshApps();
        updateClock();
        handler.post(clockTick);
        IntentFilter filter = new IntentFilter();
        filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        try { registerReceiver(connectionReceiver, filter); } catch (Exception ignored) { }
        updateConnectionIndicators();
    }

    @Override protected void onResume() {
        super.onResume();
        if (appsGrid != null) refreshApps();
        updateClock();
        updateConnectionIndicators();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(clockTick);
        try { unregisterReceiver(connectionReceiver); } catch (Exception ignored) { }
        super.onDestroy();
    }

    private void createUi() {
        ScrollView pageScroll = new ScrollView(this);
        pageScroll.setFillViewport(true);
        pageScroll.setBackgroundColor(BLACK);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(34), dp(18), dp(34), dp(24));
        pageScroll.addView(page);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(10));

        TextView input = navItem("▣  INPUT", false);
        input.setOnClickListener(v -> showInputMenu());
        header.addView(input, new LinearLayout.LayoutParams(-2, dp(48)));

        wifiStatus = navItem("○ Wi-Fi", false);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(-2, dp(48));
        statusLp.leftMargin = dp(16);
        header.addView(wifiStatus, statusLp);

        bluetoothStatus = navItem("○ Bluetooth", false);
        statusLp = new LinearLayout.LayoutParams(-2, dp(48));
        statusLp.leftMargin = dp(10);
        header.addView(bluetoothStatus, statusLp);

        View spacer = new View(this);
        header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));

        TextView settings = navItem("⚙", false);
        settings.setOnClickListener(v -> openSettings());
        header.addView(settings, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView about = navItem("ⓘ", false);
        about.setOnClickListener(v -> showAbout());
        statusLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        statusLp.leftMargin = dp(6);
        header.addView(about, statusLp);

        clock = new TextView(this);
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(20);
        clock.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        statusLp = new LinearLayout.LayoutParams(-2, dp(48));
        statusLp.leftMargin = dp(18);
        header.addView(clock, statusLp);
        page.addView(header, new LinearLayout.LayoutParams(-1, dp(58)));

        selectedAppName = sectionTitle("Selecione um aplicativo");
        selectedAppName.setTextSize(31);
        LinearLayout.LayoutParams selectedLp = new LinearLayout.LayoutParams(-1, dp(48));
        selectedLp.topMargin = dp(12);
        page.addView(selectedAppName, selectedLp);
        TextView favoriteTitle = sectionTitle("★  Favoritos");
        LinearLayout.LayoutParams sectionParams = new LinearLayout.LayoutParams(-1, -2);
        sectionParams.topMargin = dp(15);
        sectionParams.bottomMargin = dp(12);
        page.addView(favoriteTitle, sectionParams);

        HorizontalScrollView horizontal = new HorizontalScrollView(this);
        horizontal.setHorizontalScrollBarEnabled(false);
        favoritesRow = new LinearLayout(this);
        favoritesRow.setOrientation(LinearLayout.HORIZONTAL);
        favoritesRow.setGravity(Gravity.CENTER_VERTICAL);
        horizontal.addView(favoritesRow);
        page.addView(horizontal, new LinearLayout.LayoutParams(-1, dp(204)));

        TextView allTitle = sectionTitle("▦  Todos os Aplicativos");
        sectionParams = new LinearLayout.LayoutParams(-1, -2);
        sectionParams.topMargin = dp(24);
        sectionParams.bottomMargin = dp(12);
        page.addView(allTitle, sectionParams);

        appsGrid = new LinearLayout(this);
        appsGrid.setOrientation(LinearLayout.VERTICAL);
        page.addView(appsGrid, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        TextView refresh = navItem("↻  Atualizar aplicativos", false);
        refresh.setOnClickListener(v -> refreshApps());
        footer.addView(refresh);
        TextView footerSettings = navItem("⚙  Sistema", false);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(-2, dp(46));
        footerParams.leftMargin = dp(18);
        footer.addView(footerSettings, footerParams);
        footerSettings.setOnClickListener(v -> openSettings());
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(-1, dp(58));
        footerLp.topMargin = dp(18);
        page.addView(footer, footerLp);

        setContentView(pageScroll);
    }

    private TextView navItem(String text, boolean active) {
        TextView item = new TextView(this);
        item.setText(text);
        item.setTextColor(active ? Color.WHITE : Color.rgb(185, 187, 194));
        item.setTextSize(16);
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(10), 0, dp(10), 0);
        item.setFocusable(true);
        item.setBackground(roundRect(Color.TRANSPARENT, 12, active ? BLUE : Color.TRANSPARENT, active ? 1 : 0));
        item.setOnFocusChangeListener((v, focused) -> {
            v.setBackground(roundRect(focused ? Color.rgb(30, 38, 50) : Color.TRANSPARENT,
                    12, focused ? BLUE : Color.TRANSPARENT, focused ? 2 : 0));
            ((TextView) v).setTextColor(focused || active ? Color.WHITE : Color.rgb(185, 187, 194));
        });
        return item;
    }

    private TextView sectionTitle(String text) {
        TextView title = new TextView(this);
        title.setText(text);
        title.setTextColor(Color.WHITE);
        title.setTextSize(23);
        title.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        return title;
    }

    private void refreshApps() {
        if (appsGrid == null || favoritesRow == null) return;
        favoritesRow.removeAllViews();
        appsGrid.removeAllViews();
        installedApps.clear();
        favorites.clear();

        PackageManager pm = getPackageManager();
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> seenPackages = new HashSet<>();
        for (ResolveInfo info : pm.queryIntentActivities(query, 0)) {
            String pkg = info.activityInfo.packageName;
            if (!getPackageName().equals(pkg) && seenPackages.add(pkg)) installedApps.add(info);
        }
        Collections.sort(installedApps, (a, b) ->
                a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));

        String[] preferred = {"youtube", "netflix", "prime video", "amazon prime", "disney", "max", "hbo", "spotify"};
        for (String key : preferred) {
            for (ResolveInfo info : installedApps) {
                String label = info.loadLabel(pm).toString().toLowerCase(Locale.ROOT);
                if (label.contains(key) && !favorites.contains(info)) {
                    favorites.add(info);
                    break;
                }
            }
        }
        for (ResolveInfo info : installedApps) {
            if (favorites.size() >= 8) break;
            if (!favorites.contains(info)) favorites.add(info);
        }

        for (int i = 0; i < favorites.size(); i++) {
            ResolveInfo info = favorites.get(i);
            LinearLayout card = createAppCard(info, true, i == 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(218), dp(190));
            lp.rightMargin = dp(14);
            favoritesRow.addView(card, lp);
        }

        int screenWidthDp = (int) (getResources().getDisplayMetrics().widthPixels /
                getResources().getDisplayMetrics().density);
        int columns = screenWidthDp >= 1100 ? 8 : screenWidthDp >= 760 ? 6 : 4;
        int rows = (int) Math.ceil(installedApps.size() / (double) columns);
        for (int row = 0; row < rows; row++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.TOP);
            for (int col = 0; col < columns; col++) {
                int index = row * columns + col;
                if (index >= installedApps.size()) break;
                LinearLayout tile = createAppCard(installedApps.get(index), false, false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(148), 1f);
                lp.setMargins(dp(4), dp(3), dp(4), dp(8));
                line.addView(tile, lp);
            }
            appsGrid.addView(line, new LinearLayout.LayoutParams(-1, dp(156)));
        }

        if (installedApps.isEmpty()) {
            TextView empty = sectionTitle("Nenhum aplicativo encontrado.");
            appsGrid.addView(empty);
        }
        if (favoritesRow.getChildCount() > 0) favoritesRow.getChildAt(0).requestFocus();
    }

    private LinearLayout createAppCard(ResolveInfo info, boolean large, boolean selected) {
        PackageManager pm = getPackageManager();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setFocusable(true);
        card.setClickable(true);
        card.setPadding(dp(6), dp(8), dp(6), dp(7));
        card.setBackground(roundRect(large ? Color.rgb(12, 13, 16) : BLACK, large ? 20 : 16,
                selected ? BLUE : Color.rgb(48, 49, 54), selected ? 2 : 1));

        Drawable appIcon;
        try { appIcon = info.loadIcon(pm); }
        catch (Exception e) { appIcon = getApplicationInfo().loadIcon(pm); }

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(appIcon);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setAdjustViewBounds(true);
        icon.setBackground(roundRect(iconBackdrop(appIcon), 18, Color.TRANSPARENT, 0));
        int iconSize = large ? 116 : 82;
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(iconSize), dp(iconSize));
        iconLp.gravity = Gravity.CENTER;
        card.addView(icon, iconLp);

        TextView label = new TextView(this);
        label.setText(info.loadLabel(pm));
        label.setTextColor(Color.WHITE);
        label.setTextSize(large ? 15 : 12);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2);
        label.setIncludeFontPadding(true);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(-1, -2);
        labelLp.topMargin = dp(7);
        card.addView(label, labelLp);

        card.setOnFocusChangeListener((v, focused) -> {
            if (focused && selectedAppName != null) selectedAppName.setText(info.loadLabel(pm).toString());
            v.setScaleX(focused ? 1.045f : 1f);
            v.setScaleY(focused ? 1.045f : 1f);
            v.setElevation(focused ? dp(12) : 0);
            v.setBackground(roundRect(focused ? Color.rgb(25, 31, 40) :
                    (large ? Color.rgb(12, 13, 16) : BLACK), large ? 20 : 16,
                    focused ? BLUE : Color.rgb(48, 49, 54), focused ? 3 : 1));
        });
        card.setOnClickListener(v -> openApp(info.activityInfo.packageName));
        return card;
    }

    // Sample the icon artwork and use a softened version of its own color behind it.
    private int iconBackdrop(Drawable drawable) {
        Bitmap bitmap = Bitmap.createBitmap(28, 28, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        android.graphics.Rect old = new android.graphics.Rect(drawable.getBounds());
        drawable.setBounds(0, 0, 28, 28);
        drawable.draw(canvas);
        drawable.setBounds(old);

        long r = 0, g = 0, b = 0, count = 0;
        for (int y = 0; y < 28; y++) for (int x = 0; x < 28; x++) {
            int c = bitmap.getPixel(x, y);
            if (Color.alpha(c) > 100) {
                r += Color.red(c); g += Color.green(c); b += Color.blue(c); count++;
            }
        }
        bitmap.recycle();
        if (count == 0) return SURFACE;
        float red = (float) r / count, green = (float) g / count, blue = (float) b / count;
        // Keep the brand hue while darkening bright artwork so the full logo stays legible.
        return Color.rgb((int) (red * .48f), (int) (green * .48f), (int) (blue * .48f));
    }

    private GradientDrawable roundRect(int color, int radius, int strokeColor, int strokeWidth) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        if (strokeWidth > 0) shape.setStroke(dp(strokeWidth), strokeColor);
        return shape;
    }

    private void openApp(String packageName) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(packageName);
        if (intent != null) startActivity(intent);
    }

    private void showInputMenu() {
        String[] inputs = {"USB", "HDMI"};
        new android.app.AlertDialog.Builder(this)
                .setTitle("Selecionar entrada")
                .setItems(inputs, (dialog, which) -> {
                    if (which == 0) openUsb();
                    else openHdmi();
                }).setNegativeButton("Cancelar", null).show();
    }

    private void openUsb() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("*/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Não foi possível abrir o conteúdo USB.", Toast.LENGTH_LONG).show();
        }
    }

    private void openHdmi() {
        String[] actions = {"android.settings.HDMI_SETTINGS", "android.settings.DISPLAY_SETTINGS"};
        for (String action : actions) {
            try {
                Intent intent = new Intent(action);
                if (intent.resolveActivity(getPackageManager()) != null) {
                    startActivity(intent);
                    return;
                }
            } catch (Exception ignored) { }
        }
        Toast.makeText(this, "A troca para HDMI depende do seletor de entrada do firmware. Use o botão Source/Input do projetor.", Toast.LENGTH_LONG).show();
    }

    private void updateConnectionIndicators() {
        if (wifiStatus != null) {
            boolean connected = false;
            try {
                ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
                Network network = cm.getActiveNetwork();
                NetworkCapabilities caps = network == null ? null : cm.getNetworkCapabilities(network);
                connected = caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            } catch (Exception ignored) { }
            wifiStatus.setText(connected ? "● Wi-Fi" : "○ Wi-Fi");
            wifiStatus.setTextColor(connected ? Color.rgb(74, 210, 130) : Color.rgb(145, 145, 150));
        }
        if (bluetoothStatus != null) {
            boolean enabled = false;
            boolean connected = false;
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                enabled = adapter != null && adapter.isEnabled();
                if (enabled) {
                    connected = adapter.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothProfile.STATE_CONNECTED
                            || adapter.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothProfile.STATE_CONNECTED;
                }
            } catch (Exception ignored) { }
            bluetoothStatus.setText(connected ? "● Bluetooth" : enabled ? "◐ Bluetooth" : "○ Bluetooth");
            bluetoothStatus.setTextColor(connected ? Color.rgb(74, 210, 130) :
                    enabled ? Color.rgb(245, 190, 70) : Color.rgb(145, 145, 150));
        }
    }

    private void openSettings() {
        try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        catch (Exception ignored) { }
    }

    private void showAbout() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("HY320 Launcher")
                .setMessage("Interface leve para seu projetor HY320 Mini.")
                .setPositiveButton("OK", null).show();
    }

    private void updateClock() {
        if (clock != null) {
            clock.setText(new SimpleDateFormat("HH:mm  •  dd/MM EEE", new Locale("pt", "BR"))
                    .format(new Date()));
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
