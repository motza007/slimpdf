# SlimPDF (`com.pmdeveloper.slimpdf`) — Spec & QA Report

- **Package:** `com.pmdeveloper.slimpdf` | **Version:** `1.0.0 (1)` | `targetSdk 36`, `compileSdk 34`, 16 KB aligned
- **Monetization:** `slimpdf_pro_lifetime` (**฿79** / `$2.49` US) + AdMob Rewarded (`ca-app-pub-9345246520898076/7236761995`, App `ca-app-pub-9345246520898076~5675881272`)
- **Theme:** 2.5D Satin Slab Frosted Liquid Glass (Alabaster `#FCF8F6` & Terracotta `#E04F33`) with custom `CompressionArcView` + 2-col thumbnail page picker.
- **Verification:**
  - `HostSlimPdfTest`: `3 / 3 PASSED`
  - `assembleRelease bundleRelease`: `BUILD SUCCESSFUL` in 1m 46s
  - `release_out/slimpdf-release.aab`: `4,333,149` B (`jarsigner -verify` = 0)
  - `release_out/slimpdf-release.apk`: `2,541,031` B (`zipalign -c -P 16 4` = 0, `apksigner verify` = 0)
  - Signing SHA-256: `3F:9D:83:E7:03:D2:7A:C0:A0:1F:F1:40:87:DC:9A:39:0C:0A:D8:7C:96:05:8C:1A:8D:BB:D9:02:D0:16:F7:7A`
