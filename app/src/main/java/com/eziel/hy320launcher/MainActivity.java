package com.eziel.hy320launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int BLACK = Color.rgb(5, 6, 9);
    private static final int PANEL = Color.rgb(17, 19, 25);
    private static final int BLUE = Color.rgb(42, 145, 255);
    private static final int MUTED = Color.rgb(150, 157, 170);

    private TextView clock, date, selectedAppName, wifiStatus, bluetoothStatus;
    private LinearLayout appsGrid;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean receiverRegistered;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = new Runnable() {
        @Override public void run() { updateClock(); handler.postDelayed(this, 1000); }
    };
    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { updateConnectionIndicators(); }
    };
    private final List<ResolveInfo> installedApps = new ArrayList<>();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BLACK);
        getWindow().setNavigationBarColor(BLACK);
        getWindow().getDecorView().setSystemUiVisibility(0);
        connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        createUi();
        refreshApps();
        updateClock();
        handler.post(clockTick);
        registerStateUpdates();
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
        if (receiverRegistered) {
            try { unregisterReceiver(stateReceiver); } catch (Exception ignored) { }
            receiverRegistered = false;
        }
        if (connectivityManager != null && networkCallback != null) {
            try { connectivityManager.unregisterNetworkCallback(networkCallback); } catch (Exception ignored) { }
        }
        super.onDestroy();
    }

    private void createUi() {
        ScrollView root = new ScrollView(this);
        root.setFillViewport(true);
        root.setBackgroundColor(BLACK);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(38), dp(18), dp(38), dp(24));
        root.addView(page);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setOrientation(LinearLayout.HORIZONTAL);

        TextView input = pill("▣  INPUT", MUTED);
        input.setOnClickListener(v -> showInputMenu());
        top.addView(input, new LinearLayout.LayoutParams(-2, dp(44)));

        wifiStatus = pill("●  Wi-Fi", MUTED);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(44));
        p.leftMargin = dp(10);
        top.addView(wifiStatus, p);

        bluetoothStatus = pill("●  Bluetooth", MUTED);
        p = new LinearLayout.LayoutParams(-2, dp(44));
        p.leftMargin = dp(8);
        top.addView(bluetoothStatus, p);

        View gap = new View(this);
        top.addView(gap, new LinearLayout.LayoutParams(0, 1, 1));

        LinearLayout timeBox = new LinearLayout(this);
        timeBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        timeBox.setOrientation(LinearLayout.VERTICAL);
        clock = new TextView(this);
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(23);
        clock.setGravity(Gravity.RIGHT);
        clock.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        date = new TextView(this);
        date.setTextColor(MUTED);
        date.setTextSize(11);
        date.setGravity(Gravity.RIGHT);
        timeBox.addView(clock);
        timeBox.addView(date);
        top.addView(timeBox, new LinearLayout.LayoutParams(-2, dp(48)));
        page.addView(top, new LinearLayout.LayoutParams(-1, dp(52)));

        selectedAppName = new TextView(this);
        selectedAppName.setText("Seus aplicativos");
        selectedAppName.setTextColor(Color.WHITE);
        selectedAppName.setTextSize(34);
        selectedAppName.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        selectedAppName.setSingleLine(true);
        selectedAppName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, dp(48));
        titleLp.topMargin = dp(28);
        page.addView(selectedAppName, titleLp);

        TextView subtitle = new TextView(this);
        subtitle.setText("APLICATIVOS");
        subtitle.setTextColor(Color.rgb(103, 115, 134));
        subtitle.setTextSize(11);
        subtitle.setLetterSpacing(0.18f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, dp(24));
        subLp.topMargin = dp(2);
        subLp.bottomMargin = dp(13);
        page.addView(subtitle, subLp);

        appsGrid = new LinearLayout(this);
        appsGrid.setOrientation(LinearLayout.VERTICAL);
        page.addView(appsGrid, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        TextView refresh = pill("↻  Atualizar aplicativos", MUTED);
        refresh.setOnClickListener(v -> refreshApps());
        bottom.addView(refresh, new LinearLayout.LayoutParams(-2, dp(40)));
        TextView settings = pill("⚙  Configurações", MUTED);
        settings.setOnClickListener(v -> openSettings());
        p = new LinearLayout.LayoutParams(-2, dp(40));
        p.leftMargin = dp(10);
        bottom.addView(settings, p);
        LinearLayout.LayoutParams bottomLp = new LinearLayout.LayoutParams(-1, dp(48));
        bottomLp.topMargin = dp(14);
        page.addView(bottom, bottomLp);

        setContentView(root);
    }

    private TextView pill(String text, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(13);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(14), 0, dp(14), 0);
        view.setFocusable(true);
        view.setClickable(true);
        view.setBackground(roundRect(Color.rgb(19, 22, 29), 22, Color.rgb(39, 44, 54), 1));
        view.setOnFocusChangeListener((v, focused) -> {
            v.setBackground(roundRect(focused ? Color.rgb(30, 43, 61) : Color.rgb(19, 22, 29),
                    22, focused ? BLUE : Color.rgb(39, 44, 54), focused ? 2 : 1));
            ((TextView) v).setTextColor(focused ? Color.WHITE : color);
        });
        return view;
    }

    private void refreshApps() {
        if (appsGrid == null) return;
        appsGrid.removeAllViews();
        installedApps.clear();
        PackageManager pm = getPackageManager();
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> seen = new HashSet<>();
        for (ResolveInfo info : pm.queryIntentActivities(query, 0)) {
            if (info.activityInfo == null) continue;
            String pkg = info.activityInfo.packageName;
            if (!getPackageName().equals(pkg) && seen.add(pkg)) installedApps.add(info);
        }
        Collections.sort(installedApps, (a, b) ->
                a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));

        int widthDp = (int) (getResources().getDisplayMetrics().widthPixels /
                getResources().getDisplayMetrics().density);
        int columns = widthDp >= 1150 ? 6 : widthDp >= 850 ? 5 : widthDp >= 600 ? 4 : 3;
        int rows = (int) Math.ceil(installedApps.size() / (double) columns);
        for (int row = 0; row < rows; row++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);
            for (int col = 0; col < columns; col++) {
                int index = row * columns + col;
                if (index >= installedApps.size()) break;
                LinearLayout tile = createAppCard(installedApps.get(index));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(176), 1f);
                lp.setMargins(dp(6), dp(6), dp(6), dp(9));
                line.addView(tile, lp);
            }
            appsGrid.addView(line, new LinearLayout.LayoutParams(-1, dp(188)));
        }
        if (installedApps.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Nenhum aplicativo encontrado");
            empty.setTextColor(MUTED);
            empty.setTextSize(18);
            appsGrid.addView(empty);
        } else {
            selectedAppName.setText(installedApps.get(0).loadLabel(pm).toString());
            if (appsGrid.getChildCount() > 0) {
                LinearLayout firstRow = (LinearLayout) appsGrid.getChildAt(0);
                if (firstRow.getChildCount() > 0) firstRow.getChildAt(0).requestFocus();
            }
        }
    }

    private LinearLayout createAppCard(ResolveInfo info) {
        PackageManager pm = getPackageManager();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setFocusable(true);
        card.setClickable(true);
        card.setPadding(dp(8), dp(10), dp(8), dp(8));

        Drawable artwork;
        try { artwork = info.loadIcon(pm); }
        catch (Exception e) { artwork = getApplicationInfo().loadIcon(pm); }

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(artwork);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setBackground(roundRect(iconBackdrop(artwork), 23, Color.TRANSPARENT, 0));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(112), dp(112));
        iconLp.gravity = Gravity.CENTER;
        card.addView(icon, iconLp);

        TextView label = new TextView(this);
        label.setText(info.loadLabel(pm));
        label.setTextColor(Color.rgb(215, 220, 229));
        label.setTextSize(13);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(1);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(-1, -2);
        labelLp.topMargin = dp(9);
        card.addView(label, labelLp);

        card.setBackground(roundRect(PANEL, 22, Color.rgb(35, 39, 48), 1));
        card.setOnFocusChangeListener((v, focused) -> {
            if (focused) selectedAppName.setText(info.loadLabel(pm).toString());
            v.animate().scaleX(focused ? 1.055f : 1f).scaleY(focused ? 1.055f : 1f).setDuration(130).start();
            v.setElevation(focused ? dp(14) : 0);
            v.setBackground(roundRect(focused ? Color.rgb(27, 39, 56) : PANEL, 22,
                    focused ? BLUE : Color.rgb(35, 39, 48), focused ? 3 : 1));
            label.setTextColor(focused ? Color.WHITE : Color.rgb(215, 220, 229));
        });
        card.setOnClickListener(v -> openApp(info.activityInfo.packageName));
        return card;
    }

    private int iconBackdrop(Drawable drawable) {
        Bitmap bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        android.graphics.Rect old = new android.graphics.Rect(drawable.getBounds());
        drawable.setBounds(0, 0, 24, 24);
        drawable.draw(canvas);
        drawable.setBounds(old);
        long r = 0, g = 0, b = 0, count = 0;
        for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
            int c = bitmap.getPixel(x, y);
            if (Color.alpha(c) > 100) {
                r += Color.red(c); g += Color.green(c); b += Color.blue(c); count++;
            }
        }
        bitmap.recycle();
        if (count == 0) return Color.rgb(31, 35, 44);
        return Color.rgb((int) (r / count * .40f), (int) (g / count * .40f), (int) (b / count * .40f));
    }

    private GradientDrawable roundRect(int color, int radius, int strokeColor, int strokeWidth) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        if (strokeWidth > 0) shape.setStroke(dp(strokeWidth), strokeColor);
        return shape;
    }

    private void openApp(String packageName) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(packageName);
        if (launch != null) {
            try { startActivity(launch); }
            catch (Exception e) { Toast.makeText(this, "Não foi possível abrir o aplicativo.", Toast.LENGTH_SHORT).show(); }
        }
    }

    private void showInputMenu() {
        new AlertDialog.Builder(this)
                .setTitle("Selecionar entrada")
                .setItems(new String[]{"USB", "HDMI"}, (dialog, which) -> {
                    if (which == 0) openUsb();
                    else openHdmi();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void openUsb() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("*/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.addFlags(Intent.FLAG_LOCAL_ONLY);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "O sistema não disponibilizou um navegador de arquivos USB.", Toast.LENGTH_LONG).show();
        }
    }

    private void openHdmi() {
        String[] actions = {
                "android.settings.HDMI_SETTINGS",
                "android.settings.INPUT_SETTINGS",
                "android.settings.DISPLAY_SETTINGS",
                "com.android.tv.settings.INPUTS",
                "android.intent.action.MAIN"
        };
        for (int i = 0; i < actions.length - 1; i++) {
            try {
                Intent intent = new Intent(actions[i]);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (intent.resolveActivity(getPackageManager()) != null) {
                    startActivity(intent);
                    return;
                }
            } catch (Exception ignored) { }
        }
        Toast.makeText(this,
                "O firmware não oferece um seletor HDMI acessível ao launcher. Use SOURCE/INPUT no controle do projetor.",
                Toast.LENGTH_LONG).show();
    }

    private void registerStateUpdates() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        filter.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        filter.addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
        try {
            registerReceiver(stateReceiver, filter);
            receiverRegistered = true;
        } catch (Exception ignored) { }

        if (connectivityManager != null) {
            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network network) { runOnUiThread(() -> updateConnectionIndicators()); }
                @Override public void onLost(Network network) { runOnUiThread(() -> updateConnectionIndicators()); }
                @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                    runOnUiThread(() -> updateConnectionIndicators());
                }
            };
            try {
                connectivityManager.registerNetworkCallback(
                        new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
                        networkCallback);
            } catch (Exception ignored) { }
        }
    }

    private void updateConnectionIndicators() {
        if (wifiStatus != null) {
            boolean connected = false;
            try {
                Network active = connectivityManager == null ? null : connectivityManager.getActiveNetwork();
                NetworkCapabilities caps = active == null ? null : connectivityManager.getNetworkCapabilities(active);
                connected = caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            } catch (Exception ignored) { }
            wifiStatus.setText(connected ? "●  Wi-Fi" : "○  Wi-Fi");
            wifiStatus.setTextColor(connected ? Color.rgb(76, 220, 145) : MUTED);
        }
        if (bluetoothStatus != null) {
            boolean enabled = false, connected = false;
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                enabled = adapter != null && adapter.isEnabled();
                if (enabled) {
                    connected = adapter.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothProfile.STATE_CONNECTED
                            || adapter.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothProfile.STATE_CONNECTED
                            || adapter.getProfileConnectionState(BluetoothProfile.HEALTH) == BluetoothProfile.STATE_CONNECTED;
                }
            } catch (Exception ignored) { }
            bluetoothStatus.setText(connected ? "●  Bluetooth" : enabled ? "◐  Bluetooth" : "○  Bluetooth");
            bluetoothStatus.setTextColor(connected ? Color.rgb(76, 220, 145)
                    : enabled ? Color.rgb(255, 190, 72) : MUTED);
        }
    }

    private void openSettings() {
        try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        catch (Exception e) { Toast.makeText(this, "Configurações indisponíveis.", Toast.LENGTH_SHORT).show(); }
    }

    private void updateClock() {
        Date now = new Date();
        if (clock != null) clock.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(now));
        if (date != null) date.setText(new SimpleDateFormat("EEEE, dd 'de' MMMM", new Locale("pt", "BR")).format(now));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}