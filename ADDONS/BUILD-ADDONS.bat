@echo off
setlocal EnableExtensions
cd /d "%~dp0"
if not "%~1"=="" set "BUKKIT_API_JAR=%~1"
if not defined BUKKIT_API_JAR goto missing
if not exist "%BUKKIT_API_JAR%" goto missing
if not defined JAVA_HOME goto nojava
if not exist "%JAVA_HOME%\bin\javac.exe" goto nojava
set "JC=%JAVA_HOME%\bin\javac.exe"
set "JAR=%JAVA_HOME%\bin\jar.exe"
if not exist "..\OUTPUT" mkdir "..\OUTPUT"
if not exist "SDK" mkdir "SDK"
if exist "build-addons" rmdir /s /q "build-addons"
mkdir "build-addons\shop" "build-addons\quest" "build-addons\sdk"
"%JC%" -encoding UTF-8 --release 17 -cp "%BUKKIT_API_JAR%" -d "build-addons\shop" "bridge-api\src\dev\customgui\bukkit\api\DynamicListProvider.java" "common\src\dev\customgui\addon\Rows.java" "common\src\dev\customgui\addon\InventoryPlan.java" "shop\src\dev\customgui\addon\shop\ShopAddon.java"
if errorlevel 1 goto failed
"%JAR%" --create --file "..\OUTPUT\CustomGUI-Shop-0.3.0.jar" -C "build-addons\shop" . -C "shop\resources" plugin.yml
if errorlevel 1 goto failed
"%JC%" -encoding UTF-8 --release 17 -cp "%BUKKIT_API_JAR%" -d "build-addons\quest" "bridge-api\src\dev\customgui\bukkit\api\DynamicListProvider.java" "common\src\dev\customgui\addon\Rows.java" "common\src\dev\customgui\addon\InventoryPlan.java" "quest\src\dev\customgui\addon\quest\QuestAddon.java" "quest\src\dev\customgui\addon\quest\NpcInteractions.java" "quest\src\dev\customgui\addon\quest\NpcGuiLinks.java"
if errorlevel 1 goto failed
"%JAR%" --create --file "..\OUTPUT\CustomGUI-Quest-0.5.0.jar" -C "build-addons\quest" . -C "quest\resources" plugin.yml
if errorlevel 1 goto failed
"%JC%" -encoding UTF-8 --release 17 -d "build-addons\sdk" "bridge-api\src\dev\customgui\bukkit\api\DynamicListProvider.java"
if errorlevel 1 goto failed
"%JAR%" --create --file "SDK\CustomGUI-Bukkit-Bridge-API-1.2.0.jar" -C "build-addons\sdk" .
if errorlevel 1 goto failed
echo SUCCESS: Addons in ..\OUTPUT and SDK folder.
pause
exit /b 0
:missing
echo Supply a Spigot API 1.20.1 JAR: BUILD-ADDONS.bat "C:\path\spigot-api.jar"
echo Prebuilt addon JARs are already in OUTPUT; rebuilding addons is optional.
pause
exit /b 1
:nojava
echo Set JAVA_HOME to JDK 17.
pause
exit /b 1
:failed
echo Addon build failed. Check the compiler error above.
pause
exit /b 2
