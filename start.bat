@echo off
rem Uses a Java and Gradle folder next to this one if there is one, otherwise your own Java 21
if exist "%~dp0..\tools\jdk-21.0.13.1+2" set "JAVA_HOME=%~dp0..\tools\jdk-21.0.13.1+2"
if exist "%~dp0..\gradle-home" set "GRADLE_USER_HOME=%~dp0..\gradle-home"
cd /d "%~dp0"
call "%~dp0gradlew.bat" --no-daemon --console=plain %*
