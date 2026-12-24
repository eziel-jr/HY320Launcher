package com.eziel.hy320launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.net.Uri;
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
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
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
import android.widget.FrameLayout;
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
    private static final int WHITE = Color.WHITE;
    private static final int MUTED = Color.rgb(191, 205, 222);
    private static final int BLUE = Color.rgb(95, 174, 255);
    private static final int PANEL = Color.argb(170, 12, 17, 29);

    private TextView greeting, clock, date, selectedAppName, wifiStatus, bluetoothStatus;
    private LinearLayout favoritesRow, appsGrid;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean receiverRegistered;
    private boolean setupDialogShown;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = new Runnable() {
        @Override public void run() { updateClock(); handler.postDelayed(this, 1000); }
    };
    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { updateConnectionIndicators(); }
    };
    private final List<ResolveInfo> installedApps = new ArrayList<>();
    private final List<ResolveInfo> favoriteApps = new ArrayList<>();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(4, 8, 18));
        getWindow().setNavigationBarColor(Color.rgb(4, 8, 18));
        connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        createUi();
        refreshApps();
        updateClock();
        handler.post(clockTick);
        registerStateUpdates();
        updateConnectionIndicators();
        handler.postDelayed(() -> showSetupDialogIfNeeded(), 900);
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
        FrameLayout root = new FrameLayout(this);
        root.addView(new AuroraBackground(this), new FrameLayout.LayoutParams(-1, -1));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        scroll.setClipToPadding(false);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(58), dp(24), dp(58), dp(42));
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout timeBlock = new LinearLayout(this);
        timeBlock.setOrientation(LinearLayout.VERTICAL);
        timeBlock.setGravity(Gravity.CENTER_VERTICAL);
        greeting = new TextView(this);
        greeting.setTextColor(Color.rgb(202, 222, 240));
        greeting.setTextSize(11);
        greeting.setLetterSpacing(0.22f);
        clock = new TextView(this);
        clock.setTextColor(WHITE);
        clock.setTextSize(48);
        clock.setTypeface(android.graphics.Typeface.create("sans-serif-light", 0));
        date = new TextView(this);
        date.setTextColor(Color.rgb(190, 207, 226));
        date.setTextSize(13);
        date.setLetterSpacing(0.12f);
        timeBlock.addView(greeting);
        timeBlock.addView(clock);
        timeBlock.addView(date);
        header.addView(timeBlock, new LinearLayout.LayoutParams(0, dp(116), 1f));

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        TextView input = topPill("▣", "Inputs");
        input.setOnClickListener(v -> showInputMenu());
        controls.addView(input, pillParams(8));
        wifiStatus = topPill("⌁", "Wi-Fi");
        controls.addView(wifiStatus, pillParams(8));
        bluetoothStatus = topPill("ᛒ", "Bluetooth");
        controls.addView(bluetoothStatus, pillParams(8));
        TextView settings = topPill("⚙", "Settings");
        settings.setOnClickListener(v -> showSetupDialog());
        controls.addView(settings, pillParams(0));
        header.addView(controls, new LinearLayout.LayoutParams(-2, dp(56)));
        page.addView(header, new LinearLayout.LayoutParams(-1, dp(122)));

        selectedAppName = new TextView(this);
        selectedAppName.setText("Seus streamings");
        selectedAppName.setTextColor(WHITE);
        selectedAppName.setTextSize(43);
        selectedAppName.setTypeface(android.graphics.Typeface.create("sans-serif-light", 0));
        selectedAppName.setSingleLine(true);
        selectedAppName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, dp(58));
        titleLp.topMargin = dp(28);
        titleLp.bottomMargin = dp(8);
        page.addView(selectedAppName, titleLp);

        TextView streamingLabel = new TextView(this);
        streamingLabel.setText("STREAMING");
        streamingLabel.setTextColor(Color.rgb(177, 205, 235));
        streamingLabel.setTextSize(12);
        streamingLabel.setLetterSpacing(0.20f);
        LinearLayout.LayoutParams streamingLabelLp = new LinearLayout.LayoutParams(-1, dp(24));
        streamingLabelLp.bottomMargin = dp(8);
        page.addView(streamingLabel, streamingLabelLp);

        HorizontalScrollView featuredScroll = new HorizontalScrollView(this);
        featuredScroll.setHorizontalScrollBarEnabled(false);
        featuredScroll.setFillViewport(false);
        favoritesRow = new LinearLayout(this);
        favoritesRow.setOrientation(LinearLayout.HORIZONTAL);
        favoritesRow.setGravity(Gravity.CENTER_VERTICAL);
        featuredScroll.addView(favoritesRow, new HorizontalScrollView.LayoutParams(-2, dp(178)));
        page.addView(featuredScroll, new LinearLayout.LayoutParams(-1, dp(184)));

        TextView allLabel = new TextView(this);
        allLabel.setText("Todos os aplicativos");
        allLabel.setTextColor(Color.rgb(224, 233, 245));
        allLabel.setTextSize(19);
        allLabel.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        LinearLayout.LayoutParams allLp = new LinearLayout.LayoutParams(-1, dp(34));
        allLp.topMargin = dp(22);
        allLp.bottomMargin = dp(10);
        page.addView(allLabel, allLp);

        appsGrid = new LinearLayout(this);
        appsGrid.setOrientation(LinearLayout.VERTICAL);
        page.addView(appsGrid, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout.LayoutParams scrollLp = new FrameLayout.LayoutParams(-1, -1);
        root.addView(scroll, scrollLp);

        setContentView(root);
    }

    private LinearLayout.LayoutParams pillParams(int margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(46));
        lp.leftMargin = dp(margin);
        return lp;
    }

    private TextView topPill(String symbol, String label) {
        TextView v = new TextView(this);
        v.setText(symbol + "  " + label);
        v.setTextColor(Color.rgb(235, 243, 252));
        v.setTextSize(13);
        v.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(15), 0, dp(15), 0);
        v.setBackground(roundRect(Color.argb(75, 220, 235, 255), 25, Color.argb(105, 220, 235, 255), 1));
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnFocusChangeListener((view, focused) -> {
            view.setBackground(roundRect(focused ? Color.argb(150, 55, 111, 174) : Color.argb(75, 220, 235, 255),
                    25, focused ? BLUE : Color.argb(105, 220, 235, 255), focused ? 2 : 1));
        });
        return v;
    }

    private void refreshApps() {
        if (appsGrid == null || favoritesRow == null) return;
        appsGrid.removeAllViews();
        favoritesRow.removeAllViews();
        installedApps.clear();
        favoriteApps.clear();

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

        String[] priority = {"netflix", "primevideo", "youtube", "disney", "hotstar", "max", "globoplay", "paramount", "crunchyroll", "spotify", "pluto", "twitch", "stremio"};
        for (String key : priority) {
            for (ResolveInfo info : installedApps) {
                String pkg = info.activityInfo.packageName.toLowerCase(Locale.ROOT);
                String label = info.loadLabel(pm).toString().toLowerCase(Locale.ROOT).replace(" ", "");
                if ((pkg.contains(key) || label.contains(key)) && !favoriteApps.contains(info)) {
                    favoriteApps.add(info);
                    break;
                }
            }
        }
        for (ResolveInfo info : favoriteApps) {
            LinearLayout card = createAppCard(info, true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(250), dp(166));
            lp.setMargins(dp(7), dp(3), dp(7), dp(3));
            favoritesRow.addView(card, lp);
        }

        int widthDp = (int) (getResources().getDisplayMetrics().widthPixels /
                getResources().getDisplayMetrics().density);
        int columns = widthDp >= 1250 ? 7 : widthDp >= 1000 ? 6 : widthDp >= 760 ? 5 : 4;
        List<ResolveInfo> otherApps = new ArrayList<>(installedApps);
        otherApps.removeAll(favoriteApps);
        int rows = (int) Math.ceil(otherApps.size() / (double) columns);
        for (int row = 0; row < rows; row++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < columns; col++) {
                int index = row * columns + col;
                if (index >= otherApps.size()) break;
                LinearLayout tile = createAppCard(otherApps.get(index), false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(124), 1f);
                lp.setMargins(dp(5), dp(5), dp(5), dp(5));
                line.addView(tile, lp);
            }
            appsGrid.addView(line, new LinearLayout.LayoutParams(-1, dp(134)));
        }
        if (installedApps.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Nenhum aplicativo encontrado");
            empty.setTextColor(MUTED);
            appsGrid.addView(empty);
        } else {
            ResolveInfo initial = favoriteApps.isEmpty() ? installedApps.get(0) : favoriteApps.get(0);
            selectedAppName.setText(favoriteApps.isEmpty() ? "Seus aplicativos" : initial.loadLabel(pm).toString());
            if (favoritesRow.getChildCount() > 0) favoritesRow.getChildAt(0).requestFocus();
        }
    }

    private LinearLayout createAppCard(ResolveInfo info, boolean featured) {
        PackageManager pm = getPackageManager();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setFocusable(true);
        card.setClickable(true);
        card.setPadding(dp(featured ? 12 : 4), dp(featured ? 10 : 5), dp(featured ? 12 : 4), dp(featured ? 10 : 5));
        Drawable artwork;
        try { artwork = info.loadIcon(pm); }
        catch (Exception e) { artwork = getApplicationInfo().loadIcon(pm); }

        FrameLayout logoFrame = new FrameLayout(this);
        logoFrame.setBackground(roundRect(iconBackdrop(artwork), featured ? 18 : 16,
                Color.argb(35, 255, 255, 255), 1));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(artwork);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(
                featured ? dp(198) : dp(62), featured ? dp(104) : dp(62), Gravity.CENTER);
        logoFrame.addView(icon, iconLp);
        card.addView(logoFrame, new LinearLayout.LayoutParams(featured ? dp(220) : dp(76), featured ? dp(112) : dp(66)));

        {
            TextView label = new TextView(this);
            label.setText(info.loadLabel(pm));
            label.setTextColor(Color.rgb(225, 232, 242));
            label.setTextSize(featured ? 14 : 10);
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(1);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(-1, -2);
            labelLp.topMargin = dp(featured ? 8 : 4);
            card.addView(label, labelLp);
        }
        card.setBackground(roundRect(Color.argb(featured ? 185 : 105, 9, 14, 25), featured ? 24 : 16,
                Color.argb(35, 210, 225, 245), 1));
        card.setOnFocusChangeListener((v, focused) -> {
            if (focused) selectedAppName.setText(info.loadLabel(pm).toString());
            v.animate().scaleX(focused ? 1.045f : 1f).scaleY(focused ? 1.045f : 1f).setDuration(130).start();
            v.setElevation(focused ? dp(16) : 0);
            v.setBackground(roundRect(focused ? Color.argb(225, 30, 90, 155) : Color.argb(featured ? 185 : 105, 9, 14, 25),
                    featured ? 24 : 16, focused ? Color.rgb(119, 190, 255) : Color.argb(35, 210, 225, 245), focused ? 3 : 1));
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
            if (Color.alpha(c) > 100) { r += Color.red(c); g += Color.green(c); b += Color.blue(c); count++; }
        }
        bitmap.recycle();
        if (count == 0) return Color.rgb(31, 35, 44);
        return Color.rgb((int) (r / count * .48f), (int) (g / count * .48f), (int) (b / count * .48f));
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
        new AlertDialog.Builder(this).setTitle("Selecionar entrada")
                .setItems(new String[]{"USB", "HDMI"}, (dialog, which) -> {
                    if (which == 0) openUsb(); else openHdmi();
                }).setNegativeButton("Cancelar", null).show();
    }

    private void openUsb() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("*/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "O firmware não disponibilizou um navegador de arquivos.", Toast.LENGTH_LONG).show();
        }
    }

    private void openHdmi() {
        String[] actions = {"android.settings.HDMI_SETTINGS", "android.settings.INPUT_SETTINGS", "android.settings.DISPLAY_SETTINGS"};
        for (String action : actions) {
            try {
                Intent intent = new Intent(action);
                if (intent.resolveActivity(getPackageManager()) != null) { startActivity(intent); return; }
            } catch (Exception ignored) { }
        }
        Toast.makeText(this, "A troca HDMI não é exposta pelo firmware. Use SOURCE/INPUT no controle do projetor.", Toast.LENGTH_LONG).show();
    }

    private void registerStateUpdates() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        filter.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        filter.addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
        try { registerReceiver(stateReceiver, filter); receiverRegistered = true; } catch (Exception ignored) { }
        if (connectivityManager != null) {
            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network network) { runOnUiThread(() -> updateConnectionIndicators()); }
                @Override public void onLost(Network network) { runOnUiThread(() -> updateConnectionIndicators()); }
                @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) { runOnUiThread(() -> updateConnectionIndicators()); }
            };
            try {
                connectivityManager.registerNetworkCallback(
                        new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), networkCallback);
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
            wifiStatus.setText((connected ? "●" : "○") + "  Wi-Fi");
            wifiStatus.setTextColor(connected ? Color.rgb(100, 237, 171) : Color.rgb(220, 229, 240));
        }
        if (bluetoothStatus != null) {
            boolean enabled = false, connected = false;
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                enabled = adapter != null && adapter.isEnabled();
                if (enabled) connected = adapter.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothProfile.STATE_CONNECTED
                        || adapter.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothProfile.STATE_CONNECTED;
            } catch (Exception ignored) { }
            bluetoothStatus.setText((connected ? "●" : enabled ? "◐" : "○") + "  Bluetooth");
            bluetoothStatus.setTextColor(connected ? Color.rgb(100, 237, 171)
                    : enabled ? Color.rgb(255, 194, 92) : Color.rgb(220, 229, 240));
        }
    }

    private void showSetupDialogIfNeeded() {
        if (setupDialogShown) return;
        boolean overlayNeeded = !Settings.canDrawOverlays(this);
        boolean homeNeeded = !isDefaultHome();
        if (overlayNeeded || homeNeeded) showSetupDialog();
    }

    private boolean isDefaultHome() {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            RoleManager roles = (RoleManager) getSystemService(ROLE_SERVICE);
            return roles != null && roles.isRoleHeld(RoleManager.ROLE_HOME);
        }
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        ResolveInfo resolved = getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        return resolved != null && resolved.activityInfo != null
                && getPackageName().equals(resolved.activityInfo.packageName);
    }

    private void showSetupDialog() {
        setupDialogShown = true;
        String overlay = Settings.canDrawOverlays(this) ? "Sobreposição: permitida" : "Permitir sobreposição";
        String home = isDefaultHome() ? "Tela inicial: já definida" : "Definir como tela inicial";
        new AlertDialog.Builder(this)
                .setTitle("Configuração do HY320 Launcher")
                .setMessage("Configure o launcher para funcionar melhor. O Android solicitará sua confirmação.")
                .setPositiveButton(home, (dialog, which) -> requestDefaultHome())
                .setNeutralButton(overlay, (dialog, which) -> requestOverlayPermission())
                .setNegativeButton("Agora não", null)
                .show();
    }

    private void requestOverlayPermission() {
        if (Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "A permissão de sobreposição já está ativa.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Abra as permissões especiais nas configurações do Android.", Toast.LENGTH_LONG).show();
        }
    }

    private void requestDefaultHome() {
        if (isDefaultHome()) {
            Toast.makeText(this, "O HY320 Launcher já é a tela inicial padrão.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                RoleManager roles = (RoleManager) getSystemService(ROLE_SERVICE);
                if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 4102);
                    return;
                }
            }
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            startActivity(Intent.createChooser(home, "Escolher tela inicial"));
        } catch (Exception e) {
            Toast.makeText(this, "Não foi possível abrir a seleção da tela inicial. Verifique os aplicativos padrão nas configurações.", Toast.LENGTH_LONG).show();
        }
    }

    private void openSettings() {
        try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        catch (Exception e) { Toast.makeText(this, "Configurações indisponíveis.", Toast.LENGTH_SHORT).show(); }
    }

    private void updateClock() {
        Date now = new Date();
        int hour = Integer.parseInt(new SimpleDateFormat("H", Locale.getDefault()).format(now));
        String greetingText = hour < 12 ? "BOM DIA" : hour < 18 ? "BOA TARDE" : "BOA NOITE";
        if (greeting != null) greeting.setText(greetingText);
        if (clock != null) clock.setText(new SimpleDateFormat("h:mm", Locale.getDefault()).format(now));
        if (date != null) date.setText(new SimpleDateFormat("EEEE, dd 'DE' MMMM", new Locale("pt", "BR")).format(now).toUpperCase(new Locale("pt", "BR")));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private static class AuroraBackground extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        AuroraBackground(Context context) { super(context); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            canvas.drawColor(Color.rgb(3, 7, 15));
            drawGlow(canvas, w * .20f, h * .02f, Math.max(w, h) * .62f,
                    new int[]{Color.argb(170, 0, 204, 206), Color.argb(85, 0, 117, 210), Color.TRANSPARENT});
            drawGlow(canvas, w * .10f, h * .43f, Math.max(w, h) * .60f,
                    new int[]{Color.argb(115, 0, 87, 190), Color.argb(55, 0, 57, 135), Color.TRANSPARENT});
            drawGlow(canvas, w * .88f, h * .17f, Math.max(w, h) * .48f,
                    new int[]{Color.argb(150, 116, 30, 190), Color.argb(65, 77, 25, 135), Color.TRANSPARENT});
            drawGlow(canvas, w * .55f, h * .90f, Math.max(w, h) * .72f,
                    new int[]{Color.argb(45, 0, 54, 115), Color.TRANSPARENT, Color.TRANSPARENT});
        }
        private void drawGlow(Canvas canvas, float x, float y, float radius, int[] colors) {
            paint.setShader(new RadialGradient(x, y, radius, colors, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
            paint.setShader(null);
        }
    }
}