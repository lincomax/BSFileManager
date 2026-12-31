#!/usr/bin/env bash
# Install the APK on the emulator, open it, swipe through the windows, then delete a folder and a file inside folders, and restore them from the Recycle Bin, make, open and extract zip and 7z archives, and hide the popup of one that takes longer. Fails if it crashed or they didn't survive.
set -u
APK="$1"
PKG=bs.file.manager
DIR=$(dirname "$0")
SHOTS=screenshots
NESTED=DCIM/nest/deep/nested.txt
mkdir -p "$SHOTS"

stop_emulator() {
  # the emulator often won't exit on its own, which leaves the job hanging
  adb emu kill || true
  sleep 5
  pkill -9 -f qemu-system || true
}

shot() { adb exec-out screencap -p > "$SHOTS/$1.png" || true; }

# puts a screenshot in the log as text, for reading it where artifacts can't be downloaded
print_shot() { echo "SHOT-BEGIN $1"; base64 -w 4000 "$SHOTS/$1.png"; echo "SHOT-END $1"; }

print_ui() {
  adb shell uiautomator dump /data/local/tmp/ui.xml > /dev/null 2>&1
  echo "ON SCREEN:"
  adb shell cat /data/local/tmp/ui.xml | grep -oE '(text|content-desc)="[^"]+"' | sort -u
}

fail() {
  echo "FAILED: $1"
  adb logcat -d -b crash | head -40
  shot failed
  print_ui
  print_shot failed
  adb shell find /sdcard/.xRecycleBS /sdcard/0-bin-check /sdcard/DCIM
  adb logcat -d | grep -iE "$PKG|AndroidRuntime|zhanghai" | tail -150
  stop_emulator
  exit 1
}

check_crash() {
  adb logcat -d -b crash > crash.txt || true
  # only crashes from this app count, not from other apps on the emulator
  if grep -q "Process: $PKG" crash.txt; then
    cat crash.txt
    fail "app crashed"
  fi
  adb shell pidof "$PKG" > /dev/null || fail "app is not running"
}

# find_now TEXT [STATE]: position of something on screen right now, see ui-find.py
find_now() {
  adb shell uiautomator dump /data/local/tmp/ui.xml > /dev/null 2>&1
  at=$(adb shell cat /data/local/tmp/ui.xml | python3 "$DIR/ui-find.py" "$@" 2> /dev/null)
  sleep 1
  [ -n "$at" ] && echo "$at"
}

# The emulator sometimes drops input, so each step is repeated until it worked, and says how often.
# until_done TEXT CHECK [hold]: tap or hold TEXT until the command CHECK succeeds
until_done() {
  for n in 1 2 3 4 5; do
    if at=$(find_now "$1"); then
      if [ "${3:-tap}" = hold ]; then adb shell input swipe $at $at 1000; else adb shell input tap $at; fi
    fi
    sleep 3
    if eval "$2"; then echo "'$1' done after $n"; return 0; fi
  done
  fail "'$1' didn't do anything"
}

on_screen() { find_now "$@" > /dev/null; }

# for what takes a while, instead of repeating the step that leads to it
wait_for() {
  for _ in 1 2 3 4 5 6 7 8; do on_screen "$@" && return 0; done
  return 1
}

# the front window's name is on its chip, the others only have a description
in_front() {
  adb shell uiautomator dump /data/local/tmp/ui.xml > /dev/null 2>&1
  adb shell cat /data/local/tmp/ui.xml | grep -q "text=\"$1\""
}

read -r W H <<< "$(adb shell wm size | tail -1 | grep -oE '[0-9]+x[0-9]+' | tr 'x' ' ')"
swipe() {
  if [ "$1" = left ]; then from=$((W * 85 / 100)); to=$((W * 15 / 100)); else from=$((W * 15 / 100)); to=$((W * 85 / 100)); fi
  adb shell input swipe $from $((H / 2)) $to $((H / 2)) $2
}

# swipe_to DIRECTION WINDOW
swipe_to() {
  for n in 1 2 3 4 5 6; do
    # the emulator is too slow to see much of a quicker swipe
    ms=500
    swipe $1 $ms
    sleep 3
    if in_front "$2"; then echo "swiped $1 to $2 after $n, ${ms}ms"; return 0; fi
    echo "swipe $1 number $n (${ms}ms) didn't reach $2"
  done
  fail "can't swipe to $2"
}

adb install -r "$APK" || exit 1
adb shell appops set "$PKG" MANAGE_EXTERNAL_STORAGE allow
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb shell "mkdir -p /sdcard/0-bin-check/sub && echo keep-me > /sdcard/0-bin-check/sub/inner.txt"
adb shell "mkdir -p /sdcard/0-gone-check && echo bye > /sdcard/0-gone-check/inner.txt"
adb shell "mkdir -p /sdcard/DCIM/nest/deep && echo keep-me-too > /sdcard/$NESTED"
adb shell "mkdir -p /sdcard/0-7z-check/pack/sub && echo keep-me-secret > /sdcard/0-7z-check/pack/sub/inner.txt && head -c 3000000 /dev/urandom > /sdcard/0-7z-check/pack/random"
adb logcat -c
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
sleep 15
shot 1-local
# around all the windows and back to Local, then the other way
swipe_to left "Recycle Bin"
swipe_to left Network
swipe_to left Local
swipe_to right Network
swipe_to right "Recycle Bin"
swipe_to right Local
check_crash

until_done 0-bin-check "on_screen Delete" hold
shot 2-selected
until_done Delete "on_screen OK"
shot 3-delete-dialog
until_done OK "! adb shell ls /sdcard/0-bin-check > /dev/null 2>&1"
adb shell find /sdcard/.xRecycleBS | grep -q "0-bin-check/sub/inner.txt" || fail "deleted folder isn't in the bin"

swipe_to left "Recycle Bin"
on_screen 0-bin-check || fail "Recycle Bin window doesn't list the folder"
shot 4-recycle-bin
until_done 0-bin-check "on_screen Restore" hold
shot 5-bin-selected
until_done Close "! on_screen Restore"
until_done 0-bin-check "on_screen Restore"
shot 6-bin-details
until_done Restore "adb shell ls /sdcard/0-bin-check > /dev/null 2>&1"
[ "$(adb shell cat /sdcard/0-bin-check/sub/inner.txt | tr -d '\r\n')" = keep-me ] || fail "folder wasn't restored"
adb shell find /sdcard/.xRecycleBS | grep -q "0-bin-check" && fail "restored folder left something in the bin"
shot 7-bin-empty

# the same for a file inside folders
swipe_to right Local
until_done DCIM "on_screen nest"
until_done nest "on_screen deep"
until_done deep "on_screen nested.txt"
until_done nested.txt "on_screen Delete" hold
until_done Delete "on_screen OK"
until_done OK "! adb shell ls /sdcard/$NESTED > /dev/null 2>&1"
adb shell find /sdcard/.xRecycleBS | grep -q "$NESTED" || fail "deleted file isn't in the bin"
until_done "Internal Storage" "on_screen Alarms"
# restoring has to bring its folders back too
adb shell rm -r /sdcard/DCIM/nest
swipe_to left "Recycle Bin"
until_done nested.txt "on_screen Restore"
until_done Restore "adb shell ls /sdcard/$NESTED > /dev/null 2>&1"
[ "$(adb shell cat /sdcard/$NESTED | tr -d '\r\n')" = keep-me-too ] || fail "file wasn't restored"
adb shell find /sdcard/.xRecycleBS | grep -q DCIM && fail "restored file left something in the bin"

# unchecking the box deletes for good, and leaves everything else alone
swipe_to right Local
until_done 0-gone-check "on_screen Cut" hold
until_done Delete "on_screen OK"
on_screen Delete && fail "delete dialog doesn't start on the Recycle Bin"
# the title turns into Delete
until_done "Move to Recycle Bin" "on_screen Delete"
shot 9-delete-unchecked
until_done OK "! adb shell ls /sdcard/0-gone-check > /dev/null 2>&1"
adb shell find /sdcard/.xRecycleBS | grep -q "0-gone-check" && fail "permanently deleted folder went to the bin"
[ "$(adb shell cat /sdcard/0-bin-check/sub/inner.txt | tr -d '\r\n')" = keep-me ] || fail "deleting one folder touched another"

# Empty Recycle Bin
until_done 0-bin-check "on_screen Cut" hold
until_done Delete "on_screen OK"
until_done OK "! adb shell ls /sdcard/0-bin-check > /dev/null 2>&1"
swipe_to left "Recycle Bin"
until_done "More options" "on_screen 'Empty Recycle Bin'"
until_done "Empty Recycle Bin" "on_screen Delete"
shot 10-empty-dialog
until_done Delete "! adb shell find /sdcard/.xRecycleBS | grep -q 0-bin-check"

# pin a folder from its own menu: it goes above everything, and unpinning puts it back
row_y() { find_now "$1" | cut -d' ' -f2; }
is_above() { a=$(row_y "$1"); b=$(row_y "$2"); [ -n "$a" ] && [ -n "$b" ] && [ "$a" -lt "$b" ]; }
open_row_menu() {
  for _ in 1 2 3; do
    adb shell input tap $((W * 992 / 1080)) "$(row_y "$1")"
    sleep 3
    on_screen "$2" && return 0
  done
  fail "menu of '$1' doesn't have '$2'"
}
swipe_to right Local
is_above Alarms Download || fail "folders aren't in name order to begin with"
open_row_menu Download "Pin to top"
until_done "Pin to top" "is_above Download Alarms"
shot 11-pinned
open_row_menu Download Unpin
shot 12-unpin-menu
adb shell input keyevent BACK
sleep 2

# large icons and a long name, only for the screenshot
adb shell touch /sdcard/a-file-name-that-is-much-too-long-to-fit-on-a-single-line-of-the-list_1.2.3.txt
until_done "Navigate up" "on_screen Settings"
until_done Settings "on_screen Interface"
for _ in 1 2 3; do
  on_screen "Large icons" && break
  adb shell input swipe $((W / 2)) $((H * 7 / 10)) $((W / 2)) $((H * 4 / 10)) 500
  sleep 2
done
at=$(find_now "Large icons") && adb shell input tap $at
sleep 2
adb shell input keyevent BACK
sleep 3
shot 13-large-icons
check_crash
# not Download: the path bar keeps showing the last opened folder, which would be found instead of the row
until_done Music "! on_screen Alarms"
adb shell input keyevent BACK
sleep 2
open_row_menu Download Unpin
until_done Unpin "is_above Alarms Download"

# A folder made by something else while the app is open, at the top of the list. Only says when it shows up, since the list may keep its place with the folder just above the screen.
adb shell mkdir /sdcard/0-0-new-check
sleep 5
shot 19-new-folder
if on_screen 0-0-new-check; then
  echo "NEW FOLDER: on screen by itself"
else
  # slow and short, to not pull to refresh
  adb shell input swipe $((W / 2)) $((H * 4 / 10)) $((W / 2)) $((H * 4 / 10 + 300)) 1000
  sleep 3
  if on_screen 0-0-new-check; then
    echo "NEW FOLDER: listed, but only on screen after scrolling up"
  else
    until_done "More options" "on_screen Refresh"
    until_done Refresh "! on_screen Refresh"
    sleep 3
    adb shell input swipe $((W / 2)) $((H * 4 / 10)) $((W / 2)) $((H * 4 / 10 + 300)) 1000
    sleep 3
    if on_screen 0-0-new-check; then echo "NEW FOLDER: only listed after Refresh"; else echo "NEW FOLDER: not listed, even after Refresh"; fi
  fi
  shot 20-new-folder-after
fi
adb shell rmdir /sdcard/0-0-new-check
sleep 5

# A zip, and a 7z without and one with a password: made here, opened with the 7-Zip of the computer this runs on, then extracted and opened here.
PASSWORD=Secret7z
command -v 7z > /dev/null || sudo apt-get install -y 7zip
adb pull /sdcard/0-7z-check/pack original > /dev/null
# type_into FIELD TEXT, with the FIELD's id
type_into() {
  until_done "id/$1" "on_screen id/$1 focused"
  adb shell input text "$2"
  sleep 2
}
until_done 0-7z-check "on_screen pack"
open_row_menu pack Compress
until_done Compress "on_screen 'Create archive'"
until_done .zip "on_screen .zip checked"
until_done OK "adb shell ls /sdcard/0-7z-check/pack.zip > /dev/null 2>&1"
adb pull /sdcard/0-7z-check/pack.zip pack.zip > /dev/null
unzip -q pack.zip -d zipped || fail "zip can't be opened elsewhere"
diff -r original zipped/pack || fail "zip has other files than it should"
adb shell rm /sdcard/0-7z-check/pack.zip
sleep 5
open_row_menu pack Compress
until_done Compress "on_screen 'Create archive'"
until_done .7z "on_screen .7z checked"
until_done OK "adb shell ls /sdcard/0-7z-check/pack.7z > /dev/null 2>&1"
adb pull /sdcard/0-7z-check/pack.7z plain.7z > /dev/null
7z x -oplain plain.7z > 7z.txt || { cat 7z.txt; fail "7z without a password can't be opened elsewhere"; }
diff -r original plain/pack || fail "7z without a password has other files than it should"
adb shell rm /sdcard/0-7z-check/pack.7z
sleep 5
open_row_menu pack Compress
until_done Compress "on_screen 'Create archive'"
until_done .7z "on_screen .7z checked"
type_into passwordEdit "$PASSWORD"
type_into repeatPasswordEdit "$PASSWORD"
shot 14-7z-dialog
until_done OK "adb shell ls /sdcard/0-7z-check/pack.7z > /dev/null 2>&1"
adb pull /sdcard/0-7z-check/pack.7z pack.7z > /dev/null
7z l -pwrong pack.7z > /dev/null 2>&1 && fail "file names in the 7z aren't hidden"
7z x -p"$PASSWORD" -ounpacked pack.7z > 7z.txt || { cat 7z.txt; fail "7z can't be opened elsewhere"; }
diff -r original unpacked/pack || fail "7z has other files than it should"

adb shell rm -r /sdcard/0-7z-check/pack
open_row_menu pack.7z Extract
until_done Extract "on_screen 'Extract here (1)'"
until_done "Extract here (1)" "wait_for 'Password required'"
type_into passwordEdit wrong
until_done OK "wait_for 'Wrong password'"
shot 15-7z-wrong-password
type_into passwordEdit "$PASSWORD"
is_extracted() {
  rm -rf extracted
  adb pull /sdcard/0-7z-check/pack/pack extracted > /dev/null 2>&1 && diff -r original extracted > /dev/null
}
until_done OK is_extracted

adb shell rm -r /sdcard/0-7z-check/pack
is_opened() {
  # unless the password is still known from extracting
  if on_screen "Password required"; then
    type_into passwordEdit "$PASSWORD"
    until_done OK "wait_for pack"
  fi
  on_screen pack
}
until_done pack.7z is_opened
until_done pack "on_screen random"
shot 16-7z-opened
check_crash
adb shell input keyevent BACK
sleep 2
adb shell input keyevent BACK
sleep 2

# The popup of something that takes longer: no notification until it's hidden, and one with the result in the end. Its progress keeps changing, which uiautomator can't read, so this asks Android instead.
has_popup() { adb shell dumpsys activity activities | grep -E "Resumed" | grep -q FileJobProgressDialog; }
notifications() { adb shell dumpsys notification --noredact | grep -A 60 "NotificationRecord.*pkg=$PKG" | grep -E "android.(title|text)="; }
adb shell "mkdir /sdcard/0-7z-check/large && head -c 150000000 /dev/urandom > /sdcard/0-7z-check/large/random"
sleep 5
on_screen large || until_done 0-7z-check "on_screen large"
open_row_menu large Compress
until_done Compress "on_screen 'Create archive'"
until_done .7z "on_screen .7z checked"
until_done OK has_popup
shot 17-popup
notifications | grep -q "large.7z" && fail "there's a notification although the popup isn't hidden"
# the same as its Hide button
adb shell input keyevent BACK
sleep 3
has_popup && fail "popup wasn't hidden"
notifications | grep -q "large.7z" || { notifications; fail "no notification after hiding the popup"; }
for _ in $(seq 60); do notifications | grep -q Finished && break; sleep 5; done
notifications
notifications | grep -q Finished || fail "no notification with the result"
adb shell ls /sdcard/0-7z-check/large.7z || fail "large 7z is missing"
check_crash

# the sort menu stays open after its box is tapped
until_done "View and sort" "on_screen 'Only for this folder'"
at=$(find_now "Only for this folder")
adb shell input tap $at
sleep 3
on_screen "Only for this folder" || fail "the sort menu closed"
shot 18-sort-menu
adb shell input tap $at
sleep 3
on_screen "Only for this folder" || fail "the sort menu closed"
adb shell input keyevent BACK
sleep 2
for _ in 1 2 3 4 5; do
  on_screen Alarms && break
  adb shell input keyevent BACK
  sleep 2
done
adb shell rm -r /sdcard/0-7z-check

# a narrower screen with bigger text, where the window icons used to get cut off
adb shell wm density 480
adb shell settings put system font_scale 1.15
sleep 6
shot 8-large
check_crash
for name in 14-7z-dialog 17-popup 18-sort-menu; do print_shot $name; done
echo "Launch check passed"
stop_emulator
