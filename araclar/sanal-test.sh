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
adb shell dumpsys deviceidle whitelist +$P
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell pm grant $P android.permission.READ_LOGS
adb shell pm grant $P android.permission.WRITE_SECURE_SETTINGS
adb shell cmd package set-home-activity $P/.AnaSayfa | tee -a $S
sleep 2
# Uretici servisi gibi zorla kapat; ana ekran kendiliginden donmeli
adb shell am force-stop $P; sleep 1; adb shell input keyevent HOME; sleep 7
bak "zorla kapatilinca ana ekran ve servis donuyor" "adb shell dumpsys activity services $P | grep -q 'isForeground=true'"
cek 2-anasayfa-gece-gunduz
bak "ana sayfa gorunuyor" "ekranda 'CarPlay.i aç|Bağlanıyor|CarPlay.e geç'"
# Hata penceresi gizleme
bak "hata pencereleri gizlendi" "[ \"\$(adb shell settings get global hide_error_dialogs | tr -d '\\r')\" = 1 ]"
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 3
for i in 1 2 3; do adb shell am crash com.android.settings; sleep 2; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 2; done
bak "coken uygulama pencere acmiyor" "! adb shell dumpsys window windows | grep -q 'Application Error'"
# Kontak basinda Wi-Fi kapatma
adb shell svc wifi enable; sleep 5
adb shell am force-stop $P; adb shell run-as $P rm -f shared_prefs/durum.xml; adb shell input keyevent HOME; sleep 8
bak "kontakta wifi kapaniyor" "adb shell settings get global wifi_on | grep -q 0"
adb shell am start -W -n $P/.AnaEkran | tee -a $S; sleep 4; dokun Atla; sleep 2; cek 3-karne
adb shell svc data disable; adb shell svc wifi disable; sleep 4; dokun "Güncelle"; sleep 30; cek 3b-internet
bak "guncelle dugmesi internete kendisi baglaniyor" "! ekranda 'ulaşılamadı|denetlenemedi'"
bak "is bitince wifi kapaniyor" "adb shell settings get global wifi_on | grep -q 0"
adb shell svc data enable
# ZLink yayinini taklit et
adb shell am broadcast -a com.zjinnova.zlink --es status CONNECTED --es phoneMode carplay_wireless >/dev/null; sleep 3; adb shell input keyevent HOME; sleep 2; cek 4-baglandi; adb shell am start -n $P/.AnaEkran >/dev/null; sleep 2; bak 'ekran baglantiyi gosteriyor' "ekranda 'saniyede bağlandı'"
adb shell am broadcast -a com.zjinnova.zlink --es status DISCONNECT >/dev/null; sleep 2; cek 5-koptu; bak 'ekran kopmayi gosteriyor' "ekranda '1 kez koptu'"
adb shell am start -f 0x10008000 -n $P/.AnaEkran --es ornekKod 1 >/dev/null; sleep 3; cek 6-kod
# Internetten CarPlay'e ve CarPlay'den internete tek dokunusla gecis
adb shell svc wifi enable; sleep 9; adb shell input keyevent HOME; sleep 3; cek 5g-internette
dokun "CarPlay'e geç"; sleep 7; cek 5h-gecis
adb shell am broadcast -a com.zjinnova.zlink --es status ACTION_ZJ_PHONEFOUND --es phoneMode carplay_wireless >/dev/null; sleep 1
adb shell am broadcast -a com.zjinnova.zlink --es status CONNECTED --es phoneMode carplay_wireless >/dev/null; sleep 3; oku
grep -E 'gecis_|bt_modul' $O/olay.txt | tee -a $S
bak "tek dokunusla carplaye gecis" "grep gecis_carplay $O/olay.txt | grep '\"deneme\":1' | grep -q '\"oldu\":true'"
bak "gecis wifi kapatiyor" "adb shell settings get global wifi_on | grep -q 0"
adb shell am broadcast -a com.zjinnova.zlink --es status DISCONNECT >/dev/null; sleep 1
dokun "İnternet"; sleep 14; oku; grep gecis_internet $O/olay.txt | tee -a $S
bak "tek dokunusla internete gecis" "grep gecis_internet $O/olay.txt | grep -q '\"oldu\":true'"
dokun Görünüm; sleep 3; cek 6a-gorunum
bak "esli telefon listesi" "ekranda 'Deneme iPhone'"
dokun Ufuk; sleep 1; adb shell input keyevent HOME; sleep 2; cek 6b-ufuk-gece
adb shell svc wifi disable; sleep 2
dokun Görünüm; sleep 2; dokun Far; sleep 1; adb shell input keyevent HOME; sleep 2; cek 6c-far-gece
dokun Görünüm; sleep 2; dokun Stüdyo; sleep 1
# Baglanti ekrani: yalnizca baglanirken, geri viteste ve aramada asla
adb shell appops set $P SYSTEM_ALERT_WINDOW allow; adb shell setprop sys.reverse.exit 1
yay() { adb shell am broadcast -a com.zjinnova.zlink --es status $1 --es phoneMode carplay_wireless >/dev/null; }
perdevar() { adb shell dumpsys window windows | grep -q CorollaPerde; }
zon() { adb shell "log -p i -t wm_set_resumed_activity '[0,com.zjinnova.zlink/com.zjinnova.android.zlink.features.main.MainActivity,deneme]'"; }
geri() { adb shell "log -p i -t zj 'SystemEventsBroadcastReceiver: action=com.zjinnova.zlink.action.BACKCAR_$1'"; }
zon; yay ACTION_ZJ_PHONEFOUND; sleep 2; cek 7a-perde
bak "baglanirken sade ekran cikiyor" "perdevar"
geri START; sleep 1.5; bak "geri viteste kalkiyor" "! perdevar"
yay ACTION_ZJ_PHONEFOUND; sleep 1.5; bak "geri vitesteyken hic cikmiyor" "! perdevar"
geri STOP; yay ACTION_ZJ_PHONEFOUND; sleep 1.5; bak "geri vitesten sonra donuyor" "perdevar"
yay PHONE_RING_ON; sleep 1; bak "arama gelince kalkiyor" "! perdevar"
yay PHONE_RING_OFF; yay ACTION_ZJ_PHONEFOUND; sleep 1.5; adb shell setprop sys.reverse.exit 0; sleep 1; bak "ikinci geri vites isaretiyle kalkiyor" "! perdevar"
adb shell setprop sys.reverse.exit 1; yay ACTION_ZJ_PHONEFOUND; sleep 1.5; yay CONNECTED; sleep 2; bak "carplay gelince kalkiyor" "! perdevar"
yay DISCONNECT; oku; grep -E '"perde"|geri_vites' $O/olay.txt | tee -a $S
adb shell "log -p i -t wm_set_resumed_activity '[0,$P/.AnaSayfa,deneme]'"; sleep 1
# Radyo: acilir, kanal degisir, sayfadan cikinca calmaya devam eder
adb shell input keyevent HOME; sleep 1; dokun Radyo; sleep 3; cek 7b-radyo
bak "radyo sayfasi aciliyor" "ekranda 'Kanallarım'"
dokun "102.2"; sleep 2; cek 7c-radyo-kanal
adb shell input keyevent HOME; sleep 3; cek 7d-radyo-arkada
bak "sayfadan cikinca radyo suruyor" "ekranda '102.2' && ! adb logcat -d -s SahteModul | grep -q '40465,192,129'"
dokun "Sonraki şarkı"; sleep 2; bak "ana ekran dugmesi kanal degistiriyor" "ekranda '88.8'"
yay MAIN_AUDIO_START; sleep 1; bak "carplay muzigi baslayinca radyo birakiyor" "! ekranda '88.8'"
yay MAIN_AUDIO_STOP
# Yansitma: ilk seferde anlatan sayfa
dokun Yansıt; sleep 2; bak "ilk yansitmada ogretme sayfasi" "ekranda 'bir kez göster'"
dokun Başla; sleep 4; bak "yardimci yalnizca istenince aciliyor" "adb shell settings get secure enabled_accessibility_services | grep -q YansitmaYardimci"
adb shell settings delete secure enabled_accessibility_services >/dev/null
# Aractaki durum: baska uygulama ekranin agini acik tutarken internet dugmesi
adb shell input keyevent HOME; adb shell svc wifi disable; sleep 2
adb shell cmd wifi start-softap Deneme open 2>&1 | tail -1 | tee -a $S; sleep 4
if adb shell dumpsys wifi | grep -qE 'mWifiApState: ?13|WIFI_AP_STATE_ENABLED|curState=StartedState'; then
  oku; N=$(grep -c wifi_ac $O/olay.txt); dokun "İnternet"; sleep 8; cek 7e-ag-acikken; oku; grep wifi_ac $O/olay.txt | tail -1 | tee -a $S
  adb logcat -d | grep -iE "only Settings can toggle|SoftAp" | tail -3 | cut -c1-200 | tee -a $S
  adb shell dumpsys window windows | grep -E "mCurrentFocus|mFocusedApp" | tee -a $S
else echo "BILGI sanal cihaz ag paylasimini acamadi, bu deneme atlandi" | tee -a $S; fi
adb shell cmd wifi stop-softap >/dev/null 2>&1; sleep 2; adb shell svc wifi disable
adb shell am force-stop $P; sleep 1; adb shell input keyevent HOME; sleep 6
# Yanlis kip uyarisi ve uygulama listesi
adb shell input keyevent HOME; adb shell am broadcast -a com.zjinnova.zlink --es status LINK_TYPE_CHANGE --es phoneMode mirror >/dev/null; sleep 2; cek 5b-kip-uyarisi
bak "yanlis kip uyarisi" "ekranda 'yansıtma kipinde'"
dokun Uygulamalar; sleep 4; cek 5c-uygulamalar
adb shell input keyevent HOME; sleep 1; adb shell su 0 date 010110002027.00; sleep 3; adb shell am broadcast -a com.zjinnova.zlink --es status LINK_TYPE_CHANGE --es phoneMode carplay_wireless >/dev/null; sleep 2; cek 5e-gunduz
dokun Görünüm; sleep 2; dokun Ufuk; sleep 1; adb shell input keyevent HOME; sleep 2; cek 6d-ufuk-gunduz
dokun Görünüm; sleep 2; dokun Far; sleep 1; adb shell input keyevent HOME; sleep 2; cek 6e-far-gunduz
# Kontak kapanisini taklit et: surec oldurulur, acilis yayini gelir
adb shell am kill $P; adb shell input keyevent HOME; sleep 2; adb shell "kill -9 \$(pidof $P)"; sleep 2
adb shell am broadcast -a android.intent.action.BOOT_COMPLETED -p $P >/dev/null; sleep 8
bak "acilis yayiniyla servis geri geliyor" "adb shell dumpsys activity services $P | grep -q 'isForeground=true'"
sleep 25; oku
bak "kontak basladi kaydi" "grep -q kontak_basladi $O/olay.txt"
bak "zlink yayini kaydi" "grep 'status=CONNECTED' $O/olay.txt | grep -q 'phoneMode=carplay_wireless'"
bak "on plan kaydi" "grep -q on_plan $O/olay.txt"
bak "bekci kaydi" "grep -q bekci_wifi $O/olay.txt"
bak "kontakta zlink acma denemesi" "grep -q carplay_oto $O/olay.txt"
bak "olcum kaydi" "grep -q olcum $O/olay.txt"
bak "sistem kaydi" "adb shell run-as $P ls -l files/kayit/sistem.txt | tee -a $S | grep -q sistem"
bak "cihaz kunyesi" "adb shell run-as $P ls files/bekleyen | tee -a $S | grep -q cihaz"
bak "cokme yok" "! adb logcat -d -b crash | grep -q $P"
adb shell "run-as $P sh -c 'gzip -dc files/bekleyen/*cihaz*.gz'" > $O/cihaz.txt
adb logcat -d -b crash > $O/cokme.txt
adb shell dumpsys meminfo $P | grep -E 'TOTAL( PSS)?:' | tee -a $S

# Yayinlanan (imzali) surum: eskisini kur, uygulama icinden guncelle
if [ -f araclar/eski-surum.txt ]; then
  adb uninstall $P >/dev/null; adb shell svc wifi enable; sleep 12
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
  for i in 1 2 3 4 5; do dokun Atla; sleep 1; done; dokun "GitHub'a bağlan"; sleep 8
  bak 'github kodu aliniyor' "ekranda '[A-Z0-9]{4}-[A-Z0-9]{4}'"
fi
rm -f $O/u.xml
exit $HATA
