$ErrorActionPreference = "Stop"

Write-Host "Building the VYRON AI portable Windows desktop bundle..."
uv sync --extra desktop --extra packaging

if (Test-Path "build") { Remove-Item "build" -Recurse -Force }
if (Test-Path "dist/VYRON-AI") { Remove-Item "dist/VYRON-AI" -Recurse -Force }

uv run pyinstaller --noconfirm --clean --windowed --name "VYRON-AI" --collect-all PySide6 --collect-all uvicorn --collect-all fastapi --collect-all pydantic --collect-all pydantic_settings --collect-submodules vyron "src/vyron/desktop/launcher.py"

Copy-Item ".env.example" "dist/VYRON-AI/.env.example"
New-Item -ItemType Directory -Force "dist/VYRON-AI/docs" | Out-Null
Copy-Item "docs/DESKTOP_APP.md" "dist/VYRON-AI/docs/DESKTOP_APP.md"
Copy-Item "README.md" "dist/VYRON-AI/README.md"

Write-Host ""
Write-Host "Build complete: dist/VYRON-AI/"
Write-Host "Copy the whole folder to a writable location before launching VYRON-AI.exe."
Write-Host "Copy .env.example to .env and edit local settings if needed."
