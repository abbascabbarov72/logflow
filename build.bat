@echo off
setlocal enabledelayedexpansion
rem Kaynaklar goreli yolla derlenir (klasor adindaki bosluk/Turkce karakter sorun cikarmaz).
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
set SRCS=src\logflow\*.java
for /d %%d in (src\logflow\*) do set SRCS=!SRCS! %%d\*.java
javac -encoding UTF-8 -d out !SRCS!
if errorlevel 1 exit /b 1
xcopy /e /i /q /y resources out > nul
