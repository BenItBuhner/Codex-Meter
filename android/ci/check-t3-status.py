"""Read the public T3 status feed without building the app or using credentials."""

import json
import urllib.request


def main():
    request = urllib.request.Request(
        "https://status.t3.codes/status.json",
        headers={"Accept": "application/json", "User-Agent": "codex-meter-android/status-check"},
    )
    with urllib.request.urlopen(request, timeout=10) as response:
        raw = response.read(2 * 1024 * 1024).decode("utf-8")
    print(raw)
    try:
        data = json.loads(raw)
        state = data["connect"]["state"] if isinstance(data["incidents"], list) else None
        parsed = {
            "working": "OPERATIONAL",
            "problems": "DEGRADED",
            "down": "MAJOR_OUTAGE",
        }.get(state, "UNKNOWN")
    except (ValueError, KeyError, TypeError):
        parsed = "UNKNOWN"
    print("T3 Connect:", parsed)


if __name__ == "__main__":
    main()
