@echo off
rem Arguman verilmezse ornek gunluk (data\app.log) kullanilir; nereden calistirilirsa calistirilsin bulunur.
if "%~1"=="" (
    java -cp "%~dp0out" adaptor.Main "%~dp0data\app.log"
) else (
    java -cp "%~dp0out" adaptor.Main %*
)
