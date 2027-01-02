# BS File Manager to-do

Not part of the app. Notes on things to come back to.

## Come back to

- New window button: make it open a blank new window. Code: `action_new_task` in `FileListFragment.kt`.
- Open in terminal: tapping it says "No application found to handle this action". Code: `terminal/Terminal.kt` and `openInTerminal()` in `FileListFragment.kt`.
- Custom icon per extension: pick which of the BS Icons an extension gets, in Settings. Code: `getIconName()` in `BsIcons.kt`, which would check the custom choices before `types.txt`.

## Possible

- BS Icons: convert the SVGs to Android's own icon format (vector drawables), if drawing them is noticeably slow in lists. Code: `getBitmap()` in `BsIcons.kt`.
