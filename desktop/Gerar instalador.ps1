# Builds the Windows installer: desktop\build\installer\Ensaia-Setup-<version>.exe
#   .\Gerar instalador.ps1 -Version 0.5.0            builds it
#   .\Gerar instalador.ps1 -Version 0.5.0 -Install   builds it and installs it on this PC
# Needs (in the project's .tools folder): jdk-21.0.13+9, innosetup (ISCC.exe) and uv\uv.exe.
param(
    [string]$Version = "0.5.2",
    [switch]$Install
)
$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot
$tools = Join-Path $root ".tools"
$iscc = Join-Path $tools "innosetup\ISCC.exe"
if (-not (Test-Path $iscc)) { throw "Inno Setup não encontrado em $iscc" }
if (-not (Test-Path (Join-Path $tools "uv\uv.exe"))) { throw "uv.exe não encontrado em $tools\uv" }

$env:JAVA_HOME = Join-Path $tools "jdk-21.0.13+9"
Push-Location $PSScriptRoot
try {
    & .\gradlew.bat createDistributable --quiet "-PappVersion=$Version"
    if ($LASTEXITCODE -ne 0) { throw "Falha ao gerar o app" }
    & $iscc /Q "/DAppVersion=$Version" "installer\Ensaia.iss"
    if ($LASTEXITCODE -ne 0) { throw "Falha ao gerar o instalador" }
} finally {
    Pop-Location
}
$setup = Join-Path $PSScriptRoot "build\installer\Ensaia-Setup-$Version.exe"
"Instalador: $setup ({0:N0} MB)" -f ((Get-Item $setup).Length / 1MB)
if ($Install) { Start-Process $setup -ArgumentList "/SILENT" -Wait }
