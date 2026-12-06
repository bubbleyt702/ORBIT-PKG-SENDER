#!/usr/bin/env python3
import re
import sys

latest = sys.argv[1].strip() if len(sys.argv) > 1 else ""
match = re.fullmatch(r"v(\d+)\.(\d+)", latest)

if not match:
    major, minor = 1, 0
elif int(match.group(2)) >= 12:
    major, minor = int(match.group(1)) + 1, 0
else:
    major, minor = int(match.group(1)), int(match.group(2)) + 1

version_name = f"{major}.{minor}"
version_code = major * 100 + minor + 1
print(f"{version_name}|{version_code}")
