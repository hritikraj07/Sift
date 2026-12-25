# Sift v1.0.0

## Highlights
- **Swipe-based photo & video cleanup**: Swipe left to mark for deletion, swipe right to keep, tap for full-screen preview, or use one-handed action buttons with multi-step Undo.
- **Inline video & audio playback**: Videos and audio play directly inside the swipe card with Media3 ExoPlayer controls (play/pause, seek, mute, replay) without navigating away.
- **Unified file cleanup & inline previews**: Swipe through accessible documents, PDFs, audio, code files, and archives directly in the same deck.
  - Multi-page vertically scrollable PDF rendering (`PdfRenderer` with bounded LRU cache).
  - Offline DOCX/ODT rendering for headings, inline bold/italic text, bordered tables, and embedded images.
  - Monospace code and plain-text previews.
  - Read-only ZIP archive entry listings without automatic extraction.
- **Full-gallery duplicate photo detection**: Groups exact (SHA-256) and visually similar (perceptual hash) copies across accessible albums, displaying every matching copy with individual selection, Select all, Keep Preferred, and safe Trash/Delete confirmation.
- **Live file size visibility**: Displays each item's actual stored file size (`B`, `KB`, `MB`, `GB`) inside the swipe card.
- **Theme & navigation polish**: Icon-only Light/Dark toggle on the main screen (`System default` in Settings), smooth theme-consistent bottom navigation transitions, Home double-tap scroll-to-top, and directional Undo entrance animations.

## Improvements
- Offline-only architecture with no `INTERNET` permission and no broad filesystem access.
- Background scanning and hash caching with Room so large galleries stay responsive.
- Adaptive edge-to-edge UI supporting gesture navigation and three-button navigation.

## Bug Fixes
- Fixed white flash frames during Dark Mode tab transitions by syncing window and `NavHost` backgrounds with the active theme.
- Fixed delayed file deletion confirmation after left swipes and ensured cancelled/denied deletions never advance the deck.
- Fixed Undo/status pill overlapping the card filename and file size bar.
- Added software-decoder fallback for video playback on devices with hardware codec issues.
- Refined the sorting progress bar spacing with an explicit item counter and simplified the Duplicate Photos subtitle.

## Installation
Download `sift.apk` from the release assets (once signed and published via GitHub Actions or local signing) and install it on an Android 10 (API 29) or newer device.

## Known Issues
- Legacy binary `.doc` (OLE2) files are not natively rendered on Android; tap **Open** to view them in a compatible external app.
- Permanently deleted SAF folder files cannot be undone automatically by Android; Undo in file mode applies to reversible Keep actions.
- Production release signing requires configuring a keystore locally or via GitHub Actions secrets before publishing a signed `sift.apk`.
