from PIL import Image, ImageDraw
import os

RES = "/workspace/projects/night-radio-android/app/src/main/res"
SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}

BG = (12, 14, 19, 255)
LINE = (40, 48, 63, 255)
AMBER = (245, 166, 35, 255)
RED = (255, 77, 79, 255)


def draw_icon(S, rounded=True):
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if rounded:
        d.rounded_rectangle([0, 0, S - 1, S - 1], radius=int(S * 0.24), fill=BG)
        d.rounded_rectangle([1, 1, S - 2, S - 2], radius=int(S * 0.24),
                            outline=LINE, width=max(1, S // 110))
    else:
        d.ellipse([0, 0, S - 1, S - 1], fill=BG)
        d.ellipse([1, 1, S - 2, S - 2], outline=LINE, width=max(1, S // 110))

    # 마이크 캡슐
    cw, ch = 0.24 * S, 0.36 * S
    cx, cy = 0.5 * S, 0.40 * S
    d.rounded_rectangle([cx - cw / 2, cy - ch / 2, cx + cw / 2, cy + ch / 2],
                        radius=cw / 2, fill=AMBER)
    # 캡슐 안쪽 음영선
    d.rounded_rectangle([cx - cw / 2 + 0.035 * S, cy - ch / 2 + 0.05 * S,
                         cx + cw / 2 - 0.035 * S, cy - ch / 2 + 0.13 * S],
                        radius=0.02 * S, fill=(12, 14, 19, 160))

    # 받침 아크
    ar = 0.21 * S
    acy = 0.545 * S
    d.arc([cx - ar, acy - ar, cx + ar, acy + ar], start=0, end=180,
          fill=AMBER, width=max(2, int(0.038 * S)))
    # 기둥과 바닥
    sw = max(2, int(0.038 * S))
    d.line([cx, acy + ar, cx, 0.83 * S], fill=AMBER, width=sw)
    d.line([cx - 0.10 * S, 0.83 * S, cx + 0.10 * S, 0.83 * S], fill=AMBER, width=sw)

    # ON AIR 점
    dr = 0.058 * S
    dcx, dcy = 0.755 * S, 0.255 * S
    d.ellipse([dcx - dr, dcy - dr, dcx + dr, dcy + dr], fill=RED)
    return img


for name, px in SIZES.items():
    folder = os.path.join(RES, "mipmap-" + name)
    os.makedirs(folder, exist_ok=True)
    big = px * 4
    draw_icon(big, rounded=True).resize((px, px), Image.LANCZOS).save(
        os.path.join(folder, "ic_launcher.png"))
    draw_icon(big, rounded=False).resize((px, px), Image.LANCZOS).save(
        os.path.join(folder, "ic_launcher_round.png"))
    print("wrote", folder, px)

# 미리보기용 큰 이미지
draw_icon(512, rounded=True).save("/workspace/projects/night-radio-android/tools/icon_preview.png")
print("done")
