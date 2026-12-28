# 更新日志

最新版本放在最前面。发布新版本时，在顶部增加版本段落，同时提高版本号和 versionCode；更新内容使用 Markdown 编写，小节标题使用三级标题。

## 1.2.0
versionCode: 10200

- 存储打通（按真机取证机制）：建空间/开机/修复时按999标准补齐系统应用集（媒体、权限控制器、设置存储、SystemUI、密钥链等），外部存储包取证显示998/999均未装且卷已挂载故不装；新增空间管理「修复存储」一键补齐+启动解锁+扫描并提示重启。禁停空间重建卷、禁装相机包不变。
- 独立权限/通知/自启动设置、各空间独立权限默认开；权限仍走管理器分发（runtime+AppOp+per-uid），999显式排除。
- UI对齐：深色圆角卡片、空间/全部应用/空间管理/设置四栏、999只读说明、名称数字编号开关、图标角标开关、最近任务/选择器显示开关、停用隐藏与隐藏管家开关。
- 保留99槽位、binder-only、三重门禁看门狗、999删除复查、不提供停999。

## 1.1.15
versionCode: 10115

- 紧急恢复：1.1.14 同步媒体停止空间重建卷后，998 空间未解锁、分身打不开。现彻底移除停空间重建卷逻辑，同步媒体不再停空间；启动分身/开机启动空间时 startProfile 后若未解锁，自动 unlockUser 解锁克隆空间（与主空间共享凭据）并等待，998 未解锁状态可自动恢复。
- 相机撤回：移除开相机开关补装系统相机包逻辑，相机开关恢复只分发权限；开机启动空间时卸载已装进模块空间（998..900）的相机包副本，桌面「相机·998」图标消失。不碰 999/主空间相机。
- 存储如实处理：保留补装 MediaProvider/ExternalStorage、mount 尝试、媒体文件同步与结果弹窗；卷挂不上弹窗如实显示状态，不再冒险停空间，不影响分身打开。

## 1.1.14
versionCode: 10114

- 备注尾巴彻底修复：1.1.13 桌面 Hook 识别备注名仍落空（备注文件桌面读不到/缓存），真机仍「木函997·998」。现桌面标题已带空间后缀且剥后缀后以数字结尾时无条件剥尾巴，备注目录权限一并放开可读。
- 媒体卷重建：dex 核实私有 mount(VolumeInfo) 无状态门、直调 IVold.mount；supportsExternalStorage=true 后卷状态仍 6，说明 vold 拒绝外部存储服务缺失时创建的卷。现同步媒体时若卷仍未挂载，停止该空间重建卷（vold 销毁 emulated 卷）、补装系统包、重启空间后重新 mount 并等待 MOUNTED；开机/创建空间改先补装 MediaProvider 与 ExternalStorage 再启动空间。只碰 998..900，同步弹窗输出重启前后卷状态。注意同步会短暂停止该空间分身应用。
- 拍照：开相机开关时把系统相机包补装到该空间（拍照意图不再跨空间解析失败），并成对开启读取存储/照片权限以便存图。

## 1.1.13
versionCode: 10113

- 备注多后缀修复：服务端已把标题改为备注名时，桌面兜底 Hook 包名查找落空又加了一遍空间后缀（真机「木函997·998」）。现桌面 Hook 识别已注册备注名不再加后缀、剥已有后缀，服务端备注名同样剥后缀，两边标题一致。
- 媒体卷仍不挂真因与修复：dex 核实 supportsExternalStorage(user) 是 StorageSessionController 解析外部存储服务包（com.android.externalstorage）而非 MediaProvider，模块空间从未装该包，卷被忽略（UNMOUNTABLE）且单独 mount 起不了 FUSE 会话（1.1.12 真机 mount 已请求、状态仍 6）。现同步/开机/创建空间时同时补装 MediaProvider 与 ExternalStorage 到模块空间，session onUnlockUser 重初始化后走官方 mount 并等待 MOUNTED；同步弹窗输出外部存储包名、supportsExternalStorage、isMountDisallowed 与挂载前后卷状态诊断。只碰 998..900，不碰 999/主空间。

## 1.1.12
versionCode: 10112

- 媒体卷 UNMOUNTABLE 真因与修复：dumpsys mount 显示 emulated;998 state=UNMOUNTABLE（999/0 MOUNTED）。dex 核实 onVolumeCreatedLocked 对与父空间共享媒体的克隆 profile，若 supportsExternalStorage(user)=false（该空间无外部存储服务，即未装 MediaProvider）直接忽略该卷、永不挂载；1.1.11 的 onUnlockUser/completeUnlockUser/maybeRemountVolumes 回调不会重挂已忽略的卷。现同步/开机/创建空间时先补装 MediaProvider，再走官方 IStorageManager.mount("emulated;<id>") 路径真挂载并等待卷状态 MOUNTED 后才重扫，卷状态写入同步结果；只碰模块空间、不碰 999/主空间，失败如实显示。
- 备注服务端显示：借鉴上游 DisplayHooks，在 system_server Hook getApplicationInfo/getActivityInfo/getPackageInfo/getLauncherActivities/最近任务，仅调用方为桌面/SystemUI/设置且目标为模块空间 998..900 时复制对象改 nonLocalizedLabel 为备注名（无备注「原名·空间号」），备注文件由 system_server 读（mtime+长度戳缓存），防重入、异常返回原结果；不碰 999、调用方不含 securitycore/securitycenter。重启后备注名直接显示，不再需要重新保存备注；桌面进程 Hook 保留兜底。

## 1.1.11
versionCode: 10111

- 媒体卷挂载：MediaProvider 已补装但 scan_file 报 Volume external_primary not found、相册仍空，真因是克隆 profile 外部卷未 FUSE 挂载。开机启动/同步重扫前请本地 mount 服务对模块空间执行 onUnlockUser/completeUnlockUser/maybeRemountVolumes 再扫描，只碰模块空间、不碰 999/主空间卷，失败如实写入同步结果。
- 存储/照片开关仍关不了修复：AppOp 关闭同时设置 per-package 与 per-uid 模式（uid 模式优先于包模式，MIUI 可能持有 allow 的 uid 模式），状态判断同时查 checkOperation 与 getUidMode。
- 备注刷新修复：改备注桌面闪但标题不更新、重建才生效。桌面备注读取取消缓存、ShortcutInfo 包名从启动 Intent 兜底解析（此前包名取不到导致备注查找落空只显示后缀），保存备注无条件重启桌面。
- 备注持久化：备注以模块登记目录 notes.properties 为准，管理器启动读回同步到本地缓存，旧备注自动迁移上行；刷机升级清管理器数据不再丢备注。

## 1.1.10
versionCode: 10110

- 媒体索引修复：真机证据确认 com.android.providers.media.module 未装进模块空间（User 998 installed=false、无媒体库目录），同步文件拷过去相册仍空。创建分身/创建空间/开机启动/同步媒体时把该系统包补装到登记模块空间（唯一系统应用例外，只允许此包名，不碰 999/主空间），装好后以目标空间身份全卷+DCIM/Pictures 重扫。
- 存储/照片开关关不掉修复：READ_EXTERNAL_STORAGE 与 READ_MEDIA_* 是父子拆分权限，单独撤销任一抛 IllegalStateException（真机已复现）。这两开关关闭时只关 AppOp MODE_IGNORED、不撤销运行时权限，打开时运行时+AppOp 成对开；状态判断结合 AppOp，存储/照片重叠状态如实联动显示。
- 备注同步修复：改备注桌面不闪（killProcess 静默失败）、显示「备注名.998」重复后缀。保存备注后改为 Binder 强停桌面+杀进程并验证 pid 变化、失败重试并明确提示；备注名不加空间后缀、无备注才加后缀且先剥已有后缀防重复；备注缓存戳含文件长度防同秒编辑读旧值。

## 1.1.9
versionCode: 10109

- 同步媒体重扫+反馈：文件已同步但分身相册仍空，真因是同步后只强停媒体提供者、从未真正重扫。本版改为以目标空间身份调用 MediaProvider 全卷扫描（覆盖已同步文件）并扫描 DCIM/Pictures；同步完成弹结果弹窗显示文件数/大小/失败数与重扫结果；同步命令超时由 180 秒放宽到 1800 秒。
- 权限开关关不掉修复：关闭时 AppOp 强制 MODE_IGNORED（此前 MODE_DEFAULT 在运行时权限仍授予时等效允许）；撤销异常不再吞、最终状态不对时明确报错；开关读回加防重入，不再自动重开；状态判断结合 AppOp。获取已安装应用/读取存储/照片视频/通知均可开可关。
- 搜索历史：998 木函内部数据目录正常可写（shared_prefs 持续更新），历史不保存与写外部存储被挡有关，而写权限补齐依赖「读取存储」关掉再打开、此前开关关不掉。修开关后重开一次「读取存储」即补齐 WRITE_EXTERNAL_STORAGE 与 OP_WRITE/LEGACY 成对授权。

## 1.1.8
versionCode: 10108

- 备注实时更新：保存/清除备注且变化时重启桌面进程刷新，桌面图标名称立即变备注名（桌面会闪一下），不再需要删分身重建。
- 媒体一键同步：空间管理新增「同步媒体」，主空间 DCIM+Pictures 增量同步到模块空间（单向、跳过已同步、不删分身独有文件），同步后触发媒体重扫，显示文件数/大小/失败数；拒绝 999/主空间为目标。解决模块空间媒体隔离、相册看不到主空间照片。
- 发通知黑屏修复：日志定位为模块分身通知触发 SystemUI 以分身用户身份创建自身 Context 失败（Own package not found）导致 SystemUI 崩溃进锁屏。本版在 SystemUI 进程把模块槽位的自身 Context 创建映射回主空间，fail-safe。
- 搜索历史不保存/外部存储写入：真机确认模块空间外部存储只有 Android 目录、WRITE_EXTERNAL_STORAGE 未授予且 AppOp 为 ignore。创建/开机启动空间时建齐 DCIM/Pictures/Download 等标准目录并修属主权限；「读取存储」开关补齐写权限与对应 AppOp。

## 1.1.7
versionCode: 10107

- 桌面名称区分修路径（第二轮）：真机确认 1.1.6 的 loadLabel Hook 不在桌面取标题路径上，桌面已有图标标题来自桌面数据库、应用抽屉来自 LauncherActivityInfo.getLabel()。本版 Hook 这两个确切入口并守卫数据库写回，模块槽位有备注显示备注名、无备注显示「原名·空间号」，fail-safe。
- 管理器权限第二层开关：真机确认 998 运行时权限已授予但 AppOps 层无 READ_MEDIA_* 允许记录（999 有），导致存储/照片给了仍读不到。本版每个权限开关成对设置 AppOps（通知/存储/照片视频音频/相机/麦克风/定位/通讯录/获取已安装应用），关闭恢复默认；通知开关状态以通知开关层为准，修正旧 targetSdk 应用误报关闭。
- 998 分身发通知黑屏进锁屏：日志只覆盖解锁后数秒、无分身应用崩溃记录，证据不足以定点修复，本版不盲改；通知本身可到达。需复现后抓取更完整日志再定位。

## 1.1.6
versionCode: 10106

- 修复删模块分身误伤系统分身 999：根源是安全核心组件（securitycore）被教认识模块槽位后，把删 998 分身当成双开移除、摘掉双开名单，重启对账时删掉 999 同包名分身（真机已复现）。本版 securitycore 与手机管家进程不再装身份 Hook；管理器删分身/删空间后自动复查 999 同名分身，异常明确报警。
- 最近任务显示模块分身：真机输出定位 998 任务在系统列表中但 mUserSetupComplete=false（999 为 true），桌面据此隐藏。创建/启动/开机启动模块空间时标记 user_setup_complete，与系统分身一致，覆盖全部槽位 998..900。更新后请在管理器停止并重新打开一次分身，新任务即显示。
- 桌面名称区分修路径：改 Hook ApplicationInfo/ActivityInfo.loadLabel（桌面实际调用的类），有备注显示备注名、无备注显示「原名·空间号」，防重复后缀；图标角标桌面自带，移除自加角标避免双角标。
- 删空间后免重启建分身：创建时自动跳过正在清理的空间编号顺延到下一个可用槽位，管理器提示实际空间。
- 管理器分发权限：分身行新增「权限」入口，可开关通知、获取已安装应用、读取存储、照片/视频、相机、麦克风、定位、通讯录，只改该模块空间，经 Binder 授权并读回状态；创建分身默认开通知，敏感权限不预授。绕开小米权限管理页不认新空间的问题。

## 1.1.5
versionCode: 10105

- 桌面分身区分：管理器备注名同步到模块 registry，桌面进程 Hook 图标名称——有备注显示备注名，无备注显示「原名·空间号」（如 木函·998，覆盖全部模块槽位 998..900）；图标加系统分身角标。全部 fail-safe，失败保留原显示，不拖垮桌面。
- 最近任务不显示模块分身：桌面收集包里缺桌面 APK（收集脚本 v1 未复制到 MiuiHomeT.apk），过滤点未定位，本版不盲 Hook 桌面；已修复收集脚本，拿到 APK 后定点修。期间用管理器「停止」退出后台。

## 1.1.4
versionCode: 10104

- 新增强制停止分身：模块分身不出现在最近任务里，无法手动划掉后台。分身应用列表每行新增「停止」按钮，空间管理每个空间新增「停止全部」，走 Binder 调用 IActivityManager.forceStopPackage（签名已按本机 ROM 核实），清后台任务和进程、不删数据；只停模块槽位里登记的分身应用，拒绝系统分身 999 和系统应用。

## 1.1.3
versionCode: 10103

- 管理器改版：新增「分身应用 / 全部应用 / 空间管理」三个标签。分身应用只列已建分身（应用名、备注名、空间号），可按空间筛选、按应用名/备注搜索，启动/备注/删除都在行内。
- 全部应用取消只显示前 100 个的上限，改为分批加载（每批 60 个），已建分身的应用排前面；应用名缓存，列表不卡。
- 新增删除空间：空间管理列出已创建的模块空间及每个空间的分身应用数；空空间可直接删除，有应用的空间强警告加二次确认，删除走已有 remove-space 后端（拒绝 999、校验所有权），删后备注一并清理。系统分身 999 不受影响。

## 1.1.2
versionCode: 10102

- 修复管理器「启动分身」报错：原启动路径在无主 Looper 的 root 进程里调用 ActivityThread.systemMain() 必崩。改为纯 Binder 调用 IActivityManager.startActivityAsUser（签名已按本机 ROM 核实），桌面图标启动不受影响。
- 管理器新增分身备注名：每个分身（应用+空间）可设置/修改/清除备注，列表优先显示备注名+原名+空间号，搜索可搜备注；备注只存管理器私有存储，不改系统应用名和桌面图标。
- 克隆 LSPosed/Magisk/KernelSU 等 Root 管理器类应用时弹强警告：真机克隆 LSPosed 管理器曾卡锁屏界面。

## 1.1.1
versionCode: 10101

- 修复澎湃 1.0 真机创建分身报「Cannot add more profiles of type CLONE」：原配额 Hook 只改 UserTypeDetails 的小 getter，真机上系统配额公式看到的仍是原值 1。改为同时 Hook 系统实际咨询的配额方法（getRemainingCreatableProfileCount、canAddMoreProfilesToUser、getMaxUsersOfTypePerParent），严格限定 CLONE 类型、父用户 0、上限 100；全局用户上限仅在已批准的模块创建线程内放行。配额回调加日志，失败不再静默。

## 1.1.0
versionCode: 10100

- HyperOS 1.0 测试版：仅适配小米 10 Pro（cmi，V816.0.9.0.TJACNXM，Android 13 / SDK 33），安装器严格校验机型、SDK 与指纹，不匹配直接拒绝。
- 核心多开保留 99 个模块槽位（998..900）加系统分身 999；不挂载原生库、不注入系统双开页面，管理器内列全部第三方应用创建/删除/启动分身。
- 创建/删除/启动走直接 Binder 接口，不依赖 pm/cmd shell 命令；带开机看门狗，上次开机未完成则下次自动禁用模块。
- 卸载不再要求删除双开账户，系统分身 999 数据不受本模块管理。

## 1.0.8
versionCode: 10008

- 修复了分身APP部分权限无法给予的bug
- 修复了授权登录回调异常的bug

## 1.0.7
versionCode: 10007

- 再次尝试优化规则，尝试适配更多机型

## 1.0.6
versionCode: 10006

- 尝试优化规则，尝试适配更多机型

## 1.0.5
versionCode: 10005

- 修复桌面动态扫描BUG。
- 修复打开时显示未激活BUG。
- 新增状态提示
- 移除 LSP 模块页面中过时的“已知问题”说明。

## 1.0.4
versionCode: 10004

- 新增Magisk模块与XP模块的动态扫描支持
- 新增挂载前的系统库检查
- 修复 Xiaomi 15 Ultra OS4.0.4.0.XOACNXM 安装失败的问题。
- 安装日志增加设备、系统、Root、LSPosed 和模块版本完整诊断。
- 迁移至 libxposed API 102，不再支持 legacy，升级后需重启。
- 应用内显示激活状态、框架版本和 API；模块简介动态显示运行状态或失败原因。

- 该版本存在非常多BUG，请不要使用

## 1.0.3
versionCode: 10003

- 移除安装器对 Hybrid Mount 的强制检查，可自由使用其他元模块。

## 1.0.2
versionCode: 10002

- 修复分身通知管理，并接入系统设置作用域。
- 修复分身搜索、权限管理及相关页面的跳转。

## 1.0.1
versionCode: 10001

- 安装时扫描当前 ROM，自动生成 Java 方法、资源和原生库的适配配置。
- 完善自动适配、安装步骤和设备反馈说明。

## 1.0.0
versionCode: 10000

- 发布 MiApp XSpace，统一模块 ID 与 Hook APK 包名。
- 在系统自带分身之外提供两个分身位置。
- 增加独立的模块关于页面。
