@echo off
rem Uses its own Java 21 (downloaded the first time), so nothing has to be installed
if exist "%~dp0..\gradle-home" set "GRADLE_USER_HOME=%~dp0..\gradle-home"
if exist "%~dp0..\tools\jdk-21.0.13.1+2" set "JAVA_HOME=%~dp0..\tools\jdk-21.0.13.1+2"& goto run
if exist "%~dp0java\ready.txt" goto java
echo First start: downloading Java, Minecraft and Cobblemon. This takes a few minutes...
if not exist "%~dp0java" mkdir "%~dp0java"
"%SystemRoot%\System32\curl.exe" -fL --retry 3 -o "%~dp0java\java.zip" "https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jdk/hotspot/normal/eclipse" || goto failed
"%SystemRoot%\System32\tar.exe" -xf "%~dp0java\java.zip" -C "%~dp0java" --strip-components=1 || goto failed
del "%~dp0java\java.zip"
echo ok> "%~dp0java\ready.txt"
:java
set "JAVA_HOME=%~dp0java"
:run
cd /d "%~dp0"
call "%~dp0gradlew.bat" --no-daemon --console=plain %*
exit /b %errorlevel%
:failed
echo Java could not be downloaded. Check your internet connection and try again.
exit /b 1
