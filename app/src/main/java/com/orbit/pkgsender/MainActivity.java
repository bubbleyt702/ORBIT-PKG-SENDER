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
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.text.InputType;
import android.text.method.DigitsKeyListener;
import android.graphics.Color;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.net.HttpURLConnection;
import java.net.URL;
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
    private Button accessButton, scanButton, addQueueButton, testPs4Button;
    private EditText ps4AddressInput;
    private TextView ps4ConnectionStatus;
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
        TextView connectionTitle = text("PS4 connection");
        connectionTitle.setTextSize(18); connectionTitle.setTypeface(null,1); root.addView(connectionTitle);
        ps4AddressInput = new EditText(this);
        ps4AddressInput.setSingleLine(true);
        ps4AddressInput.setHint("PS4 IP address (example: 192.168.0.100)");
        ps4AddressInput.setKeyListener(DigitsKeyListener.getInstance("0123456789."));
        ps4AddressInput.setRawInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        ps4AddressInput.setText(getSharedPreferences(PREFS,MODE_PRIVATE).getString("ps4_ip",""));
        root.addView(ps4AddressInput);
        testPs4Button = button("Check PS4 services");
        testPs4Button.setOnClickListener(v -> testPs4Receiver()); root.addView(testPs4Button);
        ps4ConnectionStatus = text("Not checked. Phone and PS4 should be on the same network.");
        root.addView(ps4ConnectionStatus);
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


    private void testPs4Receiver() {
        String address = ps4AddressInput.getText().toString().trim();
        if (!isValidIpv4(address)) {
            ps4ConnectionStatus.setText("Enter a valid PS4 IPv4 address.");
            return;
        }
        getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString("ps4_ip",address).apply();
        testPs4Button.setEnabled(false);
        ps4ConnectionStatus.setText("Checking RPI API and GoldHEN payload-server status…");
        worker.execute(() -> {
            String rpi = checkRpiApi(address);
            String etaHen = checkEtaHen(address);
            String goldHen = checkGoldHenPayloadServer(address);
            runOnUiThread(() -> {
                testPs4Button.setEnabled(true);
                String bgftText = goldHen.startsWith("READY")
                    ? "GoldHEN payload server is ready. The ORBIT BGFT payload sender is not integrated yet."
                    : "GoldHEN payload server is not reporting ready. BGFT fallback is unavailable.";
                ps4ConnectionStatus.setText("RPI: " + rpi + "\netaHEN: " + etaHen + "\nGoldHEN payload server: " + goldHen + "\n" + bgftText);
            });
        });
    }

    private String httpGet(String address, int port, String path) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL("http://" + address + ":" + port + path);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(1800);
            connection.setReadTimeout(1800);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json, text/plain, */*");
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 400 ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null) return "HTTP " + code;
            try (InputStream in = stream) {
                byte[] data = new byte[4096];
                int count = in.read(data);
                String body = count > 0 ? new String(data, 0, count, StandardCharsets.UTF_8) : "";
                return "HTTP " + code + " " + body;
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String checkRpiApi(String address) {
        String response = httpGet(address, 12800, "/api");
        if (response == null) return "not detected";
        String lower = response.toLowerCase(Locale.ROOT);
        return lower.contains("unsupported method") && lower.contains("fail")
                ? "ready (API response verified)" : "port responded, API not verified";
    }

    private String checkEtaHen(String address) {
        String response = httpGet(address, 12800, "/");
        return response != null && response.toLowerCase(Locale.ROOT).contains("etahen")
                ? "detected" : "not detected";
    }

    private String checkGoldHenPayloadServer(String address) {
        String response = httpGet(address, 9090, "/status");
        if (response == null) return "not detected";
        String normalized = response.replace(" ", "").toLowerCase(Locale.ROOT);
        return normalized.contains("status") && normalized.contains("ready")
                ? "READY (status endpoint verified)" : "responded, but not ready";
    }

    private boolean isValidIpv4(String value) {
        String[] parts = value.split("\\.",-1);
        if (parts.length != 4) return false;
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 3) return false;
            try { int n = Integer.parseInt(part); if (n < 0 || n > 255) return false; }
            catch (NumberFormatException e) { return false; }
        }
        return true;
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
                scanButton.setEnabled(true);
                boolean hasValid = false;
                int validCount = 0, invalidCount = 0;
                for(PkgEntry entry:packages) { if(entry.validation.valid) { hasValid=true; validCount++; } else invalidCount++; }
                addQueueButton.setEnabled(hasValid);
                status.setText(found.size()+" unique PKG file(s): "+validCount+" structurally valid, "+invalidCount+" invalid. Matching SHA-256 duplicates are hidden.");
                if (found.isEmpty()) packageList.addView(text("No .pkg files found."));
            });
        });
    }
    private void scanRecursive(File dir,ArrayList<PkgEntry> found,Set<String> hashes) {
        File[] children=dir.listFiles(); if(children==null)return;
        for(File f:children) {
            if(f.isDirectory()) scanRecursive(f,found,hashes);
            else if(f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".pkg")) {
                try {
                    PkgValidation validation = validatePkg(f);
                    String h=sha256(f);
                    if(hashes.add(h)) found.add(new PkgEntry(f,h,validation));
                } catch(Exception ex) {
                    PkgValidation invalid = new PkgValidation(false,"Could not read package: "+ex.getClass().getSimpleName(),"");
                    try { String h=sha256(f); if(hashes.add(h)) found.add(new PkgEntry(f,h,invalid)); } catch(Exception ignored) { }
                }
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
        c.setEnabled(e.validation.valid);
        if(!e.validation.valid) c.setText(e.file.getName()+" (not queueable)");
        card.addView(c); packageChecks.add(c);
        TextView detail=text(formatSize(e.file.length())+" • "+packageHint(e.file.getName()));
        detail.setTextSize(12); card.addView(detail);
        TextView validation=text((e.validation.valid?"VALID PS4 PKG STRUCTURE":"INVALID / INCOMPLETE PKG")+" • "+e.validation.message);
        validation.setTextSize(12);
        validation.setTextColor(e.validation.valid?Color.rgb(20,125,75):Color.rgb(180,45,45));
        card.addView(validation);
        if(e.validation.valid && !e.validation.contentId.isEmpty()) {
            TextView content=text("Content ID: "+e.validation.contentId);
            content.setTextSize(11); card.addView(content);
        }
    }
    private void addSelectedToQueue() {
        int added=0;
        for(int i=0;i<packageChecks.size();i++) if(packageChecks.get(i).isChecked()) {
            PkgEntry e=packages.get(i); boolean duplicate=false;
            for(PkgEntry q:queue) if(q.sha256.equals(e.sha256)){duplicate=true;break;}
            if(!duplicate && e.file.isFile() && e.validation.valid) {
                try {
                    PkgValidation current = validatePkg(e.file);
                    String currentHash = sha256(e.file);
                    if(current.valid && currentHash.equals(e.sha256)) { queue.add(new PkgEntry(e.file,e.sha256,current)); added++; }
                } catch(Exception ignored) { }
            }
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
            if(path!=null&&hash!=null){File f=new File(path);if(f.isFile()) {
                try { PkgValidation v=validatePkg(f); if(v.valid && sha256(f).equals(hash)) queue.add(new PkgEntry(f,hash,v)); } catch(Exception ignored) { }
            }}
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
    private PkgValidation validatePkg(File file) throws Exception {
        final long headerSize = 0x1000L;
        try(RandomAccessFile raf = new RandomAccessFile(file,"r")) {
            long length = raf.length();
            if(length < headerSize) return new PkgValidation(false,"File is smaller than the 0x1000-byte PS4 PKG header","");
            byte[] header = new byte[(int)headerSize];
            raf.readFully(header);
            ByteBuffer b = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN);
            long magic = Integer.toUnsignedLong(b.getInt(0x00));
            if(magic != 0x7F434E54L) return new PkgValidation(false,"PS4 PKG magic number does not match","");
            long entryCount = Integer.toUnsignedLong(b.getInt(0x10));
            long tableOffset = Integer.toUnsignedLong(b.getInt(0x18));
            long bodyOffset = b.getLong(0x20);
            long bodySize = b.getLong(0x28);
            long contentOffset = b.getLong(0x30);
            long contentSize = b.getLong(0x38);
            if(entryCount == 0 || entryCount > 1000000L)
                return new PkgValidation(false,"Metadata entry count is missing or unreasonable","");
            long tableSize = entryCount * 0x20L;
            if(tableOffset < headerSize || !rangeFits(tableOffset,tableSize,length))
                return new PkgValidation(false,"Metadata table points outside the file","");
            for(long i=0;i<entryCount;i++) {
                raf.seek(tableOffset + i*0x20L + 0x10L);
                byte[] entryRange = new byte[8];
                raf.readFully(entryRange);
                ByteBuffer entry = ByteBuffer.wrap(entryRange).order(ByteOrder.BIG_ENDIAN);
                long entryOffset = Integer.toUnsignedLong(entry.getInt());
                long entrySize = Integer.toUnsignedLong(entry.getInt());
                if(!rangeFits(entryOffset,entrySize,length))
                    return new PkgValidation(false,"A metadata entry points outside the file","");
            }
            if(bodyOffset < 0 || bodySize < 0 || (bodySize > 0 && !rangeFits(bodyOffset,bodySize,length)))
                return new PkgValidation(false,"Package body range is outside the file","");
            if(contentOffset < 0 || contentSize < 0 || (contentSize > 0 && !rangeFits(contentOffset,contentSize,length)))
                return new PkgValidation(false,"Content range is outside the file","");
            long pfsCount = Integer.toUnsignedLong(b.getInt(0x404));
            long pfsOffset = b.getLong(0x410);
            long pfsSize = b.getLong(0x418);
            if(pfsCount > 0 && (pfsOffset < 0 || pfsSize <= 0 || !rangeFits(pfsOffset,pfsSize,length)))
                return new PkgValidation(false,"PFS image range is outside the file","");
            byte[] idBytes = new byte[0x24];
            System.arraycopy(header,0x40,idBytes,0,idBytes.length);
            String contentId = new String(idBytes,StandardCharsets.US_ASCII).replace(String.valueOf((char)0),"").trim();
            for(int i=0;i<contentId.length();i++) {
                char ch=contentId.charAt(i);
                if(ch < 0x20 || ch > 0x7E) { contentId=""; break; }
            }
            return new PkgValidation(true,"Header and metadata ranges are structurally consistent",contentId);
        }
    }

    private boolean rangeFits(long offset,long size,long fileLength) {
        return offset >= 0 && size >= 0 && offset <= fileLength && size <= fileLength-offset;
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
    private static class PkgValidation {
        final boolean valid; final String message; final String contentId;
        PkgValidation(boolean ok,String msg,String id){valid=ok;message=msg;contentId=id;}
    }
    private static class PkgEntry {
        final File file; final String sha256; final PkgValidation validation;
        PkgEntry(File f,String h,PkgValidation v){file=f;sha256=h;validation=v;}
    }
}