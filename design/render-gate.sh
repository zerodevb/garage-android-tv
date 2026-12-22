#!/bin/zsh
# Renders the 3D glass gate once into assets/gate.png (transparent).
cd "${0:A:h}"
mkdir -p assets; T=$(mktemp -d)
perl -e 'alarm 40; exec @ARGV' "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --use-angle=metal --enable-gpu --user-data-dir="$T" --allow-file-access-from-files --hide-scrollbars --window-size=1920,1080 --default-background-color=00000000 --virtual-time-budget=3000 --enable-logging=stderr --screenshot="$PWD/assets/gate.png" "file://$PWD/gate-render.html" 2>&1 | grep -iE "CONSOLE|written"
rm -rf "$T"
