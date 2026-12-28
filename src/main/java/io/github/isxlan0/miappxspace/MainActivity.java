package io.github.isxlan0.miappxspace;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Module status, clone manager (OS1) and project links. */
public final class MainActivity extends Activity {
    private LinearLayout content;
    private LinearLayout managerList;
    private TextView managerStatus;
    private EditText managerFilter;
    private final java.util.Map<String,java.util.List<Integer>> cloneMap=new java.util.HashMap<>();
    private final java.util.List<Integer> spaceList=new java.util.ArrayList<>();
    private java.util.List<ApplicationInfo> appCache;
    private final java.util.Map<String,String> labelCache=new java.util.HashMap<>();
    private int managerTab; // 0=分身应用 1=全部应用 2=空间管理
    private int spaceFilter=-1; // -1=全部空间
    private int appPageLimit=60;
    private LinearLayout tabRow;
    private Runnable pendingCleanup;
    private boolean managerBusy;
    private int background, surface, ink, muted, accent, border;
    private TextView activation,frameworkInfo,healthDetail;
    private final android.os.Handler statusHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean resumed;
    private int statusRequest;
    private final Runnable statusChanged=()->statusHandler.post(()->{if(resumed)checkStatus();});

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        render();
    }
    @Override protected void onResume(){super.onResume();resumed=true;ModuleApplication.statusListeners.add(statusChanged);checkStatus();}
    @Override protected void onPause(){resumed=false;ModuleApplication.statusListeners.remove(statusChanged);statusRequest++;statusHandler.removeCallbacksAndMessages(null);super.onPause();}
    private void checkStatus() {
        final int request=++statusRequest;
        // Connection callbacks update the title immediately. Framework metadata
        // is optional and cannot hold the status behind a remote call.
        showStatus(ActivationStatus.evaluate(!ModuleApplication.services.isEmpty()));
        Thread worker=new Thread(()->{
            ActivationStatus status=ActivationStatus.read();
            statusHandler.post(()->{
                if(!resumed||request!=statusRequest)return;
                showStatus(status);
            });
        },"MiApp-status");worker.setDaemon(true);worker.start();
    }
    private void showStatus(ActivationStatus status) {
        activation.setText(status.title);activation.setTextColor(status.problem?Color.rgb(190,65,55):status.healthy?accent:ink);
        frameworkInfo.setText(status.framework);healthDetail.setText(status.detail);
        healthDetail.setVisibility(status.detail.isEmpty()?View.GONE:View.VISIBLE);
    }
    private int dp(int size) { return Math.round(size * getResources().getDisplayMetrics().density); }
    private GradientDrawable panel(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color); shape.setCornerRadius(dp(16)); shape.setStroke(dp(1), border);
        return shape;
    }
    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this); layout.setOrientation(LinearLayout.VERTICAL); return layout;
    }
    private TextView text(LinearLayout parent, String copy, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(copy); view.setTextSize(size); view.setTextColor(color);
        view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        view.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8); parent.addView(view, params); return view;
    }
    private LinearLayout card(String heading) {
        LinearLayout card = column(); card.setPadding(dp(20), dp(20), dp(20), dp(16)); card.setBackground(panel(surface));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2); params.bottomMargin = dp(16);
        content.addView(card, params);
        if (heading != null) text(card, heading, 18, ink, true);
        return card;
    }
    private void link(LinearLayout parent, String title, String url) {
        Button button = new Button(this); button.setText(title); button.setTextSize(14); button.setAllCaps(false);
        button.setTextColor(accent);
        button.setBackgroundTintList(ColorStateList.valueOf(surface));
        button.setMinHeight(dp(48)); button.setPadding(dp(12), dp(8), dp(12), dp(8));
        button.setOnClickListener(view -> open(url)); parent.addView(button, new LinearLayout.LayoutParams(-1, -2));
    }
    private void open(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (ActivityNotFoundException missing) { Toast.makeText(this, "未找到可打开链接的浏览器", Toast.LENGTH_LONG).show(); }
    }
    private void render() {
        boolean dark = true; // 1.2.0 parity UI: dark card theme
        background = Color.parseColor(dark ? "#181818" : "#F4F6FA"); surface = Color.parseColor(dark ? "#272727" : "#FFFFFF");
        ink = Color.parseColor(dark ? "#F5F5F5" : "#172132"); muted = Color.parseColor(dark ? "#B8BDC7" : "#5D687A");
        accent = Color.parseColor(dark ? "#88A8FF" : "#345BD6"); border = Color.parseColor(dark ? "#404040" : "#E2E7F0");
        LinearLayout root = column(); root.setBackgroundColor(background);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        content = column(); content.setPadding(dp(24), dp(24), dp(24), dp(24));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2)); root.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        setContentView(root); root.requestApplyInsets();
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        text(content, "MiApp XSpace", 30, ink, true);
        text(content, "多分身模块  ·  " + BuildConfig.VERSION_NAME, 14, muted, false);
        LinearLayout status=card("运行状态");
        activation=text(status,"",18,ink,true);
        frameworkInfo=text(status,"",14,muted,false);
        healthDetail=text(status,"",14,muted,false);
        frameworkInfo.setTextIsSelectable(true);healthDetail.setTextIsSelectable(true);
        showStatus(ActivationStatus.evaluate(!ModuleApplication.services.isEmpty()));
        renderManager();
        renderAbout();
    }
    // ---- OS1 clone manager -------------------------------------------------
    // Lists every third-party app (system apps are never cloned) and drives
    // the root control entry /data/adb/modules/miapp_xspace/bin/miapp, which
    // talks to system_server over binder. No pm/cmd shell commands are used.
    private void renderManager() {
        LinearLayout card = card("分身管理（HyperOS 1.0 测试版）");
        text(card, "系统分身 999 由系统双开管理，这里只管理模块槽位 998..900。第一次请只建 1 个分身，用酷安这类无害应用验证桌面启动、跳转和通知，再扩大。删除分身会清除该分身数据。", 14, muted, false);
        managerStatus = text(card, "点「刷新分身列表」读取现有分身（首次会弹 Magisk 授权）。", 14, ink, false);
        Button refresh = new Button(this); refresh.setText("刷新分身列表"); refresh.setAllCaps(false);
        refresh.setTextColor(accent); refresh.setBackgroundTintList(ColorStateList.valueOf(surface));
        refresh.setMinHeight(dp(48));
        refresh.setOnClickListener(v -> refreshClones());
        card.addView(refresh, new LinearLayout.LayoutParams(-1, -2));
        tabRow = new LinearLayout(this); tabRow.setOrientation(LinearLayout.HORIZONTAL);
        card.addView(tabRow, new LinearLayout.LayoutParams(-1, -2));
        managerFilter = new EditText(this);
        managerFilter.setHint("搜索应用名、备注或包名");
        managerFilter.setTextColor(ink); managerFilter.setHintTextColor(muted);
        managerFilter.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){appPageLimit=60;renderAppRows();}
            public void afterTextChanged(android.text.Editable s){}
        });
        card.addView(managerFilter, new LinearLayout.LayoutParams(-1, -2));
        managerList = column();
        card.addView(managerList, new LinearLayout.LayoutParams(-1, -2));
        renderAppRows();
        loadPersistentNotes();
    }
    // Remarks are authoritative in the module registry dir (survive
    // upgrades that clear manager data, device-verified remark loss);
    // SharedPreferences is only a render cache synced from that file.
    // If the file is empty but prefs hold remarks, migrate them up.
    private void loadPersistentNotes() {
        suAsync("notes-list", result -> {
            if (result.startsWith("ERROR:")) return;
            java.util.Map<String,String> file = new java.util.HashMap<>();
            for (String line : result.split("\n")) {
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                try { file.put(line.substring(0, eq), new String(android.util.Base64.decode(line.substring(eq + 1), android.util.Base64.DEFAULT), java.nio.charset.StandardCharsets.UTF_8)); }
                catch (Exception ignored) {}
            }
            if (file.isEmpty() && !cloneNotes().getAll().isEmpty()) {
                for (java.util.Map.Entry<String, ?> e : cloneNotes().getAll().entrySet()) {
                    String[] parts = e.getKey().split("@");
                    if (parts.length == 2) syncNote(parts[0], Integer.parseInt(parts[1]), String.valueOf(e.getValue()));
                }
                return;
            }
            android.content.SharedPreferences.Editor editor = cloneNotes().edit();
            editor.clear();
            for (java.util.Map.Entry<String,String> e : file.entrySet()) editor.putString(e.getKey(), e.getValue());
            editor.apply();
            renderAppRows();
        });
    }
    private java.util.List<ApplicationInfo> thirdPartyApps() {
        if (appCache != null) return appCache;
        PackageManager pm = getPackageManager();
        java.util.List<ApplicationInfo> apps = new java.util.ArrayList<>();
        for (ApplicationInfo app : pm.getInstalledApplications(0)) {
            if ((app.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            if (!app.enabled) continue;
            if (getPackageName().equals(app.packageName)) continue;
            labelCache.put(app.packageName, String.valueOf(app.loadLabel(pm)));
            apps.add(app);
        }
        appCache = apps;
        return apps;
    }
    private String labelOf(ApplicationInfo app) {
        String label = labelCache.get(app.packageName);
        if (label == null) {
            label = String.valueOf(app.loadLabel(getPackageManager()));
            labelCache.put(app.packageName, label);
        }
        return label;
    }
    private ApplicationInfo appByPackage(String pkg) {
        for (ApplicationInfo app : thirdPartyApps()) if (app.packageName.equals(pkg)) return app;
        return null;
    }
    private boolean matchesFilter(String filter, String label, String pkg) {
        if (filter.isEmpty()) return true;
        return label.toLowerCase(java.util.Locale.ROOT).contains(filter)
                || pkg.toLowerCase(java.util.Locale.ROOT).contains(filter)
                || notesText(pkg).contains(filter);
    }
    private void renderTabs() {
        if (tabRow == null) return;
        tabRow.removeAllViews();
        String[] tabs = {"空间", "全部应用", "空间管理", "设置"};
        for (int i = 0; i < tabs.length; i++) {
            final int tab = i;
            Button button = smallButton(tabs[i]);
            if (managerTab == i) {
                button.setTextColor(Color.WHITE);
                button.setBackgroundTintList(ColorStateList.valueOf(accent));
            }
            button.setOnClickListener(v -> { managerTab = tab; appPageLimit = 60; renderAppRows(); });
            tabRow.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }
    private void renderAppRows() {
        if (managerList == null) return;
        renderTabs();
        managerList.removeAllViews();
        String filter = managerFilter == null ? "" : managerFilter.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
        if (managerTab == 3) renderSettings();
        else if (managerTab == 0) renderCloneRows(filter);
        else if (managerTab == 2) renderSpaceRows();
        else renderAllRows(filter);
    }
    private void settingRow(String title,String desc,String key,boolean def){
 LinearLayout card=column();card.setPadding(dp(16),dp(14),dp(16),dp(14));card.setBackground(panel(surface));
 LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);managerList.addView(card,lp);
 text(card,title,16,ink,true);text(card,desc,13,muted,false);
 android.widget.Switch sw=new android.widget.Switch(this);sw.setText("开启");sw.setTextColor(ink);
 sw.setChecked(getSharedPreferences("parity",MODE_PRIVATE).getBoolean(key,def));
 sw.setOnCheckedChangeListener((v,on)->{getSharedPreferences("parity",MODE_PRIVATE).edit().putBoolean(key,on).apply();suAsync("setting "+key+" "+(on?1:0),r->{});});
 card.addView(sw);}
 private void renderSettings(){
  text(managerList,"设置",20,ink,true);
  settingRow("各空间独立权限","开启后分身权限按空间独立保存，在分身权限里修改只影响该空间；主空间和999保持原生。切换后重启一次。","permission.independent",true);
  settingRow("各空间独立通知管理","分身通知按空间独立读写。","notification.independent",true);
  settingRow("各空间独立自启动","分身自启动按空间独立开关。","autostart.independent",false);
  settingRow("桌面名称显示数字编号","桌面应用名称后自动加空间编号；改名只改文字。","name.number",true);
  settingRow("图标数字角标","所有分身空间共用开关，配合名称编号区分空间。","icon.badge",true);
  settingRow("最近任务显示空间","模块空间任务卡显示在最近任务里（主空间始终显示）。","recents.show",true);
  settingRow("应用选择器显示空间","模块空间应用出现在应用选择器里。","picker.show",true);
  settingRow("停用空间后隐藏桌面图标","停用的空间图标从桌面隐藏，重新启用恢复。","hide.stopped",false);
  settingRow("隐藏管家桌面图标","开启后桌面不显示管家图标，可从设置应用列表打开。","hide.manager",false);
  text(managerList,"系统分身999只读显示，由系统双开管理，本管理器不创建/删除/停止999。模块槽位998..900共99个。",13,muted,false);
 }
 private void cloneButtons(LinearLayout row, ApplicationInfo app, String label, int id) {
        String shownName = displayName(app.packageName, label, id);
        Button start = smallButton("启动");
        start.setOnClickListener(v -> runMiapp("start " + app.packageName + " " + id, "启动 " + shownName + " 分身 " + id));
        row.addView(start, new LinearLayout.LayoutParams(0, -2, 1));
        Button stop = smallButton("停止");
        stop.setOnClickListener(v -> confirmStop(app, shownName, id));
        row.addView(stop, new LinearLayout.LayoutParams(0, -2, 1));
        Button note = smallButton("备注");
        note.setOnClickListener(v -> editNote(app, label, id));
        row.addView(note, new LinearLayout.LayoutParams(0, -2, 1));
        Button perm = smallButton("权限");
        perm.setOnClickListener(v -> editPerms(app, label, id));
        row.addView(perm, new LinearLayout.LayoutParams(0, -2, 1));
        Button remove = smallButton("删除");
        remove.setOnClickListener(v -> confirmRemove(app, shownName, id));
        row.addView(remove, new LinearLayout.LayoutParams(0, -2, 1));
    }
    private LinearLayout buttonRow() {
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(12);
        managerList.addView(row, params);
        return row;
    }
    private void renderCloneRows(String filter) {
        // Space filter chips: only spaces that actually hold clones.
        java.util.TreeSet<Integer> spacesWithClones = new java.util.TreeSet<>(java.util.Collections.reverseOrder());
        for (java.util.List<Integer> ids : cloneMap.values()) spacesWithClones.addAll(ids);
        if (spaceFilter != -1 && !spacesWithClones.contains(spaceFilter)) spaceFilter = -1;
        LinearLayout chips = new LinearLayout(this); chips.setOrientation(LinearLayout.HORIZONTAL);
        Button all = smallButton("全部空间");
        if (spaceFilter == -1) { all.setTextColor(Color.WHITE); all.setBackgroundTintList(ColorStateList.valueOf(accent)); }
        all.setOnClickListener(v -> { spaceFilter = -1; renderAppRows(); });
        chips.addView(all, new LinearLayout.LayoutParams(0, -2, 1));
        for (int space : spacesWithClones) {
            Button chip = smallButton("空间 " + space);
            if (spaceFilter == space) { chip.setTextColor(Color.WHITE); chip.setBackgroundTintList(ColorStateList.valueOf(accent)); }
            chip.setOnClickListener(v -> { spaceFilter = space; renderAppRows(); });
            chips.addView(chip, new LinearLayout.LayoutParams(0, -2, 1));
        }
        LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(-1, -2);
        chipParams.bottomMargin = dp(12);
        managerList.addView(chips, chipParams);
        // One row per clone, newest space first, then app name.
        java.util.List<String[]> clones = new java.util.ArrayList<>();
        for (java.util.Map.Entry<String, java.util.List<Integer>> entry : cloneMap.entrySet())
            for (int id : entry.getValue()) clones.add(new String[]{entry.getKey(), String.valueOf(id)});
        clones.sort((a, b) -> {
            int bySpace = Integer.compare(Integer.parseInt(b[1]), Integer.parseInt(a[1]));
            if (bySpace != 0) return bySpace;
            ApplicationInfo aa = appByPackage(a[0]), bb = appByPackage(b[0]);
            String la = aa == null ? a[0] : labelOf(aa), lb = bb == null ? b[0] : labelOf(bb);
            return la.compareToIgnoreCase(lb);
        });
        int shown = 0;
        for (String[] clone : clones) {
            String pkg = clone[0]; int id = Integer.parseInt(clone[1]);
            if (spaceFilter != -1 && id != spaceFilter) continue;
            ApplicationInfo app = appByPackage(pkg);
            String label = app == null ? pkg : labelOf(app);
            if (!matchesFilter(filter, label, pkg)) continue;
            shown++;
            String note = cloneNote(pkg, id);
            String head = (note.isEmpty() ? label : note + "（" + label + "）")
                    + "\n空间 " + id + " · " + pkg;
            text(managerList, head, 15, ink, false);
            LinearLayout row = buttonRow();
            if (app != null) cloneButtons(row, app, label, id);
            else text(managerList, "主应用已卸载，只能删除该分身。", 13, muted, false);
        }
        if (shown == 0) text(managerList, cloneMap.isEmpty()
                ? "还没有模块分身。点上方「刷新分身列表」读取，或切到「全部应用」新建。"
                : "没有符合筛选的分身。", 14, muted, false);
    }
    private void renderSpaceRows() {
        if (spaceList.isEmpty()) {
            text(managerList, "还没有模块空间。点上方「刷新分身列表」读取。", 14, muted, false);
            return;
        }
        text(managerList, "删除空间会清除该空间内全部应用的数据，不能恢复。系统分身 999 不在这里，也不会被动。", 13, muted, false);
        for (int space : spaceList) {
            java.util.List<String> names = new java.util.ArrayList<>();
            for (java.util.Map.Entry<String, java.util.List<Integer>> entry : cloneMap.entrySet()) {
                if (!entry.getValue().contains(space)) continue;
                ApplicationInfo app = appByPackage(entry.getKey());
                String label = app == null ? entry.getKey() : labelOf(app);
                names.add(displayName(entry.getKey(), label, space));
            }
            String head = "空间 " + space + " · " + names.size() + " 个分身应用"
                    + (names.isEmpty() ? "（空空间）" : "\n" + String.join("、", names));
            text(managerList, head, 15, ink, false);
            LinearLayout row = buttonRow();
            Button stopAll = smallButton("停止全部");
            stopAll.setOnClickListener(v -> confirmStopSpace(space, names));
            row.addView(stopAll, new LinearLayout.LayoutParams(0, -2, 1));
            Button sync = smallButton("同步媒体");
            sync.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("同步媒体到空间 " + space)
                .setMessage("把主空间 DCIM + Pictures 增量同步到空间 " + space
                    + "（单向，已同步文件跳过，不删分身独有文件）。会占用与照片相当的存储空间，照片多时需要一些时间。")
                .setPositiveButton("开始同步", (d, w) -> runMiapp("sync-media " + space, "同步媒体到空间 " + space))
                .setNegativeButton("取消", null).show());
            row.addView(sync, new LinearLayout.LayoutParams(0, -2, 1));
            Button repair = smallButton("修复存储");
            repair.setOnClickListener(v -> runMiapp("repair-storage " + space, "修复空间 " + space + " 存储（补齐系统应用，完成后建议重启）"));
            row.addView(repair, new LinearLayout.LayoutParams(0, -2, 1));
            Button remove = smallButton("删除空间 " + space);
            remove.setOnClickListener(v -> confirmRemoveSpace(space, names));
            row.addView(remove, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }
    private void confirmRemoveSpace(int space, java.util.List<String> names) {
        if (names.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("删除空空间 " + space)
                .setMessage("空间 " + space + " 里没有分身应用。删除这个空空间？以后需要时会自动重新创建。")
                .setPositiveButton("删除空间", (d, w) -> removeSpace(space))
                .setNegativeButton("取消", null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("⚠ 删除空间 " + space)
            .setMessage("空间 " + space + " 里有 " + names.size() + " 个分身应用（" + String.join("、", names)
                    + "）。删除空间会清除这些分身的全部数据，不能恢复。系统分身 999 不受影响。")
            .setPositiveButton("继续", (d, w) -> new AlertDialog.Builder(this)
                .setTitle("再次确认")
                .setMessage("确定删除空间 " + space + " 和里面全部 " + names.size() + " 个分身的数据吗？")
                .setPositiveButton("确定删除", (d2, w2) -> removeSpace(space))
                .setNegativeButton("取消", null).show())
            .setNegativeButton("取消", null).show();
    }
    private void removeSpace(int space) {
        pendingCleanup = () -> {
            android.content.SharedPreferences.Editor editor = cloneNotes().edit();
            for (String key : cloneNotes().getAll().keySet())
                if (key.endsWith("@" + space)) editor.remove(key);
            editor.apply();
        };
        runMiapp("remove-space " + space, "删除空间 " + space);
    }
    private void renderAllRows(String filter) {
        java.util.List<ApplicationInfo> apps = new java.util.ArrayList<>(thirdPartyApps());
        // Apps that already have clones first, then by name. No 100 cap:
        // render in batches of 60 behind a load-more button so hundreds of
        // apps cannot freeze the UI.
        apps.sort((a, b) -> {
            boolean ca = cloneMap.containsKey(a.packageName), cb = cloneMap.containsKey(b.packageName);
            if (ca != cb) return ca ? -1 : 1;
            return labelOf(a).compareToIgnoreCase(labelOf(b));
        });
        int shown = 0, total = 0;
        for (ApplicationInfo app : apps) {
            String label = labelOf(app);
            if (!matchesFilter(filter, label, app.packageName)) continue;
            total++;
            if (shown >= appPageLimit) continue;
            shown++;
            java.util.List<Integer> ids = cloneMap.getOrDefault(app.packageName, java.util.Collections.emptyList());
            StringBuilder head = new StringBuilder(label).append("\n").append(app.packageName);
            for (int id : ids) {
                String note = cloneNote(app.packageName, id);
                head.append("\n空间 ").append(id).append("：");
                if (!note.isEmpty()) head.append(note).append("（").append(label).append("）");
                else head.append(label);
            }
            text(managerList, head.toString(), 15, ink, false);
            LinearLayout row = buttonRow();
            Button create = smallButton("新建分身");
            create.setOnClickListener(v -> confirmCreate(app, label));
            row.addView(create, new LinearLayout.LayoutParams(0, -2, 1));
            for (int id : ids) cloneButtons(row, app, label, id);
        }
        if (total == 0) { text(managerList, "没有匹配的第三方应用。", 14, muted, false); return; }
        text(managerList, "共 " + total + " 个应用，已显示 " + shown + " 个。", 13, muted, false);
        if (shown < total) {
            Button more = smallButton("加载更多");
            more.setOnClickListener(v -> { appPageLimit += 60; renderAppRows(); });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(12);
            managerList.addView(more, params);
        }
    }
    private Button smallButton(String label) {
        Button button = new Button(this); button.setText(label); button.setTextSize(13); button.setAllCaps(false);
        button.setTextColor(accent); button.setBackgroundTintList(ColorStateList.valueOf(surface));
        button.setMinHeight(dp(44));
        return button;
    }
    // Clone notes live only in this manager's private storage; they never
    // rename the system app or the launcher icon.
    private android.content.SharedPreferences cloneNotes() {
        return getSharedPreferences("clone-notes", MODE_PRIVATE);
    }
    private String cloneNote(String pkg, int id) {
        return cloneNotes().getString(pkg + "@" + id, "");
    }
    private String notesText(String pkg) {
        StringBuilder all = new StringBuilder();
        for (java.util.Map.Entry<String, ?> entry : cloneNotes().getAll().entrySet())
            if (entry.getKey().startsWith(pkg + "@")) all.append(entry.getValue()).append(' ');
        return all.toString().toLowerCase(java.util.Locale.ROOT);
    }
    private String displayName(String pkg, String label, int id) {
        String note = cloneNote(pkg, id);
        return note.isEmpty() ? label : note;
    }
    private static final String[][] PERM_DEFS = {
        {"notify", "通知"}, {"installed", "获取已安装应用"}, {"storage", "读取存储"},
        {"media", "读取照片/视频"}, {"camera", "相机"}, {"mic", "麦克风"},
        {"location", "定位"}, {"contacts", "通讯录"},
    };
    private void suAsync(String args, java.util.function.Consumer<String> done) {
        Thread worker = new Thread(() -> {
            String output;
            try { output = su("/data/adb/modules/miapp_xspace/bin/miapp " + args); }
            catch (Exception e) { output = "ERROR:" + e.getMessage(); }
            final String result = output;
            statusHandler.post(() -> done.accept(result));
        }, "MiApp-perm");
        worker.setDaemon(true); worker.start();
    }
    private void editPerms(ApplicationInfo app, String label, int id) {
        toast("读取权限状态…");
        suAsync("perm-state " + app.packageName + " " + id, state -> {
            if (state.startsWith("ERROR:")) { toast("读取权限失败：" + state.substring(6)); return; }
            java.util.Map<String, Boolean> current = new java.util.HashMap<>();
            for (String line : state.split("\n")) {
                String[] kv = line.trim().split("=");
                if (kv.length == 2) current.put(kv[0], "1".equals(kv[1]));
            }
            java.util.Map<String, android.widget.Switch> toggles = new java.util.HashMap<>();
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(20), dp(8), dp(20), dp(8));
            final boolean[] applying = {false};
            for (String[] def : PERM_DEFS) {
                android.widget.Switch toggle = new android.widget.Switch(this);
                toggle.setText(def[1]);
                toggle.setTextSize(15);
                toggle.setChecked(Boolean.TRUE.equals(current.get(def[0])));
                // Anti-reentry: programmatic setChecked during read-back
                // must not fire another perm-set (that loop re-opened
                // switches the user had just closed, device-verified).
                toggle.setOnCheckedChangeListener((v, on) -> {
                    if (applying[0]) return;
                    toggle.setEnabled(false);
                    suAsync("perm-set " + app.packageName + " " + id + " " + def[0] + " " + (on ? 1 : 0), result -> {
                        toggle.setEnabled(true);
                        applying[0] = true;
                        if (result.startsWith("ERROR:")) {
                            toggle.setChecked(!on);
                            toast(def[1] + (on ? "授权" : "撤销") + "失败：" + result.substring(6));
                        } else {
                            // Read back actual state from the system.
                            for (String line : result.split("\n")) {
                                String[] kv = line.trim().split("=");
                                android.widget.Switch t = kv.length == 2 ? toggles.get(kv[0]) : null;
                                if (t != null) t.setChecked("1".equals(kv[1]));
                            }
                            toast(def[1] + (on ? "已开启" : "已关闭") + "（空间 " + id + "）");
                        }
                        applying[0] = false;
                    });
                });
                toggles.put(def[0], toggle);
                box.addView(toggle);
            }
            new AlertDialog.Builder(this).setTitle("权限「" + label + "」空间 " + id)
                .setMessage("只改这个分身的权限，不影响主应用和系统分身 999。应用没声明的权限开关可能不生效。")
                .setView(box)
                .setPositiveButton("完成", null).show();
        });
    }
    private void editNote(ApplicationInfo app, String label, int id) {
        EditText input = new EditText(this);
        input.setHint("备注名，留空清除");
        input.setText(cloneNote(app.packageName, id));
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(this).setTitle("备注「" + label + "」空间 " + id)
            .setMessage("备注会同步显示到桌面分身图标名称，保存后桌面将刷新一下立即生效，不改系统应用名。")
            .setView(input)
            .setPositiveButton("保存", (d, w) -> {
                String value = input.getText().toString().trim();
                android.content.SharedPreferences.Editor editor = cloneNotes().edit();
                if (value.isEmpty()) editor.remove(app.packageName + "@" + id);
                else editor.putString(app.packageName + "@" + id, value);
                editor.apply();
                renderAppRows();
                syncNote(app.packageName, id, value);
            })
            .setNeutralButton("清除备注", (d, w) -> {
                cloneNotes().edit().remove(app.packageName + "@" + id).apply();
                renderAppRows();
                syncNote(app.packageName, id, "");
            })
            .setNegativeButton("取消", null).show();
    }
    private void syncNote(String pkg, int id, String value) {
        String encoded = value.isEmpty() ? "-"
            : android.util.Base64.encodeToString(value.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                android.util.Base64.NO_WRAP);
        runMiapp("note " + pkg + " " + id + " " + encoded, "同步备注到桌面");
    }
    private boolean riskyRootTool(ApplicationInfo app, String label) {
        String pkg = app.packageName.toLowerCase(java.util.Locale.ROOT);
        String name = label.toLowerCase(java.util.Locale.ROOT);
        String[] knownPackages = {
            "org.lsposed.manager", "com.topjohnwu.magisk", "io.github.vvb2060.magisk",
            "me.weishu.kernelsu", "com.sukisu.ultra", "me.bmax.apatch"
        };
        for (String known : knownPackages) if (pkg.equals(known)) return true;
        String[] knownNames = {"lsposed", "magisk", "kernelsu", "sukisu", "apatch"};
        for (String known : knownNames) if (name.contains(known)) return true;
        return false;
    }
    private void confirmCreate(ApplicationInfo app, String label) {
        if (riskyRootTool(app, label)) {
            new AlertDialog.Builder(this).setTitle("⚠ 高风险应用")
                .setMessage("「" + label + "」是 Root/框架管理器类应用。克隆后在分身里启动可能卡锁屏、反复重启或与主空间的 Root 状态冲突（真机已出现过克隆 LSPosed 管理器卡锁屏）。强烈建议不要克隆。仍要继续吗？")
                .setPositiveButton("仍要创建", (d, w) -> confirmCreateChecked(app, label))
                .setNegativeButton("取消", null).show();
            return;
        }
        confirmCreateChecked(app, label);
    }
    private void confirmCreateChecked(ApplicationInfo app, String label) {
        java.util.List<Integer> ids = cloneMap.getOrDefault(app.packageName, java.util.Collections.emptyList());
        int target = -1;
        for (int id = CloneRegistry.MAX; id >= CloneSlots.MIN_ACTIVE; id--) if (!ids.contains(id)) { target = id; break; }
        if (target < 0) { toast("这个应用的分身槽位已用完"); return; }
        final int slot = target;
        new AlertDialog.Builder(this).setTitle("新建分身")
            .setMessage("为「" + label + "」创建分身（优先空间 " + slot + "，刚删除的空间会自动顺延到下一个可用空间，不用重启）？数据与主应用和系统分身 999 完全隔离，通知默认开启。")
            .setPositiveButton("创建", (d, w) -> runMiapp("create " + app.packageName + " " + slot, "创建 " + label + " 分身 " + slot))
            .setNegativeButton("取消", null).show();
    }
    private void confirmRemove(ApplicationInfo app, String label, int id) {
        new AlertDialog.Builder(this).setTitle("删除分身")
            .setMessage("删除「" + label + "」在空间 " + id + " 的分身？该分身的全部数据会被清除，不能恢复。删除后会自动复查系统分身 999 的同名分身是否完好。")
            .setPositiveButton("删除", (d, w) -> {
                pendingCleanup = () -> cloneNotes().edit().remove(app.packageName + "@" + id).apply();
                runMiapp("remove " + app.packageName + " " + id, "删除 " + label + " 分身 " + id);
            })
            .setNegativeButton("取消", null).show();
    }
    private void confirmStop(ApplicationInfo app, String label, int id) {
        new AlertDialog.Builder(this).setTitle("强制停止分身")
            .setMessage("强制停止「" + label + "」在空间 " + id + " 的分身？会清掉它的后台任务和进程，不删数据，下次打开重新启动。主应用和系统分身 999 不受影响。")
            .setPositiveButton("停止", (d, w) ->
                runMiapp("stop " + app.packageName + " " + id, "停止 " + label + " 分身 " + id))
            .setNegativeButton("取消", null).show();
    }
    private void confirmStopSpace(int space, java.util.List<String> names) {
        if (names.isEmpty()) { toast("空间 " + space + " 没有分身应用，无需停止"); return; }
        new AlertDialog.Builder(this).setTitle("停止空间全部应用")
            .setMessage("强制停止空间 " + space + " 里全部 " + names.size() + " 个分身应用（"
                    + String.join("、", names) + "）？会清掉它们的后台任务和进程，不删数据。主应用和系统分身 999 不受影响。")
            .setPositiveButton("停止全部", (d, w) ->
                runMiapp("stop-space " + space, "停止空间 " + space + " 全部应用"))
            .setNegativeButton("取消", null).show();
    }
    private void refreshClones() {
        runMiapp("instances-all", "读取分身列表");
    }
    private void runMiapp(String args, String what) {
        if (managerBusy) { toast("正在执行，请稍等"); return; }
        managerBusy = true;
        managerStatus.setText(what + "…");
        Thread worker = new Thread(() -> {
            String output; boolean ok;
            try {
                output = su("/data/adb/modules/miapp_xspace/bin/miapp " + args,
                        args.startsWith("sync-media") ? 1800 : 180);
                ok = true;
            } catch (Exception e) {
                output = String.valueOf(e.getMessage()); ok = false;
            }
            final String result = output; final boolean success = ok;
            statusHandler.post(() -> {
                managerBusy = false;
                if (success && args.equals("instances-all")) {
                    cloneMap.clear();
                    spaceList.clear();
                    int count = 0;
                    for (String line : result.split("\n")) {
                        String[] parts = line.trim().split("@");
                        if (parts.length == 2) {
                            try {
                                int space = Integer.parseInt(parts[1]);
                                if (parts[0].equals("space")) {
                                    if (!spaceList.contains(space)) spaceList.add(space);
                                } else {
                                    cloneMap.computeIfAbsent(parts[0], k -> new java.util.ArrayList<>()).add(space);
                                    count++;
                                }
                            } catch (NumberFormatException ignored) {}
                        }
                    }
                    spaceList.sort(java.util.Collections.reverseOrder());
                    managerStatus.setText("现有模块分身 " + count + " 个，模块空间 " + spaceList.size() + " 个。");
                    renderAppRows();
                } else if (success) {
                    if (pendingCleanup != null) { pendingCleanup.run(); pendingCleanup = null; }
                    managerStatus.setText(what + "完成。正在刷新列表…");
                    if (args.startsWith("sync-media")) {
                        // Show the backend result (files/MB/failures/scan);
                        // discarding it made sync look like nothing happened.
                        new AlertDialog.Builder(this).setTitle(what + "完成")
                            .setMessage(result.trim())
                            .setPositiveButton("好", null).show();
                    } else toast(what + "完成");
                    refreshClones();
                } else {
                    pendingCleanup = null;
                    managerStatus.setText(what + "失败：\n" + result);
                    toast(what + "失败，看上方说明");
                }
            });
        }, "MiApp-manager");
        worker.setDaemon(true); worker.start();
    }
    private String su(String command) throws Exception { return su(command, 180); }
    private String su(String command, int timeoutSeconds) throws Exception {
        Process process = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        Thread reader = new Thread(() -> {
            try (java.io.InputStream in = process.getInputStream()) {
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            } catch (java.io.IOException ignored) {}
        });
        reader.start();
        if (!process.waitFor(timeoutSeconds, java.util.concurrent.TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IllegalStateException("命令超时：" + command);
        }
        reader.join();
        String text = new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8).trim();
        if (process.exitValue() != 0) throw new IllegalStateException(text.isEmpty() ? "exit " + process.exitValue() : text);
        return text;
    }
    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
    private void renderAbout() {
        LinearLayout project = card("关于模块");
        text(project, AppInfo.DESCRIPTION, 16, ink, false);
        text(project, "版本 " + BuildConfig.VERSION_NAME + "（" + BuildConfig.VERSION_CODE + "）\n作者 Xiao Lan / isxlan0\n模块 ID miapp_xspace\n包名 " + getPackageName(), 14, muted, false);
        text(project, "模块开源地址：\n" + AppInfo.SOURCE, 14, accent, false).setTextIsSelectable(true);
        link(project, "在 GitHub 查看源码", AppInfo.SOURCE);
        link(project, "反馈问题", AppInfo.SOURCE + "/issues");
        LinearLayout credits = card("致谢");
        text(credits, "感谢以下项目提供的接口、运行框架与实现参考。", 14, muted, false);
        for (String[] credit : AppInfo.CREDITS) {
            link(credits, credit[0], credit[2]); text(credits, credit[1], 14, muted, false);
        }
        text(credits, "原始转发库来自适配设备的 HyperOS ROM；小米 / HyperOS 系统组件并非本项目原创，其权利归相应权利人。", 14, muted, false);
        LinearLayout uninstall = card("卸载说明"); text(uninstall, AppInfo.UNINSTALL, 14, ink, false);
        LinearLayout disclaimer = card("免责声明"); text(disclaimer, AppInfo.DISCLAIMER, 14, muted, false);
        text(disclaimer, "本项目原创代码使用 MIT License；依赖项目与系统组件遵循各自许可证。", 14, muted, false);
        link(disclaimer, "查看项目许可证", AppInfo.SOURCE + "/blob/main/LICENSE");
        text(content, "MiApp XSpace · 开源项目", 12, muted, false).setGravity(Gravity.CENTER);
    }
}
