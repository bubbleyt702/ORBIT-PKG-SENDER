package com.orbit.pkgsender;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.graphics.Color;

import androidx.documentfile.provider.DocumentFile;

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
    private static final int PICK_DOWNLOADS = 41;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ArrayList<PkgEntry> packages = new ArrayList<>();
    private final ArrayList<CheckBox> packageChecks = new ArrayList<>();
    private LinearLayout root;
    private LinearLayout packageList;
    private TextView status;
    private TextView folderLabel;
    private Uri folderUri;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        buildUi();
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

        TextView subtitle = new TextView(this);
        subtitle.setText("PS4 package library");
        subtitle.setTextColor(Color.rgb(80, 91, 115));
        subtitle.setTextSize(14);
        addGap();
        root.addView(subtitle);

        Button choose = button("Select Downloads folder");
        choose.setOnClickListener(v -> chooseFolder());
        root.addView(choose);

        folderLabel = text("No folder selected");
        root.addView(folderLabel);

        Button scan = button("Scan for PKG files");
        scan.setOnClickListener(v -> scanFolder());
        root.addView(scan);

        status = text("Select your Downloads folder to begin.");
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

    private void chooseFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_DOWNLOADS);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_DOWNLOADS && resultCode == Activity.RESULT_OK && data != null) {
            folderUri = data.getData();
            int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            getContentResolver().takePersistableUriPermission(folderUri, flags);
            DocumentFile folder = DocumentFile.fromTreeUri(this, folderUri);
            folderLabel.setText(folder == null ? "Selected folder unavailable" : "Folder: " + folder.getName());
            scanFolder();
        }
    }

    private void scanFolder() {
        if (folderUri == null) {
            status.setText("Select the Downloads folder first.");
            return;
        }
        status.setText("Scanning PKG files and checking duplicates…");
        packageList.removeAllViews();
        packages.clear();
        packageChecks.clear();

        worker.execute(() -> {
            ArrayList<PkgEntry> found = new ArrayList<>();
            Set<String> hashes = new HashSet<>();
            DocumentFile folder = DocumentFile.fromTreeUri(this, folderUri);
            if (folder != null) scanRecursive(folder, found, hashes);

            runOnUiThread(() -> {
                packages.addAll(found);
                for (PkgEntry entry : packages) addPackageRow(entry);
                status.setText(found.size() + " unique PKG file(s) found. Duplicates with matching SHA-256 were hidden.");
                if (found.isEmpty()) {
                    TextView empty = text("No .pkg files found in this folder or its subfolders.");
                    packageList.addView(empty);
                }
            });
        });
    }

    private void scanRecursive(DocumentFile dir, ArrayList<PkgEntry> found, Set<String> hashes) {
        DocumentFile[] children = dir.listFiles();
        if (children == null) return;
        for (DocumentFile child : children) {
            if (child.isDirectory()) {
                scanRecursive(child, found, hashes);
            } else if (child.isFile() && child.getName() != null && child.getName().toLowerCase(Locale.ROOT).endsWith(".pkg")) {
                try {
                    String hash = sha256(child);
                    if (hashes.add(hash)) {
                        found.add(new PkgEntry(child, hash));
                    }
                } catch (Exception ignored) {
                    // An unreadable file is omitted rather than treated as verified.
                }
            }
        }
    }

    private String sha256(DocumentFile file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = getContentResolver().openInputStream(file.getUri())) {
            if (in == null) throw new IllegalStateException("Cannot open file");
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
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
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
        final DocumentFile file;
        final String sha256;
        PkgEntry(DocumentFile file, String sha256) {
            this.file = file;
            this.sha256 = sha256;
        }
    }
}
