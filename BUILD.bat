@echo off
setlocal EnableExtensions
cd /d "%~dp0"
if not exist "gradlew.bat" goto missing
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" goto checkjava
set "JAVA_HOME="
where javac.exe >nul 2>&1
if errorlevel 1 goto nojava
for /f "delims=" %%J in ('where javac.exe') do if not defined JAVA_HOME for %%K in ("%%~dpJ..") do set "JAVA_HOME=%%~fK"
:checkjava
"%JAVA_HOME%\bin\javac.exe" -version > "%~dp0build-log.txt" 2>&1
findstr /b /c:"javac 17." /c:"javac 17 " "%~dp0build-log.txt" >nul
if errorlevel 1 goto nojava
set "PATH=%JAVA_HOME%\bin;%PATH%"
if not exist "OUTPUT" mkdir "OUTPUT"
if not exist "OUTPUT\." goto copyfailed
if exist "OUTPUT\customgui-0.9.9.6.1.jar" del /q "OUTPUT\customgui-0.9.9.6.1.jar"
echo Building. First build downloads Forge and Gradle. Please wait.
call gradlew.bat --no-daemon --console=plain clean build >> "%~dp0build-log.txt" 2>&1
if errorlevel 1 goto failed
call gradlew.bat --no-daemon --console=plain exportModJar >> "%~dp0build-log.txt" 2>&1
if errorlevel 1 goto copyfailed
if not exist "OUTPUT\customgui-0.9.9.6.1.jar" goto copyfailed
echo SUCCESS: "%~dp0OUTPUT\customgui-0.9.9.6.1.jar"
explorer.exe "%~dp0OUTPUT"
pause
exit /b 0
:nojava
echo JDK 17 required. Set JAVA_HOME to your JDK 17 installation folder.
echo JDK 17 required. > "%~dp0build-log.txt"
pause
exit /b 1
:missing
echo Extract the entire ZIP before running BUILD.bat.
pause
exit /b 1
:failed
echo BUILD FAILED. Send build-log.txt to diagnose.
pause
exit /b 1

:copyfailed
echo BUILD SUCCESSFUL, but JAR export failed. Check build\libs and OUTPUT.
pause
exit /b 2
