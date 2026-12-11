set -ex
mkdir -p capturas
adb install app/build/outputs/apk/debug/app-debug.apk
adb shell svc wifi disable; adb shell svc data disable
adb shell dumpsys webviewupdate | head -5
adb logcat -c
adb shell am start -W -n app.circuitvision.elt247/.MainActivity
sleep 8
PID=$(adb shell pidof app.circuitvision.elt247 | tr -d '\r')
adb forward tcp:9222 localabstract:webview_devtools_remote_$PID
R=0; node tools/probar.mjs > capturas/prueba.txt 2>&1 || R=$?
adb exec-out screencap -p > capturas/final.png
adb shell content query --uri content://media/external/images/media --projection _display_name:_size || true
adb logcat -d | grep -iE "chromium|AndroidRuntime" | tail -40 > capturas/log.txt || true
cat capturas/prueba.txt capturas/log.txt
exit $R
