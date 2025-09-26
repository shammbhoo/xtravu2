@echo off
echo ========================================
echo Real-Time Metrics Files Checker
echo ========================================
echo.

echo Checking if device is connected...
adb devices
echo.

echo Listing all metrics files...
adb shell run-as com.mob.xtravu2 ls -la /data/data/com.mob.xtravu2/files/realtime_metrics/
echo.

echo Getting the latest metrics file...
for /f %%i in ('adb shell run-as com.mob.xtravu2 ls -t /data/data/com.mob.xtravu2/files/realtime_metrics/ ^| head -1') do (
    echo Latest file: %%i
    echo.
    echo Content of latest file:
    echo ========================================
    adb shell run-as com.mob.xtravu2 cat /data/data/com.mob.xtravu2/files/realtime_metrics/%%i
    echo ========================================
)
echo.

echo Creating Downloads folder for metrics...
if not exist "%USERPROFILE%\Downloads\xtravu_metrics" mkdir "%USERPROFILE%\Downloads\xtravu_metrics"

echo Copying all metrics files to Downloads folder...
echo Step 1: Copying files to temporary location on device...
adb shell run-as com.mob.xtravu2 cp -r /data/data/com.mob.xtravu2/files/realtime_metrics/ /sdcard/xtravu_metrics_temp/
echo Step 2: Downloading files to your computer...
adb pull /sdcard/xtravu_metrics_temp/ "%USERPROFILE%\Downloads\xtravu_metrics\"
echo Step 3: Cleaning up temporary files...
adb shell rm -rf /sdcard/xtravu_metrics_temp/

echo.
echo ✅ Files saved to: %USERPROFILE%\Downloads\xtravu_metrics\
echo You can now open this folder to view all metrics files.
echo.

pause
