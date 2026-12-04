@echo off
rem Kaynaklar goreli yolla derlenir (klasor adindaki bosluk/Turkce karakter sorun cikarmaz).
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
javac -encoding UTF-8 --release 17 -d out src\adaptor\*.java src\adaptor\legacy\*.java
if errorlevel 1 exit /b 1
echo Derlendi: out\
