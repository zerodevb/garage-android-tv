#!/bin/zsh
# Reversible cleanup for the Sony BRAVIA (ATV3, Android 9). Uses `pm disable-user`: nothing is uninstalled.
#   zsh debloat.sh            show what would change
#   zsh debloat.sh --apply    disable the packages below
#   zsh debloat.sh --restore  enable everything this script disabled, and normal animations
set -e
WANT=$SONY_TV   # SONY_TV=<ip>:5555 in front of the command picks another TV
for f in "${0:A:h}/../garage.env" "${0:A:h}/garage.env"; do [ -f "$f" ] && source "$f"; done
TV=${WANT:-$SONY_TV}   # your TV, as ip:5555, from garage.env
a() { adb -s $TV shell "$@" </dev/null; }

PACKAGES=(
  # tracking and remote diagnostics
  tv.samba.ssm                              # Samba TV: recognises what is on screen, for adverts
  com.qterics.da.product                    # remote diagnostics agent
  com.sony.dtv.da.service                   # Sony remote support agent
  com.sony.dtv.sonybugreportsys
  com.google.android.tv.bugreportsender
  com.google.android.feedback
  com.google.android.partnersetup
  # adverts and promotions
  com.sony.dtv.promos
  com.sony.dtv.sonyselect
  com.sony.dtv.discovery                    # Discover button's recommendation bar
  # shop demo, hotel/professional mode (b2b.hotelmode must stay: the Action Menu's service uses it)
  com.sony.dtv.demomode
  com.sony.dtv.demosupport
  com.sony.dtv.multiscreendemo
  com.sony.dtv.b2b.prosettings
  com.sony.dtv.b2b.importexport
  com.sony.dtv.b2b.rs232csupport
  com.sony.dtv.b2b.vendorprotocol
  # unused apps and help
  com.sony.dtv.smarthelp
  com.sony.dtv.imanual
  com.sony.dtv.youview                      # UK only
  com.youview.tv.servicehost                # UK only
  com.google.android.music                  # service closed in 2020
  com.google.android.play.games
  com.google.android.syncadapters.calendar
  com.google.android.syncadapters.contacts
  com.google.android.onetimeinitializer
  com.google.android.sss.authbridge
)

[ -n "$TV" ] || [[ "$1" != --* ]] || { echo "Set SONY_TV=<tv-ip>:5555 in garage.env"; exit 1; }
if [[ "$1" == --* ]]; then   # each TV has its own undo list, named after its serial number
  ID=$(a getprop ro.serialno | tr -d '\r'); [ -n "$ID" ] || { echo "Can't reach $TV"; exit 1; }
  LOG="${0:A:h}/disabled-packages.txt.$ID"
fi
case "$1" in
  --restore)
    [ -f "$LOG" ] || { echo "Nothing to restore."; exit 0; }
    while read -r p; do a pm enable --user 0 $p; done < "$LOG"
    for s in window_animation_scale transition_animation_scale animator_duration_scale; do a settings put global $s 1.0; done
    mv "$LOG" "$LOG.restored" ;;
  --apply)
    enabled=$(a pm list packages -e | tr -d '\r')
    for p in $PACKAGES; do
      print -r -- "$enabled" | grep -qx "package:$p" || { echo "skip (absent or already off): $p"; continue; }
      if a pm disable-user --user 0 $p | grep -q disabled-user; then echo "off: $p"; echo $p >> "$LOG"; else echo "FAILED: $p"; fi
    done
    for s in window_animation_scale transition_animation_scale animator_duration_scale; do a settings put global $s 0.5; done ;;
  *) print -l $PACKAGES; echo; echo "Run with --apply to disable these." ;;
esac
