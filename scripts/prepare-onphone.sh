#!/usr/bin/env bash
# Stage only the two pinned build inputs. Never install or pair a device.
set -euo pipefail
cd "$(dirname "$0")/.."
assets=out/onphone/assets
mkdir -p "$assets"
temp=$(mktemp -d out/onphone/fetch.XXXXXXXX)
trap 'rm -rf "$temp"' EXIT

prepare_asset() {
    local name=$1 digest=$2 url=$3 file
    file="$assets/$name"
    if [[ -e "$file" ]]; then
        if ! printf '%s  %s\n' "$digest" "$file" | shasum -a 256 -c -; then
            echo "Unexpected contents in $file. Move the file aside before retrying." >&2
            exit 1
        fi
        return
    fi
    curl --fail --location --proto '=https' --proto-redir '=https' --retry 2 \
        --connect-timeout 15 --max-time 600 --output "$temp/$name" "$url"
    printf '%s  %s\n' "$digest" "$temp/$name" | shasum -a 256 -c -
    mv "$temp/$name" "$file"
}

prepare_asset scrcpy-server \
    84924bd564a1eb6089c872c7521f968058977f91f5ff02514a8c74aff3210f3a \
    https://github.com/Genymobile/scrcpy/releases/download/v4.0/scrcpy-server-v4.0
prepare_asset tiny.bin \
    be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21 \
    https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.bin
