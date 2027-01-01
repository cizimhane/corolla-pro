#!/bin/bash
# Android 12, 1280x720, 160 dpi sanal ekranda uctan uca deneme.
set -u
P=com.corollapro.tani; O=cikti; mkdir -p $O; S=$O/sanal.txt; : > $S
HATA=0
bak() { if eval "$2"; then echo "GECTI  $1" | tee -a $S; else echo "KALDI  $1" | tee -a $S; HATA=1; fi; }
cek() { adb exec-out screencap -p > $O/$1.png; }
oku() { adb shell "run-as $P sh -c 'cat files/kayit/olay.jsonl 2>/dev/null; for f in files/bekleyen/*olay*.gz; do gzip -dc \$f 2>/dev/null; done'" > $O/olay.txt; }
dokun() {
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > $O/u.xml
  local k; k=$(python3 - "$1" <<'P'
import re,sys
import xml.etree.ElementTree as E
for n in E.parse('cikti/u.xml').getroot().iter('node'):
    if (n.get('text') or '').lower()==sys.argv[1].lower() or (n.get('content-desc') or '').lower()==sys.argv[1].lower():
        a=list(map(int,re.findall(r'\d+',n.get('bounds')))); print((a[0]+a[2])//2,(a[1]+a[3])//2); break
P
); if [ -z "$k" ]; then echo "bulunamadi: $1" | tee -a $S; return 1; fi; adb shell input tap $k; }
ekranda() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml | grep -qE "$1"; }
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
dokun Atla; sleep 2; cek 3-test
# ZLink yayinini taklit et
adb shell am broadcast -a com.zjinnova.zlink --es status CONNECTED --es phoneMode carplay_wireless >/dev/null; sleep 3; cek 4-baglandi; bak 'ekran baglantiyi gosteriyor' "ekranda 'saniyede bağlandı'"
adb shell am broadcast -a com.zjinnova.zlink --es status DISCONNECT >/dev/null; sleep 2; cek 5-koptu; bak 'ekran kopmayi gosteriyor' "ekranda '1 kez koptu'"
adb shell am start -f 0x10008000 -n $P/.AnaEkran --es ornekKod 1 >/dev/null; sleep 3; cek 6-kod
# Kontak kapanisini taklit et: surec oldurulur, acilis yayini gelir
adb shell am kill $P; adb shell input keyevent HOME; sleep 2; adb shell "kill -9 \$(pidof $P)"; sleep 2
adb shell am broadcast -a android.intent.action.BOOT_COMPLETED -p $P >/dev/null; sleep 8
bak "acilis yayiniyla servis geri geliyor" "adb shell dumpsys activity services $P | grep -q 'isForeground=true'"
sleep 25; oku
bak "kontak basladi kaydi" "grep -q kontak_basladi $O/olay.txt"
bak "zlink yayini kaydi" "grep 'status=CONNECTED' $O/olay.txt | grep -q 'phoneMode=carplay_wireless'"
bak "on plan kaydi" "grep -q on_plan $O/olay.txt"
bak "ag kaydi" "grep -q ag_durum $O/olay.txt"
bak "olcum kaydi" "grep -q olcum $O/olay.txt"
bak "sistem kaydi" "adb shell run-as $P ls -l files/kayit/sistem.txt | tee -a $S | grep -q sistem"
bak "cihaz kunyesi" "adb shell run-as $P ls files/bekleyen | tee -a $S | grep -q cihaz"
bak "cokme yok" "! adb logcat -d -b crash | grep -q $P"
adb shell "run-as $P sh -c 'gzip -dc files/bekleyen/*cihaz*.gz'" > $O/cihaz.txt
adb logcat -d -b crash > $O/cokme.txt
adb shell dumpsys meminfo $P | grep -E 'TOTAL( PSS)?:' | tee -a $S

# Yayinlanan (imzali) surum: eskisini kur, uygulama icinden guncelle
if [ -f araclar/eski-surum.txt ]; then
  adb uninstall $P >/dev/null
  curl -fsSL "$(cat araclar/eski-surum.txt)" -o eski.apk && adb install eski.apk
  adb shell appops set $P REQUEST_INSTALL_PACKAGES allow
  adb shell am start -W -n $P/.AnaEkran >/dev/null; sleep 6
  E=$(adb shell dumpsys package $P | grep -m1 versionName)
  dokun "Güncelle"; sleep 6; cek 7-guncelle; dokun "Yükle"; sleep 12; cek 8-yukle
  dokun Update || dokun Install; sleep 15; cek 9-yuklendi
  Y=$(adb shell dumpsys package $P | grep -m1 versionName); echo "$E -> $Y" | tee -a $S
  bak "imzali surum kendini guncelliyor" "[ \"$E\" != \"$Y\" ]"
  adb shell am start -W -n $P/.AnaEkran >/dev/null; sleep 5
  bak "guncel imzali surum calisiyor" "adb shell dumpsys activity services $P | grep -q 'isForeground=true'"
  bak "imzali surumde cokme yok" "! adb logcat -d -b crash | grep -q $P"
  # Gercek GitHub kodu alinabiliyor mu (kod goruntuye ve kayda yazilmaz)
  for i in 1 2 3 4; do dokun Atla; sleep 1; done; dokun "GitHub'a bağlan"; sleep 8
  bak 'github kodu aliniyor' "ekranda '[A-Z0-9]{4}-[A-Z0-9]{4}'"
fi
rm -f $O/u.xml
exit $HATA
