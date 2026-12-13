@echo off
cd /d "%~dp0"
title Flux Client 2.0.0 Dev
echo ==========================================
echo Starting Flux Client 2.0.0 Dev Launch...
echo ==========================================
call gradlew.bat runClient
pause
