#!/usr/bin/env bash
set -euo pipefail
umask 077

: "${APPLE_TEAM_ID:?}" "${ASC_API_KEY_ID:?}" "${ASC_API_ISSUER:?}" "${ASC_API_KEY:?}"
: "${IOS_DISTRIBUTION_P12:?}" "${IOS_DISTRIBUTION_PASSWORD:?}" "${IOS_APP_PROFILE:?}" "${IOS_REPLAYKIT_PROFILE:?}"

signing_dir=$(mktemp -d "${RUNNER_TEMP:?}/ios-signing.XXXXXX")
keychain="$signing_dir/distribution.keychain-db"
trap 'security delete-keychain "$keychain" >/dev/null 2>&1 || true; rm -rf "$signing_dir"' EXIT
keychain_password=$(openssl rand -hex 32)

printf '%s' "$IOS_DISTRIBUTION_P12" | base64 -D > "$signing_dir/distribution.p12"
security create-keychain -p "$keychain_password" "$keychain"
security set-keychain-settings -lut 1800 "$keychain"
security unlock-keychain -p "$keychain_password" "$keychain"
security import "$signing_dir/distribution.p12" -k "$keychain" -P "$IOS_DISTRIBUTION_PASSWORD" -T /usr/bin/codesign
security set-key-partition-list -S apple-tool:,apple: -s -k "$keychain_password" "$keychain" >/dev/null
security list-keychains -d user -s "$keychain"

profiles_dir="$HOME/Library/Developer/Xcode/UserData/Provisioning Profiles"
mkdir -p "$profiles_dir"
install_profile() {
    local encoded=$1 bundle_id=$2
    printf '%s' "$encoded" | base64 -D > "$signing_dir/profile.mobileprovision"
    security cms -D -i "$signing_dir/profile.mobileprovision" > "$signing_dir/profile.plist"
    local application_id uuid
    application_id=$(plutil -extract Entitlements.application-identifier raw -o - "$signing_dir/profile.plist")
    test "$application_id" = "$APPLE_TEAM_ID.$bundle_id"
    uuid=$(plutil -extract UUID raw -o - "$signing_dir/profile.plist")
    cp "$signing_dir/profile.mobileprovision" "$profiles_dir/$uuid.mobileprovision"
    plutil -extract Name raw -o - "$signing_dir/profile.plist"
}

app_bundle=com.sirmaxen.BotyslawSkaner
extension_bundle="$app_bundle.broadcast"
app_profile=$(install_profile "$IOS_APP_PROFILE" "$app_bundle")
extension_profile=$(install_profile "$IOS_REPLAYKIT_PROFILE" "$extension_bundle")

export API_PRIVATE_KEYS_DIR="$signing_dir"
printf '%s\n' "$ASC_API_KEY" > "$signing_dir/AuthKey_$ASC_API_KEY_ID.p8"

archive="$signing_dir/BotyslawSkaner.xcarchive"
xcodebuild -project ios/BotyslawSkaner.xcodeproj \
    -scheme BotyslawSkaner -configuration Release -destination 'generic/platform=iOS' \
    -archivePath "$archive" \
    CODE_SIGN_STYLE=Manual CODE_SIGN_IDENTITY='Apple Distribution' DEVELOPMENT_TEAM="$APPLE_TEAM_ID" \
    BOTYSLAW_APP_PROFILE="$app_profile" BOTYSLAW_REPLAYKIT_PROFILE="$extension_profile" \
    CURRENT_PROJECT_VERSION="$((1000 + GITHUB_RUN_NUMBER))" archive

export_options="$signing_dir/ExportOptions.plist"
python3 - "$export_options" "$APPLE_TEAM_ID" "$app_bundle" "$app_profile" "$extension_bundle" "$extension_profile" <<'PYTHON'
import plistlib
import sys

path, team, app, app_profile, extension, extension_profile = sys.argv[1:]
with open(path, 'wb') as output:
    plistlib.dump({
        'method': 'app-store-connect',
        'teamID': team,
        'signingStyle': 'manual',
        'signingCertificate': 'Apple Distribution',
        'manageAppVersionAndBuildNumber': False,
        'provisioningProfiles': {app: app_profile, extension: extension_profile},
    }, output)
PYTHON

xcodebuild -exportArchive -archivePath "$archive" -exportPath "$signing_dir/export" \
    -exportOptionsPlist "$export_options"
xcrun altool --upload-app --type ios --file "$signing_dir/export/BotyslawSkaner.ipa" \
    --apiKey "$ASC_API_KEY_ID" --apiIssuer "$ASC_API_ISSUER"
