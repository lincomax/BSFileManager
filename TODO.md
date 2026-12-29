# BS File Manager to-do

Not part of the app. Notes on things to come back to.

## Come back to

### New window

- "New window" in the top bar ⋮ menu is Material's own feature: it opens a separate copy of the app in Android's recent apps, not one of the swipeable windows. The plan is for "open in new window" to open a folder or saved connection as an extra swipeable window instead, and replace this item. Code: `action_new_task` in `FileListFragment.kt`, and `action_open_in_new_task` on the path bar in `BreadcrumbLayout.kt`.

### Terminal

- "Open in terminal" in the top bar ⋮ menu only works with Terminal Emulator for Android (`jackpal.androidterm`) or another app that has a `TermHere` share target. Without one it does nothing, and on network and archive folders it does nothing at all (there's a `// TODO` in `openInTerminal()`). Code: `terminal/Terminal.kt` and `openInTerminal()` in `FileListFragment.kt`.

## Possible

- Nothing yet.
