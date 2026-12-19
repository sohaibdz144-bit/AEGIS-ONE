#!/usr/bin/env python3
"""AEGIS ONE offline desktop companion. Local files only; no network or background collection."""
import csv
import json
import tkinter as tk
from datetime import datetime
from pathlib import Path
from tkinter import filedialog, messagebox, ttk

APP_TITLE = "AEGIS ONE — لوحة الكمبيوتر"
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
        "AEGIS ONE — تقرير محلي",
        "=" * 34,
        f"إصدار التطبيق: {data.get('appVersion', 'غير معروف')}",
        f"تاريخ التصدير: {date_text}",
        f"البطارية: {data.get('battery', 'غير معروف')}",
        f"قفل التطبيق: {'مفعّل' if data.get('appLockEnabled') is True else 'غير مفعّل'}",
        f"الإنذار: {'نشط وقت التصدير' if data.get('alarmActive') is True else 'غير نشط'}",
        "",
        f"سجل الأحداث ({len(events)}):",
    ]
    lines.extend(f"• {event}" for event in events)
    lines.extend(["", str(data.get("privacyNote", "بيانات مصدّرة يدوياً."))])
    return "\n".join(lines)


class Dashboard(tk.Tk):
    def __init__(self):
        super().__init__()
        self.title(APP_TITLE)
        self.geometry("900x650")
        self.minsize(650, 480)
        self.configure(bg="#0b1020")
        self.snapshot = None
        self.source_path = None
        style = ttk.Style(self)
        try:
            style.theme_use("clam")
        except tk.TclError:
            pass
        style.configure("Treeview", rowheight=27, font=("Segoe UI", 10))
        style.configure("Treeview.Heading", font=("Segoe UI", 10, "bold"))
        tk.Label(self, text="AEGIS ONE", fg="#50d8e8", bg="#0b1020",
                 font=("Segoe UI", 24, "bold")).pack(anchor="w", padx=24, pady=(20, 2))
        tk.Label(self, text="لوحة محلية لقراءة النسخ الاحتياطية — لا يوجد اتصال شبكي",
                 fg="#c5d2e3", bg="#0b1020", font=("Segoe UI", 11)).pack(anchor="w", padx=24)
        toolbar = tk.Frame(self, bg="#0b1020")
        toolbar.pack(fill="x", padx=24, pady=16)
        self._button(toolbar, "فتح نسخة JSON", self.open_snapshot).pack(side="left", padx=(0, 8))
        self._button(toolbar, "تصدير CSV", self.export_csv).pack(side="left", padx=8)
        self._button(toolbar, "حفظ تقرير TXT", self.export_txt).pack(side="left", padx=8)
        self._button(toolbar, "نسخ الملخص", self.copy_summary).pack(side="left", padx=8)
        self.status = tk.Label(self, text="لم يتم فتح أي ملف بعد", fg="#50d8e8",
                               bg="#0b1020", font=("Segoe UI", 10))
        self.status.pack(anchor="w", padx=24, pady=(0, 8))
        self.cards = tk.Frame(self, bg="#0b1020")
        self.cards.pack(fill="x", padx=24)
        self.output = tk.Text(self, bg="#151e32", fg="#f4f7fb", insertbackground="white",
                              relief="flat", wrap="word", font=("Segoe UI", 10), padx=16, pady=14)
        self.output.pack(fill="both", expand=True, padx=24, pady=16)
        self.output.insert("end", "افتح ملف aegis-one-snapshot.json الذي صدّرته من الهاتف.\n\n"
                                  "يمكنك بعد ذلك حفظ سجل الأحداث بصيغة CSV أو إنشاء تقرير TXT.\n"
                                  "الملفات تبقى على جهازك ولا يتم إرسالها إلى أي خادم.")

    @staticmethod
    def _button(parent, label, command):
        return tk.Button(parent, text=label, command=command, bg="#50d8e8", fg="#0b1020",
                         activebackground="#8beaf4", relief="flat",
                         font=("Segoe UI", 10, "bold"), padx=12, pady=8)

    def _summary(self):
        if self.snapshot is None:
            messagebox.showinfo("AEGIS ONE", "افتح نسخة JSON أولاً.")
            return None
        return build_summary(self.snapshot)

    def open_snapshot(self):
        chosen = filedialog.askopenfilename(title="اختر نسخة AEGIS ONE",
                                            filetypes=[("JSON files", "*.json"), ("All files", "*.*")])
        if not chosen:
            return
        try:
            data = load_snapshot(chosen)
            self.snapshot, self.source_path = data, Path(chosen)
            self.output.delete("1.0", "end")
            self.output.insert("end", build_summary(data))
            self.status.config(text=f"تم تحميل النسخة: {self.source_path.name}")
        except (OSError, json.JSONDecodeError, ValueError, TypeError) as exc:
            messagebox.showerror("تعذر فتح النسخة", str(exc))

    def export_csv(self):
        if self.snapshot is None:
            self._summary()
            return
        chosen = filedialog.asksaveasfilename(defaultextension=".csv",
                    filetypes=[("CSV", "*.csv")], initialfile="aegis-events.csv")
        if not chosen:
            return
        with open(chosen, "w", newline="", encoding="utf-8-sig") as handle:
            writer = csv.writer(handle)
            writer.writerow(["رقم", "الحدث"])
            writer.writerows((index, event) for index, event in enumerate(self.snapshot.get("events", []), 1))
        self.status.config(text=f"تم حفظ CSV: {Path(chosen).name}")

    def export_txt(self):
        summary = self._summary()
        if summary is None:
            return
        chosen = filedialog.asksaveasfilename(defaultextension=".txt",
                    filetypes=[("Text", "*.txt")], initialfile="aegis-report.txt")
        if not chosen:
            return
        Path(chosen).write_text(summary, encoding="utf-8")
        self.status.config(text=f"تم حفظ التقرير: {Path(chosen).name}")

    def copy_summary(self):
        summary = self._summary()
        if summary is None:
            return
        self.clipboard_clear()
        self.clipboard_append(summary)
        self.status.config(text="تم نسخ الملخص إلى الحافظة")


if __name__ == "__main__":
    Dashboard().mainloop()
