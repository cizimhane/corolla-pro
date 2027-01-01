#!/bin/bash
# Android 12, 1280x720, 160 dpi sanal ekranda uctan uca deneme.
set -u
P=com.corollapro.tani; O=cikti; mkdir -p $O; S=$O/sanal.txt; : > $S
HATA=0
bak() { if eval "$2"; then echo "GECTI  $1" | tee -a $S; else echo "KALDI  $1" | tee -a $S; HATA=1; fi; }
cek() { adb exec-out screencap -p > $O/$1.png; }
oku() { adb shell "run-as $P sh -c 'cat files/kayit/olay.jsonl 2>/dev/null; for f in files/bekleyen/*olay*.gz; do gzip -dc \$f 2>/dev/null; done'" > $O/olay.txt; }
adb root; sleep 3; adb wait-for-device
adb shell wm size 1280x720; adb shell wm density 160; adb shell settings put system accelerometer_rotation 0
adb shell settings put global policy_control immersive.full=* ; sleep 3
adb install -r apk/*.apk
adb shell am start -W -n $P/.AnaEkran | tee -a $S; sleep 8; cek 1-kurulum
bak "servis on planda calisiyor" "adb shell dumpsys activity services $P | grep -q 'isForeground=true'"
adb shell appops set $P GET_USAGE_STATS allow
adb shell dumpsys deviceidle whitelist +$P
adb shell pm grant $P android.permission.ACCESS_FINE_LOCATION
adb shell pm grant $P android.permission.READ_LOGS
sleep 2
adb shell am force-stop $P; sleep 1
adb shell am start -W -n $P/.AnaEkran | tee -a $S; sleep 6; cek 2-github
adb shell input tap 535 490; sleep 2; cek 3-test
# ZLink yayinini taklit et
adb shell am broadcast -a com.zjinnova.zlink --es status CONNECTED --es phoneMode carplay_wireless >/dev/null; sleep 3; cek 4-baglandi
adb shell am broadcast -a com.zjinnova.zlink --es status DISCONNECT >/dev/null; sleep 2; cek 5-koptu
adb shell am start -n $P/.AnaEkran -f 0x10008000 --es ornekKod 1 >/dev/null; sleep 3; cek 6-kod
# Kontak kapanisini taklit et: surec oldurulur, acilis yayini gelir
adb shell am kill $P; adb shell input keyevent HOME; sleep 2; adb shell "kill -9 \$(pidof $P)"; sleep 2
adb shell am broadcast -a android.intent.action.BOOT_COMPLETED -p $P >/dev/null; sleep 8
bak "acilis yayiniyla servis geri geliyor" "adb shell dumpsys activity services $P | grep -q 'isForeground=true'"
sleep 25; oku
bak "kontak basladi kaydi" "grep -q kontak_basladi $O/olay.txt"
bak "zlink yayini kaydi" "grep -q 'status=CONNECTED' $O/olay.txt"
bak "on plan kaydi" "grep -q on_plan $O/olay.txt"
bak "ag kaydi" "grep -q ag_durum $O/olay.txt"
bak "olcum kaydi" "grep -q olcum $O/olay.txt"
bak "sistem kaydi" "adb shell run-as $P ls -l files/kayit/sistem.txt | tee -a $S | grep -q sistem"
bak "cihaz kunyesi" "adb shell run-as $P ls files/bekleyen | tee -a $S | grep -q cihaz"
bak "cokme yok" "! adb logcat -d -b crash | grep -q $P"
adb shell "run-as $P sh -c 'gzip -dc files/bekleyen/*cihaz*.gz'" > $O/cihaz.txt
adb logcat -d -b crash > $O/cokme.txt
adb shell dumpsys meminfo $P | grep -E 'TOTAL( PSS)?:' | tee -a $S
exit $HATA
