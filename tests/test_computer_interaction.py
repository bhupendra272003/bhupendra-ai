import pytest

from vyron.desktop.computer import validate_click, validate_text


def test_click_coordinates_must_fit_captured_screen() -> None:
    assert validate_click(10, 20, 100, 80) == (10, 20)
    with pytest.raises(ValueError, match="within the captured screen"):
        validate_click(100, 20, 100, 80)
    with pytest.raises(ValueError, match="Capture the screen"):
        validate_click(0, 0, 0, 0)


def test_typed_text_is_bounded_and_nonempty() -> None:
    assert validate_text("hello") == "hello"
    with pytest.raises(ValueError, match="Enter text"):
        validate_text("")
    with pytest.raises(ValueError, match="200 characters"):
        validate_text("x" * 201)
    with pytest.raises(ValueError, match="printable ASCII"):
        validate_text("नमस्ते")
    with pytest.raises(ValueError, match="printable ASCII"):
        validate_text("bad\\ntext")
