# Android accessibility navigation — first safe slice

## Scope in this build

BHUPENDRA'S AI adds an optional Android AccessibilityService for one narrowly scoped action:

- Voice request: "Open Instagram Reels" (also accepts "Open Instagram and go to Reels").
- If the service is not enabled, B-ONE opens Android Accessibility settings and explains that the user must enable **BHUPENDRA'S AI Instagram navigation**.
- After the user enables it and repeats the request, B-ONE opens Instagram.
- The service observes events from `com.instagram.android` only. It looks for an exact visible "Reels" label and clicks its clickable parent once.
- A request expires after 15 seconds. No pending request means no UI inspection or click.

## Privacy and safety boundaries

- Accessibility is off by default and is never enabled programmatically.
- The user must opt in through Android system settings and can disable it there at any time.
- The service is restricted to Instagram by its declared package filter.
- This first slice does not read message contents, type text, send messages, like, follow, post, purchase, or confirm dialogs.
- It does not capture screenshots, use coordinate taps, or perform arbitrary gestures.
- If Instagram's UI does not expose an exact Reels label, the service does nothing.

## Validation still required

CI can compile and unit-test command parsing, but cannot prove the installed Instagram UI exposes a compatible Reels node. Test on the target OPPO A16 and current Instagram version before describing this navigation as reliable. Android/OEM accessibility behavior and app UI changes can affect it.
