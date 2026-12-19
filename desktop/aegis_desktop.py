#!/usr/bin/env python3
"""AEGIS ONE offline desktop companion. No network access or background collection."""
import json
import tkinter as tk
from tkinter import filedialog, messagebox
from pathlib import Path

APP_TITLE = "AEGIS ONE — Offline Desktop"
EXPECTED_FORMAT = "aegis-one-desktop-snapshot"


class Dashboard(tk.Tk):
    def __init__(self):
        super().__init__()
        self.title(APP_TITLE)
        self.geometry("760x560")
        self.minsize(560, 420)
        self.configure(bg="#0b1020")
        tk.Label(self, text="AEGIS ONE", fg="#50d8e8", bg="#0b1020",
                 font=("Segoe UI", 22, "bold")).pack(anchor="w", padx=22, pady=(20, 2))
        tk.Label(self, text="لوحة كمبيوتر محلية — عرض نسخة مصدّرة يدوياً",
                 fg="#c5d2e3", bg="#0b1020", font=("Segoe UI", 11)).pack(anchor="w", padx=22)
        tk.Button(self, text="فتح ملف النسخة JSON", command=self.open_snapshot,
                  bg="#50d8e8", fg="#0b1020", relief="flat",
                  font=("Segoe UI", 11, "bold"), padx=14, pady=9).pack(anchor="w", padx=22, pady=18)
        self.status = tk.Label(self, text="لم يتم فتح أي ملف بعد", fg="#50d8e8",
                               bg="#0b1020", font=("Segoe UI", 10))
        self.status.pack(anchor="w", padx=22)
        self.output = tk.Text(self, bg="#151e32", fg="#f4f7fb", insertbackground="white",
                              relief="flat", wrap="word", font=("Consolas", 10), padx=14, pady=12)
        self.output.pack(fill="both", expand=True, padx=22, pady=(10, 22))
        self.output.insert("end", "افتح ملف aegis-one-snapshot.json الذي صدّرته من الهاتف.\n\n"
                                  "هذه اللوحة تعمل محلياً دون اتصال بالشبكة.\n"
                                  "النسخة لا تحتوي على رقم الطوارئ أو إحداثيات الموقع.")

    def open_snapshot(self):
        chosen = filedialog.askopenfilename(title="اختر نسخة AEGIS ONE",
                                            filetypes=[("JSON files", "*.json"), ("All files", "*.*")])
        if not chosen:
            return
        try:
            data = json.loads(Path(chosen).read_text(encoding="utf-8"))
            if data.get("format") != EXPECTED_FORMAT or data.get("schemaVersion") != 1:
                raise ValueError("صيغة الملف أو إصدار المخطط غير مدعوم.")
            events = data.get("events", [])
            if not isinstance(events, list) or not all(isinstance(item, str) for item in events):
                raise ValueError("سجل الأحداث غير صالح.")
            lines = [
                "ملخص الجهاز",
                f"إصدار التطبيق: {data.get('appVersion', 'غير معروف')}",
                f"تاريخ التصدير: {data.get('exportedAt', 'غير معروف')}",
                f"البطارية وقت التصدير: {data.get('battery', 'غير معروف')}",
                f"قفل التطبيق: {'مفعّل' if data.get('appLockEnabled') else 'غير مفعّل'}",
                f"الإنذار وقت التصدير: {'نشط' if data.get('alarmActive') else 'غير نشط'}",
                "",
                f"سجل الأحداث ({len(events)}):",
                *[f"• {event}" for event in events],
                "",
                data.get("privacyNote", "بيانات محلية مصدّرة يدوياً."),
            ]
            self.output.delete("1.0", "end")
            self.output.insert("end", "\n".join(lines))
            self.status.config(text=f"تم تحميل: {Path(chosen).name}")
        except (OSError, json.JSONDecodeError, ValueError, TypeError) as exc:
            messagebox.showerror("تعذر فتح النسخة", str(exc))


if __name__ == "__main__":
    Dashboard().mainloop()
