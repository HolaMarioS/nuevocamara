@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

set "ADB=adb"
where adb >nul 2>nul
if errorlevel 1 (
  if defined ANDROID_HOME if exist "%ANDROID_HOME%\platform-tools\adb.exe" set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
)
"%ADB%" version >nul 2>nul
if errorlevel 1 (
  echo ERROR: adb no esta instalado o no esta en PATH.
  echo Descarga Android Platform-Tools: https://developer.android.com/tools/releases/platform-tools
  echo O instala desde el movil siguiendo INSTALADOR-ANDROID14.md.
  pause
  exit /b 1
)

set "APK=%~1"
if "%APK%"=="" (
  for /f "delims=" %%f in ('dir /b /o-n "CamaraFull-*.apk" 2^>nul') do if not defined APK set "APK=%%f"
)
if not defined APK (
  for /f "delims=" %%f in ('dir /b /o-n "..\apk\CamaraFull-*.apk" 2^>nul') do if not defined APK set "APK=..\apk\%%f"
)
if not defined APK (
  echo ERROR: no se encontro ningun APK CamaraFull-*.apk.
  pause
  exit /b 1
)
echo APK a instalar: %APK%

echo Dispositivos conectados:
"%ADB%" devices
echo.
echo Instalando (actualizacion sin borrar datos)...
"%ADB%" install -r "%APK%"
if not errorlevel 1 (
  echo Instalacion correcta.
  "%ADB%" shell am start -n com.mym.control/.MainActivity >nul 2>nul
  echo Listo. Se ha abierto CamaraFull en el telefono.
  pause
  exit /b 0
)

echo.
echo No se pudo actualizar sin borrar datos.
echo Lo mas habitual es que la version instalada tenga otra firma.
echo Si aceptas perder la licencia y los ajustes guardados, ejecuta:
echo   adb uninstall com.mym.control
echo y vuelve a ejecutar este instalador.
pause
exit /b 1
