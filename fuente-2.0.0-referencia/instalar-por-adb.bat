@echo off
setlocal
set APK=%~1
if "%APK%"=="" set APK=CamaraFull-2.0.0.apk
where adb >nul 2>nul
if errorlevel 1 (
  echo adb no esta en PATH. Instala Android Platform-Tools o usa la instalacion manual.
  pause
  exit /b 1
)
adb devices
echo Desinstalando version anterior de com.mym.control (si existe)...
adb uninstall com.mym.control
adb uninstall com.yilocal.control
echo Instalando %APK% ...
adb install -r -d "%APK%"
echo Listo. Abre CamaraFull en el telefono.
pause
