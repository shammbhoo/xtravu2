@echo off
echo ========================================
echo Real-Time Metrics Files Checker (Alternative Method)
echo ========================================
echo.

echo Checking if device is connected...
adb devices
echo.

echo Trying alternative methods to access metrics files...
echo.

echo Method 1: Using run-as command...
adb shell run-as com.mob.xtravu2 ls /data/data/com.mob.xtravu2/files/realtime_metrics/ 2>nul
if %errorlevel% equ 0 (
    echo ✅ run-as method works!
    goto :copy_files
) else (
    echo ❌ run-as method failed
)

echo.
echo Method 2: Using shell with su (if device is rooted)...
adb shell "su -c 'ls /data/data/com.mob.xtravu2/files/realtime_metrics/'" 2>nul
if %errorlevel% equ 0 (
    echo ✅ su method works!
    goto :copy_files_su
) else (
    echo ❌ su method failed
)

echo.
echo Method 3: Using external storage (if app writes there)...
adb shell ls /sdcard/Android/data/com.mob.xtravu2/files/ 2>nul
if %errorlevel% equ 0 (
    echo ✅ External storage method works!
    goto :copy_files_external
) else (
    echo ❌ External storage method failed
)

echo.
echo ❌ All methods failed. Possible solutions:
echo 1. Make sure the app is running and has generated metrics files
echo 2. Use a debug build of the app (not release build)
echo 3. Enable USB debugging on your device
echo 4. Try using Android Studio Device File Explorer instead
echo.
pause
exit /b 1

:copy_files
echo.
echo Using run-as method to copy files...
echo Creating Downloads folder...
if not exist "%USERPROFILE%\Downloads\xtravu_metrics" mkdir "%USERPROFILE%\Downloads\xtravu_metrics"

echo Copying files to temporary location...
adb shell run-as com.mob.xtravu2 cp -r /data/data/com.mob.xtravu2/files/realtime_metrics/ /sdcard/xtravu_metrics_temp/

echo Downloading files to your computer...
adb pull /sdcard/xtravu_metrics_temp/ "%USERPROFILE%\Downloads\xtravu_metrics\"

echo Cleaning up temporary files...
adb shell rm -rf /sdcard/xtravu_metrics_temp/
goto :success

:copy_files_su
echo.
echo Using su method to copy files...
echo Creating Downloads folder...
if not exist "%USERPROFILE%\Downloads\xtravu_metrics" mkdir "%USERPROFILE%\Downloads\xtravu_metrics"

echo Copying files to temporary location...
adb shell "su -c 'cp -r /data/data/com.mob.xtravu2/files/realtime_metrics/ /sdcard/xtravu_metrics_temp/'"

echo Downloading files to your computer...
adb pull /sdcard/xtravu_metrics_temp/ "%USERPROFILE%\Downloads\xtravu_metrics\"

echo Cleaning up temporary files...
adb shell rm -rf /sdcard/xtravu_metrics_temp/
goto :success

:copy_files_external
echo.
echo Using external storage method to copy files...
echo Creating Downloads folder...
if not exist "%USERPROFILE%\Downloads\xtravu_metrics" mkdir "%USERPROFILE%\Downloads\xtravu_metrics"

echo Downloading files to your computer...
adb pull /sdcard/Android/data/com.mob.xtravu2/files/ "%USERPROFILE%\Downloads\xtravu_metrics\"
goto :success

:success
echo.
echo ✅ Files saved to: %USERPROFILE%\Downloads\xtravu_metrics\
echo Opening Downloads folder...
start "" "%USERPROFILE%\Downloads\xtravu_metrics"
echo.
echo Done!
pause
