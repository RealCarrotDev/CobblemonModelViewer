@echo off
title Loading the model viewer, takes about a minute. Close the game window when done.
rem Double-click, or drop a .bbmodel file on this icon
set "APT_MODEL=%~1"
call "%~dp0start.bat" mymodel
if errorlevel 1 (
  echo.
  echo The viewer didn't start. If another viewer window is still open, close it and try again.
  pause
)
