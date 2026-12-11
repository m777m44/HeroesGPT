"""Finds tap targets in a screenshot of the notification shade.

`uiautomator dump` cannot be used there while a notification updates every second (the UI never
becomes idle), so the smoke test reads the pixels instead. Pure Python, no imaging library.

  shade_action.py shot.png chevron        -> "x y" of the first expand arrow below the quick settings
  shade_action.py shot.png action <y>     -> "x y" of the first action label of the notification
                                             card that contains row <y>
Prints nothing when the target is not found.
"""
import struct
import sys
import zlib


def load(path):
    data = open(path, "rb").read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG")
    pos, width, height, depth, kind, idat = 8, 0, 0, 0, 0, []
    while pos < len(data):
        size, tag = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + size]
        pos += 12 + size
        if tag == b"IHDR":
            width, height, depth, kind, _, _, interlace = struct.unpack(">IIBBBBB", body)
            if depth != 8 or kind not in (2, 6) or interlace:
                raise ValueError("unsupported PNG layout")
        elif tag == b"IDAT":
            idat.append(body)
        elif tag == b"IEND":
            break
    bpp = 3 if kind == 2 else 4
    raw = zlib.decompress(b"".join(idat))
    stride = width * bpp
    rows, prev, p = [], bytearray(stride), 0
    for _ in range(height):
        f = raw[p]
        line = bytearray(raw[p + 1:p + 1 + stride])
        p += 1 + stride
        if f == 1:
            for i in range(bpp, stride):
                line[i] = (line[i] + line[i - bpp]) & 255
        elif f == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 255
        elif f == 3:
            for i in range(stride):
                left = line[i - bpp] if i >= bpp else 0
                line[i] = (line[i] + ((left + prev[i]) >> 1)) & 255
        elif f == 4:
            for i in range(stride):
                a = line[i - bpp] if i >= bpp else 0
                b = prev[i]
                c = prev[i - bpp] if i >= bpp else 0
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                line[i] = (line[i] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        rows.append(line)
        prev = line
    return width, height, bpp, rows


def main():
    width, height, bpp, rows = load(sys.argv[1])
    mode = sys.argv[2]

    def px(x, y):
        i = x * bpp
        return rows[y][i], rows[y][i + 1], rows[y][i + 2]

    def white(x, y):
        return min(px(x, y)) >= 235

    def ink(x, y):
        return min(px(x, y)) < 190

    if mode == "chevron":
        # The expand arrow sits in the header row, near the right edge of a white card.
        x0, x1 = int(width * 0.86), int(width * 0.95)
        top = int(height * 0.30)
        ys = [y for y in range(top, height - 4)
              if white(x0 - 6, y) and any(ink(x, y) for x in range(x0, x1))]
        if not ys:
            return
        end = ys[0]
        for y in ys[1:]:
            if y - end > 3:
                break
            end = y
        xs = [x for y in range(ys[0], end + 1) for x in range(x0, x1) if ink(x, y)]
        print((min(xs) + max(xs)) // 2, (ys[0] + end) // 2)
        return

    if mode == "action":
        seed = int(sys.argv[3])
        col = max(6, int(width * 0.04))
        if not white(col, seed):
            return
        bottom = seed
        while bottom + 1 < height and white(col, bottom + 1):
            bottom += 1
        band = range(max(seed, bottom - int(height * 0.07)), bottom - 5)
        left, right = int(width * 0.05), int(width * 0.65)
        cols = [x for x in range(left, right) if any(ink(x, y) for y in band)]
        if not cols:
            return
        end = cols[0]
        for x in cols[1:]:
            if x - end > max(8, width // 40):
                break
            end = x
        ys = [y for y in band for x in range(cols[0], end + 1) if ink(x, y)]
        print((cols[0] + end) // 2, (min(ys) + max(ys)) // 2)


if __name__ == "__main__":
    try:
        main()
    except Exception as e:  # the caller treats empty output as "not found"
        sys.stderr.write("shade_action: %s\n" % e)
