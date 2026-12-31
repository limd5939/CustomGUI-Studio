@echo off
setlocal EnableExtensions EnableDelayedExpansion
cd /d "%~dp0"
set "JAVAC=javac.exe"
set "JAVA=java.exe"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" (
  set "JAVAC=%JAVA_HOME%\bin\javac.exe"
  set "JAVA=%JAVA_HOME%\bin\java.exe"
)
"%JAVAC%" -version
if errorlevel 1 goto nojava
set "DIR=%TEMP%\cgui-regression-%RANDOM%-%RANDOM%"
if exist "%DIR%" (
  echo Temporary path already exists. Start TEST.bat again.
  exit /b 1
)
mkdir "%DIR%" || exit /b 1
set "ARGS="
for /f "usebackq delims=" %%T in ("TESTS\STANDALONE-LIST.txt") do set "ARGS=!ARGS! TESTS/%%T.java"
"%JAVAC%" --release 17 -encoding UTF-8 -proc:none -sourcepath src/main/java -d "%DIR%" !ARGS!
if errorlevel 1 goto failed
for /f "usebackq delims=" %%T in ("TESTS\STANDALONE-LIST.txt") do (
  "%JAVA%" -cp "%DIR%" dev.customgui.%%T
  if errorlevel 1 goto failed
)
rmdir /s /q "%DIR%"
echo All standalone regression tests passed.
pause
exit /b 0
:failed
echo Test failed. Please send the console output.
if defined DIR if exist "%DIR%" rmdir /s /q "%DIR%"
pause
exit /b 1
:nojava
echo JDK 17 or newer is required for the standalone tests.
pause
exit /b 1
