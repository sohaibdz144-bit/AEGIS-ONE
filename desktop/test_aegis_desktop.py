import json
import tempfile
import unittest
from pathlib import Path

from aegis_snapshot import EXPECTED_FORMAT, build_summary, load_snapshot, validate_snapshot


class SnapshotTests(unittest.TestCase):
    def sample(self):
        return {"format": EXPECTED_FORMAT, "schemaVersion": 1, "appVersion": "0.7.0",
                "exportedAt": 0, "battery": "85%", "appLockEnabled": True,
                "alarmActive": False, "events": ["تم فتح التطبيق"]}

    def test_valid_snapshot(self):
        self.assertEqual(validate_snapshot(self.sample())["appVersion"], "0.7.0")

    def test_wrong_format_rejected(self):
        data = self.sample()
        data["format"] = "other"
        with self.assertRaises(ValueError):
            validate_snapshot(data)

    def test_non_string_event_rejected(self):
        data = self.sample()
        data["events"] = [42]
        with self.assertRaises(ValueError):
            validate_snapshot(data)

    def test_summary_contains_event(self):
        self.assertIn("تم فتح التطبيق", build_summary(self.sample()))

    def test_load_json_file(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "snapshot.json"
            path.write_text(json.dumps(self.sample()), encoding="utf-8")
            self.assertEqual(load_snapshot(path)["battery"], "85%")


if __name__ == "__main__":
    unittest.main()
