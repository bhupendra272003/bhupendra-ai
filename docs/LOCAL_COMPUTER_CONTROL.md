# Supervised computer interaction

This first desktop-control layer is intentionally manual and local. It is an optional capability and is not enabled merely by installing the core API.

## Install

~~~powershell
uv sync --extra desktop --extra computer
~~~

The computer extra installs PyAutoGUI and Pillow. Availability and screenshot support depend on the operating system's desktop session and permissions.

## Use

1. Open the Computer Control tab.
2. Press **Capture screen once**. The screenshot is held in memory for preview only; VYRON does not write it to disk.
3. Review the preview and the displayed screen dimensions.
4. Enable the one-action controls.
5. Enter an on-screen coordinate for one click, or exact text for the currently focused input field.
6. Review the confirmation dialog. After approval, VYRON waits three seconds so you can switch to the intended target window.
7. The single action executes and the controls disarm. A fresh screenshot is required for the next action.

Screenshots expire for action approval after 30 seconds. Click coordinates must be within the captured screen. Text entry is limited to 200 printable ASCII characters per action. PyAutoGUI's fail-safe is enabled; moving the pointer to the primary screen's upper-left corner can abort an action before it is sent.

## Emergency stop

Press **Emergency stop** to cancel the pending delayed action, disarm controls, and clear the screenshot preview. The UI does not queue multiple actions or run macros.

## Safety boundaries

- No background screen capture, recording, microphone access, or monitoring.
- No autonomous AI-generated action execution. The user chooses the coordinate or exact text.
- Every click or text entry requires a separate confirmation showing the target/action.
- Only a single click or plain text entry is supported. No key combinations, hotkeys, shell commands, file operations, or process launching.
- No cloud provider is involved in desktop control.
- Actions are local to the current interactive desktop session. Do not use this on a machine or session you do not own or administer.

This is an initial supervised interaction foundation, not a guarantee that every desktop application or OS security prompt can be controlled. Keep VYRON's API bound to loopback.
