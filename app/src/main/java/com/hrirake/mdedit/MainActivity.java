package com.hrirake.mdedit;

import android.os.Bundle;
import android.webkit.WebView;
import android.webkit.WebSettings;
import android.webkit.JavascriptInterface;
import android.print.PrintManager;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import android.webkit.WebChromeClient;
import android.webkit.JsResult;
import android.app.AlertDialog;

import androidx.appcompat.app.AppCompatActivity;
import java.io.OutputStream;

public class MainActivity extends AppCompatActivity {

    WebView webView;
    String pendingContent = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Force immersive fullscreen (safe for normal mode)
        if (!isInMultiWindowMode()) {
            getWindow().getDecorView().setSystemUiVisibility(
                    android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                    | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            );
        }

        webView = new WebView(this);
        setContentView(webView);

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);

        webView.addJavascriptInterface(new AndroidBridge(), "Android");

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                    .setMessage(message)
                    .setPositiveButton("OK", (d, w) -> result.confirm())
                    .setNegativeButton("Cancel", (d, w) -> result.cancel())
                    .setCancelable(false)
                    .show();
                return true;
            }
            @Override
            public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                    .setMessage(message)
                    .setPositiveButton("OK", (d, w) -> result.confirm())
                    .setCancelable(false)
                    .show();
                return true;
            }
        });

        webView.loadUrl("file:///android_asset/mdedit.html");
    }
    @Override
    protected void onResume() {
        super.onResume();

        if (!isInMultiWindowMode()) {
            getWindow().getDecorView().setSystemUiVisibility(
                    android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                    | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            );
        }
    }
    public class AndroidBridge {

        @JavascriptInterface
        public void saveFile(String content) {
            pendingContent = content;

            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.setType("text/markdown");
            intent.putExtra(Intent.EXTRA_TITLE, "mdedit_note.md");

            startActivityForResult(intent, 1001);
        }

        @JavascriptInterface
        public void openFile() {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("text/*");
            startActivityForResult(intent, 1002);
        }
        @JavascriptInterface
        public void saveExistingFile(String uriString, String content) {
            try {
                Uri uri = Uri.parse(uriString);

                OutputStream os = getContentResolver().openOutputStream(uri, "wt");
                os.write(content.getBytes());
                os.close();

                Toast.makeText(
                        MainActivity.this,
                        "File updated",
                        Toast.LENGTH_SHORT
                ).show();

            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        @JavascriptInterface
        public void printPage() {
            runOnUiThread(() -> {
                try {
                    PrintManager printManager =
                            (PrintManager) getSystemService(Context.PRINT_SERVICE);

                    PrintDocumentAdapter adapter =
                            webView.createPrintDocumentAdapter("MDedit");

                    printManager.print(
                            "MDedit_Print",
                            adapter,
                            new PrintAttributes.Builder()
                                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                                    .build()
                    );

                } catch (Exception e) {
                    e.printStackTrace();
                    Toast.makeText(MainActivity.this, "Print failed", Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (resultCode != RESULT_OK || data == null) return;

        try {
            Uri uri = data.getData();

            if (requestCode == 1001) {
                OutputStream os = getContentResolver().openOutputStream(uri);
                os.write(pendingContent.getBytes());
                os.close();

                String name = "file";
                android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null);
                if (cursor != null) {
                    int nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (nameIndex != -1 && cursor.moveToFirst()) {
                        name = cursor.getString(nameIndex);
                    }
                    cursor.close();
                }

                String finalName = name;
                String finalUri = uri.toString();

                // ⭐ SEND BACK TO JS (CRITICAL)
                webView.post(() ->
                    webView.evaluateJavascript(
                        "onFileSaved(" +
                            org.json.JSONObject.quote(finalName) + "," +
                            org.json.JSONObject.quote(finalUri) +
                        ");",
                        null
                    )
                );

                Toast.makeText(this, "File saved successfully", Toast.LENGTH_LONG).show();
            }

            else if (requestCode == 1002) {
                java.io.InputStream is = getContentResolver().openInputStream(uri);
                java.util.Scanner s = new java.util.Scanner(is).useDelimiter("\\A");
                String content = s.hasNext() ? s.next() : "";
                is.close();

                String name = "file";
                android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null);
                if (cursor != null) {
                    int nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (nameIndex != -1 && cursor.moveToFirst()) {
                        name = cursor.getString(nameIndex);
                    }
                    cursor.close();
                }
                String finalName = name;

                webView.post(() ->
                    webView.evaluateJavascript(
                        "loadExternalFile(" +
                            org.json.JSONObject.quote(content) + "," +
                            org.json.JSONObject.quote(finalName) + "," +
                            org.json.JSONObject.quote(uri.toString()) +
                        ");",
                        null
                    )
                );

                Toast.makeText(this, "File loaded", Toast.LENGTH_SHORT).show();
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}