#!/system/bin/sh
MODDIR=${0%/*}
exec 9> "$MODDIR/service.lock"
/system/bin/flock -n 9 9>&9 || exit 0
# Wait for boot completion (bounded), then clear the watchdog marker.
count=0
until [ "$(/system/bin/getprop sys.boot_completed)" = 1 ]; do
  count=$((count + 1))
  [ "$count" -gt 180 ] && exit 0
  sleep 2
done
rm -f "$MODDIR/.boot-pending"
if [ -f "$MODDIR/disable" ] || [ -f "$MODDIR/remove" ]; then
  exit 0
fi
"$MODDIR/bin/miapp" status > "$MODDIR/status.log" 2>&1
"$MODDIR/bin/miapp" boot-spaces > "$MODDIR/boot-spaces.log" 2>&1
while [ -d "$MODDIR" ] && [ ! -f "$MODDIR/disable" ] && [ ! -f "$MODDIR/remove" ]; do
  /system/bin/timeout -k 2 12 "$MODDIR/bin/miapp" health "$MODDIR" > "$MODDIR/health.log" 2>&1
  sleep 60
done
