$ErrorActionPreference = "Stop"

Write-Host "Building the VYRON AI Windows desktop bundle..."
uv sync --extra desktop --extra packaging

if (Test-Path "build") { Remove-Item "build" -Recurse -Force }
if (Test-Path "dist/VYRON-AI") { Remove-Item "dist/VYRON-AI" -Recurse -Force }
if (Test-Path "dist/VYRON-AI-Setup.exe") { Remove-Item "dist/VYRON-AI-Setup.exe" -Force }

uv run python scripts/create_windows_icon.py
uv run pyinstaller --noconfirm --clean --windowed --icon "assets/vyron.ico" --name "VYRON-AI" --collect-all PySide6 --collect-all uvicorn --collect-all fastapi --collect-all pydantic --collect-all pydantic_settings --collect-submodules vyron "src/vyron/desktop/launcher.py"

Copy-Item ".env.example" "dist/VYRON-AI/.env.example"
New-Item -ItemType Directory -Force "dist/VYRON-AI/docs" | Out-Null
Copy-Item "docs/DESKTOP_APP.md" "dist/VYRON-AI/docs/DESKTOP_APP.md"
Copy-Item "README.md" "dist/VYRON-AI/README.md"

$compiler = Get-Command "ISCC.exe" -ErrorAction SilentlyContinue
if (-not $compiler) {
    $candidate = Join-Path $env:ProgramFiles "Inno Setup 6/ISCC.exe"
    if (Test-Path $candidate) { $compiler = @{ Source = $candidate } }
}
if (-not $compiler) {
    throw "Inno Setup 6 compiler (ISCC.exe) is required to create the installer."
}
& $compiler.Source "packaging/windows/vyron.iss"
if ($LASTEXITCODE -ne 0) { throw "Inno Setup compilation failed with exit code $LASTEXITCODE." }

Write-Host ""
Write-Host "Build complete:"
Write-Host "  Portable folder: dist/VYRON-AI/"
Write-Host "  Installer:       dist/VYRON-AI-Setup.exe"
Write-Host "User configuration and data are stored separately under %LOCALAPPDATA%\VYRON AI."
