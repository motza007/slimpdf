package com.pmdeveloper.slimpdf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Pure-Java data models & compression calibration math for SlimPDF (host-testable).
 */
public final class PdfModels {

    public enum CompressionPreset {
        BALANCED("Balanced 75%", "สมดุลคมชัด", 0.72f, 76, 1240, false),
        PORTAL_2MB("Portal <=2 MB", "ย่อส่งพอร์ทัล <=2 MB", 0.45f, 64, 1080, false),
        ULTRA_SLIM("Ultra Target MB", "บีบอัดสูงสุด", 0.25f, 52, 860, true);

        public final String labelEn;
        public final String labelTh;
        public final float ratioHint;
        public final int jpegQuality;
        public final int maxWidthPx;
        public final boolean proOnly;

        CompressionPreset(String labelEn, String labelTh, float ratioHint,
                          int jpegQuality, int maxWidthPx, boolean proOnly) {
            this.labelEn = labelEn;
            this.labelTh = labelTh;
            this.ratioHint = ratioHint;
            this.jpegQuality = jpegQuality;
            this.maxWidthPx = maxWidthPx;
            this.proOnly = proOnly;
        }
    }

    public static final class PageItem {
        public final String id;
        public final String uriString;
        public final String sourceName;
        public final int sourcePageIndex;
        public final int widthPx;
        public final int heightPx;
        public boolean included = true;

        public PageItem(String id, String uriString, String sourceName, int sourcePageIndex, int widthPx, int heightPx) {
            this.id = id;
            this.uriString = uriString;
            this.sourceName = sourceName;
            this.sourcePageIndex = sourcePageIndex;
            this.widthPx = widthPx;
            this.heightPx = heightPx;
        }
    }

    public static final class CompressParams {
        public final int jpegQuality;
        public final int targetMaxWidthPx;

        public CompressParams(int jpegQuality, int targetMaxWidthPx) {
            this.jpegQuality = Math.max(22, Math.min(92, jpegQuality));
            this.targetMaxWidthPx = Math.max(540, Math.min(1800, targetMaxWidthPx));
        }
    }

    private PdfModels() {}

    public static CompressParams calibrateForTargetBytes(long originalBytes, long targetBytes,
                                                         int activePages, CompressionPreset preset) {
        if (preset != null && preset != CompressionPreset.ULTRA_SLIM) {
            return new CompressParams(preset.jpegQuality, preset.maxWidthPx);
        }
        int pages = Math.max(1, activePages);
        long safeTarget = Math.max(120_000L, targetBytes);
        long bytesPerPageBudget = safeTarget / pages;
        // Empirical JPEG-in-PDF calibration at ~1000px vs ~600px widths
        int quality;
        int width;
        if (bytesPerPageBudget < 45_000L) {
            quality = 28;
            width = 620;
        } else if (bytesPerPageBudget < 95_000L) {
            quality = 42;
            width = 820;
        } else if (bytesPerPageBudget < 190_000L) {
            quality = 58;
            width = 1040;
        } else {
            quality = 74;
            width = 1280;
        }
        if (originalBytes > 0 && targetBytes >= originalBytes) {
            quality = Math.max(quality, 80);
            width = Math.max(width, 1360);
        }
        return new CompressParams(quality, width);
    }

    public static boolean requiresProUnlock(int totalSourceCount, int totalActivePages,
                                            CompressionPreset preset, boolean hasProAccess) {
        if (hasProAccess) return false;
        if (totalSourceCount > 1) return true;
        if (totalActivePages > 5) return true;
        return preset != null && preset.proOnly;
    }

    public static String formatBytes(long bytes) {
        if (bytes <= 0) return "0 KB";
        if (bytes < 1024L * 1024L) {
            return Math.max(1L, Math.round(bytes / 1024.0)) + " KB";
        }
        return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0));
    }

    public static int savedPercent(long beforeBytes, long afterBytes) {
        if (beforeBytes <= 0 || afterBytes <= 0 || afterBytes >= beforeBytes) return 0;
        return (int) Math.min(99L, Math.round(((beforeBytes - afterBytes) * 100.0) / beforeBytes));
    }

    public static boolean toggleFileIncluded(List<PageItem> pages, String uriString) {
        if (pages == null || uriString == null) return false;
        boolean anyIncluded = false;
        for (PageItem p : pages) {
            if (uriString.equals(p.uriString) && p.included) {
                anyIncluded = true;
                break;
            }
        }
        boolean nextState = !anyIncluded;
        for (PageItem p : pages) {
            if (uriString.equals(p.uriString)) {
                p.included = nextState;
            }
        }
        return nextState;
    }

    public static List<String> removeFilePages(List<PageItem> pages, String uriString) {
        List<String> removedIds = new ArrayList<>();
        if (pages == null || uriString == null) return removedIds;
        Iterator<PageItem> it = pages.iterator();
        while (it.hasNext()) {
            PageItem p = it.next();
            if (uriString.equals(p.uriString)) {
                removedIds.add(p.id);
                it.remove();
            }
        }
        return removedIds;
    }
}
