# BS Files to-do

Not part of the app. Notes on things to come back to.

## Come back to

### Rotation

- The app doesn't rotate with the phone. Nothing forces portrait, but Amaze locks the screen to its current direction while asking for storage or All files access permission, and when another app shares files to it. Some of those paths never unlock it again (for example after All files access is granted in Android settings), so the lock lasts until the app is fully closed. To test: turn auto-rotate on, swipe BS Files out of recent apps, reopen it and turn the phone. Code: the `Utils.disableScreenRotation()` calls in `PermissionsActivity` and `MainActivity`.
- Once it rotates, landscape on a Pixel 5 is wider than 720dp, so it uses the wide layout (`layout-w720dp`) with the side menu pinned open on the left. Problems there:
  - The side menu header gets an empty strip above it. `Drawer.addStatusBarGapAboveHeader()` adds a status-bar-height gap, but in this layout the menu doesn't sit behind the status bar. It also reads the `status_bar_height` dimen instead of the real window insets.
  - BS Black: the status bar turns black instead of matching the #333333 top bar. `MainActivity.updateViews()` makes it transparent, but this layout isn't drawn behind it.
  - Turning back to portrait probably leaves the side menu open. `Drawer.refactorDrawerLockMode()` no longer calls `close()`, and the menu restores the pinned-open state from landscape.
- Decide whether to fix these or lock the app to portrait.

### Amaze bugs (from 3.11.5)

- Text editor cuts off files of about 51–57 KB: they open editable but only the first 51,200 characters load, and saving deletes the rest. The "too long" check in `ReadTextFileCallable` misses these sizes.
- Sorting can crash: "None on top" with sort by Size or Type mixes name and size comparisons in `FileListSorter` ("Comparison method violates its general contract").
- Copy/move of a folder fails when the destination path starts with the same text (Music into Music2). `Operations.isCopyLoopPossible` only checks whether one path contains the other. Leaves an empty folder behind; moves fall back to slow copy-and-delete.
- `ExtractService`: busy-waits on a full CPU core while the password prompt is open; an unexpected error restarts extraction over and over, one folder level deeper each time; extracted folder name is always lowercase (`CompressedHelper.getFileName`).
- `DeleteTask`: each deleted file rescans the whole selection (500 files = 250,000 rescans).
- `ZipService`: empty folders are left out of the zip; a failure keeps the half-written zip with no error shown.
- RAR files get the archive icon, Extract option and "Open with" entry, but the fdroid flavor can't decompress them.
- FTP server: if the saved password can't be decrypted it starts with anonymous read-write access; anonymous read-write is also the default before a password is set.
- `.aze` encrypted files and saved passwords all use the same fixed IV (upstream TODO).
- Minor: process viewer shows a move as a copy; APK install opens the installer before "allow installs" is granted; extensionless names ending in tar/zip/rar/gz (like "guitar") are treated as archives; restarting the FTP server can freeze the screen up to 10 s.

## Possible

- "Open with Amaze": the label (`open_with_amaze` string) on the `teamamaze.xyz/open_file` link handler in `AndroidManifest.xml`. Amaze File Utilities uses these links to jump to a file in the file manager, so the label only shows up if you use that app. Change it to "Open with BS Files" if you start using File Utilities.
- Unused things in the APK (checked in 3.11.5.6, 12.7 MB):
  - `shrinkResources` isn't set, so all unused resources ship: old Amaze drawer header images (about 216 KB), 8 `properties_*` layouts, donation and licenses layouts, about 30 icons (Telegram, XDA, payment…), about 78 strings.
  - `librootoperations.so` (2.26 MB, 4 ABIs) is only used for one root-mode "is folder" check that runs without root; the x86 copies (1.2 MB) only run on emulators.
  - BouncyCastle is about 40% of the code: `proguard.cfg` keeps about 3,600 classes, including post-quantum ones and 1.2 MB of PQC tables. Only needed for SSH keys and the FTPS certificate.
  - `ErrorActivity` can't open anymore (ACRA launched it), so its Telegram/GitHub buttons are never seen.
  - AboutLibraries leftovers: its activity is still in the manifest and its styles/resources ship.
  - "Amaze Image Viewer / Video Player / Music Player / Document Viewer" open-with entries only ask to download Amaze File Utilities; on by default (Settings › Behavior › Disable player intent filters).
  - Cloud (Box, Dropbox, Drive, OneDrive) is hidden but its code, strings, icons and permission ship.
  - A keep rule ships every MPAndroidChart type; only pie and line are used.
  - logback still writes WARN/ERROR to `cache/logs.txt`, and nothing reads it now.
  - Small: commons-net test file, unused FTP server config, multidex (not needed at Android 6+), legacy-support-v13 for one drawer toggle, Android TV launcher entry.
- Dead source (doesn't ship): base `main_toolbar`, `layout_appbar`, `layout_search`, `dialog_delete`, `grid_header`, `list_header`, `dialog_colorpicker` and `ripple*` are always overridden by their `-v16`/`-v21`/`-v22` copies at minSdk 23. Some were edited in both places. Also 91 checks for Android versions below 6.0 across 43 files.
