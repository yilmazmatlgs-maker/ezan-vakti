package com.ezanvakti.turkiye;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import androidx.core.content.FileProvider;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@CapacitorPlugin(name = "PdfManager")
public class PdfManagerPlugin extends Plugin {

    private final ExecutorService executor = Executors.newCachedThreadPool();

    private File getBooksDir() {
        File ext = getContext().getExternalFilesDir(null);
        File base = (ext != null) ? ext : getContext().getFilesDir();
        File dir = new File(base, "pdf_books");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private File getBookFile(String id) {
        String safe = id.replaceAll("[^a-zA-Z0-9_-]", "_");
        return new File(getBooksDir(), safe + ".pdf");
    }

    private boolean isValidPdf(File f) {
        if (!f.exists() || f.length() < 1024) return false;
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] hdr = new byte[4];
            if (fis.read(hdr) == 4) {
                return hdr[0] == '%' && hdr[1] == 'P' && hdr[2] == 'D' && hdr[3] == 'F';
            }
        } catch (Exception ignored) {}
        return false;
    }

    @PluginMethod
    public void listDownloaded(PluginCall call) {
        File[] files = getBooksDir().listFiles();
        JSArray arr = new JSArray();
        if (files != null) {
            for (File f : files) {
                if (f.isFile() && f.getName().endsWith(".pdf") && isValidPdf(f)) {
                    String name = f.getName();
                    arr.put(name.substring(0, name.length() - 4));
                }
            }
        }
        JSObject ret = new JSObject();
        ret.put("ids", arr);
        call.resolve(ret);
    }

    @PluginMethod
    public void downloadPdf(PluginCall call) {
        String id = call.getString("id");
        String urlStr = call.getString("url");
        if (id == null || id.isEmpty()) {
            call.reject("id gerekli");
            return;
        }
        String targetUrl = (urlStr != null && !urlStr.isEmpty())
            ? urlStr
            : "https://drive.usercontent.google.com/download?id=" + id + "&export=download&confirm=t";

        executor.execute(() -> {
            File outFile = getBookFile(id);
            File tmpFile = new File(getBooksDir(), outFile.getName() + ".tmp");
            try {
                boolean ok = fetchUrlToFile(targetUrl, tmpFile, 0);
                if (!ok || !isValidPdf(tmpFile)) {
                    String fallback = "https://drive.google.com/uc?export=download&confirm=t&id=" + id;
                    ok = fetchUrlToFile(fallback, tmpFile, 0);
                }
                if (!ok || !isValidPdf(tmpFile)) {
                    if (tmpFile.exists()) tmpFile.delete();
                    call.reject("PDF indirilemedi. İnternet bağlantısını veya Drive paylaşım iznini kontrol edin.");
                    return;
                }
                if (outFile.exists()) outFile.delete();
                tmpFile.renameTo(outFile);

                JSObject ret = new JSObject();
                ret.put("id", id);
                ret.put("size", outFile.length());
                call.resolve(ret);
            } catch (Exception e) {
                if (tmpFile.exists()) tmpFile.delete();
                call.reject("İndirme hatası: " + e.getMessage());
            }
        });
    }

    private boolean fetchUrlToFile(String urlStr, File dest, int depth) throws Exception {
        if (depth > 6) return false;
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(40000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");
        int code = conn.getResponseCode();
        if (code == HttpURLConnection.HTTP_MOVED_TEMP || code == HttpURLConnection.HTTP_MOVED_PERM || code == 303 || code == 307 || code == 308) {
            String loc = conn.getHeaderField("Location");
            conn.disconnect();
            if (loc == null) return false;
            return fetchUrlToFile(loc, dest, depth + 1);
        }
        if (code != HttpURLConnection.HTTP_OK) {
            conn.disconnect();
            return false;
        }
        try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(dest)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        } finally {
            conn.disconnect();
        }
        return true;
    }

    @PluginMethod
    public void openPdf(PluginCall call) {
        String id = call.getString("id");
        if (id == null) { call.reject("id gerekli"); return; }
        File f = getBookFile(id);
        if (!isValidPdf(f)) {
            call.reject("PDF dosyası cihazda bulunamadı veya eksik inmiş. Lütfen tekrar indirin.");
            return;
        }
        try {
            Context ctx = getContext();
            Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".pdfprovider", f);

            Intent viewIntent = new Intent(Intent.ACTION_VIEW);
            viewIntent.setDataAndType(uri, "application/pdf");
            viewIntent.setClipData(ClipData.newRawUri("PDF", uri));
            viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);

            // Explicitly grant URI read permission to ALL PDF viewer apps (Fixes WPS Office / MIUI / HyperOS!)
            List<ResolveInfo> resInfoList = ctx.getPackageManager().queryIntentActivities(
                viewIntent, PackageManager.MATCH_DEFAULT_ONLY
            );
            for (ResolveInfo resolveInfo : resInfoList) {
                String pkgName = resolveInfo.activityInfo.packageName;
                ctx.grantUriPermission(pkgName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }

            Intent chooser = Intent.createChooser(viewIntent, "PDF Okuyucu Seçin");
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(chooser);
            call.resolve();
        } catch (Exception e) {
            call.reject("PDF açılamadı: " + e.getMessage());
        }
    }

    @PluginMethod
    public void deletePdf(PluginCall call) {
        String id = call.getString("id");
        if (id != null) {
            File f = getBookFile(id);
            if (f.exists()) f.delete();
        }
        call.resolve();
    }
}
