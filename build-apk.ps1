$ErrorActionPreference = "Stop"
$env:GRADLE_USER_HOME = "D:\gradle-home"
$env:ANDROID_HOME = "D:\Android\sdk"
$env:ANDROID_SDK_ROOT = "D:\Android\sdk"

Write-Host "== lay out cmdline-tools =="
$sdk = "D:\Android\sdk"
$tmp = "D:\Android\tools-tmp"
Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
Expand-Archive -Path "D:\Android\cmdline-tools.zip" -DestinationPath $tmp -Force
New-Item -ItemType Directory -Force "$sdk\cmdline-tools\latest" | Out-Null
Copy-Item "$tmp\cmdline-tools\*" "$sdk\cmdline-tools\latest\" -Recurse -Force

Write-Host "== write local.properties =="
Set-Content -Path "D:\orbit-android\local.properties" -Value "sdk.dir=D:/Android/sdk"

Write-Host "== accept licenses =="
'$env:ANDROID_HOME = D:\Android\sdk' | Out-Null
cmd /c "echo y| D:\Android\sdk\cmdline-tools\latest\bin\sdkmanager.bat --sdk_root=D:\Android\sdk --licenses" 2>&1 | Select-Object -Last 2

Write-Host "== install platform + build tools =="
cmd /c "D:\Android\sdk\cmdline-tools\latest\bin\sdkmanager.bat --sdk_root=D:\Android\sdk platform-tools platforms;android-35 build-tools;35.0.0" 2>&1 | Select-Object -Last 3

Write-Host "== build debug APK =="
Push-Location D:\orbit-android
& .\gradlew.bat assembleDebug --console=plain 2>&1 | Select-Object -Last 40
Pop-Location
