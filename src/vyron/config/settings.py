from functools import lru_cache
from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    app_name: str = "VYRON AI"
    env: str = "development"
    host: str = "127.0.0.1"
    port: int = 8765
    data_dir: Path = Path("data")
    log_dir: Path = Path("logs")
    default_provider: str = "ollama"
    ollama_base_url: str = "http://127.0.0.1:11434"
    ollama_model: str = "llama3.2:3b"
    ollama_vision_model: str = "llava:7b"
    cloud_enabled: bool = False
    openai_api_key: str | None = None
    cloud_model: str = "gpt-6.2-astra"
    bridge_enabled: bool = False
    bridge_token: str | None = None

    model_config = SettingsConfigDict(env_prefix="VYRON_", env_file=".env", extra="ignore")


@lru_cache
def get_settings() -> Settings:
    return Settings()
