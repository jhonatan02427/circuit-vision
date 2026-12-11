package app.circuitvision.elt247;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.core.content.FileProvider;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Collections;

/** Muestra la aplicación incluida en el APK. No usa internet: todo se sirve desde assets/www. */
public class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String HOME = "https://" + HOST + "/www/index.html";
    private static final int PICK = 1, SHOT = 2, PERM_LIVE = 3, PERM_SHOT = 4;
    private WebView web;
    private ValueCallback<Uri[]> chooser;
    private PermissionRequest live;
    private Uri shot;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) WebView.setWebContentsDebuggingEnabled(true);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        web.addJavascriptInterface(new Bridge(), "CV247");
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        web.loadUrl(HOME);
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }

    /** Atrás: vuelve al inicio de la aplicación; desde el inicio, sale. */
    @Override
    public void onBackPressed() {
        web.evaluateJavascript("(function(){var a=document.querySelector('.app');if(!a||a.classList.contains('s-home'))return 0;"
                + "document.querySelector('.brand').click();return 1})()", r -> { if (!"1".equals(r)) moveTaskToBack(true); });
    }

    private static String mime(String p) {
        String e = p.substring(p.lastIndexOf('.') + 1);
        switch (e) {
            case "html": return "text/html";
            case "js": case "mjs": return "text/javascript";
            case "css": return "text/css";
            case "json": return "application/json";
            case "wasm": return "application/wasm";
            case "woff2": return "font/woff2";
            case "woff": return "font/woff";
            case "ttf": return "font/ttf";
            case "txt": return "text/plain";
            default: return "application/octet-stream";
        }
    }

    private class Client extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            if (!"http".equals(u.getScheme()) && !"https".equals(u.getScheme())) return null;
            String p = u.getPath() == null ? "" : u.getPath();
            if (HOST.equals(u.getHost()) && p.startsWith("/www/")) {
                try {
                    String m = mime(p);
                    boolean text = m.startsWith("text/") || m.equals("application/json");
                    return new WebResourceResponse(m, text ? "utf-8" : null, 200, "OK",
                            Collections.singletonMap("Cache-Control", "no-cache"), getAssets().open(p.substring(1)));
                } catch (IOException e) { /* no existe */ }
            }
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            return !HOST.equals(r.getUrl().getHost());
        }

        /** Si Android cierra el motor por falta de memoria, se reinicia en vez de caerse la aplicación. */
        @Override
        public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) {
            recreate();
            return true;
        }
    }

    private class Chrome extends WebChromeClient {
        @Override
        public void onPermissionRequest(PermissionRequest q) {
            for (String x : q.getResources()) if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(x)) {
                if (hasCamera()) { grant(q); return; }
                live = q;
                requestPermissions(new String[]{Manifest.permission.CAMERA}, PERM_LIVE);
                return;
            }
            q.deny();
        }

        @Override
        public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
            finish(null);
            chooser = cb;
            if (p.isCaptureEnabled()) {
                if (hasCamera()) photo(); else requestPermissions(new String[]{Manifest.permission.CAMERA}, PERM_SHOT);
                return true;
            }
            String[] t = p.getAcceptTypes();
            boolean pdf = t.length > 0 && t[0].contains("pdf");
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(pdf ? "application/pdf" : "image/*");
            try { startActivityForResult(i, PICK); } catch (ActivityNotFoundException e) { finish(null); }
            return true;
        }
    }

    private boolean hasCamera() { return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED; }

    private static void grant(PermissionRequest q) { q.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE}); }

    private void finish(Uri u) {
        if (chooser != null) chooser.onReceiveValue(u == null ? null : new Uri[]{u});
        chooser = null;
    }

    private File file(String name) {
        File d = new File(getCacheDir(), "img");
        d.mkdirs();
        return new File(d, name);
    }

    private Uri uri(File f) { return FileProvider.getUriForFile(this, "app.circuitvision.elt247.files", f); }

    private void photo() {
        shot = uri(file("foto.jpg"));
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, shot);
        i.setClipData(ClipData.newRawUri("", shot));
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivityForResult(i, SHOT); } catch (ActivityNotFoundException | SecurityException e) { finish(null); }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        if (code == SHOT) finish(result == RESULT_OK ? shot : null);
        else if (code == PICK) finish(result == RESULT_OK && data != null ? data.getData() : null);
        else super.onActivityResult(code, result, data);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        boolean ok = res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED;
        if (code == PERM_LIVE && live != null) {
            if (ok) grant(live); else live.deny();
            live = null;
        } else if (code == PERM_SHOT) {
            if (ok) photo(); else finish(null);
        }
    }

    /** Funciones del teléfono para la hoja de resolución. Devuelven el aviso que se muestra. */
    private class Bridge {
        private String safe(String n) {
            String x = n.replaceAll("[^\\p{L}\\p{N}._-]", "_");
            return x.endsWith(".png") ? x : x + ".png";
        }

        private Uri cached(String b64, String name) throws IOException {
            File f = file(safe(name));
            try (OutputStream o = new FileOutputStream(f)) { o.write(Base64.decode(b64, Base64.DEFAULT)); }
            return uri(f);
        }

        @JavascriptInterface
        public String save(String b64, String name) {
            if (Build.VERSION.SDK_INT < 29) return share(b64, name);
            Uri u = null;
            try {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, safe(name));
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Circuit Vision");
                u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (u == null) throw new IOException();
                try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(Base64.decode(b64, Base64.DEFAULT)); }
                return "Imagen guardada en la galería, álbum «Circuit Vision».";
            } catch (Exception e) {
                if (u != null) getContentResolver().delete(u, null, null);
                return "No se pudo guardar la imagen. Use «Compartir imagen».";
            }
        }

        @JavascriptInterface
        public String share(String b64, String name) {
            try {
                Uri u = cached(b64, name);
                Intent i = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                i.setClipData(ClipData.newRawUri("", u));
                runOnUiThread(() -> startActivity(Intent.createChooser(i, "Compartir imagen").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)));
                return "Elija con qué aplicación compartirla.";
            } catch (Exception e) { return "No se pudo compartir la imagen."; }
        }

        @JavascriptInterface
        public String copy(String b64) {
            try {
                Uri u = cached(b64, "copia.png");
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newUri(getContentResolver(), "Resolución", u));
                return "Imagen copiada.";
            } catch (Exception e) { return "No se pudo copiar la imagen. Use «Compartir imagen»."; }
        }
    }
}
