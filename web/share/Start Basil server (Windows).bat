@echo off
rem Double-click on Windows (needs Python from python.org). Plain http unless OpenSSL is installed.
cd /d "%~dp0"
python serve.py --https || python serve.py
pause
