#!/bin/sh
# Removes the C-HR system theme overlay and its symlink (root adb required), then reboots.
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"; D="$1"
"$ADB" -s "$D" shell '
# static overlay: removing the file is the off switch
blockdev --setrw /dev/block/mapper/product; mount -o remount,rw /product
rm -f /product/overlay
sync; mount -o remount,ro /product
rm -rf /data/chr-overlay
reboot'
