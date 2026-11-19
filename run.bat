@echo off
setlocal EnableDelayedExpansion
cd /d "%~dp0"

if not exist "lib\sqlite-jdbc-3.54.1.0.jar" (
  echo No se encontro lib\sqlite-jdbc-3.54.1.0.jar.
  echo Mantén la carpeta lib junto al proyecto.
  pause
  exit /b 1
)

if not exist "target\classes" mkdir "target\classes"
(
  for /r "src\main\java" %%F in (*.java) do (
    set "SOURCE_PATH=%%~fF"
    set "SOURCE_PATH=!SOURCE_PATH:\=/!"
    echo "!SOURCE_PATH!"
  )
) > "target\sources.args"

javac -encoding UTF-8 --release 17 -d "target\classes" @target\sources.args
if errorlevel 1 (
  echo.
  echo No se pudo compilar PARCHIS. Revisa la instalacion del JDK.
  pause
  exit /b 1
)
if exist "src\main\resources" xcopy /e /i /y "src\main\resources" "target\classes" >nul

set "JAVA_SPEC="
for /f "tokens=2 delims==" %%V in ('java -XshowSettings:properties -version 2^>^&1 ^| findstr /C:"java.specification.version"') do set "JAVA_SPEC=%%V"
set "JAVA_SPEC=!JAVA_SPEC: =!"
if not defined JAVA_SPEC set "JAVA_SPEC=0"
if !JAVA_SPEC! GEQ 24 (
  java --enable-native-access=ALL-UNNAMED -cp "target\classes;lib\sqlite-jdbc-3.54.1.0.jar" mx.parchis.Main
) else (
  java -cp "target\classes;lib\sqlite-jdbc-3.54.1.0.jar" mx.parchis.Main
)
if errorlevel 1 pause
