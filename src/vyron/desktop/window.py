from __future__ import annotations

import base64
import json
import time
from collections.abc import Callable
from pathlib import Path
from typing import Any

from PySide6.QtCore import Qt, QThread, QTimer, Signal
from PySide6.QtWidgets import (
    QApplication,
    QCheckBox,
    QComboBox,
    QFileDialog,
    QFormLayout,
    QHBoxLayout,
    QLabel,
    QLineEdit,
    QMainWindow,
    QMessageBox,
    QPixmap,
    QPlainTextEdit,
    QPushButton,
    QTabWidget,
    QVBoxLayout,
    QWidget,
)

from vyron.desktop.client import VYRONClient
from vyron.desktop.onboarding import inspect_ollama, save_local_model_settings


class Task(QThread):
    succeeded = Signal(object)
    failed = Signal(str)

    def __init__(self, action: Callable[[], Any], parent: QWidget | None = None) -> None:
        super().__init__(parent)
        self.action = action

    def run(self) -> None:
        try:
            self.succeeded.emit(self.action())
        except Exception as exc:  # noqa: BLE001 - surface worker failures in the desktop UI
            self.failed.emit(str(exc))


class MainWindow(QMainWindow):
    def __init__(self, client: VYRONClient) -> None:
        super().__init__()
        self.client = client
        self.tasks: list[Task] = []
        self._closing = False
        self.setWindowTitle("VYRON AI")
        self.resize(1120, 760)
        self.setMinimumSize(820, 600)
        self.tabs = QTabWidget()
        self.setCentralWidget(self.tabs)
        self.statusBar().showMessage("Connecting to local VYRON API…")
        self._build_onboarding_tab()
        self._build_diagnostics_tab()
        self._build_chat_tab()
        self._build_vision_tab()
        self._build_computer_tab()
        self._build_workflow_tab()
        self._build_memory_tab()
        self._build_tools_tab()
        self._build_integrations_tab()
        self._run(self.client.get, "/health", on_success=self._health_ready)
        self._run(self.client.get, "/api/v1/providers", on_success=self._providers_ready)
        self._check_ollama()
        self._refresh_diagnostics()

    def _run(
        self,
        method: Callable[..., Any],
        *args: Any,
        on_success: Callable[[Any], None] | None = None,
        **kwargs: Any,
    ) -> None:
        if self._closing:
            return
        task = Task(lambda: method(*args, **kwargs), self)
        self.tasks.append(task)
        task.succeeded.connect(lambda result, t=task: self._task_success(t, result, on_success))
        task.failed.connect(lambda error, t=task: self._task_failure(t, error))
        task.finished.connect(lambda t=task: self._task_finished(t))
        task.start()

    def _task_success(
        self, task: Task, result: Any, callback: Callable[[Any], None] | None
    ) -> None:
        if self._closing:
            return
        if callback:
            callback(result)
        self.statusBar().showMessage("Ready", 5000)

    def _task_failure(self, task: Task, error: str) -> None:
        if self._closing:
            return
        self.statusBar().showMessage("Request failed", 5000)
        if hasattr(self, "computer_analyze_button"):
            self.computer_analyze_button.setEnabled(True)
        QMessageBox.warning(self, "VYRON request failed", error)

    def _task_finished(self, task: Task) -> None:
        if task in self.tasks:
            self.tasks.remove(task)
        task.deleteLater()

    def _health_ready(self, data: dict[str, Any]) -> None:
        self.statusBar().showMessage(
            f"Connected · {data.get('service', 'VYRON')} · API {data.get('version', '?')}"
        )

    def _providers_ready(self, data: dict[str, Any]) -> None:
        cloud = data.get("cloud", {})
        enabled = bool(cloud.get("enabled"))
        self.provider.clear()
        self.provider.addItem("Local · Ollama", "ollama")
        self.provider.addItem(
            "Cloud · OpenAI" + (" (configured)" if enabled else " (not configured)"),
            "openai",
        )
        self.cloud_consent.setEnabled(enabled)
        self.cloud_consent.setText(
            "I explicitly consent to sending this message to OpenAI for this request"
        )

    def _build_onboarding_tab(self) -> None:
        from vyron.config.settings import get_settings

        settings = get_settings()
        page = QWidget()
        layout = QVBoxLayout(page)
        layout.addWidget(QLabel(
            "Welcome to VYRON AI. The desktop app uses your local VYRON API and Ollama by default. "
            "This setup checks local readiness only; it never downloads models or enables cloud access."
        ))
        form = QFormLayout()
        self.onboarding_ollama_url = QLineEdit(settings.ollama_base_url)
        self.onboarding_model = QComboBox()
        self.onboarding_model.setEditable(True)
        self.onboarding_model.addItem(settings.ollama_model)
        form.addRow("Local Ollama address", self.onboarding_ollama_url)
        form.addRow("Preferred local model", self.onboarding_model)
        layout.addLayout(form)
        self.onboarding_status = QLabel("Checking local Ollama…")
        self.onboarding_status.setWordWrap(True)
        layout.addWidget(self.onboarding_status)
        actions = QHBoxLayout()
        self.onboarding_check_button = QPushButton("Check again")
        self.onboarding_check_button.clicked.connect(self._check_ollama)
        save = QPushButton("Save local settings")
        save.clicked.connect(self._save_onboarding_settings)
        skip = QPushButton("Skip for now")
        skip.clicked.connect(lambda: self.onboarding_status.setText(
            "Setup skipped. You can return here at any time to check Ollama and choose a local model."
        ))
        actions.addWidget(self.onboarding_check_button)
        actions.addWidget(save)
        actions.addWidget(skip)
        layout.addLayout(actions)
        layout.addWidget(QLabel(
            "If Ollama is not installed, install it separately. If no model is listed, open a terminal "
            "and pull one yourself (for example: ollama pull llama3.2:3b). VYRON will not start a download."
        ))
        layout.addStretch(1)
        self.tabs.addTab(page, "Welcome & Setup")

    def _check_ollama(self) -> None:
        base_url = self.onboarding_ollama_url.text().strip()
        self.onboarding_status.setText("Checking local Ollama version and installed models…")
        self.onboarding_check_button.setEnabled(False)
        self._run(
            lambda: inspect_ollama(base_url),
            on_success=self._ollama_check_ready,
        )

    def _ollama_check_ready(self, result: dict[str, object]) -> None:
        self.onboarding_check_button.setEnabled(True)
        if not result.get("ok"):
            error = str(result.get("error") or "Ollama is not available.")
            self.onboarding_status.setText(
                "Ollama is not ready. Start the local Ollama service or install it, then choose "
                f"Check again. Details: {error}"
            )
            return
        models = result.get("models", [])
        if isinstance(models, list):
            current = self.onboarding_model.currentText().strip()
            self.onboarding_model.clear()
            for model in models:
                if isinstance(model, str):
                    self.onboarding_model.addItem(model)
            if current and self.onboarding_model.findText(current) < 0:
                self.onboarding_model.addItem(current)
            self.onboarding_model.setCurrentText(current)
        selected = self.onboarding_model.currentText().strip()
        installed = selected in models if isinstance(models, list) else False
        model_state = "selected model is installed" if installed else "selected model is not installed yet"
        self.onboarding_status.setText(
            f"Ollama is reachable · version {result.get('version', 'unknown')} · "
            f"{len(models) if isinstance(models, list) else 0} model(s) found · {model_state}. "
            "No model was downloaded."
        )

    def _save_onboarding_settings(self) -> None:
        from pathlib import Path

        try:
            save_local_model_settings(
                Path.cwd() / ".env",
                self.onboarding_ollama_url.text(),
                self.onboarding_model.currentText(),
            )
        except (OSError, ValueError) as exc:
            QMessageBox.warning(self, "Could not save local settings", str(exc))
            return
        QMessageBox.information(
            self,
            "Local settings saved",
            "Your Ollama address and preferred model were saved without changing other .env values. "
            "Restart VYRON AI for the running API to load the new settings.",
        )

    def _build_diagnostics_tab(self) -> None:
        page = QWidget()
        layout = QVBoxLayout(page)
        layout.addWidget(QLabel(
            "Read-only system checks for this VYRON installation. Diagnostics contact only "
            "the local Ollama service and inspect local storage; no credentials or file paths are shown."
        ))
        self.diagnostics_summary = QLabel("Diagnostics have not run yet.")
        self.diagnostics_summary.setWordWrap(True)
        layout.addWidget(self.diagnostics_summary)
        actions = QHBoxLayout()
        refresh = QPushButton("Refresh system diagnostics")
        refresh.clicked.connect(self._refresh_diagnostics)
        self.diagnostics_copy_button = QPushButton("Copy report")
        self.diagnostics_copy_button.setEnabled(False)
        self.diagnostics_copy_button.clicked.connect(self._copy_diagnostics_report)
        self.diagnostics_save_button = QPushButton("Save report…")
        self.diagnostics_save_button.setEnabled(False)
        self.diagnostics_save_button.clicked.connect(self._save_diagnostics_report)
        actions.addWidget(refresh)
        actions.addWidget(self.diagnostics_copy_button)
        actions.addWidget(self.diagnostics_save_button)
        layout.addLayout(actions)
        self.diagnostics_output = QPlainTextEdit()
        self.diagnostics_output.setReadOnly(True)
        self.diagnostics_output.setPlaceholderText("API, Ollama, models, database and workspace readiness will appear here.")
        layout.addWidget(self.diagnostics_output, 1)
        layout.addWidget(QLabel(
            "This screen never repairs files, changes settings, downloads models, enables cloud access, "
            "or sends diagnostics to a remote service."
        ))
        self.tabs.addTab(page, "System Diagnostics")

    def _refresh_diagnostics(self) -> None:
        self.diagnostics_summary.setText("Checking local API, Ollama and storage readiness…")
        self.diagnostics_copy_button.setEnabled(False)
        self.diagnostics_save_button.setEnabled(False)
        self._run(
            self.client.get,
            "/api/v1/diagnostics",
            on_success=self._diagnostics_ready,
        )

    def _diagnostics_ready(self, data: dict[str, Any]) -> None:
        self.diagnostics_data = data
        self.diagnostics_copy_button.setEnabled(True)
        self.diagnostics_save_button.setEnabled(True)
        overall = str(data.get("overall", "attention")).upper()
        self.diagnostics_summary.setText(f"Overall system status: {overall}")
        api = data.get("api", {})
        ollama = data.get("ollama", {})
        vision = data.get("vision", {})
        storage = data.get("storage", {})
        database = storage.get("database", {})
        workspace = storage.get("workspace", {})
        lines = [
            f"API: {api.get('status', 'unknown')} · version {api.get('version', 'unknown')}",
            f"Ollama service: {ollama.get('status', 'unknown')} · version {ollama.get('version') or 'not detected'}",
            f"Installed local models: {ollama.get('installed_model_count', 0)}",
            f"Chat model ({ollama.get('chat_model') or 'not configured'}): {ollama.get('chat_model_status', 'unknown')}",
            f"Vision model ({vision.get('model') or 'not configured'}): {vision.get('status', 'unknown')}",
            f"SQLite database: {'present' if database.get('exists') else 'missing'} · integrity {database.get('integrity', 'unknown')} · {database.get('size_bytes', 0)} bytes",
            f"Workspace: {'present' if workspace.get('exists') else 'missing'} · {'writable' if workspace.get('writable') else 'not writable'}",
            f"Storage status: {storage.get('status', 'unknown')}",
            "",
            "Privacy: local checks only. No credentials or absolute paths are returned.",
        ]
        self.diagnostics_output.setPlainText("\n".join(lines))

    def _diagnostics_report_json(self) -> str:
        data = getattr(self, "diagnostics_data", None)
        if not isinstance(data, dict):
            raise TypeError("Refresh diagnostics before exporting a report.")
        return json.dumps(data, indent=2, sort_keys=True) + "\n"

    def _copy_diagnostics_report(self) -> None:
        try:
            QApplication.clipboard().setText(self._diagnostics_report_json())
        except TypeError as exc:
            QMessageBox.information(self, "Diagnostics unavailable", str(exc))
            return
        self.statusBar().showMessage("Sanitized diagnostics report copied", 5000)

    def _save_diagnostics_report(self) -> None:
        try:
            report = self._diagnostics_report_json()
        except TypeError as exc:
            QMessageBox.information(self, "Diagnostics unavailable", str(exc))
            return
        filename, _ = QFileDialog.getSaveFileName(
            self, "Save diagnostics report", str(Path.home() / "vyron-diagnostics.json"),
            "JSON report (*.json)",
        )
        if not filename:
            return
        path = Path(filename)
        if path.suffix.lower() != ".json":
            path = path.with_suffix(".json")
        try:
            path.write_text(report, encoding="utf-8")
        except OSError as exc:
            QMessageBox.warning(self, "Could not save diagnostics", str(exc))
            return
        QMessageBox.information(
            self, "Diagnostics saved",
            "The sanitized local readiness report was saved. It contains no credentials or absolute file paths.",
        )

    def _build_chat_tab(self) -> None:
        page = QWidget()
        layout = QVBoxLayout(page)
        form = QFormLayout()
        self.conversation_id = QLineEdit("default")
        self.provider = QComboBox()
        self.provider.addItem("Local · Ollama", "ollama")
        self.cloud_consent = QCheckBox(
            "I explicitly consent to sending this message to OpenAI for this request"
        )
        self.cloud_consent.setEnabled(False)
        form.addRow("Conversation ID", self.conversation_id)
        form.addRow("Provider", self.provider)
        layout.addLayout(form)
        layout.addWidget(self.cloud_consent)
        self.chat_output = QPlainTextEdit()
        self.chat_output.setReadOnly(True)
        self.chat_output.setPlaceholderText("Your conversation will appear here…")
        layout.addWidget(self.chat_output, 1)
        self.chat_input = QPlainTextEdit()
        self.chat_input.setPlaceholderText("Message VYRON…")
        self.chat_input.setMaximumHeight(110)
        layout.addWidget(self.chat_input)
        actions = QHBoxLayout()
        send = QPushButton("Send message")
        send.clicked.connect(self._send_chat)
        history = QPushButton("Load history")
        history.clicked.connect(self._load_history)
        transcribe = QPushButton("Transcribe audio file")
        transcribe.clicked.connect(self._transcribe_audio)
        speak = QPushButton("Speak latest reply")
        speak.clicked.connect(self._speak_latest)
        actions.addWidget(send)
        actions.addWidget(history)
        actions.addWidget(transcribe)
        actions.addWidget(speak)
        layout.addLayout(actions)
        self.tabs.addTab(page, "Chat & Voice")

    def _send_chat(self) -> None:
        message = self.chat_input.toPlainText().strip()
        if not message:
            return
        provider = str(self.provider.currentData())
        consent = self.cloud_consent.isChecked()
        if provider == "openai" and not consent:
            QMessageBox.warning(
                self, "Cloud consent required", "Enable explicit consent before sending to OpenAI."
            )
            return
        payload = {
            "message": message,
            "conversation_id": self.conversation_id.text().strip() or "default",
            "provider": provider,
            "cloud_consent": consent,
        }
        self.chat_input.clear()
        self.chat_output.appendPlainText(f"\nYou: {message}\nVYRON: …")
        self._run(
            self.client.post,
            "/api/v1/chat",
            payload,
            on_success=lambda data: self._append_reply(data),
        )

    def _append_reply(self, data: dict[str, Any]) -> None:
        self.latest_reply = str(data.get("reply", ""))
        self.chat_output.appendPlainText(f"\nVYRON ({data.get('provider', 'local')}): {self.latest_reply}")

    def _load_history(self) -> None:
        conversation = self.conversation_id.text().strip() or "default"
        self._run(
            self.client.get,
            f"/api/v1/conversations/{conversation}/messages",
            on_success=self._show_history,
        )

    def _show_history(self, data: dict[str, Any]) -> None:
        self.chat_output.clear()
        for message in data.get("messages", []):
            self.chat_output.appendPlainText(
                f"{message.get('role', '').capitalize()}: {message.get('content', '')}"
            )

    def _transcribe_audio(self) -> None:
        filename, _ = QFileDialog.getOpenFileName(
            self, "Choose audio file", str(Path.home()), "Audio files (*.wav *.mp3 *.m4a *.flac *.ogg)"
        )
        if not filename:
            return
        from vyron.voice import transcribe_audio

        def transcribe() -> dict[str, object]:
            return transcribe_audio(Path(filename), "tiny")

        self._run(transcribe, on_success=lambda result: self.chat_input.setPlainText(str(result["text"])))

    def _speak_latest(self) -> None:
        reply = getattr(self, "latest_reply", "")
        if not reply:
            QMessageBox.information(self, "No reply", "Send a message before using speech output.")
            return
        from vyron.voice import speak_text

        self._run(lambda: speak_text(reply))

    def _build_vision_tab(self) -> None:
        page = QWidget()
        layout = QVBoxLayout(page)
        layout.addWidget(QLabel(
            "Analyse a selected PNG, JPEG, or WebP image with your local Ollama vision model. "
            "Images are sent only to the configured local Ollama server and are not saved by VYRON."
        ))
        self.vision_path = QLineEdit()
        self.vision_path.setReadOnly(True)
        choose = QPushButton("Choose image")
        choose.clicked.connect(self._choose_vision_image)
        row = QHBoxLayout()
        row.addWidget(self.vision_path, 1)
        row.addWidget(choose)
        layout.addLayout(row)
        self.vision_prompt = QPlainTextEdit()
        self.vision_prompt.setPlaceholderText("What should VYRON inspect in this image?")
        self.vision_prompt.setPlainText("Describe the image. Identify visible objects and text, and clearly state uncertainty.")
        self.vision_prompt.setMaximumHeight(100)
        layout.addWidget(self.vision_prompt)
        analyze = QPushButton("Analyse locally")
        analyze.clicked.connect(self._analyze_vision_image)
        layout.addWidget(analyze)
        self.vision_output = QPlainTextEdit()
        self.vision_output.setReadOnly(True)
        self.vision_output.setPlaceholderText("Image analysis will appear here…")
        layout.addWidget(self.vision_output, 1)
        self.tabs.addTab(page, "Vision")

    def _choose_vision_image(self) -> None:
        filename, _ = QFileDialog.getOpenFileName(
            self, "Choose image", str(Path.home()),
            "Images (*.png *.jpg *.jpeg *.webp)"
        )
        if filename:
            self.vision_path.setText(filename)

    def _analyze_vision_image(self) -> None:
        filename = self.vision_path.text().strip()
        if not filename:
            QMessageBox.information(self, "Choose an image", "Select an image file first.")
            return
        path = Path(filename)
        mime_types = {".png": "image/png", ".jpg": "image/jpeg",
                      ".jpeg": "image/jpeg", ".webp": "image/webp"}
        mime_type = mime_types.get(path.suffix.lower())
        if mime_type is None:
            QMessageBox.warning(self, "Unsupported image", "Choose a PNG, JPEG, or WebP image.")
            return
        try:
            image_bytes = path.read_bytes()
        except OSError as exc:
            QMessageBox.warning(self, "Cannot read image", str(exc))
            return
        if not image_bytes or len(image_bytes) > 5 * 1024 * 1024:
            QMessageBox.warning(self, "Image size", "Choose an image between 1 byte and 5 MiB.")
            return
        payload = {
            "prompt": self.vision_prompt.toPlainText().strip() or "Describe this image accurately.",
            "image_base64": base64.b64encode(image_bytes).decode("ascii"),
            "mime_type": mime_type,
        }
        self.vision_output.setPlainText("Analysing with the local Ollama vision model…")
        self._run(
            self.client.post, "/api/v1/vision/analyze", payload,
            on_success=lambda data: self.vision_output.setPlainText(
                f"Model: {data.get('model', 'local')}\\n\\n{data.get('analysis', '')}"
            ),
        )

    def _build_computer_tab(self) -> None:
        page = QWidget()
        layout = QVBoxLayout(page)
        layout.addWidget(QLabel(
            "On-demand screenshot preview and individually approved single actions. "
            "No background capture, macros, key combinations, or autonomous actions."
        ))
        self.computer_preview = QLabel("No screenshot captured. Press Capture screen when ready.")
        self.computer_preview.setMinimumHeight(260)
        self.computer_preview.setAlignment(Qt.AlignmentFlag.AlignCenter)
        self.computer_preview.setStyleSheet("background: #080d18; border: 1px solid #2a3852; border-radius: 8px;")
        layout.addWidget(self.computer_preview, 1)
        capture_row = QHBoxLayout()
        capture = QPushButton("Capture screen once")
        capture.clicked.connect(self._capture_computer_screen)
        self.computer_dimensions = QLabel("No capture")
        capture_row.addWidget(capture)
        capture_row.addWidget(self.computer_dimensions)
        layout.addLayout(capture_row)
        self.computer_analyze_button = QPushButton("Inspect screenshot with local vision")
        self.computer_analyze_button.clicked.connect(self._analyze_computer_screen)
        layout.addWidget(self.computer_analyze_button)
        self.computer_targets = QComboBox()
        self.computer_targets.setEnabled(False)
        self.computer_targets.addItem("No visual targets yet")
        layout.addWidget(self.computer_targets)
        use_target = QPushButton("Use selected coordinates for review")
        use_target.clicked.connect(self._apply_visual_target)
        layout.addWidget(use_target)
        self.computer_vision_output = QPlainTextEdit()
        self.computer_vision_output.setReadOnly(True)
        self.computer_vision_output.setMaximumHeight(120)
        self.computer_vision_output.setPlaceholderText("Local vision findings and candidate targets appear here. Suggestions never click automatically.")
        layout.addWidget(self.computer_vision_output)
        self.computer_arm = QCheckBox("Enable one-action-at-a-time controls")
        self.computer_arm.toggled.connect(self._set_computer_armed)
        layout.addWidget(self.computer_arm)
        click_form = QFormLayout()
        self.computer_x = QLineEdit("0")
        self.computer_y = QLineEdit("0")
        click_form.addRow("Screenshot X coordinate", self.computer_x)
        click_form.addRow("Screenshot Y coordinate", self.computer_y)
        layout.addLayout(click_form)
        self.computer_click_button = QPushButton("Review and click coordinate")
        self.computer_click_button.clicked.connect(self._request_computer_click)
        layout.addWidget(self.computer_click_button)
        self.computer_text = QLineEdit()
        self.computer_text.setPlaceholderText("Text to type (maximum 200 printable ASCII characters)")
        layout.addWidget(self.computer_text)
        self.computer_type_button = QPushButton("Review and type into focused control")
        self.computer_type_button.clicked.connect(self._request_computer_typing)
        layout.addWidget(self.computer_type_button)
        self.computer_stop_button = QPushButton("Emergency stop · disarm and clear capture")
        self.computer_stop_button.clicked.connect(self._computer_emergency_stop)
        self.computer_stop_button.setStyleSheet("background: #7a2937;")
        layout.addWidget(self.computer_stop_button)
        self.computer_status = QLabel("Disarmed. Capture is on-demand; actions are disabled.")
        layout.addWidget(self.computer_status)
        self.computer_click_button.setEnabled(False)
        self.computer_type_button.setEnabled(False)
        self._computer_capture = None
        self._computer_capture_at = None
        self._computer_pending = None
        self._computer_timer = QTimer(self)
        self._computer_timer.setSingleShot(True)
        self._computer_timer.timeout.connect(self._execute_computer_action)
        self.tabs.addTab(page, "Computer Control")

    def _analyze_computer_screen(self) -> None:
        capture = self._computer_capture
        captured_at = self._computer_capture_at
        if capture is None or captured_at is None:
            QMessageBox.information(self, "Capture required", "Capture a screenshot before asking VYRON to inspect it.")
            return
        if time.monotonic() - captured_at > 30:
            QMessageBox.information(self, "Capture expired", "Capture a fresh screenshot before visual inspection.")
            return
        prompt = (
            "Inspect this screenshot and identify visible interactive UI controls only. "
            "Return valid JSON only, with an elements array. Each element must have a short visible label, "
            "center_x integer, and center_y integer. Do not include markdown fences. "
            f"Image dimensions are {capture.width} by {capture.height} pixels. "
            "Coordinates must be absolute pixel coordinates measured from the top-left corner. "
            "Include at most 20 candidates. Do not invent controls; return an empty elements array if uncertain. "
            "These are suggestions for a human to review, not instructions to act."
        )
        payload = {
            "prompt": prompt,
            "image_base64": base64.b64encode(capture.png_bytes).decode("ascii"),
            "mime_type": "image/png",
        }
        self.computer_analyze_button.setEnabled(False)
        self.computer_vision_output.setPlainText("Inspecting this screenshot with the configured local Ollama vision model…")
        self._run(
            self.client.post, "/api/v1/vision/analyze", payload,
            on_success=lambda data: self._computer_vision_ready(data, capture),
        )

    def _computer_vision_ready(self, data: dict[str, Any], capture: Any) -> None:
        self.computer_analyze_button.setEnabled(True)
        if self._computer_capture is None or self._computer_capture.png_bytes != capture.png_bytes:
            return
        analysis = str(data.get("analysis", ""))
        try:
            from vyron.desktop.vision import parse_ui_targets
            targets = parse_ui_targets(analysis, capture.width, capture.height)
        except (ValueError, TypeError) as exc:
            self.computer_targets.clear()
            self.computer_targets.addItem("No parsed targets — review raw response")
            self.computer_targets.setEnabled(False)
            self.computer_vision_output.setPlainText(f"{exc}\n\nRaw model response:\n{analysis}")
            return
        self.computer_targets.clear()
        for target in targets:
            self.computer_targets.addItem(
                f"{target['label']} · ({target['x']}, {target['y']})",
                (target["x"], target["y"]),
            )
        self.computer_targets.setEnabled(bool(targets))
        self.computer_vision_output.setPlainText(
            f"Local model: {data.get('model', 'configured vision model')}\n"
            f"Found {len(targets)} candidate(s). These may be inaccurate. Review screenshot and coordinates manually."
        )

    def _apply_visual_target(self) -> None:
        coordinates = self.computer_targets.currentData()
        if not isinstance(coordinates, tuple) or len(coordinates) != 2:
            QMessageBox.information(self, "No target selected", "Run visual inspection and select a candidate first.")
            return
        self.computer_x.setText(str(coordinates[0]))
        self.computer_y.setText(str(coordinates[1]))
        self.computer_status.setText("Suggested coordinates copied for review only. No action has been performed.")

    def _set_computer_armed(self, armed: bool) -> None:
        self.computer_click_button.setEnabled(armed)
        self.computer_type_button.setEnabled(armed)
        self.computer_status.setText(
            "ARMED for one explicitly confirmed action. Capture a fresh screenshot first."
            if armed else "Disarmed. Capture is on-demand; actions are disabled."
        )

    def _capture_computer_screen(self) -> None:
        try:
            from vyron.desktop.computer import capture_screen
            capture = capture_screen()
        except Exception as exc:  # noqa: BLE001 - show optional dependency and OS errors
            QMessageBox.warning(self, "Screen capture unavailable", str(exc))
            return
        self._computer_capture = capture
        self._computer_capture_at = time.monotonic()
        self.computer_targets.clear()
        self.computer_targets.addItem("No visual targets yet")
        self.computer_targets.setEnabled(False)
        self.computer_vision_output.clear()
        pixmap = QPixmap()
        if not pixmap.loadFromData(capture.png_bytes, "PNG"):
            self._computer_capture = None
            self._computer_capture_at = None
            QMessageBox.warning(self, "Screen capture failed", "Could not display the captured image.")
            return
        self.computer_preview.setPixmap(pixmap.scaled(
            self.computer_preview.size(), Qt.AspectRatioMode.KeepAspectRatio,
            Qt.TransformationMode.SmoothTransformation,
        ))
        self.computer_dimensions.setText(f"{capture.width} × {capture.height} · fresh for 30 seconds")
        self.computer_status.setText("Screenshot is held in memory only. Review it before approving an action.")

    def _request_computer_click(self) -> None:
        if not self._computer_ready():
            return
        try:
            from vyron.desktop.computer import validate_click
            x, y = validate_click(
                int(self.computer_x.text()), int(self.computer_y.text()),
                self._computer_capture.width, self._computer_capture.height,
            )
        except (ValueError, TypeError) as exc:
            QMessageBox.warning(self, "Invalid click target", str(exc))
            return
        answer = QMessageBox.question(
            self, "Confirm one click",
            f"VYRON will click once at screen coordinate ({x}, {y}).\\n\\n"
            "After approval, there is a 3-second delay so you can switch to the target window. Continue?",
        )
        if answer == QMessageBox.StandardButton.Yes:
            self._computer_pending = ("click", x, y)
            self._computer_timer.start(3000)
            self.computer_status.setText("Click approved. Switch to the intended window now…")

    def _request_computer_typing(self) -> None:
        if not self._computer_ready():
            return
        try:
            from vyron.desktop.computer import validate_text
            text = validate_text(self.computer_text.text())
        except ValueError as exc:
            QMessageBox.warning(self, "Invalid text", str(exc))
            return
        answer = QMessageBox.question(
            self, "Confirm exact text entry",
            "VYRON will type exactly this text into the currently focused control:\\n\\n"
            f"{text}\\n\\nAfter approval, there is a 3-second delay to switch to the target window. Continue?",
        )
        if answer == QMessageBox.StandardButton.Yes:
            self._computer_pending = ("type", text)
            self._computer_timer.start(3000)
            self.computer_status.setText("Typing approved. Focus the intended input field now…")

    def _computer_ready(self) -> bool:
        if not self.computer_arm.isChecked():
            QMessageBox.warning(self, "Controls disarmed", "Enable the one-action controls first.")
            return False
        if self._computer_capture is None or self._computer_capture_at is None:
            QMessageBox.warning(self, "Capture required", "Capture a fresh screenshot before an action.")
            return False
        if time.monotonic() - self._computer_capture_at > 30:
            QMessageBox.warning(self, "Screenshot expired", "Capture a new screenshot before an action.")
            return False
        return True

    def _execute_computer_action(self) -> None:
        pending = self._computer_pending
        self._computer_pending = None
        if pending is None or not self.computer_arm.isChecked() or not self._computer_ready():
            return
        try:
            from vyron.desktop.computer import click_screen, type_into_focused_control
            if pending[0] == "click":
                click_screen(pending[1], pending[2], self._computer_capture.width, self._computer_capture.height)
                outcome = f"One click sent to ({pending[1]}, {pending[2]})."
            else:
                type_into_focused_control(pending[1])
                outcome = f"Typed {len(pending[1])} characters into the focused control."
            self.computer_status.setText(outcome + " Controls disarmed; capture a new screenshot for the next action.")
        except Exception as exc:  # noqa: BLE001 - surface OS automation failures
            QMessageBox.warning(self, "Computer action failed", str(exc))
            self.computer_status.setText("Action failed. Controls disarmed.")
        finally:
            self.computer_arm.setChecked(False)
            self._computer_capture = None
            self._computer_capture_at = None
            self.computer_preview.setText("Capture cleared. Take a fresh screenshot before another action.")
            self.computer_dimensions.setText("No capture")
            self.computer_targets.clear()
            self.computer_targets.addItem("No visual targets yet")
            self.computer_targets.setEnabled(False)
            self.computer_vision_output.clear()

    def _computer_emergency_stop(self) -> None:
        self._computer_timer.stop()
        self._computer_pending = None
        self.computer_analyze_button.setEnabled(True)
        self.computer_arm.setChecked(False)
        self._computer_capture = None
        self._computer_capture_at = None
        self.computer_preview.clear()
        self.computer_preview.setText("Emergency stop: capture cleared and controls disarmed.")
        self.computer_dimensions.setText("No capture")
        self.computer_targets.clear()
        self.computer_targets.addItem("No visual targets yet")
        self.computer_targets.setEnabled(False)
        self.computer_vision_output.clear()
        self.computer_status.setText("STOPPED. No pending action will be executed.")

    def _build_workflow_tab(self) -> None:
        page = QWidget()
        layout = QVBoxLayout(page)
        layout.addWidget(QLabel("Create a supervised workflow. Review the plan before approval."))
        self.workflow_plan = QPlainTextEdit()
        self.workflow_plan.setPlainText(json.dumps({
            "title": "Prepare a project brief",
            "objective": "Create a concise evidence-based project brief.",
            "steps": [{"id": "research", "title": "Collect evidence",
                       "description": "Organize the supplied facts.", "agent": "research",
                       "depends_on": []}],
        }, indent=2))
        layout.addWidget(self.workflow_plan, 2)
        create = QPushButton("Validate and create workflow")
        create.clicked.connect(self._create_workflow)
        layout.addWidget(create)
        form = QFormLayout()
        self.workflow_id = QLineEdit()
        self.workflow_step_id = QLineEdit()
        self.workflow_context = QLineEdit()
        form.addRow("Workflow ID", self.workflow_id)
        form.addRow("Step ID to run", self.workflow_step_id)
        form.addRow("Additional context", self.workflow_context)
        layout.addLayout(form)
        actions = QHBoxLayout()
        load = QPushButton("Refresh workflow")
        load.clicked.connect(self._load_workflow)
        approve = QPushButton("Approve workflow")
        approve.clicked.connect(self._approve_workflow)
        run_step = QPushButton("Run one step")
        run_step.clicked.connect(self._run_workflow_step)
        events = QPushButton("Refresh event history")
        events.clicked.connect(self._refresh_workflow_events)
        cancel = QPushButton("Cancel workflow")
        cancel.clicked.connect(self._cancel_workflow)
        actions.addWidget(load)
        actions.addWidget(events)
        actions.addWidget(approve)
        actions.addWidget(run_step)
        actions.addWidget(cancel)
        layout.addLayout(actions)
        self.workflow_output = QPlainTextEdit()
        self.workflow_output.setReadOnly(True)
        layout.addWidget(self.workflow_output, 2)
        self.tabs.addTab(page, "Agent Workflows")

    def _create_workflow(self) -> None:
        try:
            plan = json.loads(self.workflow_plan.toPlainText())
        except json.JSONDecodeError as exc:
            QMessageBox.warning(self, "Invalid JSON", str(exc))
            return
        self._run(
            self.client.post,
            "/api/v1/agents/workflows",
            plan,
            on_success=self._workflow_created,
        )

    def _workflow_created(self, data: dict[str, Any]) -> None:
        self.workflow_id.setText(str(data.get("workflow_id", "")))
        self.workflow_output.setPlainText(json.dumps(data, indent=2))
        QMessageBox.information(
            self, "Workflow created", "Created in awaiting_approval state. No step has run yet."
        )

    def _load_workflow(self) -> None:
        workflow_id = self.workflow_id.text().strip()
        if workflow_id:
            self._run(
                self.client.get_workflow,
                workflow_id,
                on_success=lambda data: self.workflow_output.setPlainText(json.dumps(data, indent=2)),
            )

    def _approve_workflow(self) -> None:
        workflow_id = self.workflow_id.text().strip()
        if not workflow_id:
            return
        answer = QMessageBox.question(
            self, "Approve workflow", "Approve this workflow? Individual steps still run one at a time."
        )
        if answer != QMessageBox.StandardButton.Yes:
            return
        self._run(
            self.client.approve_workflow,
            workflow_id,
            on_success=lambda data: self.workflow_output.setPlainText(json.dumps(data, indent=2)),
        )

    def _refresh_workflow_events(self) -> None:
        workflow_id = self.workflow_id.text().strip()
        if not workflow_id:
            QMessageBox.information(self, "Missing details", "Enter a workflow ID first.")
            return
        self._run(
            self.client.get_workflow_events,
            workflow_id,
            on_success=self._workflow_events_loaded,
        )

    def _workflow_events_loaded(self, data: dict[str, Any]) -> None:
        events = data.get("events", [])
        lines = [f"Workflow event history · {len(events)} event(s)", ""]
        for event in events:
            if not isinstance(event, dict):
                continue
            timestamp = str(event.get("occurred_at", "Unknown time"))
            event_type = str(event.get("event_type", "unknown")).replace("_", " ").title()
            step_id = event.get("step_id")
            detail = str(event.get("detail", "")).strip()
            heading = f"{timestamp}  ·  {event_type}"
            if step_id:
                heading += f"  ·  Step: {step_id}"
            lines.append(heading)
            if detail:
                lines.append(f"  {detail}")
            lines.append("")
        self.workflow_output.setPlainText("\n".join(lines).rstrip())

    def _cancel_workflow(self) -> None:
        workflow_id = self.workflow_id.text().strip()
        if not workflow_id:
            QMessageBox.information(self, "Missing details", "Enter a workflow ID first.")
            return
        answer = QMessageBox.question(
            self,
            "Cancel workflow",
            "Cancel this workflow? Pending steps will be marked cancelled. "
            "An active local model step cannot be interrupted; finish it first.",
        )
        if answer != QMessageBox.StandardButton.Yes:
            return
        self._run(
            self.client.cancel_workflow,
            workflow_id,
            on_success=lambda data: self.workflow_output.setPlainText(json.dumps(data, indent=2)),
        )

    def _run_workflow_step(self) -> None:
        workflow_id = self.workflow_id.text().strip()
        step_id = self.workflow_step_id.text().strip()
        if not workflow_id or not step_id:
            QMessageBox.information(self, "Missing details", "Enter a workflow ID and step ID.")
            return
        answer = QMessageBox.question(
            self, "Run specialist step", f"Run step '{step_id}' using the local Ollama model?"
        )
        if answer != QMessageBox.StandardButton.Yes:
            return
        self._run(
            self.client.run_workflow_step,
            workflow_id,
            step_id,
            self.workflow_context.text(),
            on_success=lambda data: self.workflow_output.setPlainText(json.dumps(data, indent=2)),
        )

    def _build_memory_tab(self) -> None:
        page = QWidget()
        layout = QVBoxLayout(page)
        form = QFormLayout()
        self.memory_query = QLineEdit()
        self.memory_conversation = QLineEdit()
        self.memory_conversation.setPlaceholderText("Leave blank to search all conversations")
        form.addRow("Search terms", self.memory_query)
        form.addRow("Conversation ID (optional)", self.memory_conversation)
        layout.addLayout(form)
        search = QPushButton("Search local memory")
        search.clicked.connect(self._search_memory)
        layout.addWidget(search)
        self.memory_output = QPlainTextEdit()
        self.memory_output.setReadOnly(True)
        layout.addWidget(self.memory_output)
        self.tabs.addTab(page, "Memory")

    def _search_memory(self) -> None:
        query = self.memory_query.text().strip()
        if not query:
            return
        params: dict[str, Any] = {"q": query}
        conversation = self.memory_conversation.text().strip()
        if conversation:
            params["conversation_id"] = conversation
        self._run(
            self.client.get,
            "/api/v1/memory/search",
            params=params,
            on_success=lambda data: self.memory_output.setPlainText(json.dumps(data, indent=2)),
        )

    def _build_tools_tab(self) -> None:
        page = QWidget()
        layout = QVBoxLayout(page)
        layout.addWidget(QLabel("Tools can access only VYRON's restricted workspace. Every action needs approval."))
        self.tool_name = QComboBox()
        layout.addWidget(self.tool_name)
        self.tool_arguments = QPlainTextEdit("{}")
        self.tool_arguments.setPlaceholderText("Tool arguments as JSON")
        layout.addWidget(self.tool_arguments, 1)
        actions = QHBoxLayout()
        refresh = QPushButton("Load tool catalog")
        refresh.clicked.connect(self._load_tools)
        execute = QPushButton("Review and execute tool")
        execute.clicked.connect(self._execute_tool)
        actions.addWidget(refresh)
        actions.addWidget(execute)
        layout.addLayout(actions)
        self.tool_output = QPlainTextEdit()
        self.tool_output.setReadOnly(True)
        layout.addWidget(self.tool_output, 2)
        self.tabs.addTab(page, "Approved Tools")
        self._load_tools()

    def _load_tools(self) -> None:
        self._run(self.client.get, "/api/v1/tools", on_success=self._tools_ready)

    def _tools_ready(self, data: dict[str, Any]) -> None:
        self.tool_name.clear()
        for name, details in data.get("tools", {}).items():
            self.tool_name.addItem(f"{name} · {details.get('risk', 'unknown')} risk", name)

    def _execute_tool(self) -> None:
        name = str(self.tool_name.currentData() or "")
        try:
            arguments = json.loads(self.tool_arguments.toPlainText() or "{}")
        except json.JSONDecodeError as exc:
            QMessageBox.warning(self, "Invalid arguments", str(exc))
            return
        if not isinstance(arguments, dict):
            QMessageBox.warning(self, "Invalid arguments", "Tool arguments must be a JSON object.")
            return
        review = json.dumps({"tool": name, "arguments": arguments}, indent=2)
        answer = QMessageBox.question(
            self,
            "Confirm exact tool action",
            "VYRON will execute this allowlisted action inside its workspace:\n\n" + review,
        )
        if answer != QMessageBox.StandardButton.Yes:
            return
        self._run(
            self.client.post,
            f"/api/v1/tools/{name}/execute",
            {"approved": True, "arguments": arguments},
            on_success=lambda data: self.tool_output.setPlainText(json.dumps(data, indent=2)),
        )

    def _build_integrations_tab(self) -> None:
        page = QWidget()
        layout = QVBoxLayout(page)
        layout.addWidget(QLabel(
            "Manage registered bridge clients on this machine. The administrator token is "
            "used for requests only and is never saved by this desktop app."
        ))
        self.bridge_status_label = QLabel("Bridge status not checked.")
        layout.addWidget(self.bridge_status_label)
        status_button = QPushButton("Refresh bridge status")
        status_button.clicked.connect(self._refresh_bridge_status)
        layout.addWidget(status_button)
        form = QFormLayout()
        self.bridge_admin_token = QLineEdit()
        self.bridge_admin_token.setEchoMode(QLineEdit.EchoMode.Password)
        self.bridge_admin_token.setPlaceholderText("Paste local bridge administrator token")
        self.bridge_client_name = QLineEdit()
        self.bridge_client_name.setPlaceholderText("e.g. VYRON Laptop")
        form.addRow("Administrator token", self.bridge_admin_token)
        form.addRow("New client name", self.bridge_client_name)
        layout.addLayout(form)
        actions = QHBoxLayout()
        refresh = QPushButton("Load registered clients")
        refresh.clicked.connect(self._load_bridge_clients)
        register = QPushButton("Register client")
        register.clicked.connect(self._register_bridge_client)
        revoke = QPushButton("Revoke selected client")
        revoke.clicked.connect(self._revoke_bridge_client)
        actions.addWidget(refresh)
        actions.addWidget(register)
        actions.addWidget(revoke)
        layout.addLayout(actions)
        self.bridge_clients_combo = QComboBox()
        self.bridge_clients_combo.addItem("Load clients to select one")
        layout.addWidget(self.bridge_clients_combo)
        self.bridge_clients_output = QPlainTextEdit()
        self.bridge_clients_output.setReadOnly(True)
        self.bridge_clients_output.setPlaceholderText("Client IDs, status, creation time and last heartbeat appear here.")
        layout.addWidget(self.bridge_clients_output, 1)
        self.tabs.addTab(page, "Integrations")
        self._refresh_bridge_status()

    def _bridge_token(self) -> str:
        return self.bridge_admin_token.text().strip()

    def _refresh_bridge_status(self) -> None:
        self._run(
            self.client.bridge_status,
            on_success=self._bridge_status_ready,
        )

    def _bridge_status_ready(self, data: dict[str, Any]) -> None:
        enabled = bool(data.get("enabled"))
        ready = bool(data.get("ready"))
        self.bridge_status_label.setText(
            f"Bridge: {'enabled' if enabled else 'disabled'} · "
            f"{'ready' if ready else 'not ready'} · "
            f"Loopback only: {'yes' if data.get('loopback_only') else 'no'} · "
            f"Admin token configured: {'yes' if data.get('token_configured') else 'no'} · "
            "Remote actions: disabled"
        )

    def _load_bridge_clients(self) -> None:
        token = self._bridge_token()
        if not token:
            QMessageBox.information(self, "Administrator token required", "Enter the bridge administrator token first.")
            return
        self._run(
            lambda: self.client.bridge_clients(token),
            on_success=self._bridge_clients_ready,
        )

    def _bridge_clients_ready(self, data: dict[str, Any]) -> None:
        clients = data.get("clients", [])
        if not isinstance(clients, list):
            self.bridge_clients_output.setPlainText("The bridge returned an invalid client list.")
            return
        self.bridge_clients_combo.clear()
        lines = []
        for item in clients:
            if not isinstance(item, dict):
                continue
            client_id = str(item.get("client_id", ""))
            name = str(item.get("name", "Unnamed client"))
            status = str(item.get("status", "unknown"))
            last_seen = str(item.get("last_seen_at") or "Never")
            created = str(item.get("created_at") or "Unknown")
            if client_id:
                self.bridge_clients_combo.addItem(f"{name} · {status} · last seen {last_seen}", client_id)
            lines.append(
                f"{name}\nID: {client_id}\nStatus: {status}\nCreated: {created}\n"
                f"Last seen: {last_seen}\n"
            )
        if not lines:
            self.bridge_clients_combo.addItem("No registered clients")
        self.bridge_clients_output.setPlainText("\n".join(lines) or "No clients have been registered.")
        
    def _register_bridge_client(self) -> None:
        token = self._bridge_token()
        name = self.bridge_client_name.text().strip()
        if not token:
            QMessageBox.information(self, "Administrator token required", "Enter the bridge administrator token first.")
            return
        if len(name) < 2 or len(name) > 64:
            QMessageBox.warning(self, "Invalid client name", "Use a client name between 2 and 64 characters.")
            return
        answer = QMessageBox.question(
            self, "Register integration client",
            f"Register '{name}' with the fixed read-only bridge capabilities?",
        )
        if answer != QMessageBox.StandardButton.Yes:
            return
        self._run(
            lambda: self.client.register_bridge_client(token, name),
            on_success=self._bridge_client_registered,
        )

    def _bridge_client_registered(self, data: dict[str, Any]) -> None:
        secret = data.get("client_token")
        if not isinstance(secret, str) or not secret:
            QMessageBox.warning(self, "Registration response", "The client was registered, but no one-time token was returned.")
        else:
            dialog = QMessageBox(self)
            dialog.setWindowTitle("Copy your one-time client token")
            dialog.setIcon(QMessageBox.Icon.Information)
            dialog.setText(
                "This client token is shown only once. Store it securely in the client that will connect. "
                "VYRON stores only its hash and cannot retrieve it later."
            )
            dialog.setInformativeText(secret)
            dialog.setTextInteractionFlags(Qt.TextInteractionFlag.TextSelectableByMouse)
            copy_button = dialog.addButton("Copy token", QMessageBox.ButtonRole.ActionRole)
            dialog.addButton(QMessageBox.StandardButton.Close)
            dialog.exec()
            if dialog.clickedButton() is copy_button:
                QApplication.clipboard().setText(secret)
        self.bridge_client_name.clear()
        self._load_bridge_clients()

    def _revoke_bridge_client(self) -> None:
        token = self._bridge_token()
        client_id = str(self.bridge_clients_combo.currentData() or "")
        if not token:
            QMessageBox.information(self, "Administrator token required", "Enter the bridge administrator token first.")
            return
        if not client_id:
            QMessageBox.information(self, "Select a client", "Load the client list and select an active client.")
            return
        answer = QMessageBox.question(
            self, "Revoke integration client",
            f"Revoke access for client {client_id}? Its client token will stop working immediately.",
        )
        if answer != QMessageBox.StandardButton.Yes:
            return
        self._run(
            lambda: self.client.revoke_bridge_client(token, client_id),
            on_success=lambda data: self._bridge_client_revoked(data),
        )

    def _bridge_client_revoked(self, data: dict[str, Any]) -> None:
        self.bridge_clients_output.appendPlainText(
            f"\nRevoked client {data.get('client_id', '')}."
        )
        self._load_bridge_clients()

    def closeEvent(self, event: Any) -> None:
        self._closing = True
        # Finish every worker before closing the shared API client. Tasks are
        # QObject children, so their lifetime is also bounded by this window.
        for task in list(self.tasks):
            task.wait()
        self.tasks.clear()
        self.client.close()
        super().closeEvent(event)


def run_desktop(client: VYRONClient) -> int:
    application = QApplication.instance() or QApplication([])
    application.setStyle("Fusion")
    application.setStyleSheet("""
        QMainWindow, QWidget { background: #0b1020; color: #e8edf5; font-size: 13px; }
        QTabWidget::pane { border: 1px solid #27334b; border-radius: 10px; }
        QTabBar::tab { background: #151e32; color: #aebbd0; padding: 10px 18px;
                       margin: 3px; border-radius: 7px; }
        QTabBar::tab:selected { background: #263b5e; color: #ffffff; }
        QLineEdit, QPlainTextEdit, QComboBox {
            background: #111a2d; color: #edf3fc; border: 1px solid #2a3852;
            border-radius: 7px; padding: 8px; selection-background-color: #315d91;
        }
        QPushButton { background: #244b78; color: #ffffff; border: 0;
                      border-radius: 7px; padding: 9px 14px; font-weight: 600; }
        QPushButton:hover { background: #30649b; }
        QPushButton:pressed { background: #1b3a5e; }
        QPushButton:disabled { background: #273247; color: #8492a8; }
        QCheckBox { spacing: 8px; color: #c9d5e6; }
        QStatusBar { background: #111a2d; color: #9fb0c8; }
        QLabel { color: #dce6f4; }
    """)
    window = MainWindow(client)
    window.show()
    return application.exec()
