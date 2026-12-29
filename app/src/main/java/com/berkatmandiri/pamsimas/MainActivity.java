package com.berkatmandiri.pamsimas;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.File;
import java.io.FileOutputStream;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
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
import androidx.core.content.FileProvider;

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
    private static final int REQ_FILE_CHOOSER = 1002;
    private ValueCallback<Uri[]> filePathCallback;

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
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;
                try {
                    Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("*/*");
                    startActivityForResult(Intent.createChooser(intent, "Pilih file backup / Excel"), REQ_FILE_CHOOSER);
                    return true;
                } catch (Exception e) {
                    filePathCallback = null;
                    Toast.makeText(MainActivity.this, "Tidak bisa membuka pencari file: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    return false;
                }
            }
        });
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
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER && filePathCallback != null) {
            Uri[] results = null;
            if (resultCode == RESULT_OK && data != null) {
                String dataString = data.getDataString();
                if (dataString != null) {
                    results = new Uri[]{Uri.parse(dataString)};
                } else if (data.getClipData() != null && data.getClipData().getItemCount() > 0) {
                    results = new Uri[]{data.getClipData().getItemAt(0).getUri()};
                }
            }
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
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
        public String saveFile(final String filename, final String content, final String mimeType) {
            try {
                String safeName = (filename == null || filename.trim().isEmpty())
                        ? ("backup-" + System.currentTimeMillis() + ".json")
                        : filename.replaceAll("[^a-zA-Z0-9._-]", "_");
                String mime = (mimeType == null || mimeType.trim().isEmpty())
                        ? "application/octet-stream"
                        : mimeType;
                byte[] bytes = (content == null ? "" : content).getBytes(StandardCharsets.UTF_8);

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Downloads.DISPLAY_NAME, safeName);
                    values.put(MediaStore.Downloads.MIME_TYPE, mime);
                    values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    ContentResolver resolver = getContentResolver();
                    Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri == null) return "ERR: Gagal membuat file di Download";
                    try (OutputStream out = resolver.openOutputStream(uri)) {
                        if (out == null) return "ERR: Tidak bisa menulis ke file";
                        out.write(bytes);
                        out.flush();
                    }
                } else {
                    File dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    if (!dlDir.exists()) dlDir.mkdirs();
                    File outFile = new File(dlDir, safeName);
                    try (FileOutputStream fos = new FileOutputStream(outFile)) {
                        fos.write(bytes);
                        fos.flush();
                    }
                }
                final String msg = "File tersimpan di Download/" + safeName;
                runOnUiThread(() -> Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show());
                return "OK:" + safeName;
            } catch (final Exception e) {
                final String err = e.getMessage() != null ? e.getMessage() : e.toString();
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Gagal simpan: " + err, Toast.LENGTH_LONG).show());
                return "ERR:" + err;
            }
        }

        @JavascriptInterface
        public String shareFile(final String filename, final String content, final String mimeType) {
            try {
                String safeName = (filename == null || filename.trim().isEmpty())
                        ? ("backup-" + System.currentTimeMillis() + ".json")
                        : filename.replaceAll("[^a-zA-Z0-9._-]", "_");
                String mime = (mimeType == null || mimeType.trim().isEmpty())
                        ? "application/json"
                        : mimeType;
                File sharedDir = new File(getCacheDir(), "shared");
                if (!sharedDir.exists()) sharedDir.mkdirs();
                File outFile = new File(sharedDir, safeName);
                byte[] bytes = (content == null ? "" : content).getBytes(StandardCharsets.UTF_8);
                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                    fos.write(bytes);
                    fos.flush();
                }
                Uri contentUri = FileProvider.getUriForFile(
                        MainActivity.this,
                        getPackageName() + ".fileprovider",
                        outFile
                );
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType(mime);
                shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
                shareIntent.putExtra(Intent.EXTRA_SUBJECT, safeName);
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                Intent chooser = Intent.createChooser(shareIntent, "Simpan ke Google Drive / Bagikan");
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                runOnUiThread(() -> startActivity(chooser));
                return "OK:" + safeName;
            } catch (final Exception e) {
                final String err = e.getMessage() != null ? e.getMessage() : e.toString();
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Gagal bagikan: " + err, Toast.LENGTH_LONG).show());
                return "ERR:" + err;
            }
        }

        @JavascriptInterface
        public String openWhatsApp(final String phone, final String text, final String target) {
            try {
                String cleanPhone = phone == null ? "" : phone.replaceAll("[^0-9]", "");
                String url = "https://api.whatsapp.com/send?phone=" + cleanPhone + "&text=" + Uri.encode(text == null ? "" : text);
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

                if ("normal".equals(target)) {
                    intent.setPackage("com.whatsapp");
                    startActivity(intent);
                    return "OK";
                } else if ("business".equals(target)) {
                    intent.setPackage("com.whatsapp.w4b");
                    startActivity(intent);
                    return "OK";
                } else {
                    Intent chooser = Intent.createChooser(intent, "Kirim lewat...");
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(chooser);
                    return "OK";
                }
            } catch (final Exception e) {
                String label = "normal".equals(target) ? "WhatsApp Biasa" : ("business".equals(target) ? "WhatsApp Business" : "WhatsApp");
                runOnUiThread(() -> Toast.makeText(MainActivity.this, label + " tidak ditemukan di HP", Toast.LENGTH_LONG).show());
                return "ERR:" + label + " tidak ditemukan di HP";
            }
        }

        @JavascriptInterface
        public String printHtmlToPdf(final String htmlDoc, final String jobName) {
            final String safeJob = (jobName == null || jobName.trim().isEmpty()) ? "Laporan-BERKAT-MANDIRI" : jobName.trim();
            runOnUiThread(() -> {
                try {
                    WebView printView = new WebView(MainActivity.this);
                    printView.getSettings().setJavaScriptEnabled(false);
                    printView.setWebViewClient(new WebViewClient() {
                        @Override
                        public void onPageFinished(WebView view, String url) {
                            try {
                                PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                                if (pm != null) {
                                    PrintDocumentAdapter adapter = view.createPrintDocumentAdapter(safeJob);
                                    pm.print(safeJob, adapter, new PrintAttributes.Builder()
                                            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                                            .build());
                                } else {
                                    Toast.makeText(MainActivity.this, "Layanan cetak PDF tidak tersedia", Toast.LENGTH_LONG).show();
                                }
                            } catch (Exception e) {
                                Toast.makeText(MainActivity.this, "Gagal cetak PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            }
                        }
                    });
                    printView.loadDataWithBaseURL(null, htmlDoc == null ? "" : htmlDoc, "text/html", "UTF-8", null);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Gagal menyiapkan PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
            return "OK";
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
                    os.write((title + "\n").getBytes(StandardCharsets.US_ASCII));

                    // Isi struk: Left + Bold OFF (tipis)
                    os.write(new byte[]{0x1B, 0x45, 0x00});
                    os.write(new byte[]{0x1B, 0x61, 0x00});

                    if ("bold_total".equals(fontMode)) {
                        String[] lines = bodyText.split("\n");
                        for (String line : lines) {
                            boolean isTotal = line.trim().toUpperCase().startsWith("TOTAL");
                            if (isTotal) os.write(new byte[]{0x1B, 0x45, 0x01});
                            os.write((line + "\n").getBytes(StandardCharsets.US_ASCII));
                            if (isTotal) os.write(new byte[]{0x1B, 0x45, 0x00});
                        }
                    } else {
                        os.write((bodyText + "\n").getBytes(StandardCharsets.US_ASCII));
                    }

                    // Paper feed
                    os.write("\n\n\n".getBytes(StandardCharsets.US_ASCII));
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
