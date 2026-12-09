<#
  Builds the SmartDSA Windows distribution:
    1. obfuscated, shaded application jar  (mvn -Pobfuscate)
    2. headless self-test of that jar      (fail fast if packaging would ship a broken build)
    3. portable app-image                  (build\dist\SmartDSA\, zipped to build\SmartDSA-<ver>-portable.zip)
    4. .msi installer                       (only if the WiX Toolset is on PATH)

  Requires JDK 21+ (jpackage, jlink) and Maven 3.9+ on PATH.
  Usage:   pwsh -File package\build-windows.ps1 [-Version 0.1.0]
#>
param(
  [string]$Version = "0.1.0"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$app   = Join-Path $root "smartdsa-app"
$jar   = Join-Path $app  "target\smartdsa.jar"
$stage = Join-Path $root "build\stage"
$dist  = Join-Path $root "build\dist"
$icon  = Join-Path $app  "package\smartdsa.ico"

Write-Host "== 1. Build obfuscated jar ==" -ForegroundColor Cyan
& mvn -B -ntp -Pobfuscate clean package
if ($LASTEXITCODE -ne 0) { throw "Maven build failed" }

Write-Host "== 2. Self-test the packaged jar ==" -ForegroundColor Cyan
& java "-Djava.awt.headless=true" -jar $jar --selftest
if ($LASTEXITCODE -ne 0) { throw "Self-test failed - refusing to package a broken build" }

Write-Host "== 3. Stage and build portable app-image ==" -ForegroundColor Cyan
Remove-Item -Recurse -Force $stage, $dist -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $stage, $dist | Out-Null
Copy-Item $jar $stage

& jpackage --type app-image --name SmartDSA --app-version $Version `
  --icon $icon --input $stage --main-jar smartdsa.jar `
  --main-class org.smartdsa.app.SmartDsaApp --dest $dist `
  --vendor "Akash Shekhar Shrivastava" --java-options -Xmx4g
if ($LASTEXITCODE -ne 0) { throw "jpackage app-image failed" }

$zip = Join-Path $root "build\SmartDSA-$Version-portable.zip"
Remove-Item -Force $zip -ErrorAction SilentlyContinue
Compress-Archive -Path (Join-Path $dist "SmartDSA") -DestinationPath $zip
Write-Host "Portable build: $zip" -ForegroundColor Green

Write-Host "== 4. Build .msi installer (if WiX present) ==" -ForegroundColor Cyan
$hasWix = (Get-Command light.exe -ErrorAction SilentlyContinue) -or (Get-Command wix.exe -ErrorAction SilentlyContinue)
if ($hasWix) {
  & jpackage --type msi --name SmartDSA --app-version $Version `
    --icon $icon --input $stage --main-jar smartdsa.jar `
    --main-class org.smartdsa.app.SmartDsaApp --dest (Join-Path $root "build") `
    --vendor "Akash Shekhar Shrivastava" --java-options -Xmx4g `
    --win-dir-chooser --win-menu --win-shortcut --win-menu-group "SmartDSA"
  if ($LASTEXITCODE -ne 0) { throw "jpackage msi failed" }
  Write-Host "Installer: build\SmartDSA-$Version.msi" -ForegroundColor Green
} else {
  Write-Host "WiX Toolset not found - skipping .msi. Install WiX 3.14 to build the installer, " `
             "or let GitHub Actions (release.yml) build it." -ForegroundColor Yellow
}

Write-Host "Done." -ForegroundColor Green
