"""Enable/disable only the optional ScreenBreak service on a paired TV."""
import argparse
import re
import subprocess

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("device", help="ADB serial, e.g. 192.0.2.10:5555")
parser.add_argument("action", choices=["enable", "disable", "status"])
args = parser.parse_args()
component = "family.screenbreak/family.screenbreak.TimerStart"
names = {component, "family.screenbreak/.TimerStart"}


def shell(*command):
    return subprocess.check_output(["adb", "-s", args.device, "shell", *command],
                                   text=True).strip()


def read_services():
    raw = shell("settings", "get", "secure", "enabled_accessibility_services")
    if raw in ("null", ""):
        return []
    if not re.fullmatch(r"[A-Za-z0-9_./:]+", raw):
        raise SystemExit("Cannot safely parse existing services. Nothing changed.")
    return raw.split(":")


before = read_services()
others = [item for item in before if item not in names]
if args.action == "enable":
    if shell("settings", "get", "secure", "accessibility_enabled") != "1":
        raise SystemExit("Accessibility is off. No global setting was changed.")
    if "package:" not in shell("pm", "path", "family.screenbreak"):
        raise SystemExit("Install ScreenBreak first.")
    after = others + [component]
elif args.action == "disable":
    after = others
else:
    after = before

if before != after:
    if read_services() != before:
        raise SystemExit("Settings changed concurrently. Nothing written.")
    if after:
        shell("settings", "put", "secure", "enabled_accessibility_services", ":".join(after))
    else:
        shell("settings", "delete", "secure", "enabled_accessibility_services")
current = read_services()
if set(current) - names != set(others) or bool(names.intersection(current)) != bool(names.intersection(after)):
    raise SystemExit("Service list verification failed.")
print("ScreenBreak startup enabled:", bool(names.intersection(current)),
      "| other services preserved:", len(others))
