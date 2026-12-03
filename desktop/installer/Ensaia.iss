; Ensaia installer (Inno Setup 6). Built by "desktop\Gerar instalador.ps1":
;   ISCC.exe /DAppVersion=0.4.0 Ensaia.iss
; Installs for the current user only (no administrator prompt), in %LOCALAPPDATA%\Programs\Ensaia,
; the same folder the old PowerShell install used, so it updates that install in place.

#ifndef AppVersion
  #define AppVersion "0.0.0"
#endif
#define AppDir "..\build\compose\binaries\main\app\Ensaia"

[Setup]
AppId={{B4E1C0D2-7A5F-4C1B-9E2D-3F6A8B0C1D2E}
AppName=Ensaia
AppVersion={#AppVersion}
AppVerName=Ensaia {#AppVersion}
AppPublisher=Ensaia
AppPublisherURL=https://github.com/littlerogger/ensaia
AppSupportURL=https://github.com/littlerogger/ensaia/issues
DefaultDirName={localappdata}\Programs\Ensaia
DisableDirPage=yes
DisableProgramGroupPage=yes
DisableReadyPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir=..\build\installer
OutputBaseFilename=Ensaia-Setup-{#AppVersion}
SetupIconFile=..\icon\out\icon.ico
UninstallDisplayIcon={app}\Ensaia.exe
UninstallDisplayName=Ensaia
WizardStyle=modern
Compression=lzma2/max
SolidCompression=yes
ShowLanguageDialog=auto
CloseApplications=no
MinVersion=10.0

[Languages]
Name: "pt"; MessagesFile: "compiler:Languages\BrazilianPortuguese.isl"
Name: "en"; MessagesFile: "compiler:Default.isl"
Name: "es"; MessagesFile: "compiler:Languages\Spanish.isl"

[CustomMessages]
pt.StartupIcon=Abrir o Ensaia ao ligar o Windows (minimizado perto do relógio)
en.StartupIcon=Open Ensaia when Windows starts (minimized next to the clock)
es.StartupIcon=Abrir Ensaia al iniciar Windows (minimizado junto al reloj)
pt.Extra=Opções:
en.Extra=Options:
es.Extra=Opciones:
pt.RemoveEngine=Apagar também o motor de separação baixado (Python, bibliotecas e modelos, cerca de 6 GB)?%n%nSuas músicas em %1 não são apagadas.
en.RemoveEngine=Also delete the downloaded separation engine (Python, libraries and models, about 6 GB)?%n%nYour songs in %1 are not deleted.
es.RemoveEngine=¿Borrar también el motor de separación descargado (Python, bibliotecas y modelos, unos 6 GB)?%n%nTus canciones en %1 no se borran.

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:Extra}"
Name: "startup"; Description: "{cm:StartupIcon}"; GroupDescription: "{cm:Extra}"

[InstallDelete]
; A clean copy of the app on every update (no files left from older versions).
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"
; Shortcuts made by the old PowerShell install, and the app's former name (StemLab).
Type: files; Name: "{userdesktop}\Ensaia.lnk"
Type: files; Name: "{userstartup}\Ensaia.lnk"
Type: files; Name: "{userprograms}\StemLab.lnk"
Type: files; Name: "{userdesktop}\StemLab.lnk"
Type: files; Name: "{userstartup}\StemLab.lnk"
Type: filesandordirs; Name: "{localappdata}\Programs\StemLab"
Type: filesandordirs; Name: "{localappdata}\StemLab"

[Files]
Source: "{#AppDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{userprograms}\Ensaia"; Filename: "{app}\Ensaia.exe"; WorkingDir: "{app}"
Name: "{userdesktop}\Ensaia"; Filename: "{app}\Ensaia.exe"; WorkingDir: "{app}"; Tasks: desktopicon
Name: "{userstartup}\Ensaia"; Filename: "{app}\Ensaia.exe"; Parameters: "--minimized"; WorkingDir: "{app}"; Tasks: startup

[Run]
Filename: "{app}\Ensaia.exe"; Description: "{cm:LaunchProgram,Ensaia}"; Flags: nowait postinstall skipifsilent

[UninstallDelete]
; Cached decoded audio (rebuilt from the songs when needed).
Type: filesandordirs; Name: "{localappdata}\Ensaia\cache"

[Code]
procedure CloseEnsaia();
var
  Code: Integer;
begin
  // The app keeps running next to the clock: close it (and its separation engine) so files can be replaced.
  Exec(ExpandConstant('{sys}\taskkill.exe'), '/F /T /IM Ensaia.exe', '', SW_HIDE, ewWaitUntilTerminated, Code);
  Exec(ExpandConstant('{sys}\taskkill.exe'), '/F /T /IM StemLab.exe', '', SW_HIDE, ewWaitUntilTerminated, Code);
  Sleep(800);
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  CloseEnsaia();
  Result := '';
end;

function InitializeUninstall(): Boolean;
begin
  CloseEnsaia();
  Result := True;
end;

procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
var
  Engine: String;
begin
  if CurUninstallStep = usPostUninstall then
  begin
    Engine := ExpandConstant('{localappdata}\Ensaia\engine');
    if DirExists(Engine) then
      if UninstallSilent or (MsgBox(FmtMessage(CustomMessage('RemoveEngine'), [ExpandConstant('{%USERPROFILE}\Ensaia')]),
          mbConfirmation, MB_YESNO) = IDYES) then
        DelTree(Engine, True, True, True);
    RemoveDir(ExpandConstant('{localappdata}\Ensaia'));
  end;
end;
