# Release APK üretir ve release/ klasörüne kopyalar.
$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent
Push-Location $root
try {
    if (-not (Test-Path "app/src/main/jniLibs/arm64-v8a/liblumen_llm.so")) {
        Write-Host "Yerel kütüphane yok, önce build-native.ps1 çalıştırılıyor..." -ForegroundColor Yellow
        & (Join-Path $PSScriptRoot "build-native.ps1")
    }
    if (Test-Path ".\gradlew.bat") {
        & .\gradlew.bat :app:assembleRelease --console=plain
    } else {
        & gradle :app:assembleRelease --console=plain
    }

    New-Item -ItemType Directory -Force release | Out-Null
    Copy-Item "app\build\outputs\apk\release\app-release.apk" "release\Lumen-1.2.0.apk" -Force
    Write-Host "APK: release\Lumen-1.2.0.apk" -ForegroundColor Green
}
finally {
    Pop-Location
}
