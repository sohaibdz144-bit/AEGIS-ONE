"""Pure snapshot validation and report helpers; intentionally GUI-independent."""
import json
from datetime import datetime
from pathlib import Path

EXPECTED_FORMAT = "aegis-one-desktop-snapshot"
MAX_FILE_BYTES = 2 * 1024 * 1024


def validate_snapshot(data):
    if not isinstance(data, dict):
        raise ValueError("محتوى JSON يجب أن يكون كائناً.")
    if data.get("format") != EXPECTED_FORMAT or data.get("schemaVersion") != 1:
        raise ValueError("صيغة الملف أو إصدار المخطط غير مدعوم.")
    events = data.get("events", [])
    if not isinstance(events, list) or len(events) > 1000:
        raise ValueError("سجل الأحداث غير صالح أو يتجاوز الحد المسموح.")
    if not all(isinstance(item, str) and len(item) <= 2000 for item in events):
        raise ValueError("يحتوي سجل الأحداث على عناصر غير صالحة.")
    battery = data.get("battery", "غير معروف")
    if not isinstance(battery, str) or len(battery) > 40:
        raise ValueError("قيمة البطارية غير صالحة.")
    return data


def load_snapshot(path):
    file_path = Path(path)
    if file_path.stat().st_size > MAX_FILE_BYTES:
        raise ValueError("حجم الملف أكبر من 2 ميغابايت.")
    return validate_snapshot(json.loads(file_path.read_text(encoding="utf-8")))


def build_summary(data):
    stamp = data.get("exportedAt")
    try:
        date_text = datetime.fromtimestamp(int(stamp) / 1000).astimezone().strftime("%Y-%m-%d %H:%M:%S")
    except (TypeError, ValueError, OSError, OverflowError):
        date_text = "غير معروف"
    events = data.get("events", [])
    lines = [
        "AEGIS ONE — تقرير محلي", "=" * 34,
        f"إصدار التطبيق: {data.get('appVersion', 'غير معروف')}",
        f"تاريخ التصدير: {date_text}",
        f"البطارية: {data.get('battery', 'غير معروف')}",
        f"قفل التطبيق: {'مفعّل' if data.get('appLockEnabled') is True else 'غير مفعّل'}",
        f"الإنذار: {'نشط وقت التصدير' if data.get('alarmActive') is True else 'غير نشط'}",
        "", f"سجل الأحداث ({len(events)}):",
    ]
    lines.extend(f"• {event}" for event in events)
    lines.extend(["", str(data.get("privacyNote", "بيانات مصدّرة يدوياً."))])
    return "\n".join(lines)
