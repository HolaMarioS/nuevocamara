@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"
set "APK=%~1"
if "%APK%"=="" (
  for /f "delims=" %%f in ('dir /b /o-n "CamaraFull-*.apk" 2^>nul') do if not defined APK set "APK=%%f"
)
if not defined APK (
  for /f "delims=" %%f in ('dir /b /o-n "..\apk\CamaraFull-*.apk" 2^>nul') do if not defined APK set "APK=..\apk\%%f"
)
if not defined APK (
  echo No se encontro ningun APK CamaraFull-*.apk.
  pause
  exit /b 1
)
where adb >nul 2>nul
if errorlevel 1 (
  echo adb no esta en PATH. Instala Android Platform-Tools o usa la instalacion manual.
  pause
  exit /b 1
)
adb devices
echo Instalando %APK% (actualizacion sin borrar datos)...
adb install -r -d "%APK%"
if not errorlevel 1 (
  echo Listo. Abre CamaraFull en el telefono.
  pause
  exit /b 0
)
echo.
echo No se pudo actualizar. Si la firma cambio, desinstala primero:
echo   adb uninstall com.mym.control
echo y vuelve a ejecutar este script (se perderan licencia y ajustes guardados).
pause
exit /b 1
