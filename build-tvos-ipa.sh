#!/usr/bin/env bash
# build-tvos-ipa.sh
# 一键编译并打包 MyGo Music Apple tvOS 版 (.ipa 或 --simulator 模拟器 .app)
# 支持在安装了 Xcode 26+ (含 AppleTVOS.sdk / AppleTVSimulator.sdk) 的 macOS 本机打包

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SIMULATOR_MODE=0
# 默认不内嵌动态 Top Shelf Extension，纯靠主 App Assets.car 静态 4K Top Shelf 壁纸直出：
# 彻底规避个人 7 天免费账号 / 自签工具因扩展签名或 App Group 失效导致 Top Shelf 空白的问题
ENABLE_TOPSHELF_EXT=0
PRIMARY_BRAND_NAME="App Icon & Top Shelf Image"
ALTERNATE_ICON_NAME="AppIconAppleMusic"
DISPLAY_NAME="MyGo Music"
IPA_FILENAME="MyGoMusic-tvOS.ipa"
APP_BUNDLE_ID="${TVOS_BUNDLE_ID:-com.egoist.mygomusic.tvos}"
EXT_BUNDLE_ID="${APP_BUNDLE_ID}.topshelf"
APP_GROUP_ID="${TVOS_APP_GROUP:-}"

for arg in "$@"; do
    case "$arg" in
        --simulator)
            SIMULATOR_MODE=1
            ;;
        --no-topshelf-extension)
            ENABLE_TOPSHELF_EXT=0
            ;;
        --with-topshelf-extension)
            ENABLE_TOPSHELF_EXT=1
            ;;
        --apple-music-icon)
            PRIMARY_BRAND_NAME="AppIconAppleMusicBrand"
            ALTERNATE_ICON_NAME="AppIconPrimaryAlt"
            DISPLAY_NAME="Apple Music"
            IPA_FILENAME="Apple Music-tvOS.ipa"
            ;;
    esac
done

if [ "${SIMULATOR_MODE}" -eq 1 ]; then
    SDK_KEY="appletvsimulator"
    PLATFORM_NAME="AppleTVSimulator"
    DEFAULT_TRIPLE="arm64-apple-tvos17.0-simulator"
    BUILD_DIR="${SCRIPT_DIR}/.build-tvos-sim"
    APP_BUNDLE="${BUILD_DIR}/MyGoMusicTV.app"
    # 模拟器默认启用 App Group 以便本地 100% 实时打通主 App ↔ Top Shelf 账号直通与设置联动
    if [ -z "${APP_GROUP_ID}" ]; then
        APP_GROUP_ID="group.${APP_BUNDLE_ID}"
    fi
else
    SDK_KEY="appletvos"
    PLATFORM_NAME="AppleTVOS"
    DEFAULT_TRIPLE="arm64-apple-tvos17.0"
    BUILD_DIR="${SCRIPT_DIR}/.build-tvos-ipa"
    PAYLOAD_DIR="${BUILD_DIR}/Payload"
    APP_BUNDLE="${PAYLOAD_DIR}/MyGoMusicTV.app"
fi

TARGET_TRIPLE="${TVOS_TARGET_TRIPLE:-${DEFAULT_TRIPLE}}"
IPA_OUT="${SCRIPT_DIR}/${IPA_FILENAME}"

echo "==> [1/4] 检查 ${SDK_KEY} SDK 环境..."
if ! xcrun --sdk "${SDK_KEY}" --show-sdk-path >/dev/null 2>&1; then
    for candidate in /Applications/Xcode*.app/Contents/Developer; do
        if [ -d "${candidate}" ]; then
            export DEVELOPER_DIR="${candidate}"
            break
        fi
    done
fi

if ! SDK_PATH="$(xcrun --sdk "${SDK_KEY}" --show-sdk-path 2>/dev/null)"; then
    echo "❌ 当前设备未检测到 ${SDK_KEY} SDK。"
    exit 1
fi

echo "    Found ${SDK_KEY} SDK: ${SDK_PATH}"
rm -rf "${BUILD_DIR}"
mkdir -p "${APP_BUNDLE}"
cp "${SCRIPT_DIR}/Sources/MyGoMusicCore/Resources/MyGoTypeScript.js" "${APP_BUNDLE}/MyGoTypeScript.js"

echo "==> [2/4] 编译 MyGoMusicCore、MyGoMusicTVUI 与 tvOS 主程序 (${TARGET_TRIPLE})..."
SWIFTC_OPT_FLAGS=("-O" "-whole-module-optimization")
if [ "${SIMULATOR_MODE}" -eq 1 ]; then
    SWIFTC_OPT_FLAGS=("-Onone")
fi

xcrun --sdk "${SDK_KEY}" swiftc \
    -Xfrontend -disable-sandbox \
    -target "${TARGET_TRIPLE}" \
    -sdk "${SDK_PATH}" \
    "${SWIFTC_OPT_FLAGS[@]}" \
    -parse-as-library \
    -module-name MyGoMusicCore \
    -emit-module -emit-module-path "${BUILD_DIR}/MyGoMusicCore.swiftmodule" \
    -emit-library -static -o "${BUILD_DIR}/libMyGoMusicCore.a" \
    "${SCRIPT_DIR}"/Sources/MyGoMusicCore/*.swift

xcrun --sdk "${SDK_KEY}" swiftc \
    -Xfrontend -disable-sandbox \
    -target "${TARGET_TRIPLE}" \
    -sdk "${SDK_PATH}" \
    "${SWIFTC_OPT_FLAGS[@]}" \
    -parse-as-library \
    -I "${BUILD_DIR}" \
    -module-name MyGoMusicTVUI \
    -emit-module -emit-module-path "${BUILD_DIR}/MyGoMusicTVUI.swiftmodule" \
    -emit-library -static -o "${BUILD_DIR}/libMyGoMusicTVUI.a" \
    "${SCRIPT_DIR}"/Sources/MyGoMusicTVUI/*.swift

xcrun --sdk "${SDK_KEY}" swiftc \
    -Xfrontend -disable-sandbox \
    "${SWIFTC_OPT_FLAGS[@]}" \
    -target "${TARGET_TRIPLE}" \
    -sdk "${SDK_PATH}" \
    -parse-as-library \
    -I "${BUILD_DIR}" \
    -L "${BUILD_DIR}" \
    -lMyGoMusicTVUI -lMyGoMusicCore \
    -o "${APP_BUNDLE}/MyGoMusicTV" \
    "${SCRIPT_DIR}/AppTV/MyGoMusicTVApp.swift"

if [ "${ENABLE_TOPSHELF_EXT}" -eq 1 ]; then
    echo "==> [3/4] 组装 MyGoMusicTV.app 资源、4K 视差图标、Top Shelf 扩展与 Info.plist..."
else
    echo "==> [3/4] 组装 MyGoMusicTV.app 资源、4K 视差图标与 Info.plist..."
fi
sed \
    -e 's/\$(EXECUTABLE_NAME)/MyGoMusicTV/g' \
    -e "s/\$(PRODUCT_BUNDLE_IDENTIFIER)/${APP_BUNDLE_ID}/g" \
    -e 's/\$(PRODUCT_NAME)/MyGo Music/g' \
    "${SCRIPT_DIR}/AppTV/Info.plist" > "${APP_BUNDLE}/Info.plist"

SDK_VERSION="$(xcrun --sdk "${SDK_KEY}" --show-sdk-version 2>/dev/null || echo '18.0')"
SDK_NAME="${SDK_KEY}${SDK_VERSION}"
/usr/libexec/PlistBuddy -c "Add :MinimumOSVersion string 17.0" "${APP_BUNDLE}/Info.plist" 2>/dev/null || true
/usr/libexec/PlistBuddy -c "Add :DTPlatformName string ${SDK_KEY}" "${APP_BUNDLE}/Info.plist" 2>/dev/null || true
/usr/libexec/PlistBuddy -c "Add :DTPlatformVersion string ${SDK_VERSION}" "${APP_BUNDLE}/Info.plist" 2>/dev/null || true
/usr/libexec/PlistBuddy -c "Add :DTSDKName string ${SDK_NAME}" "${APP_BUNDLE}/Info.plist" 2>/dev/null || true
/usr/libexec/PlistBuddy -c "Add :UIDeviceFamily array" "${APP_BUNDLE}/Info.plist" 2>/dev/null || true
/usr/libexec/PlistBuddy -c "Add :UIDeviceFamily:0 integer 3" "${APP_BUNDLE}/Info.plist" 2>/dev/null || true
/usr/libexec/PlistBuddy -c "Add :CFBundleSupportedPlatforms array" "${APP_BUNDLE}/Info.plist" 2>/dev/null || true
/usr/libexec/PlistBuddy -c "Add :CFBundleSupportedPlatforms:0 string ${PLATFORM_NAME}" "${APP_BUNDLE}/Info.plist" 2>/dev/null || true

printf "APPL????" > "${APP_BUNDLE}/PkgInfo"

xcrun actool "${SCRIPT_DIR}/AppTV/Assets.xcassets" \
    --compile "${APP_BUNDLE}" \
    --platform "${SDK_KEY}" \
    --target-device tv \
    --minimum-deployment-target 17.0 \
    --app-icon "${PRIMARY_BRAND_NAME}" \
    --alternate-app-icon "${ALTERNATE_ICON_NAME}" \
    --output-format human-readable-text \
    --output-partial-info-plist "${BUILD_DIR}/assetcatalog_generated_info.plist"

cp -R "${SCRIPT_DIR}/AppTV/zh-Hans.lproj" "${APP_BUNDLE}/zh-Hans.lproj"
cp -R "${SCRIPT_DIR}/AppTV/en.lproj" "${APP_BUNDLE}/en.lproj"
xcrun assetutil --info "${APP_BUNDLE}/Assets.car" > "${BUILD_DIR}/asset-info.json"
python3 - "${BUILD_DIR}/asset-info.json" "${PRIMARY_BRAND_NAME}" "${ALTERNATE_ICON_NAME}" <<'PY_ASSETS'
import json, sys

with open(sys.argv[1]) as f:
    names = {entry.get("Name") for entry in json.load(f)}
required = set(sys.argv[2:])
present = {n for n in names if isinstance(n, str)}
missing = [r for r in sorted(required) if not any(r in p for p in present)]
if missing:
    sys.exit("❌ tvOS 安装包缺少图标资源：" + ", ".join(missing))
PY_ASSETS

python3 - "${APP_BUNDLE}/Info.plist" "${BUILD_DIR}/assetcatalog_generated_info.plist" "${DISPLAY_NAME}" "${PRIMARY_BRAND_NAME}" "${ALTERNATE_ICON_NAME}" "${APP_GROUP_ID}" << 'PY_EOF'
import os, plistlib, sys

plist_path, partial_path, display_name, primary_brand, alt_icon, app_group = sys.argv[1:7]
with open(plist_path, "rb") as f:
    data = plistlib.load(f)

data["CFBundleDisplayName"] = display_name
data["CFBundleName"] = display_name
data["LSRequiresIPhoneOS"] = True
data["MyGoTVPrimaryBrand"] = primary_brand
data.pop("UISupportsTVTopShelfImage", None)
if app_group:
    data["MyGoTVAppGroupIdentifier"] = app_group

if os.path.exists(partial_path):
    with open(partial_path, "rb") as pf:
        partial = plistlib.load(pf)
    for k, v in partial.items():
        data[k] = v

# 保障 CFBundleIcons 中主图标与替代图标完整声明（兼容 tvOS setAlternateIconName 热切换）
icons = dict(data.get("CFBundleIcons") or {})
if "CFBundlePrimaryIcon" not in icons:
    icons["CFBundlePrimaryIcon"] = "App Icon"
alts = dict(icons.get("CFBundleAlternateIcons") or {})
if alt_icon not in alts:
    alts[alt_icon] = {"CFBundleIconName": alt_icon}
icons["CFBundleAlternateIcons"] = alts
data["CFBundleIcons"] = icons

with open(plist_path, "wb") as f:
    plistlib.dump(data, f, sort_keys=False)
PY_EOF

# 编译并内嵌动态 TV Top Shelf Extension（MyGoMusicTopShelf.appex，Apple Music 分区画廊风格）
EXT_BUNDLE=""
if [ "${ENABLE_TOPSHELF_EXT}" -eq 1 ]; then
    EXT_BUNDLE="${APP_BUNDLE}/PlugIns/MyGoMusicTopShelf.appex"
    mkdir -p "${EXT_BUNDLE}"
    echo "    编译 MyGoMusicTopShelf.appex (com.apple.tv-top-shelf)..."
    xcrun --sdk "${SDK_KEY}" swiftc \
        -Xfrontend -disable-sandbox \
        -application-extension \
        -target "${TARGET_TRIPLE}" \
        -sdk "${SDK_PATH}" \
        "${SWIFTC_OPT_FLAGS[@]}" \
        -parse-as-library \
        -module-name MyGoMusicTopShelf \
        -framework Foundation -framework TVServices \
        -Xlinker -e -Xlinker _NSExtensionMain \
        -o "${EXT_BUNDLE}/MyGoMusicTopShelf" \
        "${SCRIPT_DIR}/Sources/MyGoMusicCore/TVTopShelfSnapshot.swift" \
        "${SCRIPT_DIR}/AppTVTopShelf/ContentProvider.swift"

    cp "${SCRIPT_DIR}"/AppTVTopShelf/Resources/*.jpg "${EXT_BUNDLE}/"
    printf "XPC!????" > "${EXT_BUNDLE}/PkgInfo"

    # 生成扩展 Info.plist：严格保持 NSExtensionPrincipalClass 位于 NSExtension 字典首位（规避 tvOS 扩展启动失灵坑）
    python3 - "${EXT_BUNDLE}/Info.plist" "${EXT_BUNDLE_ID}" "${SDK_KEY}" "${SDK_VERSION}" "${SDK_NAME}" "${PLATFORM_NAME}" "${APP_GROUP_ID}" << 'EXT_PLIST_EOF'
import plistlib, sys

out_path, ext_bid, sdk_key, sdk_ver, sdk_name, platform_name, app_group = sys.argv[1:8]
plist = {
    "CFBundleDevelopmentRegion": "zh-Hans",
    "CFBundleDisplayName": "MyGo Music Top Shelf",
    "CFBundleExecutable": "MyGoMusicTopShelf",
    "CFBundleIdentifier": ext_bid,
    "CFBundleInfoDictionaryVersion": "6.0",
    "CFBundleName": "MyGoMusicTopShelf",
    "CFBundlePackageType": "XPC!",
    "CFBundleShortVersionString": "0.1.24.11",
    "CFBundleVersion": "1",
    "MinimumOSVersion": "17.0",
    "DTPlatformName": sdk_key,
    "DTPlatformVersion": sdk_ver,
    "DTSDKName": sdk_name,
    "UIDeviceFamily": [3],
    "CFBundleSupportedPlatforms": [platform_name],
    "NSAppTransportSecurity": {
        "NSAllowsArbitraryLoads": True,
    },
    "NSExtension": {
        "NSExtensionPrincipalClass": "MyGoMusicTopShelf.ContentProvider",
        "NSExtensionPointIdentifier": "com.apple.tv-top-shelf",
    },
}
if app_group:
    plist["MyGoTVAppGroupIdentifier"] = app_group

with open(out_path, "wb") as f:
    plistlib.dump(plist, f, sort_keys=False)
EXT_PLIST_EOF
fi

ENTITLEMENTS_PLIST="${BUILD_DIR}/entitlements.plist"
EXT_ENTITLEMENTS_PLIST="${BUILD_DIR}/ext_entitlements.plist"
python3 - "${ENTITLEMENTS_PLIST}" "${EXT_ENTITLEMENTS_PLIST}" "${APP_BUNDLE_ID}" "${EXT_BUNDLE_ID}" "${APP_GROUP_ID}" "${SIMULATOR_MODE}" << 'ENT_GEN_EOF'
import plistlib, sys

app_ent_path, ext_ent_path, app_bid, ext_bid, app_group, sim_mode = sys.argv[1:7]
if sim_mode == "1":
    # Apple TV 模拟器 Ad-hoc 签名严禁写入伪造的 application-identifier / team-identifier（会被 AMFI 直接拒启），仅声明 App Group 即可 100% 打通跨进程共享
    app_ent = {}
    ext_ent = {}
else:
    app_ent = {
        "application-identifier": f"EGOIST0001.{app_bid}",
        "com.apple.developer.team-identifier": "EGOIST0001",
    }
    ext_ent = {
        "application-identifier": f"EGOIST0001.{ext_bid}",
        "com.apple.developer.team-identifier": "EGOIST0001",
    }
if app_group:
    app_ent["com.apple.security.application-groups"] = [app_group]
    ext_ent["com.apple.security.application-groups"] = [app_group]

with open(app_ent_path, "wb") as f:
    plistlib.dump(app_ent, f)
with open(ext_ent_path, "wb") as f:
    plistlib.dump(ext_ent, f)
ENT_GEN_EOF

if [ "${SIMULATOR_MODE}" -eq 1 ]; then
    if [ -n "${EXT_BUNDLE}" ]; then
        codesign --force --sign - --entitlements "${EXT_ENTITLEMENTS_PLIST}" "${EXT_BUNDLE}"
    fi
    codesign --force --sign - --entitlements "${ENTITLEMENTS_PLIST}" "${APP_BUNDLE}"
    echo "✅ Apple TV 模拟器 App 构建完成: ${APP_BUNDLE}"
    exit 0
fi

# 规范“由内而外”签名：先签 Top Shelf .appex，再签主 .app
if [ -n "${EXT_BUNDLE}" ]; then
    codesign --force --sign - --entitlements "${EXT_ENTITLEMENTS_PLIST}" "${EXT_BUNDLE}"
fi
codesign --force --sign - --entitlements "${ENTITLEMENTS_PLIST}" "${APP_BUNDLE}"

echo "==> [4/4] 压缩生成 ${IPA_FILENAME}..."
rm -f "${IPA_OUT}"
(
    cd "${BUILD_DIR}"
    zip -qry "${IPA_OUT}" Payload
)

echo "✅ tvOS 真机安装包构建完成: ${IPA_OUT}"
ls -lh "${IPA_OUT}"
