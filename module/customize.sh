#!/system/bin/sh
# MiApp XSpace OS1 test build installer.
# Hard gate first: exactly one verified device/ROM. Nothing on the system is
# touched before every check passes.
. "$MODPATH/install-diagnostics.sh"
miapp_environment
[ "$BOOTMODE" = true ] || miapp_abort "请在 Magisk 管理器中安装，不要在 recovery 里刷。"
[ "$ARCH" = arm64 ] || miapp_abort "仅支持 arm64。"
[ "$API" = 33 ] || miapp_abort "这是 HyperOS 1.0（Android 13 / SDK 33）专用包，当前 SDK=$API，拒绝安装。"
miapp_device=$(getprop ro.product.device)
[ "$miapp_device" = cmi ] || miapp_abort "这是小米 10 Pro（cmi）专用包，当前机型代号=$miapp_device，拒绝安装。"
miapp_fingerprint=$(getprop ro.build.fingerprint)
case "$miapp_fingerprint" in
  *V816.0.9.0.TJACNXM*) ;;
  *) miapp_abort "系统版本不匹配：需要 V816.0.9.0.TJACNXM，当前指纹=$miapp_fingerprint，拒绝安装。" ;;
esac
[ -d /data/adb/modules/zygisk_lsposed ] || miapp_abort "请先安装并启用 LSPosed。"
[ ! -f /data/adb/modules/zygisk_lsposed/disable ] || miapp_abort "LSPosed 处于禁用状态。"
[ ! -f /data/adb/modules/zygisk_lsposed/remove ] || miapp_abort "LSPosed 已安排卸载，请先取消卸载。"

. "$MODPATH/upgrade.sh"
DATA_DIR=$(miapp_registry_dir /data/system)
miapp_print "- HyperOS 1.0 测试版：不挂载原生库，不注入系统双开页面。"
miapp_print "- 保留 99 个模块槽位（998..900）；系统分身 999 由系统双开管理，本模块不创建、不删除、不动它的数据。"
miapp_print "- 模块上游开源地址: https://github.com/isxlan0/MiAppRepeatedlyPass（99 槽 fork: Rikka06/MiAppXSpace-99）"

set_perm_recursive "$MODPATH" 0 0 0755 0644
for script in customize.sh install-diagnostics.sh post-fs-data.sh status-description.sh service.sh action.sh uninstall.sh bin/miapp; do
  set_perm "$MODPATH/$script" 0 0 0755
done
# Never mount anything on OS1.
touch "$MODPATH/skip_mount"
set_perm "$MODPATH/skip_mount" 0 0 0644
rm -f "$MODPATH/.boot-pending"
mkdir -p "$DATA_DIR"
chown 0:1000 "$DATA_DIR"
chmod 0770 "$DATA_DIR"
touch "$DATA_DIR/profile-control.lock"
chown 0:1000 "$DATA_DIR/profile-control.lock"
chmod 0660 "$DATA_DIR/profile-control.lock"
/system/bin/restorecon "$DATA_DIR" 2>/dev/null

miapp_print "- 安装管理器/Hook 组件（bridge.apk）。"
install_output=$(/system/bin/pm install -r --user 0 "$MODPATH/bridge.apk" 2>&1)
case "$install_output" in
  *Success*) miapp_print "- Hook 组件安装成功。" ;;
  *)
    miapp_print "- pm install 失败，尝试备用方式：$install_output"
    cp "$MODPATH/bridge.apk" /data/local/tmp/miapp-bridge.apk
    chmod 0644 /data/local/tmp/miapp-bridge.apk
    install_output=$(/system/bin/cmd package install -r --user 0 /data/local/tmp/miapp-bridge.apk 2>&1)
    rm -f /data/local/tmp/miapp-bridge.apk
    case "$install_output" in
      *Success*) miapp_print "- Hook 组件备用安装成功。" ;;
      *) miapp_abort "Hook 组件安装失败：$install_output（若提示签名不一致，请先卸载旧版 MiApp XSpace APK 再装；不要动系统双开。）" ;;
    esac
    ;;
esac

miapp_print "- 需要支持 libxposed API 102 的 LSPosed。"
miapp_print "- 重启前先在 LSPosed 启用 io.github.isxlan0.miappxspace，作用域勾选：系统框架、系统桌面、安全核心组件、手机管家、系统界面、设置。"
miapp_print "- 重启后打开 MiApp XSpace 管理器，第一次只建 1 个分身（建议酷安）验证，再逐步多开。"
miapp_print "- 卸载顺序：管理器里逐个删模块分身 → LSPosed 禁用本模块 → 重启 → Magisk 卸载模块。全程不要动系统双开开关，不要删除双开账户。"
miapp_print "- 本次安装日志：/data/adb/modules/${MODPATH##*/}/install.log（重启后）"
