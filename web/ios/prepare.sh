#!/bin/sh
# Copies the web app next to this project (Web/) and puts the icon in place. Run from this folder.
set -e
cd "$(dirname "$0")"
rm -rf Web && cp -R ../basil-iphone Web
echo "Web app copied. Now run: xcodegen && open Basil.xcodeproj"
