@echo off
setlocal
cd /d "%~dp0"
if not exist build mkdir build
if /i "%VSCMD_ARG_TGT_ARCH%"=="x64" goto ready
for /f "usebackq tokens=*" %%v in (`"%ProgramFiles(x86)%\Microsoft Visual Studio\Installer\vswhere.exe" -latest -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath`) do set "VSROOT=%%v"
if not defined VSROOT exit /b 1
call "%VSROOT%\Common7\Tools\VsDevCmd.bat" -arch=x64 -host_arch=x64 || exit /b 1
:ready
cl /nologo /std:c++17 /EHsc /W4 /O2 /MT /utf-8 /permissive- /Fobuild\controls.obj /Febuild\controls.exe tests\windows.cpp user32.lib dwmapi.lib gdi32.lib shell32.lib advapi32.lib ole32.lib uuid.lib /link /SUBSYSTEM:CONSOLE || exit /b 1
build\controls.exe || exit /b 1
