#!/system/bin/sh
# OS1: no native overlay is ever mounted. Boot watchdog: service.sh removes
# .boot-pending only after sys.boot_completed=1. If the marker is still here
# at post-fs-data, the previous boot never completed, so disable the module
# for this boot instead of risking a boot loop. Re-enable in Magisk manually.
MODDIR=${0%/*}
touch "$MODDIR/skip_mount" 2>/dev/null
if [ -f "$MODDIR/.boot-pending" ]; then
  previous=$(cat "$MODDIR/.boot-pending" 2>/dev/null)
  current=$(cat /proc/sys/kernel/random/boot_id 2>/dev/null)
  if [ -n "$previous" ] && [ "$previous" != "$current" ]; then
    touch "$MODDIR/disable"
    echo "$(date '+%Y-%m-%d %H:%M:%S') watchdog: previous boot ($previous) did not complete; module disabled for safety" >> "$MODDIR/watchdog.log"
  fi
fi
cat /proc/sys/kernel/random/boot_id > "$MODDIR/.boot-pending" 2>/dev/null
exit 0
