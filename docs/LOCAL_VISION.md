# Local image understanding

VYRON's first vision feature accepts a user-selected image and asks a configured local Ollama vision model to analyse it.

## Configure

Install and run Ollama. Pull a vision-capable model that fits available RAM/VRAM, for example:

~~~powershell
ollama pull llava:7b
~~~

Set the model in the local .env file:

~~~dotenv
VYRON_OLLAMA_VISION_MODEL=llava:7b
~~~

The model is configurable; the example is not a hardware-performance guarantee. The model is downloaded by Ollama separately from the VYRON Python package.

## API

POST /api/v1/vision/analyze accepts JSON with prompt, image_base64, and mime_type. Supported MIME types are image/png, image/jpeg, and image/webp. The API limits decoded images to 5 MiB, validates base64 and image signatures, and sends the image only to the configured local Ollama server using its /api/chat image input format.

The API returns the selected provider, model, and analysis. It does not persist image bytes or analysis in conversation memory. Invalid image payloads are rejected before calling Ollama. Provider failures are surfaced; there is no cloud fallback.

## Desktop

Open VYRON and choose the Vision tab. Select an image, edit the analysis prompt, and press Analyse locally. The image is read from the selected path and sent to the local API. It is not copied into VYRON's workspace or SQLite database.

## Safety boundary

This milestone is image understanding only. It does not capture the screen continuously, record the desktop, inspect other applications in the background, move the pointer, click, type, or execute commands. A future computer-interaction milestone must add a visible preview, narrowly scoped action proposals, explicit confirmation for each consequential action, and a reliable stop control.
