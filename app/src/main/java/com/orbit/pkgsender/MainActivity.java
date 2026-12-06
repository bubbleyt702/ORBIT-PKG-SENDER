package com.orbit.pkgsender;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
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
    private static final String PREFS = "orbit_queue";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ArrayList<PkgEntry> packages = new ArrayList<>();
    private final ArrayList<CheckBox> packageChecks = new ArrayList<>();
    private final ArrayList<PkgEntry> queue = new ArrayList<>();
    private LinearLayout root, packageList, queueList;
    private TextView status, queueStatus;
    private Button accessButton, scanButton, addQueueButton;
    private File downloadsDir;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        loadQueue();
        buildUi();
        refreshPermissionState();
        renderQueue();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(28));
        root.setBackgroundColor(Color.rgb(246,248,253));
        scroll.addView(root);
        TextView title = text("ORBIT PKG SENDER");
        title.setTextColor(Color.rgb(12,34,115)); title.setTextSize(25); title.setTypeface(null,1);
        root.addView(title);
        root.addView(text("PS4 package library"));
        accessButton = button("Grant access to Downloads");
        accessButton.setOnClickListener(v -> requestStorageAccess()); root.addView(accessButton);
        root.addView(text("Downloads: " + downloadsDir.getAbsolutePath()));
        scanButton = button("Scan Downloads");
        scanButton.setOnClickListener(v -> scanDownloads()); root.addView(scanButton);
        status = text("Grant file access once, then scan Downloads.");
        status.setTextColor(Color.rgb(34,57,112)); root.addView(status);
        TextView foundTitle = text("Discovered packages");
        foundTitle.setTextSize(18); foundTitle.setTypeface(null,1); root.addView(foundTitle);
        packageList = new LinearLayout(this); packageList.setOrientation(LinearLayout.VERTICAL); root.addView(packageList);
        addQueueButton = button("Add selected packages to queue");
        addQueueButton.setEnabled(false); addQueueButton.setOnClickListener(v -> addSelectedToQueue()); root.addView(addQueueButton);
        TextView qTitle = text("Transfer queue"); qTitle.setTextSize(18); qTitle.setTypeface(null,1); root.addView(qTitle);
        queueStatus = text("0 packages queued"); root.addView(queueStatus);
        queueList = new LinearLayout(this); queueList.setOrientation(LinearLayout.VERTICAL); root.addView(queueList);
        TextView note = text("Queue items are saved on this phone. Transfer processing will be enabled when the PS4 sender is implemented.");
        note.setTextSize(12); note.setTextColor(Color.GRAY); root.addView(note);
        setContentView(scroll);
    }

    private void refreshPermissionState() {
        boolean granted = hasStorageAccess();
        accessButton.setVisibility(granted ? View.GONE : View.VISIBLE);
        scanButton.setEnabled(granted);
        status.setText(granted ? "Access granted. Ready to scan Downloads and every subfolder."
                : "Android requires All files access to scan the complete Downloads folder.");
    }
    private boolean hasStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        if (Build.VERSION.SDK_INT >= 23) return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        return true;
    }
    private void requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                i.setData(Uri.parse("package:" + getPackageName())); startActivityForResult(i,REQUEST_STORAGE);
            } catch (Exception e) { startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),REQUEST_STORAGE); }
        } else if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,Manifest.permission.WRITE_EXTERNAL_STORAGE},REQUEST_STORAGE);
        } else refreshPermissionState();
    }
    @Override protected void onResume() { super.onResume(); if (accessButton != null) refreshPermissionState(); }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g) {
        super.onRequestPermissionsResult(r,p,g); if (r == REQUEST_STORAGE) refreshPermissionState();
    }

    private void scanDownloads() {
        if (!hasStorageAccess()) { refreshPermissionState(); status.setText("Grant All files access before scanning."); return; }
        if (!downloadsDir.isDirectory()) { status.setText("Downloads folder not found."); return; }
        scanButton.setEnabled(false); addQueueButton.setEnabled(false);
        status.setText("Scanning Downloads and subfolders. Calculating SHA-256…");
        packageList.removeAllViews(); packages.clear(); packageChecks.clear();
        worker.execute(() -> {
            ArrayList<PkgEntry> found = new ArrayList<>();
            Set<String> hashes = new HashSet<>();
            scanRecursive(downloadsDir,found,hashes);
            runOnUiThread(() -> {
                packages.addAll(found);
                for (PkgEntry e : packages) addPackageRow(e);
                scanButton.setEnabled(true); addQueueButton.setEnabled(!packages.isEmpty());
                status.setText(found.size()+" unique PKG file(s) found. Matching SHA-256 duplicates are hidden.");
                if (found.isEmpty()) packageList.addView(text("No .pkg files found."));
            });
        });
    }
    private void scanRecursive(File dir,ArrayList<PkgEntry> found,Set<String> hashes) {
        File[] children=dir.listFiles(); if(children==null)return;
        for(File f:children) {
            if(f.isDirectory()) scanRecursive(f,found,hashes);
            else if(f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".pkg")) {
                try { String h=sha256(f); if(hashes.add(h)) found.add(new PkgEntry(f,h)); } catch(Exception ignored) { }
            }
        }
    }
    private String sha256(File f)throws Exception {
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)) {
            byte[] b=new byte[524288]; int n; while((n=in.read(b))!=-1)d.update(b,0,n);
        }
        StringBuilder s=new StringBuilder(); for(byte b:d.digest())s.append(String.format(Locale.ROOT,"%02x",b)); return s.toString();
    }
    private void addPackageRow(PkgEntry e) {
        LinearLayout card=card(packageList);
        CheckBox c=new CheckBox(this); c.setText(e.file.getName()); c.setTextColor(Color.rgb(25,36,62)); c.setTextSize(14);
        card.addView(c); packageChecks.add(c);
        TextView detail=text(formatSize(e.file.length())+" • "+packageHint(e.file.getName()));
        detail.setTextSize(12); card.addView(detail);
    }
    private void addSelectedToQueue() {
        int added=0;
        for(int i=0;i<packageChecks.size();i++) if(packageChecks.get(i).isChecked()) {
            PkgEntry e=packages.get(i); boolean duplicate=false;
            for(PkgEntry q:queue) if(q.sha256.equals(e.sha256)){duplicate=true;break;}
            if(!duplicate && e.file.isFile()){queue.add(e);added++;}
            packageChecks.get(i).setChecked(false);
        }
        saveQueue(); renderQueue();
        status.setText(added+" package(s) added. Existing queue duplicates were skipped.");
    }
    private void renderQueue() {
        if(queueList==null)return;
        queueList.removeAllViews();
        queueStatus.setText(queue.size()+(queue.size()==1?" package queued":" packages queued"));
        if(queue.isEmpty()){queueList.addView(text("Your queue is empty."));return;}
        for(int i=0;i<queue.size();i++) {
            PkgEntry e=queue.get(i); final PkgEntry target=e;
            LinearLayout row=card(queueList);
            row.addView(text((i+1)+". "+e.file.getName()));
            row.addView(text(formatSize(e.file.length())+" • Waiting"));
            Button remove=button("Remove from queue");
            remove.setOnClickListener(v->{queue.remove(target);saveQueue();renderQueue();});
            row.addView(remove);
        }
    }
    private void loadQueue() {
        SharedPreferences p=getSharedPreferences(PREFS,MODE_PRIVATE);
        int n=p.getInt("count",0);
        for(int i=0;i<n;i++){
            String path=p.getString("path_"+i,null), hash=p.getString("hash_"+i,null);
            if(path!=null&&hash!=null){File f=new File(path);if(f.isFile())queue.add(new PkgEntry(f,hash));}
        }
    }
    private void saveQueue() {
        SharedPreferences.Editor e=getSharedPreferences(PREFS,MODE_PRIVATE).edit().clear();
        e.putInt("count",queue.size());
        for(int i=0;i<queue.size();i++){e.putString("path_"+i,queue.get(i).file.getAbsolutePath());e.putString("hash_"+i,queue.get(i).sha256);}
        e.apply();
    }
    private LinearLayout card(LinearLayout parent) {
        LinearLayout c=new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(12),dp(10),dp(12),dp(10)); c.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(5),0,dp(5));
        parent.addView(c,p);return c;
    }
    private String packageHint(String name) {
        String u=name.toUpperCase(Locale.ROOT);Matcher m=Pattern.compile("CUSA[0-9]{5}").matcher(u);
        String id=m.find()?m.group():"Title ID not identified";
        String kind=u.contains("-A0")?"Update filename hint":(u.contains("-D")?"DLC filename hint":"Application / other (unverified)");
        return id+" • "+kind;
    }
    private String formatSize(long b) {
        if(b<1024)return b+" B"; if(b<1048576)return String.format(Locale.ROOT,"%.1f KB",b/1024.0);
        return String.format(Locale.ROOT,"%.2f GB",b/1073741824.0);
    }
    private Button button(String label) {
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(24,65,190)));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(8),0,dp(5));b.setLayoutParams(p);return b;
    }
    private TextView text(String value) {
        TextView t=new TextView(this);t.setText(value);t.setTextColor(Color.rgb(55,66,89));t.setTextSize(14);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(4),0,dp(4));t.setLayoutParams(p);return t;
    }
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
    private static class PkgEntry {
        final File file; final String sha256;
        PkgEntry(File f,String h){file=f;sha256=h;}
    }
}