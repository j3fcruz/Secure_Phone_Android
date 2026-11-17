# Installs the debug APK, launches it, and extracts the crash from logcat. Windows PowerShell 5.1 compatible.
# Usage (repo root, phone connected, USB debugging ON):   powershell -ExecutionPolicy Bypass -File tools\capture-crash.ps1
# Send crash.txt (NOT logcat-full.txt, which can contain other apps' data).
param([string]$Apk = "app\build\outputs\apk\debug\app-debug.apk", [string]$Pkg = "com.patronhubdevs.securephone")
$ErrorActionPreference = "Stop"
$adb = (Get-Command adb -ErrorAction SilentlyContinue).Source
if (-not $adb) { $c = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"; if (Test-Path $c) { $adb = $c } }
if (-not $adb) { throw "adb not found. Install Android SDK Platform-Tools or add it to PATH." }
Write-Host "Using $adb"
$devs = @(& $adb devices) | Select-Object -Skip 1 | Where-Object { $_ -match "\S" }
$ready = @($devs | Where-Object { $_ -match "\sdevice$" })
if ($ready.Count -eq 0) {
    Write-Host ($devs -join "`n")
    throw @"
No authorized device found (adb lists: '$($devs -join ' | ')').
 - 'unauthorized'  -> unlock the phone and tap ALLOW on the 'Allow USB debugging?' prompt (tick 'Always allow').
 - nothing listed  -> Settings > About phone > tap MIUI version 7 times; then Additional settings > Developer options:
                      turn ON 'USB debugging' AND 'Install via USB' AND 'USB debugging (Security settings)';
                      set the USB mode on the phone to 'File transfer'; use a data cable (not charge-only); try another port.
 - or use Wireless debugging (Android 11+): Developer options > Wireless debugging > Pair device with pairing code,
   then run:  adb pair <ip:port>   and   adb connect <ip:port>
Re-run this script once 'adb devices' shows a line ending in 'device'.
"@
}
if (-not (Test-Path $Apk)) { throw "APK not found: $Apk (run .\gradlew assembleDebug first)" }
& $adb install -r $Apk
if ($LASTEXITCODE -ne 0) { throw "adb install failed (exit $LASTEXITCODE). On Xiaomi enable Developer options > Install via USB." }
& $adb logcat -c
& $adb shell monkey -p $Pkg -c android.intent.category.LAUNCHER 1 | Out-Null
Start-Sleep -Seconds 6
$log = @(& $adb logcat -d -v threadtime)
$log | Out-File -Encoding utf8 logcat-full.txt
$out = New-Object System.Collections.Generic.List[string]
$out.Add("device: " + (& $adb shell getprop ro.product.model) + " / Android " + (& $adb shell getprop ro.build.version.release) + " (API " + (& $adb shell getprop ro.build.version.sdk) + ")")
for ($i = 0; $i -lt $log.Count; $i++) {
    if ($log[$i] -match "FATAL EXCEPTION|Fatal signal|ANR in|Process: $Pkg") {
        $out.Add("----- match at line $i -----"); $end = [Math]::Min($i + 60, $log.Count - 1); for ($j = $i; $j -le $end; $j++) { $out.Add($log[$j]) }
    }
}
$out.Add("----- other errors from the app / Hilt / Room / Keystore -----")
$log | Select-String -Pattern "$Pkg.*(Exception|Error)|Caused by|hilt|dagger|SQLite|Keystore|KeyStore|UnsatisfiedLink|NoClassDefFound" | Select-Object -First 80 | ForEach-Object { $out.Add($_.Line) }
$out | Out-File -Encoding utf8 crash.txt
Write-Host "Wrote crash.txt ($($out.Count) lines). Send it back."
