@echo off
setlocal
cd /d "%~dp0"
if not exist build mkdir build
if not exist dist mkdir dist
if /i "%VSCMD_ARG_TGT_ARCH%"=="x64" goto ready
for /f "usebackq tokens=*" %%v in (`"%ProgramFiles(x86)%\Microsoft Visual Studio\Installer\vswhere.exe" -latest -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath`) do set "VSROOT=%%v"
if not defined VSROOT exit /b 1
call "%VSROOT%\Common7\Tools\VsDevCmd.bat" -arch=x64 -host_arch=x64 || exit /b 1
:ready
set "FLAGS=/nologo /std:c++17 /EHsc /W4 /O2 /MT /utf-8 /permissive-"
cl %FLAGS% /Fobuild\engine.obj /Febuild\engine.exe tests\engine.cpp || exit /b 1
build\engine.exe || exit /b 1
cl %FLAGS% /Fobuild\icon.obj /Febuild\icon.exe tests\icon.cpp || exit /b 1
build\icon.exe || exit /b 1
pushd updater || exit /b 1
go build -trimpath -ldflags="-s -w -H=windowsgui" -o ..\build\snowfall-update.exe ./cmd/update
if errorlevel 1 (
    popd
    exit /b 1
)
popd
rc /nologo /fobuild\windows.res src\windows.rc || exit /b 1
cl %FLAGS% /Fobuild\windows.obj /Fedist\Snowfall.exe src\windows.cpp build\windows.res user32.lib dwmapi.lib gdi32.lib shell32.lib advapi32.lib ole32.lib uuid.lib /link /SUBSYSTEM:WINDOWS /DYNAMICBASE /NXCOMPAT || exit /b 1
start "" /wait dist\Snowfall.exe --self-test
if errorlevel 1 exit /b 1
echo PASS Windows layered window smoke test
