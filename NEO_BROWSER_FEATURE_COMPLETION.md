# Neo Browser feature update

## Music player reliability update
- Removed the retired/unreliable Piped instance list and the hard-coded lofi query previously presented as trending.
- Standardized catalogue discovery on Audius track search and the actual weekly trending endpoint.
- Added fallback between Audius API and discovery-provider hosts; optional `AUDIUS_API_KEY` can be supplied as a Gradle property or environment variable at build time.
- Resolves the final redirected Audius stream URL before handing it to Media3.
- Added search debounce and cancellation so stale keystrokes do not overwrite newer results.
- Waits for the Media3 controller to become available instead of silently dropping an early play request.
- Reports stream-resolution, service-start, and playback failures in the player state.
- Improved shuffle selection and repeat-all queue wraparound.
- Added an explicit empty-results message.

## Existing browser changes retained
- Web content is laid out separately from the bottom dock.
- Glass blur is reduced for lower GPU cost.
- Android system document picker support and host-based shield updates are retained.

## Verification
- Source-level checks and ZIP integrity checks are performed for this package.
- A full Android APK build and on-device playback test have not been run in this environment. Audius availability, regional stream access, and individual track rights/availability can still vary. Do not describe this as fully device-verified until the APK is built and playback is tested on-device.
