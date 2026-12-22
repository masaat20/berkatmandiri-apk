package com.berkatmandiri.pamsimas;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends AppCompatActivity {

    // GANTI dengan URL Cloudflare Pages Anda jika ingin selalu terhubung D1 online.
    // Jika dibiarkan kosong atau offline, otomatis memakai file lokal di assets/index.html.
    private static final String APP_URL = "file:///android_asset/index.html";
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
    private static final int REQ_BT_PERM = 1001;

    private WebView webView;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        requestBluetoothPermissions();

        webView = new WebView(this);
        setContentView(webView);

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setAllowContentAccess(true);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(true);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.addJavascriptInterface(new AndroidBtBridge(), "AndroidBT");
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : "";
                if (scheme.equals("https") && uri.getHost() != null &&
                        (uri.getHost().contains("wa.me") || uri.getHost().contains("api.whatsapp.com"))) {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                }
                if (scheme.equals("tel") || scheme.equals("mailto") || scheme.equals("whatsapp")) {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                }
                return false;
            }
        });

        webView.loadUrl(APP_URL);
    }

    private void requestBluetoothPermissions() {
        List<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.BLUETOOTH_CONNECT);
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.BLUETOOTH_SCAN);
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.ACCESS_FINE_LOCATION);
            }
        }
        if (!needed.isEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), REQ_BT_PERM);
        }
    }

    private boolean hasConnectPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_BT_PERM) {
            Toast.makeText(this, "Izin Bluetooth diperbarui", Toast.LENGTH_SHORT).show();
        }
    }

    public class AndroidBtBridge {

        @JavascriptInterface
        public boolean isAvailable() {
            return BluetoothAdapter.getDefaultAdapter() != null;
        }

        @JavascriptInterface
        public void openBluetoothSettings() {
            Intent intent = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        }

        @JavascriptInterface
        public String listPaired() {
            JSONArray arr = new JSONArray();
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null) return "[]";
                if (!hasConnectPermission()) {
                    requestBluetoothPermissions();
                    return "[]";
                }
                Set<BluetoothDevice> bonded = adapter.getBondedDevices();
                if (bonded != null) {
                    for (BluetoothDevice d : bonded) {
                        JSONObject o = new JSONObject();
                        o.put("name", d.getName() != null ? d.getName() : "Printer BT");
                        o.put("address", d.getAddress());
                        arr.put(o);
                    }
                }
            } catch (Exception e) {
                return "[]";
            }
            return arr.toString();
        }

        @JavascriptInterface
        public String printEscPos(final String macAddress, final String title, final String bodyText, final String fontMode) {
            if (!hasConnectPermission()) {
                requestBluetoothPermissions();
                return "Izin Bluetooth belum diberikan";
            }
            final BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                return "Bluetooth HP belum aktif";
            }
            if (macAddress == null || macAddress.trim().isEmpty()) {
                return "Alamat MAC printer kosong";
            }

            new Thread(() -> {
                BluetoothSocket socket = null;
                try {
                    BluetoothDevice device = adapter.getRemoteDevice(macAddress.trim());
                    adapter.cancelDiscovery();
                    socket = device.createRfcommSocketToServiceRecord(SPP_UUID);
                    socket.connect();
                    OutputStream os = socket.getOutputStream();

                    // ESC @ init
                    os.write(new byte[]{0x1B, 0x40});

                    // Font mode
                    if ("small".equals(fontMode)) {
                        os.write(new byte[]{0x1B, 0x4D, 0x01}); // Font B (kecil/rapat)
                    } else {
                        os.write(new byte[]{0x1B, 0x4D, 0x00}); // Font A (standar)
                    }

                    // Judul BERKAT MANDIRI: Center + Bold ON
                    os.write(new byte[]{0x1B, 0x61, 0x01});
                    os.write(new byte[]{0x1B, 0x45, 0x01});
                    os.write((title + "
").getBytes(StandardCharsets.US_ASCII));

                    // Isi struk: Left + Bold OFF (tipis)
                    os.write(new byte[]{0x1B, 0x45, 0x00});
                    os.write(new byte[]{0x1B, 0x61, 0x00});

                    if ("bold_total".equals(fontMode)) {
                        String[] lines = bodyText.split("
");
                        for (String line : lines) {
                            boolean isTotal = line.trim().toUpperCase().startsWith("TOTAL");
                            if (isTotal) os.write(new byte[]{0x1B, 0x45, 0x01});
                            os.write((line + "
").getBytes(StandardCharsets.US_ASCII));
                            if (isTotal) os.write(new byte[]{0x1B, 0x45, 0x00});
                        }
                    } else {
                        os.write((bodyText + "
").getBytes(StandardCharsets.US_ASCII));
                    }

                    // Paper feed
                    os.write("


".getBytes(StandardCharsets.US_ASCII));
                    os.flush();
                    Thread.sleep(300);

                    runOnUiThread(() -> Toast.makeText(MainActivity.this, "Struk berhasil dicetak!", Toast.LENGTH_SHORT).show());
                } catch (final Exception e) {
                    runOnUiThread(() -> Toast.makeText(MainActivity.this, "Gagal cetak: " + e.getMessage(), Toast.LENGTH_LONG).show());
                } finally {
                    if (socket != null) {
                        try { socket.close(); } catch (Exception ignored) {}
                    }
                }
            }).start();

            return "QUEUED";
        }
    }
}
