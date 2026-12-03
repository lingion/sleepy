# Current Code State (Before Fix)

- `JwWakeUpCompatParsers.kt`:
  - `WakeUpCompat.parseKingoSuperHtml` chain 3 (`#kbDiv`) uses `cell.text().trim()` with `substringBeforeLast('(')` and `substringAfterLast('(')`, which drops all preceding courses in multi-course cells and corrupts the last course's name.
  - `WakeUpCompat.parseKingoSuperHtml` `emit()` splits `weeksText` by `,` before checking parity, so `3-4,8-11,13-18双周` treats `3-4` and `8-11` as every-week (`type = 0`) instead of even-week (`type = 2`).
- `JwWebViewFrameCapture.kt`:
  - `FrameTraversalTree.ANCHORS` lists `mytable`, `reportArea`, `xkinfo`, but omits `kbDiv`.
