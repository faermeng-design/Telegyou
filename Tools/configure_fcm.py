"""Install the Firebase Android client for the afatDebug APK only."""
import json
import os
from pathlib import Path


def configure(raw, root):
    if not raw.strip():
        print("No TELEGYOU_GOOGLE_SERVICES_JSON configured. Using existing Firebase resources.")
        return
    data = json.loads(raw)
    if not isinstance(data, dict) or data.get("type") == "service_account" or "private_key" in raw:
        raise ValueError("Expected Android google-services.json. Never use a service account here.")
    project = data["project_info"]
    sender = str(project["project_number"])
    if not sender.isdigit() or not project["project_id"] or project["project_id"] == "tmessages2":
        raise ValueError("Use the Telegyou Firebase project")
    for client in data["client"]:
        info = client["client_info"]
        if info["android_client_info"]["package_name"] != "com.telegyou.app.beta":
            continue
        if not info["mobilesdk_app_id"].startswith("1:" + sender + ":android:") or not any(
                key.get("current_key") for key in client.get("api_key", [])):
            raise ValueError("Invalid Firebase Android client")
        dest = root / "TMessagesProj_App/src/afatDebug/google-services.json"
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_text(json.dumps(dict(data, client=[client])), encoding="utf-8")
        print("Configured Firebase for com.telegyou.app.beta")
        return
    raise ValueError("Missing Firebase client for com.telegyou.app.beta")


if __name__ == "__main__":
    configure(os.environ.get("TELEGYOU_GOOGLE_SERVICES_JSON", ""), Path.cwd())
