#!/bin/bash
set -ex
P=io.github.bennydev28.dayandcash
R=$P.test/androidx.test.runner.AndroidJUnitRunner
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -G 16M
for t in ringsOnLockedPhoneUntilStopped recalculatingAtTheDueMomentKeepsTheAlarm snoozeRingsAgain siteSendsTasksToTheAlarm colourSetReachesTheAlarm setupScreen; do
  adb shell am instrument -w -e class $P.AlarmTest#$t $R | tee -a result.txt
done
# closed app: the instrumented process ends here, and the alarm has to start the app again
adb shell am instrument -w -e class $P.AlarmTest#leaveAlarmForClosedApp $R | tee -a result.txt
sleep 3; adb shell am kill $P || true
echo "process after closing: [$(adb shell pidof $P || true)]" | tee -a result.txt
adb shell input keyevent KEYCODE_SLEEP
sleep 45
adb shell dumpsys activity services $P | grep -q "isForeground=true" && echo "closed app: rang" | tee -a result.txt || echo "closed app: FAILED" | tee -a result.txt
adb shell screencap -p /data/local/tmp/closed.png || true
mkdir -p shots; for s in alarm panel site colours alarmcolour setup closed; do adb pull /data/local/tmp/$s.png shots/ || true; done
adb logcat -d | grep -E "FATAL|AndroidRuntime: +at|I dayandcash|TestRunner: (started|finished)|ForegroundService|BackgroundActivity|Background started FGS|MediaPlayer|setting.*time|TIME_SET|dayandcash/.AlarmActivity" | cut -c1-300 | head -300 > shots/log.txt || true
cp result.txt shots/
! grep -qE "FAILURES|FAILED|Process crashed|INSTRUMENTATION_STATUS_CODE: -2" result.txt
