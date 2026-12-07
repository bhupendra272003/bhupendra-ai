from pathlib import Path

from vyron.desktop.launcher import prepare_frozen_user_home


def test_frozen_launcher_creates_user_home_and_copies_default_config(tmp_path: Path) -> None:
    install_dir = tmp_path / "Program Files" / "VYRON AI"
    install_dir.mkdir(parents=True)
    (install_dir / ".env.example").write_text(
        "VYRON_CLOUD_ENABLED=false\n", encoding="utf-8"
    )
    local_app_data = tmp_path / "LocalAppData"

    home = prepare_frozen_user_home(
        install_dir / "VYRON-AI.exe", {"LOCALAPPDATA": str(local_app_data)}
    )

    assert home == local_app_data / "VYRON AI"
    assert (home / ".env").read_text(encoding="utf-8") == "VYRON_CLOUD_ENABLED=false\n"
    assert not (install_dir / ".env").exists()


def test_frozen_launcher_never_overwrites_existing_user_config(tmp_path: Path) -> None:
    install_dir = tmp_path / "install"
    install_dir.mkdir()
    (install_dir / ".env.example").write_text("default=true\n", encoding="utf-8")
    local_app_data = tmp_path / "LocalAppData"
    user_home = local_app_data / "VYRON AI"
    user_home.mkdir(parents=True)
    (user_home / ".env").write_text("my-setting=preserve\n", encoding="utf-8")

    home = prepare_frozen_user_home(
        install_dir / "VYRON-AI.exe", {"LOCALAPPDATA": str(local_app_data)}
    )

    assert home == user_home
    assert (home / ".env").read_text(encoding="utf-8") == "my-setting=preserve\n"
