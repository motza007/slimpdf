import com.pmdeveloper.slimpdf.PdfModels;
import com.pmdeveloper.slimpdf.PdfModels.CompressParams;
import com.pmdeveloper.slimpdf.PdfModels.CompressionPreset;
import com.pmdeveloper.slimpdf.PdfModels.PageItem;
import java.util.ArrayList;
import java.util.List;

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

        // 4. Whole-file Skip toggle & Remove pages helpers
        List<PageItem> list = new ArrayList<>();
        list.add(new PageItem("a1", "content://a", "Invoice.pdf", 0, 100, 140));
        list.add(new PageItem("a2", "content://a", "Invoice.pdf", 1, 100, 140));
        list.add(new PageItem("b1", "content://b", "Receipt.pdf", 0, 100, 140));
        boolean st1 = PdfModels.toggleFileIncluded(list, "content://a");
        check(!st1 && !list.get(0).included && !list.get(1).included && list.get(2).included,
                "toggle skips entire first file only");
        boolean st2 = PdfModels.toggleFileIncluded(list, "content://a");
        check(st2 && list.get(0).included && list.get(1).included,
                "second toggle restores entire first file");
        List<String> rem = PdfModels.removeFilePages(list, "content://a");
        check(rem.size() == 2 && list.size() == 1 && "b1".equals(list.get(0).id),
                "removeFilePages deletes all pages of target file cleanly");

        System.out.println("HostSlimPdfTest: ALL 4 TESTS PASSED");
    }
}
