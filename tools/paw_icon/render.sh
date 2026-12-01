#!/bin/sh
# 런처 아이콘 5장(발바닥 캐릭터 3D)을 다시 그려 app/src/main/res/mipmap-xxxhdpi 에 넣음.
# 그림은 index.html이 그림 (동작은 그 안의 POSES). Chrome과 cwebp(brew install webp)가 필요
# 사용: tools/paw_icon/render.sh
cd "$(dirname "$0")" || exit 1
OUT=../../app/src/main/res/mipmap-xxxhdpi
TMP=$(mktemp -d)
for i in 0 1 2 3 4; do
  # 432px = 아이콘 한 겹(108dp)의 xxxhdpi 크기. 4배로 크게 그려 줄임(ss=4)
  "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --user-data-dir="$TMP/profile" \
    --no-first-run --disable-extensions --hide-scrollbars --enable-gpu --use-angle=metal --force-device-scale-factor=1 \
    --window-size=432,432 --virtual-time-budget=8000 --screenshot="$TMP/$i.png" \
    "file://$PWD/index.html?pose=$i&s=432&ss=4" 2>/dev/null
  cwebp -quiet -q 92 "$TMP/$i.png" -o "$OUT/ic_launcher_${i}_foreground.webp" || exit 1
done
rm -rf "$TMP"
