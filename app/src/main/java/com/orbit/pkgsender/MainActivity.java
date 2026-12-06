package com.orbit.pkgsender;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.graphics.Color;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private static final int REQUEST_STORAGE = 52;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ArrayList<PkgEntry> packages = new ArrayList<>();
    private final ArrayList<CheckBox> packageChecks = new ArrayList<>();
    private LinearLayout root;
    private LinearLayout packageList;
    private TextView status;
    private TextView folderLabel;
    private Button accessButton;
    private Button scanButton;
    private File downloadsDir;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        buildUi();
        refreshPermissionState();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(28));
        root.setBackgroundColor(Color.rgb(246, 248, 253));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("ORBIT PKG SENDER");
        title.setTextColor(Color.rgb(12, 34, 115));
        title.setTextSize(25);
        title.setTypeface(null, 1);
        root.addView(title);

        TextView subtitle = text("PS4 package library");
        subtitle.setTextColor(Color.rgb(80, 91, 115));
        addGap();
        root.addView(subtitle);

        accessButton = button("Grant access to Downloads");
        accessButton.setOnClickListener(v -> requestStorageAccess());
        root.addView(accessButton);

        folderLabel = text("Downloads: " + downloadsDir.getAbsolutePath());
        root.addView(folderLabel);

        scanButton = button("Scan Downloads");
        scanButton.setOnClickListener(v -> scanDownloads());
        root.addView(scanButton);

        status = text("Grant file access once, then scan Downloads.");
        status.setTextColor(Color.rgb(34, 57, 112));
        root.addView(status);

        TextView listTitle = text("Discovered packages");
        listTitle.setTextSize(18);
        listTitle.setTypeface(null, 1);
        root.addView(listTitle);

        packageList = new LinearLayout(this);
        packageList.setOrientation(LinearLayout.VERTICAL);
        root.addView(packageList);
        setContentView(scroll);
    }

    private void refreshPermissionState() {
        boolean granted = hasStorageAccess();
        accessButton.setVisibility(granted ? View.GONE : View.VISIBLE);
        scanButton.setEnabled(granted);
        if (granted) {
            status.setText("Access granted. Ready to scan Downloads and every subfolder.");
        } else {
            status.setText("Android requires All files access to scan the complete Downloads folder.");
        }
    }

    private boolean hasStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        if (Build.VERSION.SDK_INT >= 23) {
            return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private void requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivityForResult(intent, REQUEST_STORAGE);
            } catch (Exception e) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                startActivityForResult(intent, REQUEST_STORAGE);
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_STORAGE);
        } else {
            refreshPermissionState();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (accessButton != null) refreshPermissionState();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_STORAGE) refreshPermissionState();
    }

    private void scanDownloads() {
        if (!hasStorageAccess()) {
            refreshPermissionState();
            status.setText("Grant All files access before scanning.");
            return;
        }
        if (!downloadsDir.exists() || !downloadsDir.isDirectory()) {
            status.setText("Downloads folder was not found: " + downloadsDir.getAbsolutePath());
            return;
        }

        status.setText("Scanning Downloads and all subfolders. Calculating SHA-256…");
        packageList.removeAllViews();
        packages.clear();
        packageChecks.clear();

        worker.execute(() -> {
            ArrayList<PkgEntry> found = new ArrayList<>();
            Set<String> hashes = new HashSet<>();
            scanRecursive(downloadsDir, found, hashes);
            runOnUiThread(() -> {
                packages.addAll(found);
                for (PkgEntry entry : packages) addPackageRow(entry);
                status.setText(found.size() + " unique PKG file(s) found in Downloads and subfolders. Matching SHA-256 duplicates are hidden.");
                if (found.isEmpty()) packageList.addView(text("No .pkg files found in Downloads or its subfolders."));
            });
        });
    }

    private void scanRecursive(File dir, ArrayList<PkgEntry> found, Set<String> hashes) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                scanRecursive(child, found, hashes);
            } else if (child.isFile() && child.getName().toLowerCase(Locale.ROOT).endsWith(".pkg")) {
                try {
                    String hash = sha256(child);
                    if (hashes.add(hash)) found.add(new PkgEntry(child, hash));
                } catch (Exception ignored) {
                    // Skip unreadable files rather than claiming they were checked.
                }
            }
        }
    }

    private String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[1024 * 512];
            int read;
            while ((read = in.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        StringBuilder out = new StringBuilder();
        for (byte b : digest.digest()) out.append(String.format(Locale.ROOT, "%02x", b));
        return out.toString();
    }

    private void addPackageRow(PkgEntry entry) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.setMargins(0, dp(5), 0, dp(5));
        packageList.addView(card, cardParams);

        CheckBox check = new CheckBox(this);
        check.setText(entry.file.getName());
        check.setTextColor(Color.rgb(25, 36, 62));
        check.setTextSize(14);
        card.addView(check);
        packageChecks.add(check);

        TextView details = text(formatSize(entry.file.length()) + "  •  " + packageHint(entry.file.getName()));
        details.setTextSize(12);
        card.addView(details);
    }

    private String packageHint(String name) {
        String upper = name.toUpperCase(Locale.ROOT);
        Matcher id = Pattern.compile("CUSA[0-9]{5}").matcher(upper);
        String titleId = id.find() ? id.group() : "Title ID not identified";
        String kind = upper.contains("-A0") ? "Update filename hint" :
                (upper.contains("-D") ? "DLC filename hint" : "Application / other (unverified)");
        return titleId + " • " + kind;
    }

    private String formatSize(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(24, 65, 190)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(10), 0, dp(6));
        b.setLayoutParams(p);
        return b;
    }

    private TextView text(String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(Color.rgb(55, 66, 89));
        t.setTextSize(14);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(5), 0, dp(5));
        t.setLayoutParams(p);
        return t;
    }

    private void addGap() {
        View gap = new View(this);
        root.addView(gap, new LinearLayout.LayoutParams(1, dp(8)));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private static class PkgEntry {
        final File file;
        final String sha256;
        PkgEntry(File file, String sha256) {
            this.file = file;
            this.sha256 = sha256;
        }
    }
}