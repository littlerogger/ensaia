# Installs (or updates) Ensaia for the current Windows user.
#   - copies the app to %LOCALAPPDATA%\Programs\Ensaia
#   - Start menu and desktop shortcuts
#   - starts with Windows, minimized next to the clock
#   - removes the install and shortcuts from when the app was called StemLab
$ErrorActionPreference = "Stop"
$src = Join-Path $PSScriptRoot "build\compose\binaries\main\app\Ensaia"
$dst = Join-Path $env:LOCALAPPDATA "Programs\Ensaia"
if (-not (Test-Path (Join-Path $src "Ensaia.exe"))) { throw "Gere o app antes: gradlew createDistributable" }

# Close a running copy (under either name) so its files can be replaced.
Get-Process Ensaia, StemLab -ErrorAction SilentlyContinue | Stop-Process -Force -Confirm:$false
Start-Sleep -Milliseconds 800

if (Test-Path $dst) { Remove-Item $dst -Recurse -Force -Confirm:$false }
New-Item -ItemType Directory -Force (Split-Path $dst) | Out-Null
Copy-Item $src $dst -Recurse
$exe = Join-Path $dst "Ensaia.exe"

# The separation engine (Python + models) stays in the project folder: tell the installed app where it is.
$engine = (Split-Path $PSScriptRoot).Replace('\', '/')
[IO.File]::AppendAllText((Join-Path $dst "app\Ensaia.cfg"), "`r`njava-options=-Dstemlab.engine=$engine`r`n")

$shell = New-Object -ComObject WScript.Shell
function Make-Link($path, $arguments) {
    $l = $shell.CreateShortcut($path)
    $l.TargetPath = $exe
    $l.Arguments = $arguments
    $l.WorkingDirectory = $dst
    $l.IconLocation = "$exe,0"
    $l.Description = "Ensaia"
    $l.Save()
}
$startMenu = [Environment]::GetFolderPath("Programs")
$desktop = [Environment]::GetFolderPath("Desktop")
$startup = [Environment]::GetFolderPath("Startup")

# Old name: shortcuts and install folder.
foreach ($dir in @($startMenu, $desktop, $startup)) {
    $old = Join-Path $dir "StemLab.lnk"
    if (Test-Path $old) { Remove-Item $old -Force -Confirm:$false }
}
$oldInstall = Join-Path $env:LOCALAPPDATA "Programs\StemLab"
if (Test-Path $oldInstall) { Remove-Item $oldInstall -Recurse -Force -Confirm:$false }
$oldCache = Join-Path $env:LOCALAPPDATA "StemLab"
if (Test-Path $oldCache) { Remove-Item $oldCache -Recurse -Force -Confirm:$false }

Make-Link (Join-Path $startMenu "Ensaia.lnk") ""
Make-Link (Join-Path $desktop "Ensaia.lnk") ""
Make-Link (Join-Path $startup "Ensaia.lnk") "--minimized"

Start-Process $exe
"Ensaia instalado em $dst"
