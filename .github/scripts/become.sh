#!/usr/bin/env bash
# Gives a running emulator the limits of a phone: size density letters heap low buttons
set -euo pipefail
size=$1 density=$2 letters=$3 heap=$4 low=$5 buttons=$6
A="adb -s emulator-5554"
booted() { for _ in $(seq 1 150); do
  if [ "$(timeout 5s $A shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; then return 0; fi; sleep 2; done; return 1; }
again() { for attempt in 1 2 3 4 5; do "$@" && return 0; sleep 3; $A wait-for-device; done; return 1; }
$A wait-for-device; booted
again $A root; $A wait-for-device
# Android reads how much memory it has, and how much an app may use, when it starts.
$A shell "stop; setprop sys.boot_completed 0; setprop dalvik.vm.heapsize ${heap}m; setprop dalvik.vm.heapgrowthlimit $((heap / 2))m; $([ "$low" = true ] && echo 'setprop ro.config.low_ram true;') start"
booted
again $A unroot; $A wait-for-device; booted; sleep 20
$A shell wm size "$size"; $A shell wm density "$density"; $A shell settings put system font_scale "$letters"
if [ "$buttons" = true ]; then $A shell cmd overlay enable com.android.internal.systemui.navbar.threebutton || true; fi
sleep 15
echo "Android $($A shell getprop ro.build.version.release), $($A shell getprop ro.product.cpu.abilist), little memory: $($A shell getprop ro.config.low_ram), heap $($A shell getprop dalvik.vm.heapsize), $($A shell wm size | tail -1), $($A shell wm density | tail -1), letters $letters"
$A shell head -2 /proc/meminfo
