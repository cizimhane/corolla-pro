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
adb shell wm size 1280x816; adb shell wm density 160; adb shell settings put system accelerometer_rotation 0
sleep 3
# Sanal cihazin 96 px alt cubugu cikinca uygulamaya aractaki gibi 1280x720 kalir.
adb install -r apk/*.apk
adb shell am start -W -n $P/.AnaSayfa | tee -a $S; sleep 8; cek 1-izinler
bak "ilk acilista izin listesi" "ekranda 'izin eksik'"
bak "servis on planda calisiyor" "adb shell dumpsys activity services $P | grep -q 'isForeground=true'"
adb shell dumpsys deviceidle whitelist +$P
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell pm grant $P android.permission.READ_LOGS
adb shell pm grant $P android.permission.ACCESS_FINE_LOCATION; adb shell pm grant $P android.permission.ACCESS_COARSE_LOCATION
adb shell pm grant $P android.permission.WRITE_SECURE_SETTINGS
adb shell cmd package set-home-activity $P/.AnaSayfa | tee -a $S
sleep 2
# Uretici servisi gibi zorla kapat; ana ekran kendiliginden donmeli
adb shell am force-stop $P; sleep 1; adb shell input keyevent HOME; sleep 7
bak "zorla kapatilinca ana ekran ve servis donuyor" "adb shell dumpsys activity services $P | grep -q 'isForeground=true'"
cek 2-anasayfa-gece-gunduz
bak "ana sayfa gorunuyor" "ekranda 'CarPlay' && ekranda 'Uygulamalar'"
# Acilis: yeni kontakta farlar yanarak gelir, kendiliginden kapanir, ayni kontakta bir daha cikmaz
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 6
adb shell am force-stop $P; adb shell run-as $P rm -f shared_prefs/durum.xml; adb shell "run-as $P sed -i '/acilis/d' shared_prefs/tercih.xml"
adb shell setprop sys.reverse.exit 1
adb shell "screenrecord --time-limit 9 /sdcard/acilis.mp4" & sleep 1
adb shell am start -n $P/.AnaSayfa >/dev/null; sleep 10; adb pull /sdcard/acilis.mp4 $O/acilis.mp4 >/dev/null
bak "acilis bir kez isaretlendi" "adb shell run-as $P cat shared_prefs/tercih.xml | grep -q acilisUyku"
bak "acilis kapaniyor ve ana ekran kullaniliyor" "dokun Sürüş && sleep 2 && ekranda 'km/sa|Konum'"
adb shell input keyevent HOME; sleep 2
if [ ! -f araclar/kisa ]; then
# Hata penceresi gizleme
bak "hata pencereleri gizlendi" "[ \"\$(adb shell settings get global hide_error_dialogs | tr -d '\\r')\" = 1 ]"
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 3
for i in 1 2 3; do adb shell am crash com.android.settings; sleep 2; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 2; done
bak "coken uygulama pencere acmiyor" "! adb shell dumpsys window windows | grep -q 'Application Error'"
# Kontak basinda Wi-Fi kapatma
adb shell svc wifi enable; sleep 5
adb shell am force-stop $P; adb shell run-as $P rm -f shared_prefs/durum.xml
adb shell input keyevent HOME; sleep 8
bak "kontakta wifi kapaniyor" "adb shell settings get global wifi_on | grep -q 0"
adb shell am start -W -n $P/.AnaEkran | tee -a $S; sleep 4; cek 3-baglanti
bak "eski kisayol baglanti bolumune aciliyor" "ekranda 'öncelik ver'"
adb shell svc data disable; adb shell svc wifi disable; sleep 4; dokun "Güncelleme"; sleep 1; dokun "Güncelle"; sleep 32; cek 3b-guncelleme
bak "guncelle dugmesi internete kendisi baglaniyor" "ekranda 'son sürümü kullanıyorsun|hazır'"
bak "is bitince wifi kapaniyor" "adb shell settings get global wifi_on | grep -q 0"
# ZLink yayinini taklit et
adb shell am broadcast -a com.zjinnova.zlink --es status CONNECTED --es phoneMode carplay_wireless >/dev/null; sleep 3; adb shell input keyevent HOME; sleep 2; cek 4-baglandi; bak 'ekran baglantiyi gosteriyor' "ekranda '\"Bağlı\"'"
olc() { adb shell "log -p i -t z-link '$1'"; }
olc "[AirPlay] Audio Latency Offset 44100, Sender 44100, Relative 0"; olc "[AirPlayReceiverSessionScreen] Late frame (244 ms, 1 total late frames): ab"
sleep 70; adb shell am start -n $P/.AnaEkran >/dev/null; sleep 3; cek 4b-surus
bak 'surus olcumu gorunuyor' "ekranda '1,0 sn' && ekranda '1 kez'"
bak 'carplay acikken hafif kayit' "adb shell ps -A -o ARGS | grep logcat | grep -q 'am_crash:I'"
adb shell am broadcast -a com.zjinnova.zlink --es status DISCONNECT >/dev/null; sleep 2; adb shell input keyevent HOME; sleep 1; cek 5-koptu; bak 'ekran kopmayi gosteriyor' "ekranda 'bağlı değil'"
adb shell svc wifi disable; sleep 14; oku; bak 'yolda kopan carplay kendisi yeniden deniyor' "grep -q yeniden_baglan $O/olay.txt"; adb shell svc data enable
adb shell am start -f 0x10008000 -n $P/.AnaSayfa --es ornekKod 1 >/dev/null; sleep 3; cek 6-kod; dokun Vazgeç; sleep 1
# Internetten CarPlay'e ve CarPlay'den internete tek dokunusla gecis
adb shell svc wifi enable; sleep 9; adb shell input keyevent HOME; sleep 3; cek 5g-internette
dokun "CarPlay"; sleep 7; cek 5h-gecis
adb shell am broadcast -a com.zjinnova.zlink --es status ACTION_ZJ_PHONEFOUND --es phoneMode carplay_wireless >/dev/null; sleep 1
adb shell am broadcast -a com.zjinnova.zlink --es status CONNECTED --es phoneMode carplay_wireless >/dev/null; sleep 3; oku
grep -E 'gecis_|bt_modul' $O/olay.txt | tee -a $S
bak "tek dokunusla carplaye gecis" "grep gecis_carplay $O/olay.txt | grep '\"deneme\":1' | grep -q '\"oldu\":true'"
bak "gecis wifi kapatiyor" "adb shell settings get global wifi_on | grep -q 0"
adb shell am broadcast -a com.zjinnova.zlink --es status DISCONNECT >/dev/null; sleep 1
adb shell svc wifi enable; sleep 8
sec() { adb shell input keyevent HOME; sleep 1; dokun Ayarlar; sleep 1; dokun "$1"; sleep 1; adb shell input keyevent HOME; sleep 2; cek "$2"; bak "ana ekran $1" "ekranda 'CarPlay' && ! adb logcat -d -b crash | grep -q $P"; }
dokun Ayarlar; sleep 2; cek 6a-gorunum; dokun Telefonlar; sleep 3; cek 6a-telefonlar
bak "esli telefon listesi" "ekranda 'Deneme iPhone'"
dokun İzinler; sleep 1; cek 6a-izinler
sec Kokpit 6b-kokpit-gece-wifi-uyarisi; sec Stop 6c-stop-gece
adb shell svc wifi disable; sleep 2
sec Ufuk 6c-ufuk-gece; sec Stüdyo 6c-studyo-gece; sec Kokpit 6b-kokpit-gece; sec Çizgi 6c-cizgi-gece
# Sistem cubugu yer kapladiginda tasma olmamali (aracta kullanilabilir yukseklik 662 olabilir)
adb shell wm size 1280x758; sleep 3
sec Kokpit 6k-kokpit-662; sec Stop 6k-stop-662; sec Çizgi 6k-cizgi-662
adb shell wm size 1280x816; sleep 3; adb shell input keyevent HOME; sleep 1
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
yay PHONE_CALL_ON; yay PHONE_RING_OFF; yay ACTION_ZJ_PHONEFOUND; sleep 1.5; bak "arama cevaplaninca da cikmiyor" "! perdevar"
yay PHONE_CALL_OFF; yay ACTION_ZJ_PHONEFOUND; sleep 1.5; bak "arama bitince donuyor" "perdevar"; adb shell setprop sys.reverse.exit 0; sleep 1; bak "ikinci geri vites isaretiyle kalkiyor" "! perdevar"
adb shell setprop sys.reverse.exit 1; yay ACTION_ZJ_PHONEFOUND; sleep 1.5; yay CONNECTED; sleep 2; bak "carplay gelince kalkiyor" "! perdevar"
yay DISCONNECT; oku; grep -E '"perde"|geri_vites' $O/olay.txt | tee -a $S
adb shell "log -p i -t wm_set_resumed_activity '[0,$P/.AnaSayfa,deneme]'"; sleep 1
# Aractaki 2 Ocak hatasi: listede yanlis telefon varken dogru telefon modulun kaydindan ogrenilir ve o cagrilir
adb shell "log -p d -t blink 'send_hfp_connect_status connect(1) addr(001122AABBCC) name(Deneme iPhone)'"; sleep 2
adb install -r apk/sahte/zlink.apk >/dev/null 2>&1
adb shell input keyevent HOME; sleep 1; dokun CarPlay; sleep 7; cek 7j-baglaniyor
bak "baglanirken zlink sayfasi gorunmuyor" "perdevar"
bak "carplay dogru telefonu cagiriyor" "adb logcat -d -s SahteModul | grep '8:6,1 metin' | tail -1 | grep -q 001122AABBCC"
on() { adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' | grep -q "$1"; }
for n in $(seq 1 25); do on $P && break; sleep 3; done; sleep 1; cek 7j-baglanamadi
bak "baglanamayinca zlink sayfasinda birakmiyor" "on $P && ekranda 'Telefon'"
# CarPlay kontakta uygulamadan once baglandiysa taninir; ustune ekran cikmaz, CarPlay one gelir
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 6
adb shell am force-stop $P; adb shell run-as $P rm -f shared_prefs/durum.xml
adb shell "log -p i -t zj 'AppEventsBroadcastSender: #Intent;action=com.zjinnova.zlink;S.phoneMode=carplay_wireless;S.status=CONNECTED;end'"; sleep 2
adb shell am start -n $P/.AnaSayfa >/dev/null; sleep 6; cek 7j-zaten-bagli; oku
bak "onceden kurulan carplay taniniyor" "grep -q carplay_zaten_bagli $O/olay.txt && ! perdevar && on zlink"
yay DISCONNECT; sleep 1; adb uninstall com.zjinnova.zlink >/dev/null; adb shell input keyevent HOME; sleep 2
# Surus: GPS hizi ve mesafesi, sahte OBD cihazi, dolum kaydi
python3 araclar/sahte-elm.py & ELM=$!
adb shell setprop debug.corolla.obd 10.0.2.2:35000
adb shell input keyevent HOME; sleep 1; dokun Sürüş; sleep 2
( for n in $(seq 0 34); do adb emu geo fix 32.$((850000 + n * 320)) 39.92 900 12 54 >/dev/null 2>&1; sleep 1; done ) &
sleep 26; cek 8a-surus
bak "gps hizi gorunuyor" "ekranda '\"(99|100|101)\"'"
sleep 12
dokun Yolculuklar; sleep 1; cek 8b-yolculuklar
bak "yolculuk kaydediliyor" "ekranda '0,[3-9] km|1,[0-9] km'"
dokun Motor; sleep 1; cek 8c-motor-yok; dokun "OBD cihazına bağlan"; sleep 9; dokun Oku; sleep 3; cek 8d-motor
bak "obd degerleri" "ekranda '\"800\"' && ekranda '83°' && ekranda '\"14,1\"'"
bak "ariza kodlari okunuyor" "ekranda 'P0133, P0420'"
dokun Canlı; sleep 1; cek 8e-canli-obd
dokun "Yakıt ve LPG"; sleep 1; dokun "Dolum ekle"; sleep 1; dokun 4; dokun 1; dokun Tutar; dokun 9; dokun 5; dokun 0; dokun Kilometre; dokun 5; dokun 0; dokun 0; dokun 0; dokun 0; cek 8f-dolum; dokun Kaydet; sleep 1
dokun "Dolum ekle"; sleep 1; dokun 3; dokun 6; dokun Kilometre; dokun 5; dokun 0; dokun 4; dokun 0; dokun 0; dokun Kaydet; sleep 1; cek 8g-yakit
bak "dolumdaki kilometre sayaca isleniyor" "ekranda '50.40[0-9] km'"
bak "lpg tuketimi hesaplaniyor" "ekranda '\"9,0\"'"
dokun Bakım; sleep 1; dokun "Motor yağı ve filtresi"; sleep 1; cek 8h-bakim-formu; dokun Kaydet; sleep 1; cek 8i-bakim
bak "bakim kalani yaziyor" "ekranda 'Kalan: (15.000|14.99[0-9]) km'"
kill $ELM; adb shell setprop debug.corolla.obd ''; adb shell setprop debug.corolla.obd x
# Telefon: rehber, son aramalar, arama ve kapatma
adb shell input keyevent HOME; sleep 1; dokun Telefon; sleep 3; cek 9c-telefon
dokun Cihazlar; sleep 1; cek 9d-cihazlar; dokun "Deneme iPhone"; sleep 4; dokun Rehber; sleep 1; cek 9e-rehber
bak "rehber gorunuyor" "ekranda 'Ayşe Deneme' && ekranda 'Çınar Deneme'"
dokun "Son aramalar"; sleep 1; cek 9f-sonlar
dokun Tuşlar; sleep 1; for k in 0 5 3 2 1 1 1 2 2 3 3; do dokun $k; done; sleep 1; cek 9g-tuslar; dokun Ara; sleep 4; cek 9h-gorusme
bak "arama yapiliyor ve kisi taniniyor" "ekranda 'Ayşe Deneme' && ekranda 'Aramayı bitir'"
dokun "Aramayı bitir"; sleep 3; bak "arama kapaniyor" "! ekranda 'Aramayı bitir'"
adb shell input keyevent HOME; sleep 2
# Radyo: acilir, kanal degisir, sayfadan cikinca calmaya devam eder
adb shell input keyevent HOME; sleep 1; dokun Radyo; sleep 3; cek 7b-radyo
bak "radyo sayfasi aciliyor" "ekranda 'TRT FM' && ekranda 'Listeden çıkar|Kanalı kaydet'"
dokun "102.2"; sleep 2; cek 7c-radyo-kanal
adb shell input keyevent HOME; sleep 3; cek 7d-radyo-arkada
bak "sayfadan cikinca radyo suruyor" "ekranda '102.2' && ! adb logcat -d -s SahteModul | grep -q '40465,192,129'"
adb shell setprop debug.corolla.tus 1,19; sleep 2; bak "direksiyon ileri tusu kanal degistiriyor" "ekranda '88.8'"
adb shell setprop debug.corolla.tus 1,21; sleep 2; bak "direksiyon geri tusu kanal degistiriyor" "ekranda '102.2'"
dokun "Sonraki şarkı"; sleep 2; bak "ana ekran dugmesi kanal degistiriyor" "ekranda '88.8'"
yay PHONE_CALL_ON; yay PHONE_RING_ON; sleep 1; yay MAIN_AUDIO_START; sleep 1; yay PHONE_RING_OFF; yay MAIN_AUDIO_STOP; sleep 1; bak "aramada radyo susuyor" "! ekranda '88.8'"
yay PHONE_CALL_OFF; yay MAIN_AUDIO_START; yay MAIN_AUDIO_STOP; sleep 5; cek 7d-aramadan-sonra; bak "arama bitince radyo kendisi donuyor" "ekranda '88.8'"
yay MAIN_AUDIO_START; sleep 1; yay MAIN_AUDIO_STOP; sleep 4; bak "cok kisa kesintide radyo donuyor" "ekranda '88.8'"
yay MAIN_AUDIO_START; sleep 5; bak "carplay muzigi baslayinca radyo birakiyor" "! ekranda '88.8'"
yay MAIN_AUDIO_STOP; sleep 3; bak "carplay muzigi durunca radyo kendisi acilmiyor" "! ekranda '88.8'"
# Geri viteste ses: ekran kisar, uygulama yariya kadar geri acar, sonra eski duzeye doner
adb shell setprop debug.corolla.sessiz 1; geri START; sleep 5; oku; grep '"ses_geri"' $O/olay.txt | tail -4 | tee -a $S
bak "geri viteste uc ses yolu da deneniyor" "[ $(grep -c ses_geri_adim $O/olay.txt) -ge 3 ]"
bak "geri viteste ses geri aciliyor" "adb logcat -d -s SahteModul | grep -q '16:515,0,0' && adb logcat -d -s SahteModul | grep -q '16:515,1,20'"
adb shell setprop debug.corolla.sessiz 0; geri STOP; sleep 3
bak "geri vitesten sonra eski ses duzeyi" "adb logcat -d -s SahteModul | grep '16:515,1' | tail -1 | grep -q '515,1,24'"
adb shell svc data disable
# Aractaki durum: ZLink'in agi acikken Internet dugmesi. Once izin sayfasi, sonra tek dokunus.
softap() { adb shell cmd wifi stop-softap >/dev/null 2>&1; sleep 2; for i in 1 2 3 4 5; do adb shell svc wifi disable; sleep 2; adb shell settings get global wifi_on | grep -q 0 && break; done; adb shell cmd wifi start-softap Deneme open >/dev/null 2>&1; sleep 4; echo "ag acik, wifi_on=$(adb shell settings get global wifi_on)" | tee -a $S; }
adb install -r apk/sahte/zlink.apk 2>&1 | tail -1 | tee -a $S
adb shell input keyevent HOME; sleep 1; dokun "İnternet"; sleep 2; cek 7e-izin
bak "ilk basista izin sayfasi" "ekranda 'bir kez izin ver'"
adb shell appops set $P WRITE_SETTINGS allow; adb shell input keyevent HOME; sleep 1; softap
dokun "İnternet"; sleep 2; dokun "İzin ver"; sleep 2; cek 7f-izin-tamam; dokun "Devam et"; sleep 1; cek 7f-internet-araniyor; sleep 11; cek 7f-internet; oku; grep -E '"wifi_ac"|ag_kapat' $O/olay.txt | tail -3 | tee -a $S
bak "internet sayfasi durumu gosteriyor" "ekranda 'İnternet açık|aranıyor'"
bak "ag acikken internet penceresiz aciliyor" "adb shell settings get global wifi_on | grep -q 1 && grep '\"wifi_ac\"' $O/olay.txt | tail -1 | grep -q '\"yol\":\"ag_kapat\"'"
# Yedek yol: ag kapatma izni yoksa pencere acilir ve anahtara uygulama dokunur
adb shell appops set $P WRITE_SETTINGS ignore; adb shell input keyevent HOME; sleep 1; softap
dokun "İnternet"; sleep 18; oku; cek 7g-pencere; grep -E '"wifi_ac"|wifi_anahtari|"sayfa"|yardimci_ac' $O/olay.txt | tail -4 | cut -c1-600 | tee -a $S
bak "yedek yolda anahtara kendisi dokunuyor" "adb shell settings get global wifi_on | grep -q 1 && grep wifi_anahtari $O/olay.txt | tail -1 | grep -q '\"oldu\":true'"
adb shell cmd wifi stop-softap >/dev/null 2>&1; adb shell appops set $P WRITE_SETTINGS allow
# Yansitma: tek dokunusla ZLink yansitmaya gecer, yapilacak adim ekranda yazar
adb shell svc wifi enable; sleep 6; adb shell input keyevent HOME; sleep 1; dokun Yansıt; sleep 1; cek 7h-yansit-sayfasi; sleep 13; cek 7h-yansit; oku; grep -E 'zlink_sec|"sayfa"' $O/olay.txt | tail -2 | cut -c1-500 | tee -a $S
bak "yansit tek dokunusla zlinki yansitmaya aliyor" "grep zlink_sec $O/olay.txt | tail -1 | grep -q '\"oldu\":true'"
grep -o '"adBilinen":[a-z]*' $O/olay.txt | tail -1 | tee -a $S
bak "iphone adimi ekranda yaziyor" "adb shell dumpsys window windows | grep -q CorollaRehber"
adb shell am broadcast -a com.zjinnova.zlink --es status CONNECTED --es phoneMode airplay_wireless >/dev/null; sleep 1.5
bak "goruntu gelince yazi kalkiyor" "! adb shell dumpsys window windows | grep -q CorollaRehber"
adb shell am broadcast -a com.zjinnova.zlink --es status DISCONNECT --es phoneMode airplay_wireless >/dev/null; sleep 20; cek 7i-yansitmadan-donus; oku; grep -E 'yansitmadan_donus|"yansiyor"' $O/olay.txt | tail -3 | tee -a $S
bak "yansitma bitince carplaye kendisi donuyor" "grep -q yansitmadan_donus $O/olay.txt && grep zlink_sec $O/olay.txt | tail -1 | grep '\"yansitma\":false' | grep -q '\"oldu\":true'"
adb shell am broadcast -a com.zjinnova.zlink --es status MAIN_PAGE_SHOW --es phoneMode mirror >/dev/null
adb shell input keyevent HOME; sleep 2; dokun "CarPlay"; sleep 9; oku; grep zlink_sec $O/olay.txt | tail -1 | tee -a $S
bak "yansitmadan carplaye tek dokunusla donus" "grep zlink_sec $O/olay.txt | tail -1 | grep '\"yansitma\":false' | grep -q '\"oldu\":true'"
adb uninstall com.zjinnova.zlink >/dev/null; adb shell svc wifi disable; adb shell svc data enable
adb shell am force-stop $P; sleep 1; adb shell input keyevent HOME; sleep 6
# Yanlis kip uyarisi ve uygulama listesi
adb shell input keyevent HOME; adb shell am broadcast -a com.zjinnova.zlink --es status LINK_TYPE_CHANGE --es phoneMode mirror >/dev/null; sleep 2; cek 5b-kip-uyarisi
bak "yanlis kip uyarisi" "ekranda 'yansıtma kipinde'"
dokun Uygulamalar; sleep 4; cek 5c-uygulamalar
adb shell input keyevent HOME; sleep 1; adb shell su 0 date 010110002027.00; sleep 3; adb shell am broadcast -a com.zjinnova.zlink --es status LINK_TYPE_CHANGE --es phoneMode carplay_wireless >/dev/null; sleep 2; cek 5e-gunduz
sec Kokpit 6d-kokpit-gunduz; sec Stop 6e-stop-gunduz; sec Far 6e-far-gunduz; sec Çizgi 6e-cizgi-gunduz; dokun Ayarlar; sleep 1; dokun Bağlantı; sleep 1; cek 6f-baglanti-gunduz; adb shell input keyevent HOME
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
fi # kisa
if [ -f araclar/eski-surum.txt ]; then
  adb uninstall $P >/dev/null; adb shell svc wifi enable; sleep 12
  curl -fsSL "$(cat araclar/eski-surum.txt)" -o eski.apk && adb install eski.apk
  adb shell appops set $P REQUEST_INSTALL_PACKAGES allow
  adb shell am start -W -n $P/.AnaEkran >/dev/null; sleep 6
  E=$(adb shell dumpsys package $P | grep -m1 versionName)
  dokun Güncelleme; sleep 2; dokun "Güncelle"; sleep 25; cek 7-guncelle; dokun "Yükle"; sleep 12; cek 8-yukle
  dokun Update || dokun Install; sleep 15; cek 9-yuklendi
  Y=$(adb shell dumpsys package $P | grep -m1 versionName); echo "$E -> $Y" | tee -a $S
  bak "imzali surum kendini guncelliyor" "[ \"$E\" != \"$Y\" ]"
  adb shell am start -W -n $P/.AnaSayfa >/dev/null; sleep 5; cek 9b-guncel
  bak "guncel imzali surum calisiyor" "adb shell dumpsys activity services $P | grep -q 'isForeground=true'"
  bak "imzali surumde cokme yok" "! adb logcat -d -b crash | grep -q $P"
  # Gercek GitHub kodu alinabiliyor mu (kod goruntuye ve kayda yazilmaz)
  adb shell am start -n $P/.AnaEkran >/dev/null; sleep 2; dokun Güncelleme || for i in 1 2 3 4 5; do dokun Atla; sleep 1; done; sleep 1; dokun "GitHub'a bağlan"; sleep 8
  bak 'github kodu aliniyor' "ekranda '[A-Z0-9]{4}-[A-Z0-9]{4}'"
fi
rm -f $O/u.xml
exit $HATA
