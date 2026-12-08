import com.pmdeveloper.slimpdf.PdfModels;
import com.pmdeveloper.slimpdf.PdfModels.CompressParams;
import com.pmdeveloper.slimpdf.PdfModels.CompressionPreset;

public class HostSlimPdfTest {
    private static void check(boolean cond, String msg) { if (!cond) throw new AssertionError("FAILED: " + msg); }
    public static void main(String[] args) {
        // 1. Calibration lowers quality & width cleanly for tight MB budgets
        CompressParams tight = PdfModels.calibrateForTargetBytes(10_000_000L, 400_000L, 10, CompressionPreset.ULTRA_SLIM);
        check(tight.jpegQuality <= 35 && tight.targetMaxWidthPx <= 700, "tight calibration bounds");
        CompressParams relaxed = PdfModels.calibrateForTargetBytes(1_000_000L, 5_000_000L, 2, CompressionPreset.ULTRA_SLIM);
        check(relaxed.jpegQuality >= 74, "relaxed calibration preserves quality");

        // 2. Saved percent & byte formatting
        check(PdfModels.savedPercent(10_000_000L, 2_500_000L) == 75, "75% saved calculation");
        check("512 KB".equals(PdfModels.formatBytes(512 * 1024L)), "KB formatting");

        // 3. Free <=5 pages single PDF vs Pro/24h multi-PDF/ultra
        check(!PdfModels.requiresProUnlock(1, 5, CompressionPreset.PORTAL_2MB, false), "5 pages single PDF free");
        check(PdfModels.requiresProUnlock(2, 4, CompressionPreset.PORTAL_2MB, false), "multi-PDF requires unlock");
        check(PdfModels.requiresProUnlock(1, 6, CompressionPreset.BALANCED, false), "6 pages requires unlock");
        check(!PdfModels.requiresProUnlock(2, 12, CompressionPreset.ULTRA_SLIM, true), "unlocked allows all");

        System.out.println("HostSlimPdfTest: ALL 3 TESTS PASSED");
    }
}
