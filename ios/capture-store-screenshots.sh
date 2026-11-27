#!/usr/bin/env bash
set -euo pipefail

output="$PWD/build/ios-store-screenshots"
derived="$PWD/build/ios-store-simulator"
mkdir -p "$output"

xcodebuild -project ios/BotyslawSkaner.xcodeproj \
    -scheme BotyslawSkaner -configuration Release \
    -destination 'generic/platform=iOS Simulator' -derivedDataPath "$derived" \
    CODE_SIGNING_ALLOWED=NO ARCHS=arm64 build

app="$derived/Build/Products/Release-iphonesimulator/BotyslawSkaner.app"
bundle=com.sirmaxen.BotyslawSkaner

capture() (
    name=$1
    filename=$2
    device=$(xcrun simctl list devices available --json | python3 -c '
import json
import re
import sys

name = sys.argv[1]
devices = json.load(sys.stdin)["devices"]
def version(runtime):
    match = re.search(r"\.iOS-(\d+(?:-\d+)*)", runtime)
    return tuple(map(int, match.group(1).split("-"))) if match else ()

for runtime in sorted(filter(version, devices), key=version, reverse=True):
    found = next((device for device in devices[runtime] if device["name"] == name), None)
    if found is not None:
        print(found["udid"])
        break
else:
    sys.exit(f"No available simulator for {name}")
' "$name")
    trap 'xcrun simctl shutdown "$device" >/dev/null 2>&1 || true' EXIT
    xcrun simctl boot "$device"
    xcrun simctl bootstatus "$device" -b
    xcrun simctl status_bar "$device" override --time '9:41' --dataNetwork wifi --wifiMode active --wifiBars 3 --batteryState unplugged --batteryLevel 100
    xcrun simctl install "$device" "$app"
    xcrun simctl privacy "$device" grant notifications "$bundle" 2>/dev/null || true
    xcrun simctl launch "$device" "$bundle" --store-screenshot
    sleep 3
    xcrun simctl io "$device" screenshot --type=jpeg --mask=black "$output/$filename.jpg"
    sips -g pixelWidth -g pixelHeight "$output/$filename.jpg"
)

capture 'iPhone 17' iphone
capture 'iPad Pro 13-inch (M5)' ipad
capture 'iPhone Duo' iphone-duo
