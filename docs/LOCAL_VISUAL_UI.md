# Local visual UI understanding

The Computer Control tab can ask the configured local Ollama vision model to inspect the screenshot you explicitly captured. This uses the same local-only `/api/v1/vision/analyze` endpoint as the Vision tab.

## Workflow

1. Capture a screenshot in Computer Control.
2. Press **Inspect screenshot with local vision**.
3. VYRON asks the local vision model to return up to 20 visible interactive-control candidates as JSON labels and absolute pixel center coordinates.
4. VYRON validates the JSON shape and rejects coordinates outside the captured image dimensions.
5. Select a candidate and press **Use selected coordinates for review**. This only copies coordinates into the click fields; it does not click.
6. Inspect the screenshot and target again. If you decide to proceed, enable the one-action controls and use the existing separate click confirmation.

## Limitations

Vision models can misread labels, overlook controls, and return inaccurate coordinates. Candidates are suggestions, not verified UI automation targets. This version does not perform OCR guarantees, accessibility-tree inspection, element highlighting, semantic browser automation, or action planning. It never clicks or types as a result of visual analysis. The screenshot remains subject to the 30-second action-approval age limit; capture again if it expires.

Image analysis is sent only to the configured local Ollama server. There is no cloud fallback. The screenshot is held in memory and is not added to conversation history or stored by VYRON.
