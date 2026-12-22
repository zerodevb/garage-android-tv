#!/bin/zsh
# Draws Garage Player's home screen banner and icon from player-logo.html.
cd "${0:A:h}"; OUT=../player/res/drawable-nodpi
shot() { local T=$(mktemp -d); perl -e 'alarm 30; exec @ARGV' "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --user-data-dir="$T" --allow-file-access-from-files --hide-scrollbars --window-size=$2 --screenshot="$PWD/$OUT/$3" "file://$PWD/player-logo.html$1" 2>&1 | grep written; rm -rf "$T"; }
shot "" 640,360 banner.png & shot "?icon" 512,512 icon.png & wait
