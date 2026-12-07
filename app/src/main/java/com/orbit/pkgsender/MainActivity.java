package com.orbit.pkgsender;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import androidx.core.content.FileProvider;
import androidx.core.app.NotificationCompat;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import org.json.JSONObject;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.Editable;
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
import java.net.ServerSocket;
import java.net.Socket;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.Inet4Address;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.Enumeration;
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
    private LinearLayout dashboardPage, libraryPage, activityPage;
    private Button homeTabButton, libraryTabButton, activityTabButton;
    private EditText pkgSearchInput;
    private String pkgFilter="All", pkgSort="Name A–Z";
    private TextView status, queueStatus;
    private Button accessButton, scanButton, addQueueButton, testPs4Button, autoConnectButton, settingsButton;
    private boolean darkMode;
    private BroadcastReceiver updateReceiver;
    private long updateDownloadId=-1L;
    private File pendingUpdateApk;
    private boolean waitingForInstallPermission=false;
    private String latestUpdateUrl="";
    private String latestUpdateVersion="";
    private EditText ps4AddressInput;
    private TextView ps4ConnectionStatus;
    private LinearLayout historyList;
    private final ArrayList<String> transferHistory = new ArrayList<>();
    private final ArrayList<String> completedTransfers = new ArrayList<>();
    private LinearLayout completedHistoryList;
    private final Handler reconnectHandler = new Handler(Looper.getMainLooper());
    private final Handler taskProgressHandler = new Handler(Looper.getMainLooper());
    private int activeTaskId = -1;
    private String activeTaskHash = "";
    private String activeTaskPhoneIp = "";
    private String activeTaskTitle = "";
    private boolean progressPollRunning = false;
    private volatile boolean transferStartupInProgress = false;
    private boolean activeTaskPaused = false;
    private int progressRetryCount = 0;
    private Button pauseTransferButton, resumeTransferButton, cancelTransferButton;
    private long previousTransferred = -1L;
    private long previousProgressAt = 0L;
    private boolean reconnectSearchRunning = false;
    private boolean hasScannedLibrary = false;
    private TextView packageEmptyState;
    private final Runnable reconnectCheck = new Runnable() { @Override public void run() { if (!serverRunning && !reconnectSearchRunning && ps4ConnectionStatus != null && ps4ConnectionStatus.getText().toString().toLowerCase(Locale.ROOT).contains("not connected")) autoFindPs4(); reconnectHandler.postDelayed(this, 20000); } };
    private File downloadsDir;
    private Button startTransferButton, stopServerButton;
    private volatile ServerSocket pkgServer;
    private volatile File servingFile;
    private volatile boolean serverRunning = false;
    private static final int PKG_SERVER_PORT = 8787;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        darkMode = getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("dark_mode",false);
        downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        loadQueue();
        loadTransferHistory();
        loadCompletedTransfers();
        updateDownloadId=getSharedPreferences(PREFS,MODE_PRIVATE).getLong("update_download_id",-1L);
        String savedPendingUpdate=getSharedPreferences(PREFS,MODE_PRIVATE).getString("pending_update_apk","");
        if(!savedPendingUpdate.isEmpty()) pendingUpdateApk=new File(savedPendingUpdate);
        buildUi();
        registerUpdateReceiver();
        recoverUpdateDownload();
        refreshPermissionState();
        renderQueue();
        restoreActiveTransfer();
        autoFindPs4();
        reconnectHandler.postDelayed(reconnectCheck, 20000);
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(18), dp(16), dp(30));
        root.setBackgroundColor(themeColor(Color.rgb(244,247,252),Color.rgb(13,18,30)));
        scroll.addView(root);

        LinearLayout hero = card(root);
        hero.setPadding(dp(20),dp(18),dp(20),dp(20));
        hero.setBackground(rounded(themeColor(Color.rgb(20,45,115),Color.rgb(22,32,57)),dp(22),themeColor(Color.rgb(20,45,115),Color.rgb(22,32,57)),0));
        LinearLayout heroTop = new LinearLayout(this);
        heroTop.setOrientation(LinearLayout.HORIZONTAL);
        heroTop.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView eyebrow=text("PS4 HOME NETWORK TOOL");
        eyebrow.setTextColor(Color.rgb(190,211,255)); eyebrow.setTextSize(10); eyebrow.setTypeface(null,1);
        LinearLayout.LayoutParams eyebrowParams=new LinearLayout.LayoutParams(0,-2,1f);
        heroTop.addView(eyebrow,eyebrowParams);
        settingsButton=button("Settings");
        settingsButton.setTextSize(12);
        LinearLayout.LayoutParams settingsParams=new LinearLayout.LayoutParams(-2,dp(40));
        settingsParams.setMargins(dp(8),0,0,0);
        settingsButton.setLayoutParams(settingsParams);
        settingsButton.setOnClickListener(v->openSettings());
        heroTop.addView(settingsButton);
        hero.addView(heroTop);
        TextView title=text("ORBIT");
        title.setTextColor(Color.WHITE); title.setTextSize(30); title.setTypeface(null,1);
        hero.addView(title);
        TextView subtitle=text("PKG SENDER  •  Manage and transfer your package library");
        subtitle.setTextColor(Color.rgb(220,230,255)); subtitle.setTextSize(13);
        hero.addView(subtitle);

        LinearLayout navigation=new LinearLayout(this);
        navigation.setOrientation(LinearLayout.HORIZONTAL);
        navigation.setPadding(dp(4),dp(4),dp(4),dp(4));
        navigation.setBackground(rounded(themeColor(Color.rgb(229,235,246),Color.rgb(25,34,51)),dp(16),themeColor(Color.rgb(229,235,246),Color.rgb(25,34,51)),0));
        LinearLayout.LayoutParams navParams=new LinearLayout.LayoutParams(-1,-2);
        navParams.setMargins(0,dp(8),0,dp(8));
        root.addView(navigation,navParams);
        homeTabButton=navButton("Home");
        libraryTabButton=navButton("Library");
        activityTabButton=navButton("Activity");
        navigation.addView(homeTabButton,new LinearLayout.LayoutParams(0,dp(44),1f));
        navigation.addView(libraryTabButton,new LinearLayout.LayoutParams(0,dp(44),1f));
        navigation.addView(activityTabButton,new LinearLayout.LayoutParams(0,dp(44),1f));

        dashboardPage=new LinearLayout(this); dashboardPage.setOrientation(LinearLayout.VERTICAL); root.addView(dashboardPage);
        libraryPage=new LinearLayout(this); libraryPage.setOrientation(LinearLayout.VERTICAL); root.addView(libraryPage);
        activityPage=new LinearLayout(this); activityPage.setOrientation(LinearLayout.VERTICAL); root.addView(activityPage);

        homeTabButton.setOnClickListener(v->showMainPage(0));
        libraryTabButton.setOnClickListener(v->showMainPage(1));
        activityTabButton.setOnClickListener(v->showMainPage(2));
        showMainPage(0);

        LinearLayout connectionCard=card(dashboardPage);
        sectionTitle(connectionCard,"PS4 connection","Connect to your console on the same network.");
        ps4AddressInput = new EditText(this);
        ps4AddressInput.setSingleLine(true);
        ps4AddressInput.setTextSize(15);
        ps4AddressInput.setTextColor(themeColor(Color.rgb(24,36,62),Color.rgb(230,236,248)));
        ps4AddressInput.setHintTextColor(themeColor(Color.rgb(135,146,166),Color.rgb(145,157,179)));
        ps4AddressInput.setHint("PS4 IP address (example: 192.168.0.100)");
        ps4AddressInput.setKeyListener(DigitsKeyListener.getInstance("0123456789."));
        ps4AddressInput.setRawInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        ps4AddressInput.setText(getSharedPreferences(PREFS,MODE_PRIVATE).getString("ps4_ip",""));
        ps4AddressInput.setPadding(dp(14),dp(12),dp(14),dp(12));
        ps4AddressInput.setBackground(rounded(themeColor(Color.rgb(247,249,253),Color.rgb(25,34,51)),dp(13),themeColor(Color.rgb(220,226,237),Color.rgb(52,65,88)),dp(1)));
        LinearLayout.LayoutParams inputParams=new LinearLayout.LayoutParams(-1,-2);
        inputParams.setMargins(0,dp(8),0,dp(5)); connectionCard.addView(ps4AddressInput,inputParams);
        autoConnectButton=button("Find PS4 automatically");
        autoConnectButton.setOnClickListener(v->autoFindPs4()); connectionCard.addView(autoConnectButton);
        testPs4Button=button("Check PS4 services");
        testPs4Button.setOnClickListener(v->testPs4Receiver()); connectionCard.addView(testPs4Button);
        ps4ConnectionStatus=text("Not connected");
        infoStyle(ps4ConnectionStatus); connectionCard.addView(ps4ConnectionStatus);

        LinearLayout libraryCard=card(libraryPage);
        sectionTitle(libraryCard,"PKG library","Scan Downloads and its subfolders. Duplicate files are hidden.");
        accessButton=button("Grant access to Downloads");
        accessButton.setOnClickListener(v->requestStorageAccess()); libraryCard.addView(accessButton);
        TextView folder=text("SOURCE  •  "+downloadsDir.getAbsolutePath());
        folder.setTextSize(11); folder.setTextColor(themeColor(Color.rgb(125,137,158),Color.rgb(151,164,186))); libraryCard.addView(folder);
        scanButton=button("Scan Downloads");
        scanButton.setOnClickListener(v->scanDownloads()); libraryCard.addView(scanButton);
        pkgSearchInput=new EditText(this);
        pkgSearchInput.setSingleLine(true);
        pkgSearchInput.setTextSize(14);
        pkgSearchInput.setHint("Search packages…");
        pkgSearchInput.setPadding(dp(13),dp(10),dp(13),dp(10));
        pkgSearchInput.setBackground(rounded(themeColor(Color.rgb(247,249,253),Color.rgb(25,34,51)),dp(12),themeColor(Color.rgb(220,226,237),Color.rgb(52,65,88)),dp(1)));
        libraryCard.addView(pkgSearchInput);
        pkgSearchInput.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){applyPackageFilters();}
            public void afterTextChanged(Editable e){}
        });
        LinearLayout libraryTools=new LinearLayout(this);
        libraryTools.setOrientation(LinearLayout.HORIZONTAL);
        Button filterButton=button("Filter: All");
        Button sortButton=button("Sort: Name A–Z");
        filterButton.setOnClickListener(v->new AlertDialog.Builder(this,darkMode?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("Filter packages").setItems(new String[]{"All","Games / applications","Updates","DLC"},(d,w)->{pkgFilter=new String[]{"All","Games / applications","Updates","DLC"}[w];filterButton.setText("Filter: "+pkgFilter);applyPackageFilters();}).show());
        sortButton.setOnClickListener(v->new AlertDialog.Builder(this,darkMode?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("Sort packages").setItems(new String[]{"Name A–Z","Name Z–A","Size: largest first","Size: smallest first","Date: newest first","Date: oldest first"},(d,w)->{pkgSort=new String[]{"Name A–Z","Name Z–A","Size: largest first","Size: smallest first","Date: newest first","Date: oldest first"}[w];sortPackages();sortButton.setText("Sort: "+pkgSort);}).show());
        libraryTools.addView(filterButton,new LinearLayout.LayoutParams(0,-2,1f));
        libraryTools.addView(sortButton,new LinearLayout.LayoutParams(0,-2,1f));
        libraryCard.addView(libraryTools);
        status=text("Grant file access once, then scan Downloads.");
        infoStyle(status); libraryCard.addView(status);
        sectionTitle(libraryCard,"Discovered packages",null);
        Button refreshLibraryButton=button("Refresh library");
        refreshLibraryButton.setOnClickListener(v->scanDownloads()); libraryCard.addView(refreshLibraryButton);
        packageList=new LinearLayout(this); packageList.setOrientation(LinearLayout.VERTICAL);
        libraryCard.addView(packageList);
        packageEmptyState=text("No packages to show."); packageEmptyState.setVisibility(View.GONE); packageList.addView(packageEmptyState);
        addQueueButton=button("Add selected packages to queue");
        addQueueButton.setEnabled(false); addQueueButton.setOnClickListener(v->addSelectedToQueue());
        libraryCard.addView(addQueueButton);

        LinearLayout transferCard=card(dashboardPage);
        sectionTitle(transferCard,"Transfer","Send the first package in your fixed FIFO queue.");
        startTransferButton=button("Start transfer to PS4");
        startTransferButton.setEnabled(false); startTransferButton.setOnClickListener(v->startTransfer());
        transferCard.addView(startTransferButton);
        stopServerButton=button("Stop PKG file server");
        stopServerButton.setEnabled(false); stopServerButton.setOnClickListener(v->stopPkgServer());
        transferCard.addView(stopServerButton);
        pauseTransferButton=button("Pause PS4 download");
        pauseTransferButton.setEnabled(false);
        pauseTransferButton.setOnClickListener(v->controlActiveTask("pause"));
        transferCard.addView(pauseTransferButton);
        resumeTransferButton=button("Resume PS4 download");
        resumeTransferButton.setEnabled(false);
        resumeTransferButton.setOnClickListener(v->controlActiveTask("resume"));
        transferCard.addView(resumeTransferButton);
        cancelTransferButton=button("Stop and cancel active task");
        cancelTransferButton.setEnabled(false);
        cancelTransferButton.setOnClickListener(v->confirmCancelActiveTask());
        transferCard.addView(cancelTransferButton);

        LinearLayout queueCard=card(dashboardPage);
        sectionTitle(queueCard,"Transfer queue","Packages are processed in the order they were added.");
        queueStatus=text("0 packages queued"); infoStyle(queueStatus); queueCard.addView(queueStatus);
        Button clearQueueButton=button("Clear queue");
        clearQueueButton.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Clear the queue?").setMessage("All waiting packages will be removed. An active PS4 task is not cancelled by this action.").setNegativeButton("Cancel",null).setPositiveButton("Clear queue",(d,w)->{queue.clear();saveQueue();renderQueue();}).show());
        queueCard.addView(clearQueueButton);
        queueList=new LinearLayout(this); queueList.setOrientation(LinearLayout.VERTICAL);
        queueCard.addView(queueList);

        LinearLayout historyCard=card(activityPage);
        sectionTitle(historyCard,"Recent activity","Latest 50 transfer events.");
        historyList=new LinearLayout(this); historyList.setOrientation(LinearLayout.VERTICAL);
        historyCard.addView(historyList);
        Button clearHistoryButton=button("Clear activity history");
        clearHistoryButton.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Clear activity history?").setMessage("This removes the saved recent activity list from this phone.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{transferHistory.clear();getSharedPreferences(PREFS,MODE_PRIVATE).edit().remove("transfer_history").apply();renderTransferHistory();}).show());
        historyCard.addView(clearHistoryButton);
        renderTransferHistory();

        LinearLayout completedCard=card(activityPage);
        sectionTitle(completedCard,"Completed downloads","Packages whose PS4 BGFT download reached completion. This does not confirm installation.");
        completedHistoryList=new LinearLayout(this); completedHistoryList.setOrientation(LinearLayout.VERTICAL);
        completedCard.addView(completedHistoryList);
        Button clearCompletedButton=button("Clear completed downloads");
        clearCompletedButton.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Clear completed downloads?").setMessage("This only clears ORBIT history. It does not remove anything from your PS4.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{completedTransfers.clear();getSharedPreferences(PREFS,MODE_PRIVATE).edit().remove("completed_transfers").apply();renderCompletedTransfers();}).show());
        completedCard.addView(clearCompletedButton);
        renderCompletedTransfers();

        TextView note=text("RPI sends packages to PS4 BGFT. The foreground transfer service keeps the phone file server available while the PS4 downloads.");
        note.setTextSize(11); note.setTextColor(themeColor(Color.rgb(120,132,151),Color.rgb(151,164,186)));
        note.setPadding(dp(5),dp(8),dp(5),dp(4)); dashboardPage.addView(note);
        setContentView(scroll);
    }

    private Button navButton(String label) {
        Button b=new Button(this);
        b.setText(label); b.setAllCaps(false); b.setTextSize(13); b.setTypeface(null,1);
        b.setMinHeight(dp(44)); b.setPadding(dp(4),0,dp(4),0);
        b.setBackground(rounded(Color.TRANSPARENT,dp(12),Color.TRANSPARENT,0));
        return b;
    }

    private void showMainPage(int page) {
        if(dashboardPage==null || libraryPage==null || activityPage==null)return;
        dashboardPage.setVisibility(page==0?View.VISIBLE:View.GONE);
        libraryPage.setVisibility(page==1?View.VISIBLE:View.GONE);
        activityPage.setVisibility(page==2?View.VISIBLE:View.GONE);
        Button[] tabs={homeTabButton,libraryTabButton,activityTabButton};
        for(int i=0;i<tabs.length;i++) {
            boolean selected=i==page;
            tabs[i].setTextColor(selected?Color.WHITE:themeColor(Color.rgb(72,86,111),Color.rgb(177,190,211)));
            tabs[i].setBackground(rounded(selected?Color.rgb(36,82,190):Color.TRANSPARENT,dp(12),selected?Color.rgb(36,82,190):Color.TRANSPARENT,0));
        }
    }

    private int themeColor(int lightColor,int darkColor) { return darkMode ? darkColor : lightColor; }

    private void openSettings() {
        String[] items={"Themes","App updates"};
        new AlertDialog.Builder(this,darkMode?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("Settings")
            .setItems(items,(dialog,which)->{ if(which==0) openThemeSettings(); else openUpdateSettings(); })
            .setNegativeButton("Close",null).show();
    }

    private void openThemeSettings() {
        String[] modes={"Light mode","Dark mode"};
        new AlertDialog.Builder(this,darkMode?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("Themes")
            .setSingleChoiceItems(modes,darkMode?1:0,(dialog,which)->{
                boolean selectedDark=which==1;
                if(selectedDark!=darkMode) {
                    getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("dark_mode",selectedDark).apply();
                    dialog.dismiss(); recreate();
                }
            }).setNegativeButton("Close",null).show();
    }

    private String installedVersionName() {
        try {
            PackageInfo info=getPackageManager().getPackageInfo(getPackageName(),0);
            return info.versionName==null?"Unknown":info.versionName;
        } catch(Exception e) { return "Unknown"; }
    }

    private void openUpdateSettings() {
        TextView info=text("Installed version: "+installedVersionName()+"\nChecking release status…");
        info.setPadding(dp(8),dp(8),dp(8),dp(8));
        AlertDialog dialog=new AlertDialog.Builder(this,darkMode?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("App updates").setView(info)
            .setPositiveButton("Check for updates",null)
            .setNegativeButton("Close",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->checkForUpdates(info,dialog)));
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->checkForUpdates(info,dialog));
        checkForUpdates(info,dialog);
    }

    private void checkForUpdates(TextView info,AlertDialog dialog) {
        info.setText("Installed version: "+installedVersionName()+"\nChecking GitHub Releases…");
        worker.execute(()->{
            HttpURLConnection connection=null;
            try {
                connection=(HttpURLConnection)new URL("https://api.github.com/repos/bubbleyt702/ORBIT-PKG-SENDER/releases/latest").openConnection();
                connection.setConnectTimeout(12000); connection.setReadTimeout(12000);
                connection.setRequestProperty("Accept","application/vnd.github+json");
                connection.setRequestProperty("User-Agent","ORBIT-PKG-SENDER");
                if(connection.getResponseCode()!=200) throw new Exception("GitHub returned HTTP "+connection.getResponseCode());
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                try(InputStream in=connection.getInputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)bytes.write(buf,0,n);}
                JSONObject release=new JSONObject(bytes.toString("UTF-8"));
                String tag=release.optString("tag_name","");
                String url="";
                org.json.JSONArray assets=release.optJSONArray("assets");
                if(assets!=null) for(int i=0;i<assets.length();i++) {
                    JSONObject asset=assets.optJSONObject(i);
                    if(asset!=null && "app-release.apk".equals(asset.optString("name",""))) {url=asset.optString("browser_download_url","");break;}
                }
                if(tag.isEmpty()||url.isEmpty()) throw new Exception("Latest release does not contain app-release.apk.");
                String latest=tag.startsWith("v")?tag.substring(1):tag;
                String installed=installedVersionName();
                boolean newer=compareVersions(latest,installed)>0;
                String resultVersion=latest; String resultUrl=url;
                runOnUiThread(()->{
                    if(isFinishing()||!dialog.isShowing())return;
                    latestUpdateVersion=resultVersion; latestUpdateUrl=resultUrl;
                    if(newer) {
                        info.setText("Installed version: "+installed+"\nNew version available: "+resultVersion);
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Download update");
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->downloadLatestUpdate());
                    } else {
                        info.setText("Installed version: "+installed+"\nUp to date");
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Check again");
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->checkForUpdates(info,dialog));
                    }
                });
            } catch(Exception e) {
                String message="Installed version: "+installedVersionName()+"\nUpdate check failed: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());
                runOnUiThread(()->{if(!isFinishing()&&dialog.isShowing())info.setText(message);});
            } finally {if(connection!=null)connection.disconnect();}
        });
    }

    private int compareVersions(String a,String b) {
        try {
            String[] x=a.split("[.-]"), y=b.split("[.-]");
            for(int i=0;i<Math.max(x.length,y.length);i++) {
                int left=i<x.length?Integer.parseInt(x[i].replaceAll("[^0-9].*$","")):0;
                int right=i<y.length?Integer.parseInt(y[i].replaceAll("[^0-9].*$","")):0;
                if(left!=right)return Integer.compare(left,right);
            }
        } catch(Exception ignored) { return a.compareToIgnoreCase(b); }
        return 0;
    }

    private void registerUpdateReceiver() {
        if(updateReceiver!=null)return;
        updateReceiver=new BroadcastReceiver(){
            @Override public void onReceive(Context context,Intent intent) {
                if(!DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction()))return;
                long id=intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID,-1L);
                if(id!=updateDownloadId)return;
                recoverUpdateDownload();
            }
        };
        IntentFilter filter=new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(updateReceiver,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(updateReceiver,filter);
    }

    private void recoverUpdateDownload() {
        long savedId=updateDownloadId;
        if(savedId<0)return;
        DownloadManager manager=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
        if(manager==null)return;
        try(Cursor cursor=manager.query(new DownloadManager.Query().setFilterById(savedId))) {
            if(cursor==null||!cursor.moveToFirst())return;
            int downloadStatus=cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            if(downloadStatus==DownloadManager.STATUS_SUCCESSFUL) {
                File apk=new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),"ORBIT-update.apk");
                if(apk.isFile()&&apk.length()>0) {
                    pendingUpdateApk=apk;
                    getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString("pending_update_apk",apk.getAbsolutePath()).apply();
                    launchDownloadedUpdate();
                }
            } else if(downloadStatus==DownloadManager.STATUS_FAILED) {
                int reason=cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON));
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().remove("update_download_id").apply();
                updateDownloadId=-1L;
                android.widget.Toast.makeText(this,"Update download failed (code "+reason+"). Try again.",android.widget.Toast.LENGTH_LONG).show();
            }
        } catch(Exception e) {
            android.widget.Toast.makeText(this,"Could not check update download: "+e.getMessage(),android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private void downloadLatestUpdate() {
        if(latestUpdateUrl.isEmpty())return;
        try {
            registerUpdateReceiver();
            DownloadManager manager=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
            DownloadManager.Request request=new DownloadManager.Request(Uri.parse(latestUpdateUrl));
            request.setTitle("ORBIT PKG SENDER update");
            request.setDescription("Downloading version "+latestUpdateVersion);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalFilesDir(this,Environment.DIRECTORY_DOWNLOADS,"ORBIT-update.apk");
            long newId=manager.enqueue(request);
            updateDownloadId=newId;
            getSharedPreferences(PREFS,MODE_PRIVATE).edit()
                .putLong("update_download_id",newId)
                .remove("pending_update_apk")
                .apply();
            pendingUpdateApk=null;
            android.widget.Toast.makeText(this,"Downloading ORBIT update… The installer will open when it finishes.",android.widget.Toast.LENGTH_LONG).show();
        } catch(Exception e) {
            android.widget.Toast.makeText(this,"Could not start update download: "+e.getMessage(),android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private void launchDownloadedUpdate() {
        if(pendingUpdateApk==null||!pendingUpdateApk.isFile()||pendingUpdateApk.length()==0)return;
        if(Build.VERSION.SDK_INT>=26&&!getPackageManager().canRequestPackageInstalls()) {
            waitingForInstallPermission=true;
            Intent settingsIntent=new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName()));
            startActivityForResult(settingsIntent,REQUEST_INSTALL_PERMISSION);
            android.widget.Toast.makeText(this,"Allow ORBIT to install updates. The installer will open when you return.",android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        waitingForInstallPermission=false;
        try {
            Uri apkUri=FileProvider.getUriForFile(this,getPackageName()+".fileprovider",pendingUpdateApk);
            Intent install=new Intent(Intent.ACTION_INSTALL_PACKAGE);
            install.setDataAndType(apkUri,"application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            install.putExtra(Intent.EXTRA_RETURN_RESULT,true);
            startActivityForResult(install,REQUEST_INSTALL_RESULT);
        } catch(Exception e) {
            android.widget.Toast.makeText(this,"Could not open Android installer: "+e.getMessage(),android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private static final int REQUEST_INSTALL_PERMISSION=53;
    private static final int REQUEST_INSTALL_RESULT=54;

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==REQUEST_INSTALL_PERMISSION) {
            if(Build.VERSION.SDK_INT<26||getPackageManager().canRequestPackageInstalls()) {
                waitingForInstallPermission=false;
                launchDownloadedUpdate();
            } else {
                android.widget.Toast.makeText(this,"Install permission was not granted. You can retry from App updates.",android.widget.Toast.LENGTH_LONG).show();
            }
        } else if(requestCode==REQUEST_INSTALL_RESULT) {
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().remove("pending_update_apk").remove("update_download_id").apply();
            pendingUpdateApk=null;
            updateDownloadId=-1L;
            if(resultCode==RESULT_OK) android.widget.Toast.makeText(this,"ORBIT update installed.",android.widget.Toast.LENGTH_LONG).show();
            else android.widget.Toast.makeText(this,"Installation was cancelled or did not complete. Check the Android installer message.",android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private void sectionTitle(LinearLayout parent,String title,String subtitle) {
        TextView heading=text(title);
        heading.setTextSize(17); heading.setTextColor(themeColor(Color.rgb(24,39,73),Color.rgb(232,238,250))); heading.setTypeface(null,1);
        heading.setPadding(0,dp(2),0,0); parent.addView(heading);
        if(subtitle!=null) {
            TextView sub=text(subtitle); sub.setTextSize(12); sub.setTextColor(themeColor(Color.rgb(125,137,158),Color.rgb(151,164,186)));
            parent.addView(sub);
        }
    }

    private void infoStyle(TextView view) {
        view.setTextSize(12); view.setTextColor(themeColor(Color.rgb(55,75,116),Color.rgb(194,205,224)));
        view.setPadding(dp(12),dp(10),dp(12),dp(10));
        view.setBackground(rounded(themeColor(Color.rgb(241,245,252),Color.rgb(27,37,56)),dp(12),themeColor(Color.rgb(230,236,247),Color.rgb(49,62,84)),dp(1)));
    }

    private android.graphics.drawable.GradientDrawable rounded(int color,int radius,int strokeColor,int strokeWidth) {
        android.graphics.drawable.GradientDrawable drawable=new android.graphics.drawable.GradientDrawable();
        drawable.setColor(color); drawable.setCornerRadius(dp(radius));
        if(strokeWidth>0) drawable.setStroke(dp(strokeWidth),strokeColor);
        return drawable;
    }

    private void refreshPermissionState() {
        boolean granted = hasStorageAccess();
        accessButton.setVisibility(granted ? View.GONE : View.VISIBLE);
        scanButton.setEnabled(granted);
        status.setVisibility(granted ? View.GONE : View.VISIBLE);
        if (!granted) status.setText("Android requires All files access to scan the complete Downloads folder.");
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
    @Override protected void onResume() { super.onResume(); if (accessButton != null) refreshPermissionState(); if(hasScannedLibrary && hasStorageAccess() && scanButton!=null && scanButton.isEnabled()) scanDownloads(); if(pendingUpdateApk!=null && pendingUpdateApk.isFile() && !waitingForInstallPermission && (Build.VERSION.SDK_INT<26 || getPackageManager().canRequestPackageInstalls())) launchDownloadedUpdate(); else recoverUpdateDownload(); }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g) {
        super.onRequestPermissionsResult(r,p,g); if (r == REQUEST_STORAGE) refreshPermissionState();
    }


    private void startTransfer() {
        if(activeTaskId>=0) { status.setText("An existing BGFT task is active. Resume, pause, or cancel it before starting another package."); return; }
        if (queue.isEmpty()) { status.setText("Queue is empty."); return; }
        String ps4 = ps4AddressInput.getText().toString().trim();
        if (!isValidIpv4(ps4)) { ps4ConnectionStatus.setText("Not connected"); return; }
        PkgEntry entry = queue.get(0);
        if (!entry.file.isFile()) { status.setText("The queued PKG file no longer exists."); return; }
        startTransferButton.setEnabled(false);
        transferStartupInProgress=true;
        requestNotificationPermissionIfNeeded();
        try { TransferKeepAliveService.start(this,entry.file.getName()); }
        catch(Exception serviceError) { startTransferButton.setEnabled(!queue.isEmpty()); status.setText("Could not start background transfer service: "+serviceError.getMessage()); return; }
        status.setText("Verifying package and starting the phone file server…");
        worker.execute(() -> {
            try {
                PkgValidation current = validatePkg(entry.file);
                String hash = sha256(entry.file);
                if (!current.valid || !hash.equals(entry.sha256)) throw new Exception("PKG changed after it was queued. Scan and queue it again.");
                String phoneIp = getLocalIpv4();
                if (phoneIp == null) throw new Exception("Could not find your phone's Wi-Fi IPv4 address. Connect to the same Wi-Fi as the PS4.");
                servingFile = entry.file;
                startPkgServer();
                String packageUrl = "http://" + phoneIp + ":" + PKG_SERVER_PORT + "/" +
                        URLEncoder.encode(entry.file.getName(), "UTF-8").replace("+", "%20");
                String installBody = "{\"type\":\"direct\",\"packages\":[\"" + packageUrl + "\"]}";
                String installResponse = postJson(ps4, "/api/install", installBody);
                if (installResponse == null) throw new Exception("RPI did not respond on port 12800. Confirm RPI is running on the PS4.");
                Matcher taskMatcher = Pattern.compile("\"task_id\"\\s*:\\s*(-?\\d+)").matcher(installResponse);
                if (!Pattern.compile("\\\"status\\\"\\s*:\\s*\\\"success\\\"", Pattern.CASE_INSENSITIVE).matcher(installResponse).find())
                    throw new Exception("RPI rejected the package: " + installResponse);
                if (!taskMatcher.find()) throw new Exception("RPI response did not include a task ID: " + installResponse);
                int taskId = Integer.parseInt(taskMatcher.group(1));
                if (taskId < 0) throw new Exception("PS4 reported that this package is already installed or has no new BGFT task.");
                activeTaskId=taskId; activeTaskHash=entry.sha256; activeTaskPhoneIp=phoneIp;
                try { activeTaskTitle=new JSONObject(installResponse).optString("title",""); } catch(Exception ignored) { activeTaskTitle=""; }
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().putInt("active_task_id",taskId).putString("active_task_path",entry.file.getAbsolutePath()).putString("active_task_hash",entry.sha256).putString("active_task_phone_ip",phoneIp).putString("active_task_title",activeTaskTitle).putString("active_task_ps4_ip",ps4).putBoolean("active_task_paused",false).apply();
                String startResponse = startBgftTaskWithRetry(ps4,taskId);
                if (!rpiActionSucceeded(startResponse)) throw new Exception("RPI registered task " + taskId + " but could not confirm start after safe retries. The existing task was saved for recovery; ORBIT will not register a duplicate. Last response: " + startResponse);
                activeTaskId = taskId;
                transferStartupInProgress=false;
                activeTaskPaused = false;
                progressRetryCount = 0;
                activeTaskHash = entry.sha256;
                activeTaskPhoneIp = phoneIp;
                try { activeTaskTitle = new JSONObject(installResponse).optString("title", ""); } catch(Exception ignored) { activeTaskTitle = ""; }
                getSharedPreferences(PREFS,MODE_PRIVATE).edit()
                    .putInt("active_task_id",taskId)
                    .putString("active_task_path",entry.file.getAbsolutePath())
                    .putString("active_task_hash",entry.sha256)
                    .putString("active_task_phone_ip",phoneIp)
                    .putString("active_task_title",activeTaskTitle)
                    .putString("active_task_ps4_ip",ps4)
                    .putBoolean("active_task_paused",false)
                    .apply();
                addTransferHistory(entry.file.getName(), "Started • BGFT task " + taskId);
                runOnUiThread(() -> {
                    startTransferButton.setEnabled(false);
                    stopServerButton.setEnabled(true);
                    ps4ConnectionStatus.setText("Connected");
                    status.setText("Transfer started: " + (activeTaskTitle.isEmpty()?entry.file.getName():activeTaskTitle+" • "+entry.file.getName()) + "\nPhone file server: http://" + phoneIp + ":" + PKG_SERVER_PORT + "\nYou can leave ORBIT in the background. Keep Wi-Fi connected.");
                    queueStatus.setText("BGFT task " + taskId + " started • monitoring PS4 download progress");
                    updateTaskControlButtons();
                    taskProgressHandler.removeCallbacks(progressPoll);
                    taskProgressHandler.post(progressPoll);
                });
            } catch (Exception e) {
                transferStartupInProgress=false;
                String detail = e.getClass().getSimpleName() + ": " + (e.getMessage() == null ? "No additional error details" : e.getMessage());
                addTransferHistory(entry.file.getName(), "Failed • " + detail);
                runOnUiThread(() -> {
                    startTransferButton.setEnabled(!queue.isEmpty() && activeTaskId<0);
                    if(activeTaskId>=0) { updateTaskControlButtons(); taskProgressHandler.removeCallbacks(progressPoll); taskProgressHandler.postDelayed(progressPoll,5000); }
                    else TransferKeepAliveService.stop(this);
                    notifyTransferResult("Transfer failed",entry.file.getName()+" • "+detail,false);
                    status.setText("Transfer failed\nTechnical detail: " + detail);
                });
            }
        });
    }

    private final Runnable progressPoll = new Runnable() {
        @Override public void run() { pollActiveTask(); }
    };

    private void restoreActiveTransfer() {
        SharedPreferences prefs=getSharedPreferences(PREFS,MODE_PRIVATE);
        int taskId=prefs.getInt("active_task_id",-1);
        String path=prefs.getString("active_task_path","");
        String hash=prefs.getString("active_task_hash","");
        String phoneIp=prefs.getString("active_task_phone_ip","");
        String taskTitle=prefs.getString("active_task_title","");
        activeTaskPaused=prefs.getBoolean("active_task_paused",false);
        if(taskId<0 || path.isEmpty() || hash.isEmpty()) return;
        activeTaskId=taskId;
        activeTaskHash=hash;
        activeTaskPhoneIp=phoneIp;
        activeTaskTitle=taskTitle;
        startTransferButton.setEnabled(false);
        queueStatus.setText("Existing BGFT task " + taskId + " must be reconciled before another package can be submitted.");
        File file=new File(path);
        worker.execute(() -> {
            try {
                if(!file.isFile() || !sha256(file).equals(hash)) throw new Exception("The active PKG is missing or has changed. ORBIT will not submit a duplicate task.");
                String currentIp=getLocalIpv4();
                if(currentIp==null || !currentIp.equals(phoneIp)) throw new Exception("Phone IP changed since this BGFT task was created. The existing task is preserved; ORBIT will not register it again because that could create a duplicate.");
                servingFile=file;
                startPkgServer();
                activeTaskId=taskId; activeTaskHash=hash; activeTaskPhoneIp=phoneIp; activeTaskTitle=taskTitle;
                runOnUiThread(() -> {
                    stopServerButton.setEnabled(true);
                    status.setText("Recovered existing BGFT task " + taskId + ". Reconnecting to its progress; no new task will be submitted.");
                    queueStatus.setText(activeTaskPaused ? "BGFT task " + taskId + " is paused." : "Recovering existing BGFT task " + taskId + "…");
                    updateTaskControlButtons();
                    taskProgressHandler.removeCallbacks(progressPoll);
                    if(!activeTaskPaused) taskProgressHandler.post(progressPoll);
                });
            } catch(Exception e) {
                runOnUiThread(() -> status.setText("Recovery needs attention: " + e.getMessage()));
            }
        });
    }

    private void pollActiveTask() {
        if(activeTaskId<0 || progressPollRunning || activeTaskPaused) return;
        progressPollRunning=true;
        final int taskId=activeTaskId;
        final String ps4=ps4AddressInput.getText().toString().trim();
        worker.execute(() -> {
            String response=postJson(ps4,"/api/get_task_progress","{\"task_id\":"+taskId+"}");
            runOnUiThread(() -> {
                progressPollRunning=false;
                if(activeTaskId!=taskId) return;
                if(response==null) {
                    status.setText("BGFT task " + taskId + " is still saved. PS4/RPI is temporarily unreachable; ORBIT will retry checking the SAME task. It will not submit another package.");
                    taskProgressHandler.postDelayed(progressPoll,nextProgressRetryDelay());
                    return;
                }
                try {
                    JSONObject data=new JSONObject(response);
                    if(!"success".equalsIgnoreCase(data.optString("status"))) throw new Exception("RPI progress response: " + response);
                    progressRetryCount=0;
                    int error=data.optInt("error",0);
                    if(error!=0) {
                        status.setText("BGFT task " + taskId + " reported error 0x" + Integer.toHexString(error).toUpperCase(Locale.ROOT) + ". Task is preserved for inspection; no duplicate retry was submitted.");
                        addTransferHistory(activeTaskFileName(),"Needs attention • BGFT error 0x"+Integer.toHexString(error).toUpperCase(Locale.ROOT));
                        notifyTransferResult("PS4 transfer failed",activeTaskFileName()+" • BGFT error 0x"+Integer.toHexString(error).toUpperCase(Locale.ROOT),false);
                        TransferKeepAliveService.stop(this);
                        return;
                    }
                    long total=parseProgressNumber(data.opt("length_total"));
                    long transferred=parseProgressNumber(data.opt("transferred_total"));
                    int remaining=data.optInt("rest_sec_total",-1);
                    long now=System.currentTimeMillis();
                    String speedText="Speed calculating…";
                    if(previousTransferred>=0 && previousProgressAt>0 && now>previousProgressAt) {
                        double bytesPerSecond=(transferred-previousTransferred)/((now-previousProgressAt)/1000.0);
                        if(bytesPerSecond>=0) speedText=formatRate(bytesPerSecond);
                    }
                    previousTransferred=transferred; previousProgressAt=now;
                    if(total>0) {
                        int percent=(int)Math.max(0,Math.min(100,(transferred*100.0)/total));
                        String eta=remaining>=0?formatDuration(remaining):"Calculating…";
                        status.setText("BGFT task " + taskId + " • " + percent + "% downloaded\n" + formatSize(transferred) + " / " + formatSize(total) + "\n" + speedText + " • ETA " + eta);
                        queueStatus.setText("PS4 download in progress • task " + taskId);
                        if(transferred>=total) {
                            completeActiveDownload(taskId);
                            return;
                        }
                    } else {
                        status.setText("BGFT task " + taskId + " is active. RPI has not reported a valid total size yet; progress is not estimated.");
                    }
                    taskProgressHandler.postDelayed(progressPoll,3000);
                } catch(Exception e) {
                    status.setText("Could not interpret BGFT progress. Existing task " + taskId + " is preserved. Detail: " + e.getMessage());
                    taskProgressHandler.postDelayed(progressPoll,nextProgressRetryDelay());
                }
            });
        });
    }

    private long nextProgressRetryDelay() {
        progressRetryCount=Math.min(progressRetryCount+1,4);
        return Math.min(30000L,5000L << (progressRetryCount-1));
    }

    private long parseProgressNumber(Object value) {
        if(value==null || value==JSONObject.NULL) return -1L;
        String raw=String.valueOf(value).trim();
        try { if(raw.startsWith("0x") || raw.startsWith("0X")) return Long.parseUnsignedLong(raw.substring(2),16); return Long.parseLong(raw); }
        catch(Exception e) { return -1L; }
    }

    private String formatRate(double bytesPerSecond) {
        if(bytesPerSecond<1024) return String.format(Locale.ROOT,"%.0f B/s",bytesPerSecond);
        if(bytesPerSecond<1048576) return String.format(Locale.ROOT,"%.1f KB/s",bytesPerSecond/1024.0);
        return String.format(Locale.ROOT,"%.2f MB/s",bytesPerSecond/1048576.0);
    }

    private String formatDuration(long seconds) {
        if(seconds<0) return "Unknown";
        long h=seconds/3600, m=(seconds%3600)/60, sec=seconds%60;
        return h>0?h+"h "+m+"m":(m>0?m+"m "+sec+"s":sec+"s");
    }

    private String activeTaskFileName() {
        String path=getSharedPreferences(PREFS,MODE_PRIVATE).getString("active_task_path","");
        return path.isEmpty()?"Active PKG":new File(path).getName();
    }

    private void completeActiveDownload(int taskId) {
        String fileName=activeTaskFileName();
        for(int i=0;i<queue.size();i++) if(queue.get(i).sha256.equals(activeTaskHash)) { queue.remove(i); break; }
        saveQueue();
        addTransferHistory(fileName,"Download completed • BGFT task "+taskId);
        addCompletedTransfer(fileName,"BGFT task "+taskId);
        notifyTransferResult("PS4 download completed",fileName+" has finished downloading to the PS4.",true);
        activeTaskId=-1; activeTaskHash=""; activeTaskPhoneIp=""; previousTransferred=-1L; previousProgressAt=0L;
        getSharedPreferences(PREFS,MODE_PRIVATE).edit()
            .remove("active_task_id").remove("active_task_path").remove("active_task_hash")
            .remove("active_task_phone_ip").remove("active_task_title").remove("active_task_ps4_ip").remove("active_task_paused").apply();
        taskProgressHandler.removeCallbacks(progressPoll);
        stopPkgServer();
        TransferKeepAliveService.stop(this);
        activeTaskPaused=false;
        progressRetryCount=0;
        updateTaskControlButtons();
        renderQueue();
        status.setText("PS4 BGFT download completed for " + fileName + ".");
        queueStatus.setText(queue.size()+" package(s) waiting in FIFO order.");
        if(!queue.isEmpty()) {
            status.setText(status.getText()+" Starting the next package in FIFO order…");
            taskProgressHandler.postDelayed(() -> { if(activeTaskId<0 && !queue.isEmpty()) startTransfer(); },1500);
        }
        if(isDestroyed()) worker.shutdown();
    }

    private void updateTaskControlButtons() {
        boolean active=activeTaskId>=0;
        if(pauseTransferButton!=null) pauseTransferButton.setEnabled(active && !activeTaskPaused);
        if(resumeTransferButton!=null) resumeTransferButton.setEnabled(active && activeTaskPaused);
        if(cancelTransferButton!=null) cancelTransferButton.setEnabled(active);
    }

    private boolean rpiActionSucceeded(String response) {
        if(response==null) return false;
        try { return "success".equalsIgnoreCase(new JSONObject(response).optString("status","")); }
        catch(Exception e) { return false; }
    }

    private void controlActiveTask(String action) {
        if(activeTaskId<0) return;
        final int taskId=activeTaskId;
        final String ps4=getSharedPreferences(PREFS,MODE_PRIVATE).getString("active_task_ps4_ip",ps4AddressInput.getText().toString().trim());
        final boolean pause=action.equals("pause");
        Button selected=pause?pauseTransferButton:resumeTransferButton;
        if(selected!=null) selected.setEnabled(false);
        status.setText(pause?"Pausing PS4 download…":"Resuming PS4 download…");
        worker.execute(() -> {
            String response=postJson(ps4,pause?"/api/pause_task":"/api/resume_task","{\"task_id\":"+taskId+"}");
            runOnUiThread(() -> {
                if(activeTaskId!=taskId) return;
                if(!rpiActionSucceeded(response)) {
                    status.setText((pause?"Pause":"Resume")+" failed. BGFT response: "+(response==null?"No response":response));
                    updateTaskControlButtons();
                    return;
                }
                activeTaskPaused=pause;
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("active_task_paused",pause).apply();
                if(pause) taskProgressHandler.removeCallbacks(progressPoll);
                else { progressRetryCount=0; taskProgressHandler.removeCallbacks(progressPoll); taskProgressHandler.post(progressPoll); }
                status.setText(pause?"PS4 download paused.":"PS4 download resumed.");
                queueStatus.setText("BGFT task "+taskId+(pause?" • Paused":" • Running"));
                updateTaskControlButtons();
            });
        });
    }

    private void confirmCancelActiveTask() {
        if(activeTaskId<0) return;
        new AlertDialog.Builder(this,darkMode?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("Stop the active PS4 task?")
            .setMessage("This asks RPI to stop and unregister the current BGFT download. The package stays in your queue so you can send it again.")
            .setNegativeButton("Keep downloading",null)
            .setPositiveButton("Stop and cancel",(dialog,which)->cancelActiveTask()).show();
    }

    private void cancelActiveTask() {
        final int taskId=activeTaskId;
        if(taskId<0) return;
        final String ps4=getSharedPreferences(PREFS,MODE_PRIVATE).getString("active_task_ps4_ip",ps4AddressInput.getText().toString().trim());
        if(cancelTransferButton!=null) cancelTransferButton.setEnabled(false);
        status.setText("Stopping BGFT task "+taskId+"…");
        worker.execute(() -> {
            String body="{\"task_id\":"+taskId+"}";
            String stopped=postJson(ps4,"/api/stop_task",body);
            String unregistered=rpiActionSucceeded(stopped)?postJson(ps4,"/api/unregister_task",body):null;
            runOnUiThread(() -> {
                if(activeTaskId!=taskId) return;
                if(!rpiActionSucceeded(stopped) || !rpiActionSucceeded(unregistered)) {
                    status.setText("Could not fully stop and unregister BGFT task "+taskId+". ORBIT preserved its task record to prevent duplicate submission. Stop: "+(stopped==null?"No response":stopped)+" • Unregister: "+(unregistered==null?"Not completed":unregistered));
                    updateTaskControlButtons();
                    return;
                }
                taskProgressHandler.removeCallbacks(progressPoll);
                activeTaskId=-1; activeTaskHash=""; activeTaskPhoneIp=""; activeTaskTitle=""; activeTaskPaused=false; progressRetryCount=0;
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().remove("active_task_id").remove("active_task_path").remove("active_task_hash").remove("active_task_phone_ip").remove("active_task_title").remove("active_task_ps4_ip").remove("active_task_paused").apply();
                stopPkgServer();
                TransferKeepAliveService.stop(this);
                updateTaskControlButtons();
                renderQueue();
                status.setText("BGFT task stopped and unregistered. The package remains at the front of the FIFO queue.");
            });
        });
    }

    private String postJson(String address, String path, String body) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL("http://" + address + ":12800" + path).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(15000);
            connection.setDoOutput(true);
            connection.setUseCaches(false);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] data = body.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(data.length);
            try (OutputStream out = connection.getOutputStream()) { out.write(data); }
            int code = connection.getResponseCode();
            InputStream in = code >= 200 && code < 400 ? connection.getInputStream() : connection.getErrorStream();
            if (in == null) return "HTTP " + code;
            try (InputStream stream = in; ByteArrayOutputStream result = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096]; int n;
                while ((n = stream.read(buffer)) != -1) result.write(buffer, 0, n);
                return new String(result.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (Exception e) { return null; }
        finally { if (connection != null) connection.disconnect(); }
    }

    private String getLocalIpv4() throws Exception {
        Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
        String fallback = null;
        while (interfaces.hasMoreElements()) {
            NetworkInterface ni = interfaces.nextElement();
            if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
            Enumeration<InetAddress> addresses = ni.getInetAddresses();
            while (addresses.hasMoreElements()) {
                InetAddress address = addresses.nextElement();
                if (!(address instanceof Inet4Address) || address.isLoopbackAddress() || !address.isSiteLocalAddress()) continue;
                String ip = address.getHostAddress();
                if (ni.getName().toLowerCase(Locale.ROOT).contains("wlan") || ni.getName().toLowerCase(Locale.ROOT).contains("wifi")) return ip;
                if (fallback == null) fallback = ip;
            }
        }
        return fallback;
    }

    private synchronized void startPkgServer() throws Exception {
        if (serverRunning && pkgServer != null && !pkgServer.isClosed()) return;
        ServerSocket server = new ServerSocket(PKG_SERVER_PORT, 8, InetAddress.getByName("0.0.0.0"));
        pkgServer = server;
        serverRunning = true;
        Thread thread = new Thread(() -> {
            while (serverRunning && !server.isClosed()) {
                try {
                    Socket client = server.accept();
                    Thread handler = new Thread(() -> servePkgRequest(client), "ORBIT-PKG-HTTP");
                    handler.start();
                } catch (Exception e) { if (serverRunning) e.printStackTrace(); }
            }
        }, "ORBIT-PKG-Server");
        thread.setDaemon(true);
        thread.start();
    }

    private void servePkgRequest(Socket client) {
        try (Socket socket = client;
             BufferedInputStream in = new BufferedInputStream(socket.getInputStream());
             BufferedOutputStream out = new BufferedOutputStream(socket.getOutputStream())) {
            socket.setSoTimeout(15000);
            ByteArrayOutputStream headerBytes = new ByteArrayOutputStream();
            int state = 0, value;
            while ((value = in.read()) != -1 && headerBytes.size() < 16384) {
                headerBytes.write(value);
                if ((state == 0 && value == 13) || (state == 2 && value == 13)) state++;
                else if ((state == 1 && value == 10) || (state == 3 && value == 10)) state++;
                else state = value == 13 ? 1 : 0;
                if (state == 4) break;
            }
            String headers = new String(headerBytes.toByteArray(), StandardCharsets.ISO_8859_1);
            String[] lines = headers.split("\\r\\n");
            if (lines.length == 0) return;
            String[] request = lines[0].split(" ");
            if (request.length < 2) { writeHttpError(out, 400, "Bad Request"); return; }
            boolean head = request[0].equalsIgnoreCase("HEAD");
            if (!head && !request[0].equalsIgnoreCase("GET")) { writeHttpError(out, 405, "Method Not Allowed"); return; }
            String requested = URLDecoder.decode(request[1].split("\\?")[0].replaceFirst("^/", ""), "UTF-8");
            File file = servingFile;
            if (file == null || !file.isFile() || !requested.equals(file.getName())) { writeHttpError(out, 404, "Not Found"); return; }
            long length = file.length(), start = 0, end = length - 1;
            for (String line : lines) if (line.toLowerCase(Locale.ROOT).startsWith("range:")) {
                Matcher m = Pattern.compile("bytes=(\\d+)-(\\d*)").matcher(line.substring(line.indexOf(':') + 1).trim());
                if (m.find()) {
                    start = Long.parseLong(m.group(1));
                    if (!m.group(2).isEmpty()) end = Math.min(end, Long.parseLong(m.group(2)));
                }
            }
            if (start < 0 || start >= length || end < start) { writeHttpError(out, 416, "Range Not Satisfiable"); return; }
            boolean partial = start > 0 || end < length - 1;
            String response = (partial ? "HTTP/1.1 206 Partial Content\r\n" : "HTTP/1.1 200 OK\r\n") +
                    "Content-Type: application/octet-stream\r\n" +
                    "Accept-Ranges: bytes\r\n" +
                    "Content-Length: " + (end - start + 1) + "\r\n" +
                    (partial ? "Content-Range: bytes " + start + "-" + end + "/" + length + "\r\n" : "") +
                    "Connection: close\r\n\r\n";
            out.write(response.getBytes(StandardCharsets.ISO_8859_1));
            if (!head) {
                try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
                    raf.seek(start);
                    byte[] buffer = new byte[262144];
                    long remaining = end - start + 1;
                    while (remaining > 0) {
                        int n = raf.read(buffer, 0, (int)Math.min(buffer.length, remaining));
                        if (n < 0) break;
                        out.write(buffer, 0, n);
                        remaining -= n;
                    }
                }
            }
            out.flush();
        } catch (Exception ignored) { }
    }

    private void writeHttpError(OutputStream out, int code, String reason) throws Exception {
        byte[] body = reason.getBytes(StandardCharsets.UTF_8);
        out.write(("HTTP/1.1 " + code + " " + reason + "\r\nContent-Length: " + body.length +
                "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
        out.write(body); out.flush();
    }

    private synchronized void stopPkgServer() {
        serverRunning = false;
        try { if (pkgServer != null) pkgServer.close(); } catch (Exception ignored) { }
        pkgServer = null;
        servingFile = null;
        if (stopServerButton != null) stopServerButton.setEnabled(false);
        if (startTransferButton != null) startTransferButton.setEnabled(!queue.isEmpty());
        if (status != null) status.setText("Phone PKG server stopped.");
    }

    private void autoFindPs4() {
        if (reconnectSearchRunning) return;
        reconnectSearchRunning = true;
        if (autoConnectButton != null) autoConnectButton.setEnabled(false);
        if (ps4ConnectionStatus != null) ps4ConnectionStatus.setText("Connecting…");
        worker.execute(() -> {
            String saved = getSharedPreferences(PREFS,MODE_PRIVATE).getString("ps4_ip","");
            String[] candidates = saved.isEmpty() ? new String[]{"192.168.0.110", "192.168.0.109"} : new String[]{saved, "192.168.0.110", "192.168.0.109"};
            String found = null;
            for (String candidate : candidates) {
                if ("ready (API response verified)".equals(checkRpiApi(candidate))) {
                    found = candidate;
                    break;
                }
            }
            final String address = found;
            runOnUiThread(() -> {
                reconnectSearchRunning = false;
                if (autoConnectButton != null) autoConnectButton.setEnabled(true);
                if (address == null) {
                    ps4ConnectionStatus.setText("Not connected");
                    return;
                }
                ps4AddressInput.setText(address);
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString("ps4_ip",address).apply();
                ps4ConnectionStatus.setText("Connected");
                testPs4Receiver();
            });
        });
    }

    private void testPs4Receiver() {
        String address = ps4AddressInput.getText().toString().trim();
        if (!isValidIpv4(address)) {
            ps4ConnectionStatus.setText("Enter a valid PS4 IPv4 address.");
            return;
        }
        getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString("ps4_ip",address).apply();
        testPs4Button.setEnabled(false);
        ps4ConnectionStatus.setText("Connecting…");
        worker.execute(() -> {
            String rpi = checkRpiApi(address);
            String etaHen = checkEtaHen(address);
            String goldHen = checkGoldHenPayloadServer(address);
            runOnUiThread(() -> {
                testPs4Button.setEnabled(true);
                ps4ConnectionStatus.setText("ready (API response verified)".equals(rpi) ? "Connected" : "Not connected");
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
        status.setVisibility(View.VISIBLE);
        status.setText("Scanning Downloads and subfolders. Calculating SHA-256…");
        packageList.removeAllViews(); packages.clear(); packageChecks.clear();
        worker.execute(() -> {
            ArrayList<PkgEntry> found = new ArrayList<>();
            Set<String> hashes = new HashSet<>();
            scanRecursive(downloadsDir,found,hashes);
            runOnUiThread(() -> {
                found.sort((a,b) -> a.file.getName().compareToIgnoreCase(b.file.getName()));
                packages.addAll(found);
                renderPackageRows();
                scanButton.setEnabled(true);
                boolean hasValid = false;
                int validCount = 0, invalidCount = 0;
                for(PkgEntry entry:packages) { if(entry.validation.valid) { hasValid=true; validCount++; } else invalidCount++; }
                addQueueButton.setEnabled(hasValid);
                status.setText("");
                status.setVisibility(View.GONE);
                hasScannedLibrary=true;
            });
        });
    }
    private void renderPackageRows() {
        packageList.removeAllViews(); packageChecks.clear();
        packageEmptyState=text("No packages to show."); packageEmptyState.setVisibility(View.GONE); packageList.addView(packageEmptyState);
        for(PkgEntry e:packages) addPackageRow(e);
        applyPackageFilters();
    }
    private void sortPackages() {
        java.util.Comparator<PkgEntry> comparator;
        switch(pkgSort) {
            case "Name Z–A": comparator=(a,b)->b.file.getName().compareToIgnoreCase(a.file.getName()); break;
            case "Size: largest first": comparator=(a,b)->Long.compare(b.file.length(),a.file.length()); break;
            case "Size: smallest first": comparator=(a,b)->Long.compare(a.file.length(),b.file.length()); break;
            case "Date: newest first": comparator=(a,b)->Long.compare(b.file.lastModified(),a.file.lastModified()); break;
            case "Date: oldest first": comparator=(a,b)->Long.compare(a.file.lastModified(),b.file.lastModified()); break;
            default: comparator=(a,b)->a.file.getName().compareToIgnoreCase(b.file.getName()); break;
        }
        packages.sort(comparator); renderPackageRows();
    }
    private void applyPackageFilters() {
        if(packageList==null)return;
        String query=pkgSearchInput==null?"":pkgSearchInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        int shown=0;
        for(int i=0;i<packageChecks.size();i++) {
            PkgEntry e=packages.get(i); CheckBox check=packageChecks.get(i);
            View row=(View)check.getParent();
            String name=e.file.getName().toLowerCase(Locale.ROOT);
            String upper=name.toUpperCase(Locale.ROOT);
            String detected=detectedPackageKind(e.file.getName());
            boolean type=pkgFilter.equals("All") ||
                (pkgFilter.equals("Updates") && detected.startsWith("Update")) ||
                (pkgFilter.equals("DLC") && detected.startsWith("DLC")) ||
                (pkgFilter.equals("Games / applications") && detected.startsWith("Game"));
            boolean visible=type && name.contains(query);
            row.setVisibility(visible?View.VISIBLE:View.GONE);
            if(visible)shown++;
        }
        if(packageEmptyState!=null) { packageEmptyState.setText(packages.isEmpty()?"No .pkg files found.":"No packages match your search or filter."); packageEmptyState.setVisibility(shown==0?View.VISIBLE:View.GONE); }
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
        CheckBox c=new CheckBox(this);
        c.setText(e.file.getName());
        c.setTextColor(themeColor(Color.rgb(25,36,62),Color.rgb(230,236,248)));
        c.setTextSize(14);
        c.setTypeface(null,1);
        if(Build.VERSION.SDK_INT>=21) c.setButtonTintList(android.content.res.ColorStateList.valueOf(Color.rgb(43,91,194)));
        c.setMinHeight(dp(48));
        c.setEnabled(e.validation.valid);
        card.addView(c);
        c.setOnLongClickListener(v->{showPackageDetails(e);return true;});
        Button detailsButton=button("Details");
        detailsButton.setOnClickListener(v->showPackageDetails(e));
        card.addView(detailsButton);
        packageChecks.add(c);
    }
    private void showPackageDetails(PkgEntry e) {
        String typeHint=packageHint(e.file.getName());
        String contentId=e.validation.contentId==null||e.validation.contentId.isEmpty()?"Not identified":e.validation.contentId;
        String titleId=extractTitleId(e.validation.contentId);
        String details="File: "+e.file.getName()+"\nSize: "+formatSize(e.file.length())+"\nModified: "+new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.getDefault()).format(new java.util.Date(e.file.lastModified()))+"\nTitle ID: "+(titleId.isEmpty()?"Not identified":titleId)+"\nContent ID: "+contentId+"\nType: "+typeHint+"\nStructure: "+(e.validation.valid?"Passed structural checks":"Failed: "+e.validation.message)+"\n\nPackage type and title information are best-effort hints; required firmware is not currently decoded.";
        new AlertDialog.Builder(this,darkMode?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert).setTitle("Package details").setMessage(details).setPositiveButton("Close",null).show();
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
        status.setVisibility(View.VISIBLE);
        status.setText(added+" package(s) added. Existing queue duplicates were skipped.");
    }
    private void requestNotificationPermissionIfNeeded() {
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED && !getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("notification_permission_requested",false)) {
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("notification_permission_requested",true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},61);
        }
    }

    private void notifyTransferResult(String title,String message,boolean success) {
        try {
            NotificationManager manager=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            if(manager==null)return;
            if(Build.VERSION.SDK_INT>=26) manager.createNotificationChannel(new NotificationChannel("orbit_results","ORBIT transfer results",NotificationManager.IMPORTANCE_DEFAULT));
            NotificationCompat.Builder builder=new NotificationCompat.Builder(this,"orbit_results")
                .setSmallIcon(success?android.R.drawable.stat_sys_download_done:android.R.drawable.stat_notify_error)
                .setContentTitle(title).setContentText(message).setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_DEFAULT);
            manager.notify((int)(System.currentTimeMillis() & 0x7fffffff),builder.build());
        } catch(SecurityException ignored) { }
    }

    private void loadCompletedTransfers() {
        Set<String> saved=getSharedPreferences(PREFS,MODE_PRIVATE).getStringSet("completed_transfers",new HashSet<>());
        if(saved!=null)completedTransfers.addAll(saved);
        completedTransfers.sort((a,b)->Long.compare(parseHistoryTime(b),parseHistoryTime(a)));
        while(completedTransfers.size()>50)completedTransfers.remove(completedTransfers.size()-1);
    }

    private void addCompletedTransfer(String fileName,String detail) {
        synchronized(completedTransfers) {
            completedTransfers.add(System.currentTimeMillis()+"|"+fileName+"|"+detail);
            completedTransfers.sort((a,b)->Long.compare(parseHistoryTime(b),parseHistoryTime(a)));
            while(completedTransfers.size()>50)completedTransfers.remove(completedTransfers.size()-1);
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putStringSet("completed_transfers",new HashSet<>(completedTransfers)).apply();
        }
        runOnUiThread(this::renderCompletedTransfers);
    }

    private void renderCompletedTransfers() {
        if(completedHistoryList==null)return;
        completedHistoryList.removeAllViews();
        if(completedTransfers.isEmpty()){completedHistoryList.addView(text("No completed downloads yet."));return;}
        java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.getDefault());
        for(String row:completedTransfers) {
            String[] parts=row.split("\\|",3); if(parts.length<3)continue;
            String when;try{when=format.format(new java.util.Date(Long.parseLong(parts[0])));}catch(Exception e){when="Unknown time";}
            LinearLayout item=card(completedHistoryList);
            TextView name=text(parts[1]);name.setTypeface(null,1);item.addView(name);
            TextView meta=text(when+" • "+parts[2]);meta.setTextSize(11);item.addView(meta);
        }
    }

    private String startBgftTaskWithRetry(String ps4,int taskId) {
        String body="{\"task_id\":"+taskId+"}";
        String response=null;
        for(int attempt=0;attempt<3;attempt++) {
            response=postJson(ps4,"/api/start_task",body);
            if(rpiActionSucceeded(response))return response;
            String progress=postJson(ps4,"/api/get_task_progress",body);
            if(rpiActionSucceeded(progress))return progress;
            if(attempt<2)try{Thread.sleep(1500L*(attempt+1));}catch(InterruptedException e){Thread.currentThread().interrupt();return response;}
        }
        return response;
    }

    private void loadTransferHistory() {
        Set<String> saved = getSharedPreferences(PREFS,MODE_PRIVATE).getStringSet("transfer_history",new HashSet<>());
        if(saved!=null) transferHistory.addAll(saved);
        transferHistory.sort((a,b)->Long.compare(parseHistoryTime(b),parseHistoryTime(a)));
        while(transferHistory.size()>50) transferHistory.remove(transferHistory.size()-1);
    }
    private long parseHistoryTime(String row) { try{return Long.parseLong(row.substring(0,row.indexOf("|")));}catch(Exception e){return 0L;} }
    private void addTransferHistory(String fileName,String result) {
        synchronized(transferHistory) {
            transferHistory.add(System.currentTimeMillis()+"|"+fileName+"|"+result);
            transferHistory.sort((a,b)->Long.compare(parseHistoryTime(b),parseHistoryTime(a)));
            while(transferHistory.size()>50) transferHistory.remove(transferHistory.size()-1);
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putStringSet("transfer_history",new HashSet<>(transferHistory)).apply();
        }
        runOnUiThread(this::renderTransferHistory);
    }
    private void renderTransferHistory() {
        if(historyList==null)return;
        historyList.removeAllViews();
        if(transferHistory.isEmpty()){historyList.addView(text("No transfers recorded yet."));return;}
        java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.getDefault());
        for(String row:transferHistory) {
            String[] parts=row.split("\\|",3); if(parts.length<3)continue;
            String when; try{when=format.format(new java.util.Date(Long.parseLong(parts[0])));}catch(Exception e){when="Unknown time";}
            LinearLayout itemCard=card(historyList);
            TextView item=text(parts[1]); item.setTextColor(themeColor(Color.rgb(31,47,80),Color.rgb(230,236,248))); item.setTypeface(null,1);
            itemCard.addView(item);
            TextView meta=text(when+"  •  "+parts[2]); meta.setTextSize(11); meta.setTextColor(themeColor(Color.rgb(119,132,154),Color.rgb(151,164,186)));
            itemCard.addView(meta);
        }
    }

    private void renderQueue() {
        if(queueList==null)return;
        queueList.removeAllViews();
        queueStatus.setText(queue.size()+(queue.size()==1?" package queued":" packages queued"));
        if(startTransferButton!=null) startTransferButton.setEnabled(!queue.isEmpty() && activeTaskId<0);
        if(queue.isEmpty()){queueList.addView(text("Your queue is empty."));return;}
        for(int i=0;i<queue.size();i++) {
            PkgEntry e=queue.get(i); final PkgEntry target=e;
            LinearLayout row=card(queueList);
            TextView name=text((i+1)+".  "+e.file.getName());
            name.setTextColor(themeColor(Color.rgb(27,42,75),Color.rgb(230,236,248))); name.setTypeface(null,1); row.addView(name);
            TextView detail=text(formatSize(e.file.length())+"  •  Waiting");
            detail.setTextSize(12); detail.setTextColor(themeColor(Color.rgb(112,127,151),Color.rgb(151,164,186))); row.addView(detail);
            Button remove=button(activeTaskId>=0 && target.sha256.equals(activeTaskHash)?"Active transfer":"Remove from queue");
            boolean isActive=activeTaskId>=0 && target.sha256.equals(activeTaskHash);
            remove.setEnabled(!isActive);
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
        SharedPreferences prefs=getSharedPreferences(PREFS,MODE_PRIVATE);
        SharedPreferences.Editor e=prefs.edit();
        int previousCount=prefs.getInt("count",0);
        for(int i=0;i<previousCount;i++) e.remove("path_"+i).remove("hash_"+i);
        e.putInt("count",queue.size());
        for(int i=0;i<queue.size();i++){e.putString("path_"+i,queue.get(i).file.getAbsolutePath());e.putString("hash_"+i,queue.get(i).sha256);}
        e.apply();
    }
    private LinearLayout card(LinearLayout parent) {
        LinearLayout c=new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16),dp(15),dp(16),dp(15));
        c.setBackground(rounded(themeColor(Color.WHITE,Color.rgb(25,34,51)),dp(19),themeColor(Color.rgb(231,236,245),Color.rgb(48,60,81)),dp(1)));
        if(Build.VERSION.SDK_INT>=21) c.setElevation(dp(2));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.setMargins(0,dp(7),0,dp(7)); parent.addView(c,p); return c;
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

    private String extractTitleId(String contentId) {
        if(contentId==null || contentId.isEmpty()) return "";
        Matcher matcher=Pattern.compile("CUSA[0-9]{5}",Pattern.CASE_INSENSITIVE).matcher(contentId);
        return matcher.find()?matcher.group().toUpperCase(Locale.ROOT):"";
    }

    private String detectedPackageKind(String name) {
        String u=name.toUpperCase(Locale.ROOT);
        if(u.contains("UPDATE") || u.matches(".*-A0[0-9A-Z_-].*") || u.contains("_PATCH")) return "Update (filename-based detection)";
        if(u.contains("DLC") || u.contains("ADDON") || u.matches(".*-D[0-9A-Z_-].*")) return "DLC (filename-based detection)";
        if(u.contains("CUSA") || u.contains("PPSA") || u.contains("PCAS")) return "Game / application (filename-based detection)";
        return "Unknown package type";
    }

    private String packageHint(String name) {
        String u=name.toUpperCase(Locale.ROOT);Matcher m=Pattern.compile("CUSA[0-9]{5}").matcher(u);
        String id=m.find()?m.group():"Title ID not identified";
        return id+" • "+detectedPackageKind(name)+" • verify against the package source";
    }
    private String formatSize(long b) {
        if(b<1024)return b+" B"; if(b<1048576)return String.format(Locale.ROOT,"%.1f KB",b/1024.0);
        if(b<1073741824L)return String.format(Locale.ROOT,"%.1f MB",b/1048576.0);
        return String.format(Locale.ROOT,"%.2f GB",b/1073741824.0);
    }
    private Button button(String label) {
        Button b=new Button(this); b.setText(label); b.setAllCaps(false);
        b.setTextColor(Color.WHITE); b.setTextSize(14); b.setTypeface(null,1);
        b.setMinHeight(dp(48)); b.setPadding(dp(14),dp(9),dp(14),dp(9));
        b.setBackground(rounded(Color.rgb(36,82,190),dp(14),Color.rgb(36,82,190),0));
        if(Build.VERSION.SDK_INT>=21) {
            b.setElevation(dp(1));
            android.content.res.ColorStateList ripple=android.content.res.ColorStateList.valueOf(Color.rgb(100,145,235));
            b.setForeground(new android.graphics.drawable.RippleDrawable(ripple,null,rounded(Color.rgb(36,82,190),dp(14),Color.rgb(36,82,190),0)));
        }
        b.setAlpha(1f);
        b.setOnTouchListener((v,event)->{ if(event.getAction()==android.view.MotionEvent.ACTION_DOWN && v.isEnabled()) v.animate().scaleX(.985f).scaleY(.985f).setDuration(70).start(); else if(event.getAction()==android.view.MotionEvent.ACTION_UP || event.getAction()==android.view.MotionEvent.ACTION_CANCEL) v.animate().scaleX(1f).scaleY(1f).setDuration(100).start(); return false; });
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.setMargins(0,dp(5),0,dp(5)); b.setLayoutParams(p); return b;
    }
    private TextView text(String value) {
        TextView t=new TextView(this); t.setText(value);
        t.setTextColor(themeColor(Color.rgb(55,66,89),Color.rgb(210,219,235))); t.setTextSize(14);
        t.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.setMargins(0,dp(3),0,dp(3)); t.setLayoutParams(p); return t;
    }
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    @Override protected void onDestroy(){reconnectHandler.removeCallbacks(reconnectCheck);if(activeTaskId<0 && !transferStartupInProgress){taskProgressHandler.removeCallbacks(progressPoll);stopPkgServer();TransferKeepAliveService.stop(this);worker.shutdownNow();}if(updateReceiver!=null)try{unregisterReceiver(updateReceiver);}catch(Exception ignored){}super.onDestroy();}
    private static class PkgValidation {
        final boolean valid; final String message; final String contentId;
        PkgValidation(boolean ok,String msg,String id){valid=ok;message=msg;contentId=id;}
    }
    private static class PkgEntry {
        final File file; final String sha256; final PkgValidation validation;
        PkgEntry(File f,String h,PkgValidation v){file=f;sha256=h;validation=v;}
    }
}