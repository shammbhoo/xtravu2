# Real-Time Metrics Files Checker - PowerShell Version

Write-Host "========================================" -ForegroundColor Cyan
Write-Host "Real-Time Metrics Files Checker" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan
Write-Host ""

Write-Host "Checking if device is connected..." -ForegroundColor Yellow
adb devices
Write-Host ""

Write-Host "Listing all metrics files..." -ForegroundColor Yellow
$files = adb shell "run-as com.mob.xtravu2 ls -la /data/data/com.mob.xtravu2/files/realtime_metrics/"
Write-Host $files
Write-Host ""

if ($files -match "No such file or directory" -or $files -eq "" -or $files -match "Permission denied") {
    Write-Host "⚠️  No metrics directory found or permission denied. Make sure:" -ForegroundColor Red
    Write-Host "   1. The app is running" -ForegroundColor Red
    Write-Host "   2. Real-time connections are active" -ForegroundColor Red
    Write-Host "   3. Metrics logger is initialized" -ForegroundColor Red
    Write-Host "   4. The app is debuggable (debug build)" -ForegroundColor Red
} else {
    Write-Host "Getting the latest metrics file..." -ForegroundColor Yellow
    $latestFile = adb shell "run-as com.mob.xtravu2 ls -t /data/data/com.mob.xtravu2/files/realtime_metrics/ | head -1"
    $latestFile = $latestFile.Trim()
    
    if ($latestFile -ne "") {
        Write-Host "Latest file: $latestFile" -ForegroundColor Green
        Write-Host ""
        Write-Host "Content of latest file:" -ForegroundColor Yellow
        Write-Host "========================================" -ForegroundColor Cyan
        adb shell "run-as com.mob.xtravu2 cat /data/data/com.mob.xtravu2/files/realtime_metrics/$latestFile"
        Write-Host "========================================" -ForegroundColor Cyan
    }
}

Write-Host ""
Write-Host "Creating Downloads folder for metrics..." -ForegroundColor Yellow
$downloadsPath = "$env:USERPROFILE\Downloads\xtravu_metrics"
if (!(Test-Path $downloadsPath)) {
    New-Item -ItemType Directory -Path $downloadsPath -Force | Out-Null
}

Write-Host "Copying all metrics files to Downloads folder..." -ForegroundColor Yellow
try {
    Write-Host "Step 1: Copying files to temporary location on device..." -ForegroundColor Yellow
    adb shell "run-as com.mob.xtravu2 cp -r /data/data/com.mob.xtravu2/files/realtime_metrics/ /sdcard/xtravu_metrics_temp/"
    
    Write-Host "Step 2: Downloading files to your computer..." -ForegroundColor Yellow
    adb pull /sdcard/xtravu_metrics_temp/ "$downloadsPath\"
    
    Write-Host "Step 3: Cleaning up temporary files..." -ForegroundColor Yellow
    adb shell "rm -rf /sdcard/xtravu_metrics_temp/"
    
    Write-Host "✅ Files saved to: $downloadsPath" -ForegroundColor Green
    Write-Host "You can now open this folder to view all metrics files." -ForegroundColor Green
    
    # Open the folder in Windows Explorer
    Write-Host ""
    Write-Host "Opening Downloads folder..." -ForegroundColor Yellow
    Start-Process explorer.exe -ArgumentList $downloadsPath
} catch {
    Write-Host "❌ Failed to copy files: $($_.Exception.Message)" -ForegroundColor Red
}

Write-Host ""
Write-Host "Press any key to continue..."
$null = $Host.UI.RawUI.ReadKey("NoEcho,IncludeKeyDown")
