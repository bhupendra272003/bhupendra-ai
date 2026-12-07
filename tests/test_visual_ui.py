import json

import pytest

from vyron.desktop.vision import parse_ui_targets


def test_parse_ui_targets_accepts_bounded_json_and_fenced_response() -> None:
    response = "\x60\x60\x60json\n" + json.dumps({"elements": [
        {"label": "Search field", "center_x": 120, "center_y": 45},
        {"label": "Outside", "center_x": 900, "center_y": 45},
        {"label": "Invalid", "center_x": "10", "center_y": 5},
    ]}) + "\n\x60\x60\x60"
    assert parse_ui_targets(response, 800, 600) == [
        {"label": "Search field", "x": 120, "y": 45}
    ]


def test_parse_ui_targets_rejects_invalid_schema_and_dimensions() -> None:
    with pytest.raises(ValueError, match="valid JSON"):
        parse_ui_targets("not json", 800, 600)
    with pytest.raises(ValueError, match="elements array"):
        parse_ui_targets("{}", 800, 600)
    with pytest.raises(ValueError, match="screenshot size"):
        parse_ui_targets('{"elements": []}', 0, 600)


def test_parse_ui_targets_limits_number_of_candidates() -> None:
    items = [{"label": str(i), "center_x": i, "center_y": 1} for i in range(30)]
    assert len(parse_ui_targets(json.dumps({"elements": items}), 100, 100)) == 20
