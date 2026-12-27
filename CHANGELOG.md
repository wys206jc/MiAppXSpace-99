# 更新日志

最新版本放在最前面。发布新版本时，在顶部增加版本段落，同时提高版本号和 versionCode；更新内容使用 Markdown 编写，小节标题使用三级标题。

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
