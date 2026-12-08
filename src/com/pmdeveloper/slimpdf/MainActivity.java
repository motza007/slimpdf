package com.pmdeveloper.slimpdf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.pmdeveloper.slimpdf.PdfModels.CompressionPreset;
import com.pmdeveloper.slimpdf.PdfModels.PageItem;
import com.pmdeveloper.slimpdf.PdfProcessor.ExportResult;
import com.pmdeveloper.slimpdf.PdfProcessor.LoadedBatch;
import com.pmdeveloper.slimpdf.SlimPdfViews.AuroraBackdropView;
import com.pmdeveloper.slimpdf.SlimPdfViews.CompressionArcView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * SlimPDF: Offline Target-MB PDF Compressor, Multi-PDF Merger & Page Reorderer.
 * 2.5D Satin Slab Frosted Liquid Glass (Alabaster & Terracotta).
 */
public class MainActivity extends Activity {

    private static final int REQ_PICK_PDF = 701;

    private SatinTheme theme;
    private boolean isThai;
    private ProEntitlementManager proManager;
    private AdMobRewardedManager adManager;

    private final List<PageItem> pages = new ArrayList<>();
    private final Map<String, Bitmap> thumbs = new HashMap<>();
    private long originalTotalBytes = 0L;
    private long targetMb = 2L;
    private CompressionPreset activePreset = CompressionPreset.PORTAL_2MB;
    private Uri lastShareUri;
    private long lastOutputBytes = 0L;

    private CompressionArcView arcView;
    private GridLayout pageGrid;
    private TextView statusPill;
    private AlertDialog unlockDialog;
    private long lastUnlockMs = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        adManager = new AdMobRewardedManager(this);
        proManager = new ProEntitlementManager(this, (isPro, p, msg) -> {
            if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            refreshTopPill();
        });
        adManager.initAndRequestConsent(this);

        handleIncoming(getIntent());
        rebuildUi();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIncoming(intent);
    }

    private void handleIncoming(Intent intent) {
        if (intent != null && Intent.ACTION_SEND.equals(intent.getAction())) {
            Uri u = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) loadSelectedPdfs(Collections.singletonList(u), false);
        }
    }

    private void rebuildUi() {
        isThai = AppLang.isThai(this);
        boolean dark = AppLang.isDark(this);
        theme = new SatinTheme(dark);

        FrameLayout root = new FrameLayout(this);
        root.addView(new AuroraBackdropView(this, theme),
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        int pad = SatinTheme.dp(this, 14f);
        outer.setPadding(pad, SatinTheme.dp(this, 36f), pad, SatinTheme.dp(this, 22f));

        outer.addView(buildTopBar());
        outer.addView(buildGaugeCard());
        outer.addView(buildPresetCard());
        outer.addView(buildPageGridCard(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(buildDock());

        root.addView(outer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        try {
            Window w = getWindow();
            w.setStatusBarColor(theme.surfaceBg);
            w.setNavigationBarColor(theme.surfaceBg);
            View decor = w.getDecorView();
            int flags = decor.getSystemUiVisibility();
            if (dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            decor.setSystemUiVisibility(flags);
        } catch (Throwable ignored) {}
        refreshTopPill();
        refreshGaugeAndGrid();
    }

    private LinearLayout buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = SatinTheme.dp(this, 8f);
        bar.setLayoutParams(lp);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_app_logo_3d);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(SatinTheme.dp(this, 36f), SatinTheme.dp(this, 36f));
        lLp.rightMargin = SatinTheme.dp(this, 9f);
        bar.addView(logo, lLp);

        TextView title = new TextView(this);
        title.setText("SlimPDF");
        title.setTextColor(theme.ink);
        title.setTextSize(19f);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        statusPill = new TextView(this);
        statusPill.setTextColor(theme.ink);
        statusPill.setTextSize(11.5f);
        statusPill.setBackground(theme.pillDrawable(this, false));
        statusPill.setPadding(SatinTheme.dp(this, 10f), SatinTheme.dp(this, 5f), SatinTheme.dp(this, 10f), SatinTheme.dp(this, 5f));
        statusPill.setOnClickListener(v -> showUnlockDialog());
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.rightMargin = SatinTheme.dp(this, 8f);
        bar.addView(statusPill, sLp);

        FrameLayout menuBtn = new FrameLayout(this);
        menuBtn.setBackground(theme.pillDrawable(this, false));
        int sz = SatinTheme.dp(this, 42f);
        ImageView mIc = new ImageView(this);
        mIc.setImageResource(R.drawable.ic_menu);
        mIc.setColorFilter(theme.ink);
        menuBtn.addView(mIc, new FrameLayout.LayoutParams(SatinTheme.dp(this, 22f), SatinTheme.dp(this, 22f), Gravity.CENTER));
        menuBtn.setOnClickListener(this::openOverflowMenu);
        bar.addView(menuBtn, new LinearLayout.LayoutParams(sz, sz));
        return bar;
    }

    private LinearLayout buildGaugeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.cardDrawable(this, 18f));
        int p = SatinTheme.dp(this, 8f);
        card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, SatinTheme.dp(this, 134f));
        lp.bottomMargin = SatinTheme.dp(this, 8f);
        card.setLayoutParams(lp);

        arcView = new CompressionArcView(this, theme);
        card.addView(arcView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return card;
    }

    private LinearLayout buildPresetCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.cardDrawable(this, 14f));
        int p = SatinTheme.dp(this, 9f);
        card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = SatinTheme.dp(this, 8f);
        card.setLayoutParams(lp);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (CompressionPreset cp : CompressionPreset.values()) {
            boolean sel = activePreset == cp;
            String lbl = isThai ? cp.labelTh : cp.labelEn;
            if (cp.proOnly && !proManager.hasProAccess()) lbl += " [PRO]";
            TextView tv = new TextView(this);
            tv.setText(lbl);
            tv.setTextSize(12f);
            tv.setTextColor(sel ? 0xFFFFFFFF : theme.ink);
            tv.setBackground(theme.pillDrawable(this, sel));
            tv.setPadding(SatinTheme.dp(this, 12f), SatinTheme.dp(this, 7f), SatinTheme.dp(this, 12f), SatinTheme.dp(this, 7f));
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tLp.rightMargin = SatinTheme.dp(this, 6f);
            tv.setLayoutParams(tLp);
            tv.setOnClickListener(v -> {
                activePreset = cp;
                rebuildUi();
            });
            row.addView(tv);
        }
        hsv.addView(row);
        card.addView(hsv);

        if (activePreset == CompressionPreset.ULTRA_SLIM) {
            LinearLayout tRow = new LinearLayout(this);
            tRow.setOrientation(LinearLayout.HORIZONTAL);
            tRow.setGravity(Gravity.CENTER_VERTICAL);
            tRow.setPadding(0, SatinTheme.dp(this, 6f), 0, 0);
            TextView tLbl = new TextView(this);
            tLbl.setText(AppLang.t(isThai, "เป้าหมาย: " + targetMb + " MB", "Target: " + targetMb + " MB"));
            tLbl.setTextColor(theme.ink);
            tLbl.setTextSize(12f);
            tRow.addView(tLbl, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            SeekBar sb = new SeekBar(this);
            sb.setMax(9);
            sb.setProgress((int) Math.max(0, targetMb - 1));
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seekBar, int p2, boolean fromUser) {
                    if (!fromUser) return;
                    targetMb = Math.max(1L, p2 + 1L);
                    tLbl.setText(AppLang.t(isThai, "เป้าหมาย: " + targetMb + " MB", "Target: " + targetMb + " MB"));
                    refreshGaugeAndGrid();
                }
                @Override public void onStartTrackingTouch(SeekBar s) {}
                @Override public void onStopTrackingTouch(SeekBar s) {}
            });
            tRow.addView(sb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(tRow);
        }
        return card;
    }

    private LinearLayout buildPageGridCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(theme.cardDrawable(this, 16f));
        int p = SatinTheme.dp(this, 8f);
        card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.bottomMargin = SatinTheme.dp(this, 8f);
        card.setLayoutParams(lp);

        ScrollView sv = new ScrollView(this);
        pageGrid = new GridLayout(this);
        pageGrid.setColumnCount(2);
        sv.addView(pageGrid);
        card.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return card;
    }

    private LinearLayout buildDock() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout pickBtn = theme.buildSatinButton(this, R.drawable.ic_doc,
                AppLang.t(isThai, pages.isEmpty() ? "เลือก PDF" : "+ รวม PDF", pages.isEmpty() ? "Pick PDF" : "+ Merge"), false);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.95f);
        lp1.rightMargin = SatinTheme.dp(this, 6f);
        pickBtn.setOnClickListener(v -> pickPdfFiles());
        row.addView(pickBtn, lp1);

        LinearLayout saveBtn = theme.buildSatinButton(this, R.drawable.ic_save,
                AppLang.t(isThai, "ย่อ & บันทึก", "Compress"), true);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f);
        lp2.rightMargin = SatinTheme.dp(this, 6f);
        saveBtn.setOnClickListener(v -> runExport(false));
        row.addView(saveBtn, lp2);

        LinearLayout shareBtn = theme.buildSatinButton(this, R.drawable.ic_share,
                AppLang.t(isThai, "แชร์", "Share"), false);
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f);
        shareBtn.setOnClickListener(v -> {
            if (lastShareUri != null) sharePdfUri(lastShareUri);
            else runExport(true);
        });
        row.addView(shareBtn, lp3);
        return row;
    }

    private void pickPdfFiles() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/pdf");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, REQ_PICK_PDF);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PICK_PDF && res == RESULT_OK && data != null) {
            List<Uri> picked = new ArrayList<>();
            ClipData cd = data.getClipData();
            if (cd != null) {
                for (int i = 0; i < cd.getItemCount(); i++) picked.add(cd.getItemAt(i).getUri());
            } else if (data.getData() != null) {
                picked.add(data.getData());
            }
            if (!picked.isEmpty()) loadSelectedPdfs(picked, !pages.isEmpty());
        }
    }

    private void loadSelectedPdfs(List<Uri> uris, boolean append) {
        new Thread(() -> {
            try {
                LoadedBatch b = PdfProcessor.loadPdfs(this, uris);
                runOnUiThread(() -> {
                    if (!append) {
                        for (Bitmap old : thumbs.values()) { if (old != null && !old.isRecycled()) old.recycle(); }
                        thumbs.clear();
                        pages.clear();
                        originalTotalBytes = 0L;
                    }
                    pages.addAll(b.pages);
                    thumbs.putAll(b.thumbs);
                    originalTotalBytes += b.totalBytes;
                    lastOutputBytes = 0L;
                    lastShareUri = null;
                    refreshGaugeAndGrid();
                });
            } catch (Throwable t) {
                runOnUiThread(() -> Toast.makeText(this, "PDF read error: " + t.getMessage(), Toast.LENGTH_SHORT).show());
            }
        }, "SlimPdfLoad").start();
    }

    private void refreshGaugeAndGrid() {
        int activeCount = 0;
        for (PageItem p : pages) if (p.included) activeCount++;
        if (arcView != null) {
            if (pages.isEmpty()) {
                arcView.updateStats(0,
                        AppLang.t(isThai, "แตะ 'เลือก PDF' เพื่อเริ่มต้น", "Tap 'Pick PDF' to begin"),
                        AppLang.t(isThai, "ออฟไลน์ 100% • ปลอดภัย", "100% Offline • No Upload"));
            } else if (lastOutputBytes > 0) {
                int saved = PdfModels.savedPercent(originalTotalBytes, lastOutputBytes);
                arcView.updateStats(saved,
                        PdfModels.formatBytes(originalTotalBytes) + " -> " + PdfModels.formatBytes(lastOutputBytes),
                        activeCount + AppLang.t(isThai, " หน้า (ส่งออกแล้ว)", " pages (Saved)"));
            } else {
                long est = activePreset == CompressionPreset.ULTRA_SLIM
                        ? Math.min(originalTotalBytes, targetMb * 1024L * 1024L)
                        : Math.round(originalTotalBytes * activePreset.ratioHint);
                int estSaved = PdfModels.savedPercent(originalTotalBytes, est);
                arcView.updateStats(estSaved,
                        PdfModels.formatBytes(originalTotalBytes) + " -> ~" + PdfModels.formatBytes(est),
                        activeCount + "/" + pages.size() + AppLang.t(isThai, " หน้าพร้อมบีบอัด", " pages ready"));
            }
        }
        if (pageGrid != null) {
            pageGrid.removeAllViews();
            if (pages.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText(AppLang.t(isThai,
                        "รองรับย่อขนาด PDF, ลบหน้าที่ไม่ใช้, สลับลำดับ, และรวมหลายไฟล์ PDF ในเครื่อง 100%",
                        "Shrink PDF file size, drop unwanted pages, reorder, or merge multiple PDFs locally."));
                empty.setTextColor(theme.muted);
                empty.setTextSize(13f);
                int ep = SatinTheme.dp(this, 18f);
                empty.setPadding(ep, ep, ep, ep);
                pageGrid.addView(empty);
                return;
            }
            for (int i = 0; i < pages.size(); i++) {
                final int idx = i;
                PageItem item = pages.get(i);
                LinearLayout tile = new LinearLayout(this);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setBackground(theme.cardDrawable(this, 12f));
                tile.setAlpha(item.included ? 1f : 0.42f);
                int tp = SatinTheme.dp(this, 6f);
                tile.setPadding(tp, tp, tp, tp);
                GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
                glp.width = 0;
                glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
                int m = SatinTheme.dp(this, 4f);
                glp.setMargins(m, m, m, m);
                tile.setLayoutParams(glp);

                ImageView iv = new ImageView(this);
                Bitmap tb = thumbs.get(item.id);
                if (tb != null && !tb.isRecycled()) iv.setImageBitmap(tb);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                tile.addView(iv, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, SatinTheme.dp(this, 118f)));

                TextView cap = new TextView(this);
                cap.setText("#" + (i + 1) + (item.included ? "" : " [Skip]"));
                cap.setTextColor(theme.ink);
                cap.setTextSize(11.5f);
                cap.setGravity(Gravity.CENTER);
                tile.addView(cap);

                tile.setOnClickListener(v -> {
                    item.included = !item.included;
                    refreshGaugeAndGrid();
                });
                pageGrid.addView(tile);
            }
        }
    }

    private void runExport(boolean shareAfter) {
        if (pages.isEmpty()) {
            pickPdfFiles();
            return;
        }
        Set<String> srcUris = new HashSet<>();
        int activeCount = 0;
        for (PageItem p : pages) {
            if (p.included) {
                activeCount++;
                srcUris.add(p.uriString);
            }
        }
        if (activeCount == 0) {
            Toast.makeText(this, AppLang.t(isThai, "กรุณาเลือกอย่างน้อย 1 หน้า", "Select at least 1 page"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (PdfModels.requiresProUnlock(srcUris.size(), activeCount, activePreset, proManager.hasProAccess())) {
            showUnlockDialog();
            return;
        }
        Toast.makeText(this, AppLang.t(isThai, "กำลังบีบอัด PDF...", "Compressing PDF..."), Toast.LENGTH_SHORT).show();
        long targetBytes = targetMb * 1024L * 1024L;
        new Thread(() -> {
            try {
                ExportResult er = PdfProcessor.exportCompressedPdf(this, pages, originalTotalBytes, targetBytes, activePreset);
                runOnUiThread(() -> {
                    lastOutputBytes = er.outputBytes;
                    lastShareUri = er.shareUri;
                    refreshGaugeAndGrid();
                    Toast.makeText(this,
                            AppLang.t(isThai, "บันทึก PDF เสร็จแล้ว (" + PdfModels.formatBytes(er.outputBytes) + ")",
                                    "Saved PDF (" + PdfModels.formatBytes(er.outputBytes) + ")"),
                            Toast.LENGTH_LONG).show();
                    if (shareAfter) sharePdfUri(er.shareUri);
                });
            } catch (Throwable t) {
                runOnUiThread(() -> Toast.makeText(this, "Export error: " + t.getMessage(), Toast.LENGTH_LONG).show());
            }
        }, "SlimPdfExport").start();
    }

    private void sharePdfUri(Uri uri) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("application/pdf");
        i.putExtra(Intent.EXTRA_STREAM, uri);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(i, "Share SlimPDF"));
    }

    private void openOverflowMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenu().add(0, 1, 0, AppLang.t(isThai, "เปลี่ยนภาษา: ไทย / EN", "Language: EN / ไทย"));
        pm.getMenu().add(0, 2, 1, AppLang.t(isThai, "สลับธีม: กลางคืน / สว่าง", "Toggle Dark / Light"));
        pm.getMenu().add(0, 3, 2, AppLang.t(isThai, "ปลดล็อก SlimPDF Pro (" + proManager.getPriceLabel(true) + ")",
                "Unlock SlimPDF Pro (" + proManager.getPriceLabel(false) + ")"));
        pm.getMenu().add(0, 4, 3, AppLang.t(isThai, "กู้คืนการซื้อ (Restore)", "Restore Purchase"));
        pm.setOnMenuItemClickListener(it -> {
            switch (it.getItemId()) {
                case 1: AppLang.toggleLang(this); rebuildUi(); return true;
                case 2: AppLang.toggleDark(this); rebuildUi(); return true;
                case 3: showUnlockDialog(); return true;
                case 4: proManager.restorePurchases(true); return true;
                default: return false;
            }
        });
        pm.show();
    }

    private void showUnlockDialog() {
        if (proManager.isPro()) { Toast.makeText(this, "SlimPDF Pro active", Toast.LENGTH_SHORT).show(); return; }
        if (unlockDialog != null && unlockDialog.isShowing()) return;
        long now = System.currentTimeMillis();
        if (now - lastUnlockMs < 600L) return;
        lastUnlockMs = now;
        String price = proManager.getPriceLabel(isThai);
        unlockDialog = new AlertDialog.Builder(this)
                .setTitle(AppLang.t(isThai, "ปลดล็อกรวมไฟล์ & บีบอัดไม่จำกัดหน้า", "Unlock Multi-PDF Merge & Target MB"))
                .setMessage(AppLang.t(isThai,
                        "ฟรีบีบอัดสูงสุด 5 หน้า/ไฟล์ • ดูโฆษณาสั้นเพื่อใช้ Pro 24 ชม. หรือซื้อถาวร " + price,
                        "Free up to 5 pages/PDF • Watch 1 short ad for 24h Pro access or unlock forever " + price))
                .setNegativeButton(AppLang.t(isThai, "ซื้อถาวร " + price, "Unlock Pro " + price), (d, w) -> {
                    d.dismiss();
                    proManager.launchPurchaseFlow(this, isThai);
                })
                .setPositiveButton(AppLang.t(isThai, "ดูโฆษณา 24 ชม.", "Watch Ad (24h)"), (d, w) -> {
                    d.dismiss();
                    adManager.showRewarded(this, new AdMobRewardedManager.RewardCallback() {
                        @Override public void onRewardGranted() {
                            runOnUiThread(() -> {
                                if (unlockDialog != null && unlockDialog.isShowing()) unlockDialog.dismiss();
                                proManager.grant24hPass();
                                Toast.makeText(MainActivity.this,
                                        AppLang.t(isThai, "ปลดล็อก Pro 24 ชม. แล้ว", "Pro 24h Pass Active"),
                                        Toast.LENGTH_SHORT).show();
                                rebuildUi();
                            });
                        }
                        @Override public void onAdUnavailable() {
                            runOnUiThread(() -> {
                                if (unlockDialog != null && unlockDialog.isShowing()) unlockDialog.dismiss();
                                Toast.makeText(MainActivity.this,
                                        AppLang.t(isThai, "โฆษณากำลังโหลด โปรดลองอีกครั้ง", "Ad loading"),
                                        Toast.LENGTH_SHORT).show();
                            });
                        }
                    });
                })
                .create();
        unlockDialog.setOnDismissListener(d -> unlockDialog = null);
        unlockDialog.show();
    }

    private void refreshTopPill() {
        if (statusPill == null) return;
        if (proManager.isPro()) statusPill.setText("PRO");
        else if (proManager.hasProAccess()) statusPill.setText("24H PRO");
        else statusPill.setText(AppLang.t(isThai, "ออฟไลน์", "Offline"));
    }

    @Override
    protected void onDestroy() {
        for (Bitmap b : thumbs.values()) { if (b != null && !b.isRecycled()) b.recycle(); }
        if (proManager != null) proManager.destroy();
        super.onDestroy();
    }
}
