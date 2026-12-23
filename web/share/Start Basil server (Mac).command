#!/bin/sh
# Double-click on a Mac: serves Basil for iPhone over your hotspot / Wi-Fi.
cd "$(dirname "$0")"
python3 serve.py --https
