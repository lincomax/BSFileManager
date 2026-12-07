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

## Possible

- "Open with Amaze": the label (`open_with_amaze` string) on the `teamamaze.xyz/open_file` link handler in `AndroidManifest.xml`. Amaze File Utilities uses these links to jump to a file in the file manager, so the label only shows up if you use that app. Change it to "Open with BS Files" if you start using File Utilities.
