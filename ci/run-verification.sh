#!/usr/bin/env bash
# Instala o app no emulador, roda o cenário de verificação, fecha e reabre o app
# e copia as imagens, o PDF e as capturas de tela para a pasta "verificacao".
set -uxo pipefail
PKG=br.app.escaladepregadores
mkdir -p verificacao

adb wait-for-device
adb shell input keyevent 82 || true
adb shell wm dismiss-keyguard || true

adb install -r apks/app-debug.apk
adb install -r apks/app-debug-androidTest.apk

adb shell am instrument -w -e class br.app.escaladepregadores.DeviceScenarioTest \
  "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee verificacao/instrumentacao.txt

(adb exec-out run-as "$PKG" tar -cf - files/verificacao | tar -xf - -C verificacao --strip-components=2) || true

# Fechar o aplicativo de verdade e abrir de novo: a escala precisa continuar lá.
adb shell am force-stop "$PKG"
sleep 2
adb shell am start -W -n "$PKG/.ui.MainActivity"
sleep 8
adb exec-out screencap -p > verificacao/tela_apos_reabrir.png
adb exec-out run-as "$PKG" cat files/escala.json > verificacao/escala_salva.json || true

grep -q "OK (1 test)" verificacao/instrumentacao.txt
