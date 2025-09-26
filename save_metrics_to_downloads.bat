@echo off
echo ========================================
echo Save Metrics to Downloads Folder
echo ========================================
echo.

echo Creating Downloads folder...
if not exist "%USERPROFILE%\Downloads\xtravu_metrics" mkdir "%USERPROFILE%\Downloads\xtravu_metrics"

echo Copying metrics files to Downloads...
echo Step 1: Copying files to temporary location on device...
adb shell run-as com.mob.xtravu2 cp -r /data/data/com.mob.xtravu2/files/realtime_metrics/ /sdcard/xtravu_metrics_temp/
echo Step 2: Downloading files to your computer...
adb pull /sdcard/xtravu_metrics_temp/ "%USERPROFILE%\Downloads\xtravu_metrics\"
echo Step 3: Cleaning up temporary files...
adb shell rm -rf /sdcard/xtravu_metrics_temp/

echo.
echo ✅ Files saved to: %USERPROFILE%\Downloads\xtravu_metrics\
echo.

echo Opening Downloads folder...
start "" "%USERPROFILE%\Downloads\xtravu_metrics"

echo Done!
pause
