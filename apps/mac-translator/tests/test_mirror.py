import pytest

from ps5_thai_sub.mirror import frame_payload


def test_missing_game_or_empty_overlay_clears_all_layers():
    assert frame_payload({"ready": False, "layers": []}) == {
        "aspect": 16 / 9,
        "duration_ms": 1500,
        "layers": [],
    }


def test_preserves_multiple_positions_and_images_without_retranslation():
    layers = [
        {"x": 0.2, "y": 0.8, "width": 0.5, "height": 0.1, "png": "fixture"},
        {"x": 0.7, "y": 0.2, "width": 0.2, "height": 0.1, "png": "fixture2"},
    ]
    result = frame_payload({"aspect": 16 / 9, "layers": layers})
    assert result["layers"] == layers
    assert result["duration_ms"] == 1500


@pytest.mark.parametrize(
    "value",
    [
        None,
        {},
        {"layers": [None] * 9},
        {"layers": [], "aspect": float("nan")},
        {"layers": [], "aspect": 8},
        {"layers": [{"png": "x" * 1048576}]},
    ],
)
def test_rejects_unbounded_or_invalid_snapshot(value):
    with pytest.raises(ValueError):
        frame_payload(value)
