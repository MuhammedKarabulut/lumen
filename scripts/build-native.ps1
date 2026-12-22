# llama.cpp JNI kütüphanelerini derler ve jniLibs altına bırakır.
# Üç varyant üretilir (LlamaBridge cihazda /proc/cpuinfo ile seçer):
#   liblumen_llm.so       -> ARMv8.6 + dotprod + fp16 + i8mm + bf16 (en hızlı, 2021+ cihazlar)
#   liblumen_llm_mid.so   -> ARMv8.2 + dotprod + fp16
#   liblumen_llm_base.so  -> baseline ARMv8-A (eski cihazlar için yedek)
# Gereksinim: Android NDK 27 + CMake 3.22.1
$ErrorActionPreference = "Stop"

$ndk = $env:ANDROID_NDK_HOME
if (-not $ndk) { $ndk = "C:\Android\sdk\ndk\27.0.12077973" }
$cmake = $env:CMAKE_BIN
if (-not $cmake) { $cmake = "C:\Android\sdk\cmake\3.22.1\bin\cmake.exe" }
$make = Join-Path $ndk "prebuilt\windows-x86_64\bin\make.exe"
$strip = Join-Path $ndk "toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-strip.exe"

if (-not (Test-Path $make)) { throw "NDK bulunamadı: $ndk" }
if (-not (Test-Path $cmake)) { throw "CMake bulunamadı: $cmake" }

$root = Split-Path $PSScriptRoot -Parent
$ndkFwd = $ndk -replace '\\', '/'
$rootFwd = $root -replace '\\', '/'
$outDir = "$rootFwd/app/src/main/jniLibs/arm64-v8a"

$common = @(
    "-DCMAKE_MAKE_PROGRAM=$($make -replace '\\','/')",
    "-DCMAKE_TOOLCHAIN_FILE=$ndkFwd/build/cmake/android.toolchain.cmake",
    "-DANDROID_ABI=arm64-v8a",
    "-DANDROID_PLATFORM=android-28",
    "-DANDROID_NDK=$ndkFwd",
    "-DCMAKE_BUILD_TYPE=Release",
    "-DCMAKE_LIBRARY_OUTPUT_DIRECTORY=$outDir",
    "-DLLAMA_BUILD_TESTS=OFF", "-DLLAMA_BUILD_EXAMPLES=OFF", "-DLLAMA_BUILD_TOOLS=OFF",
    "-DLLAMA_BUILD_SERVER=OFF", "-DLLAMA_BUILD_APP=OFF", "-DLLAMA_BUILD_UI=OFF",
    "-DLLAMA_USE_PREBUILT_UI=OFF", "-DLLAMA_BUILD_COMMON=OFF",
    "-DLLAMA_BUILD_MTMD=ON", "-DLLAMA_SUBPROCESS=OFF", "-DMTMD_VIDEO=OFF",
    "-DLLAMA_OPENSSL=OFF", "-DLLAMA_CURL=OFF",
    "-DGGML_OPENMP=OFF", "-DGGML_NATIVE=OFF", "-DGGML_CCACHE=OFF",
    "-DGGML_BACKEND_DL=OFF", "-DGGML_BUILD_TESTS=OFF", "-DGGML_BUILD_EXAMPLES=OFF",
    "-DBUILD_SHARED_LIBS=OFF"
)

function Build-Variant {
    param([string]$BuildDir, [string]$LibName, [string]$ArchFlags, [bool]$Lto = $false)

    Write-Host "== $LibName derleniyor ($ArchFlags) ==" -ForegroundColor Cyan
    Remove-Item $BuildDir -Recurse -Force -ErrorAction SilentlyContinue
    $arch = @()
    if ($ArchFlags) { $arch = @("-DCMAKE_C_FLAGS=$ArchFlags", "-DCMAKE_CXX_FLAGS=$ArchFlags") }
    $ltoFlag = if ($Lto) { "-DGGML_LTO=ON" } else { "-DGGML_LTO=OFF" }

    & $cmake -S app/src/main/cpp -B $BuildDir -G "Unix Makefiles" "-DLUMEN_LIB_NAME=$LibName" @common $ltoFlag @arch
    if ($LASTEXITCODE -ne 0) { throw "CMake yapılandırması başarısız" }

    & $make -C $BuildDir -j8
    if ($LASTEXITCODE -ne 0) { throw "Derleme başarısız" }

    $so = Join-Path $outDir "lib$LibName.so"
    if (Test-Path $strip) { & $strip --strip-unneeded $so }
    Write-Host "Hazır: $so" -ForegroundColor Green
}

Push-Location $root
try {
    Build-Variant -BuildDir "native-build-fast" -LibName "lumen_llm" -ArchFlags "-march=armv8.6-a+dotprod+fp16+i8mm+bf16" -Lto $true
    Build-Variant -BuildDir "native-build" -LibName "lumen_llm_mid" -ArchFlags "-march=armv8.2-a+dotprod+fp16" -Lto $true
    Build-Variant -BuildDir "native-build-base" -LibName "lumen_llm_base" -ArchFlags "" -Lto $false
}
finally {
    Pop-Location
}
