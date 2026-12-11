#!/bin/bash
# Питомец «Пипа» + исправление работы в фоне (Android 8-16 FGS, AppStartReceiver, remoteMessaging).
python3 - <<'PY'
import os, sys
sys.path.insert(0, "mod")
from _ascii import to_ascii, install
B = "TMessagesProj/src/main/java/org/telegram/"
print("pet: файлы")
install("NotificationsService.java", B + "messenger/")
install("TelegyouPetFragment.java", B + "ui/")

# 1. AndroidManifest: foregroundServiceType remoteMessaging|dataSync + разрешение
M = "TMessagesProj/src/main/AndroidManifest.xml"
ms = open(M, encoding="utf-8").read()
perm = '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_REMOTE_MESSAGING" />\n'
if "FOREGROUND_SERVICE_REMOTE_MESSAGING" not in ms:
    anchor = '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />\n'
    if anchor in ms:
        ms = ms.replace(anchor, anchor + perm, 1)
        print("pet: разрешение FOREGROUND_SERVICE_REMOTE_MESSAGING добавлено")
svc_old = '''        <service
            android:name=".NotificationsService"
            android:enabled="true"
            android:exported="true"
            android:foregroundServiceType="dataSync"'''
svc_new = '''        <service
            android:name=".NotificationsService"
            android:enabled="true"
            android:exported="true"
            android:foregroundServiceType="remoteMessaging|dataSync"'''
if svc_old in ms:
    ms = ms.replace(svc_old, svc_new, 1)
    print("pet: NotificationsService foregroundServiceType=remoteMessaging|dataSync")
open(M, "w", encoding="utf-8").write(ms)

# 2. ApplicationLoader: startForegroundService на Android 8+ вместо startService + автоактивация питомца при обновлении
A = B + "messenger/ApplicationLoader.java"
asrc = open(A, encoding="utf-8").read()
old_start = "                applicationContext.startService(new Intent(applicationContext, NotificationsService.class));"
new_start = """                Intent tgySvc = new Intent(applicationContext, NotificationsService.class);
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    applicationContext.startForegroundService(tgySvc);
                } else {
                    applicationContext.startService(tgySvc);
                }"""
if "NotificationsService.ensurePetEnabled" not in asrc:
    asrc = asrc.replace("    public static void startPushService() {\n", "    public static void startPushService() {\n        NotificationsService.ensurePetEnabled(applicationContext);\n", 1)
if "startForegroundService(tgySvc)" in asrc:
    print("pet: ApplicationLoader.startPushService уже обновлён")
elif asrc.count(old_start) == 1:
    asrc = asrc.replace(old_start, new_start, 1)
    print("pet: ApplicationLoader.startPushService переведён на startForegroundService")
else:
    print("WARNING pet: startService в ApplicationLoader не найден")
open(A, "w", encoding="utf-8").write(asrc)

# 2b. ConnectionsManager: не усыплять сеть в фоне, пока активен питомец (NotificationsService)
CM = B + "tgnet/ConnectionsManager.java"
cmsrc = open(CM, encoding="utf-8").read()
old_pause = "            native_pauseNetwork(currentAccount);"
new_pause = "            if (!org.telegram.messenger.NotificationsService.isEnabled()) { native_pauseNetwork(currentAccount); } else { setPushConnectionEnabled(true); }"
if "NotificationsService.isEnabled()" not in cmsrc and cmsrc.count(old_pause) == 1:
    cmsrc = cmsrc.replace(old_pause, new_pause, 1)
    open(CM, "w", encoding="utf-8").write(cmsrc)
    print("pet: ConnectionsManager не усыпляет сеть при активном питомце")

# 3. AppStartReceiver: обрабатывать и BOOT_COMPLETED, и org.telegram.start (перезапуск после убийства)
R = B + "messenger/AppStartReceiver.java"
rsrc = open(R, encoding="utf-8").read()
old_r = "if (intent != null && Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {"
new_r = 'if (intent != null && (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) || "org.telegram.start".equals(intent.getAction()))) {'
if '"org.telegram.start".equals' in rsrc:
    print("pet: AppStartReceiver уже слушает org.telegram.start")
elif rsrc.count(old_r) == 1:
    rsrc = rsrc.replace(old_r, new_r, 1)
    open(R, "w", encoding="utf-8").write(rsrc)
    print("pet: AppStartReceiver слушает org.telegram.start")
else:
    print("WARNING pet: место в AppStartReceiver не найдено")

# 4. Опционально для TelegyouSettingsFragment (если остался)
f = B + "ui/TelegyouSettingsFragment.java"
if os.path.exists(f):
    s = open(f, encoding="utf-8").read()
    PAW = "M4.5,9.5m-2.5,0a2.5,2.5 0,1 1,5 0a2.5,2.5 0,1 1,-5 0M9,5.5m-2.5,0a2.5,2.5 0,1 1,5 0a2.5,2.5 0,1 1,-5 0M15,5.5m-2.5,0a2.5,2.5 0,1 1,5 0a2.5,2.5 0,1 1,-5 0M19.5,9.5m-2.5,0a2.5,2.5 0,1 1,5 0a2.5,2.5 0,1 1,-5 0M17.34,14.86c-0.87,-1.02 -1.6,-1.89 -2.48,-2.91 -0.46,-0.54 -1.05,-1.08 -1.75,-1.32 -0.36,-0.12 -0.73,-0.13 -1.11,-0.13s-0.75,0.01 -1.12,0.14c-0.7,0.24 -1.28,0.78 -1.75,1.32 -0.87,1.02 -1.6,1.89 -2.48,2.91 -1.31,1.31 -2.92,2.76 -2.62,4.79 0.29,1.02 1.02,2.03 2.33,2.32 0.73,0.15 3.06,-0.44 5.54,-0.44h0.18c2.48,0 4.81,0.58 5.54,0.44 1.31,-0.29 2.04,-1.31 2.33,-2.32 0.31,-2.04 -1.3,-3.49 -2.61,-4.8z"
    a = "list.addView(row2(c, t7, new android.view.View(c)));"
    if "TelegyouPetFragment" not in s and s.count(a) == 1:
        tile = '''

        View tPet = tile(c, "%s", "Питомец", TelegyouPetFragment.shortStatus(), new TelegyouUi.OnClick() {
            @Override
            public void run() {
                presentFragment(new TelegyouPetFragment());
            }
        });
        list.addView(row2(c, tPet, new android.view.View(c)));''' % PAW
        s = s.replace(a, a + to_ascii(tile), 1)
        open(f, "w", encoding="utf-8").write(s)
        print("pet: плитка «Питомец» добавлена")
PY
