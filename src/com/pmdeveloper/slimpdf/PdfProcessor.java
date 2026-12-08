package com.pmdeveloper.slimpdf;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.provider.OpenableColumns;

import com.pmdeveloper.slimpdf.PdfModels.CompressParams;
import com.pmdeveloper.slimpdf.PdfModels.CompressionPreset;
import com.pmdeveloper.slimpdf.PdfModels.PageItem;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 100% offline Android PdfRenderer + PdfDocument processor supporting multi-PDF inspection,
 * page thumbnails, reorder/exclude, and iterative target-MB JPEG compression.
 */
public final class PdfProcessor {

    public static final class LoadedBatch {
        public final List<PageItem> pages = new ArrayList<>();
        public final Map<String, Bitmap> thumbs = new HashMap<>();
        public final Map<String, Long> fileSizes = new HashMap<>();
        public long totalBytes = 0L;
    }

    public static final class ExportResult {
        public File file;
        public Uri shareUri;
        public long outputBytes;
        public int exportedPages;
    }

    private PdfProcessor() {}

    public static LoadedBatch loadPdfs(Context ctx, List<Uri> uris) throws Exception {
        LoadedBatch batch = new LoadedBatch();
        for (int u = 0; u < uris.size(); u++) {
            Uri uri = uris.get(u);
            String name = queryDisplayName(ctx, uri, "Document_" + (u + 1) + ".pdf");
            long fSize = queryFileSize(ctx, uri);
            batch.totalBytes += fSize;
            batch.fileSizes.put(uri.toString(), fSize);
            try (ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(uri, "r")) {
                if (pfd == null) continue;
                try (PdfRenderer renderer = new PdfRenderer(pfd)) {
                    int count = renderer.getPageCount();
                    for (int p = 0; p < count; p++) {
                        try (PdfRenderer.Page page = renderer.openPage(p)) {
                            int pw = Math.max(1, page.getWidth());
                            int ph = Math.max(1, page.getHeight());
                            String pid = u + "_" + p + "_" + System.nanoTime();
                            PageItem item = new PageItem(pid, uri.toString(), name, p, pw, ph);
                            batch.pages.add(item);
                            int tw = 240;
                            int th = Math.max(160, Math.round(tw * ((float) ph / pw)));
                            Bitmap thumb = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888);
                            thumb.eraseColor(Color.WHITE);
                            page.render(thumb, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                            batch.thumbs.put(pid, thumb);
                        }
                    }
                }
            }
        }
        return batch;
    }

    public static ExportResult exportCompressedPdf(Context ctx, List<PageItem> pages,
                                                   long originalBytes, long targetBytes,
                                                   CompressionPreset preset) throws Exception {
        List<PageItem> active = new ArrayList<>();
        for (PageItem p : pages) {
            if (p.included) active.add(p);
        }
        if (active.isEmpty()) throw new IllegalStateException("No active pages selected");

        CompressParams params = PdfModels.calibrateForTargetBytes(originalBytes, targetBytes, active.size(), preset);
        String outName = "SlimPDF_" + System.currentTimeMillis() + ".pdf";
        File outFile = new File(AppShareProvider.getExportsDir(ctx), outName);

        renderToPdfFile(ctx, active, params, outFile);

        // Second pass binary adjustment if targeting strict MB and overshoot > 15%
        if (preset == CompressionPreset.ULTRA_SLIM && targetBytes > 0 && outFile.length() > (long) (targetBytes * 1.15)) {
            int q2 = Math.max(20, Math.round(params.jpegQuality * ((float) targetBytes / Math.max(1L, outFile.length()))));
            int w2 = Math.max(540, Math.round(params.targetMaxWidthPx * 0.78f));
            renderToPdfFile(ctx, active, new CompressParams(q2, w2), outFile);
        }

        saveToMediaStoreDownloads(ctx, outFile, outName);

        ExportResult er = new ExportResult();
        er.file = outFile;
        er.shareUri = AppShareProvider.buildUri(outName);
        er.outputBytes = outFile.length();
        er.exportedPages = active.size();
        return er;
    }

    private static void renderToPdfFile(Context ctx, List<PageItem> active,
                                        CompressParams params, File dest) throws Exception {
        Map<String, List<PageItem>> byUri = new HashMap<>();
        for (PageItem item : active) {
            byUri.computeIfAbsent(item.uriString, k -> new ArrayList<>()).add(item);
        }

        PdfDocument doc = new PdfDocument();
        Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Map<String, PdfRenderer> openRenderers = new HashMap<>();
        Map<String, ParcelFileDescriptor> openPfds = new HashMap<>();
        try {
            for (PageItem item : active) {
                PdfRenderer renderer = openRenderers.get(item.uriString);
                if (renderer == null) {
                    ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(Uri.parse(item.uriString), "r");
                    if (pfd == null) continue;
                    openPfds.put(item.uriString, pfd);
                    renderer = new PdfRenderer(pfd);
                    openRenderers.put(item.uriString, renderer);
                }
                if (item.sourcePageIndex < 0 || item.sourcePageIndex >= renderer.getPageCount()) continue;
                try (PdfRenderer.Page page = renderer.openPage(item.sourcePageIndex)) {
                    int renderW = params.targetMaxWidthPx;
                    int renderH = Math.max(100, Math.round(renderW * ((float) item.heightPx / Math.max(1, item.widthPx))));
                    Bitmap raw = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888);
                    raw.eraseColor(Color.WHITE);
                    page.render(raw, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);

                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    raw.compress(Bitmap.CompressFormat.JPEG, params.jpegQuality, baos);
                    raw.recycle();
                    byte[] jpgBytes = baos.toByteArray();
                    Bitmap slimBmp = BitmapFactory.decodeByteArray(jpgBytes, 0, jpgBytes.length);

                    int ptW = Math.max(200, Math.min(842, item.widthPx));
                    int ptH = Math.max(200, Math.round(ptW * ((float) item.heightPx / Math.max(1, item.widthPx))));
                    PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(ptW, ptH, doc.getPages().size() + 1).create();
                    PdfDocument.Page outPage = doc.startPage(info);
                    Canvas cv = outPage.getCanvas();
                    cv.drawBitmap(slimBmp, null, new android.graphics.Rect(0, 0, ptW, ptH), bmpPaint);
                    doc.finishPage(outPage);
                    slimBmp.recycle();
                }
            }
            try (FileOutputStream fos = new FileOutputStream(dest)) {
                doc.writeTo(fos);
            }
        } finally {
            doc.close();
            for (PdfRenderer r : openRenderers.values()) { try { r.close(); } catch (Throwable ignored) {} }
            for (ParcelFileDescriptor pfd : openPfds.values()) { try { pfd.close(); } catch (Throwable ignored) {} }
        }
    }

    private static void saveToMediaStoreDownloads(Context ctx, File src, String name) {
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
            cv.put(MediaStore.Downloads.MIME_TYPE, "application/pdf");
            cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/SlimPDF");
            cv.put(MediaStore.Downloads.IS_PENDING, 1);
            Uri uri = ctx.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri != null) {
                try (InputStream in = new FileInputStream(src); OutputStream out = ctx.getContentResolver().openOutputStream(uri)) {
                    if (out != null) {
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    }
                }
                cv.clear();
                cv.put(MediaStore.Downloads.IS_PENDING, 0);
                ctx.getContentResolver().update(uri, cv, null, null);
            }
        } catch (Throwable ignored) {}
    }

    private static String queryDisplayName(Context ctx, Uri uri, String fallback) {
        try (Cursor c = ctx.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.trim().isEmpty()) return n.trim();
            }
        } catch (Throwable ignored) {}
        return fallback;
    }

    private static long queryFileSize(Context ctx, Uri uri) {
        try (Cursor c = ctx.getContentResolver().query(uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) return Math.max(0L, c.getLong(0));
        } catch (Throwable ignored) {}
        return 0L;
    }
}
