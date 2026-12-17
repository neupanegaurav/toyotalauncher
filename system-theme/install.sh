#!/bin/sh
# Installs the C-HR system theme overlay (root adb required), then reboots.
#
# /product and /vendor on this unit are full, so /product/overlay is created as a symlink
# (it uses the one free inode on /product) pointing at /data/chr-overlay, where the APK lives.
# Usage: sh install.sh <device>   e.g. sh install.sh 192.168.68.72:5555
set -e
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"; D="$1"
export MSYS_NO_PATHCONV=1
"$ADB" -s "$D" shell 'mkdir -p /data/chr-overlay && chmod 755 /data/chr-overlay'
"$ADB" -s "$D" push out/CarLauncherTheme.apk /data/chr-overlay/CarLauncherTheme.apk
"$ADB" -s "$D" shell '
chmod 644 /data/chr-overlay/CarLauncherTheme.apk
chcon -R u:object_r:system_file:s0 /data/chr-overlay
if [ ! -L /product/overlay ]; then
  blockdev --setrw /dev/block/mapper/product
  mount -o remount,rw /product
  ln -s /data/chr-overlay /product/overlay; rc=$?
  sync; mount -o remount,ro /product
  [ $rc -eq 0 ] || exit 1
fi
ls -l /product/overlay /product/overlay/
reboot'
