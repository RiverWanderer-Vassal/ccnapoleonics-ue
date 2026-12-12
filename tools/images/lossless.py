# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
# Synced from cc-ue-core tools/images/lossless.py: change it there, not here.
"""Make a module's packaged images smaller WITHOUT any loss of quality, and prove it.

Mark's rule (4 Nov 2026): no loss of quality in images or sounds without his explicit review. This tool only repacks:
  - JPEG: mozjpeg's lossless optimisation (the jpegtran method: Huffman tables re-optimised, progressive). The DCT data
    is copied, never decoded and re-saved, so every pixel is unchanged. Colour profiles (ICC) are kept.
  - PNG: oxipng, lossless recompression of the same pixels. Colour profile and gamma chunks are kept.
Every image is decoded before and after; if a single pixel differs (or the size, mode or colour profile changes), the
original file is kept and the run fails. Files that would not get smaller are left as they are.

Run it on the PACKAGED copy only (e.g. build/vmod/images), never on the art sources.
Needs: pip install --break-system-packages mozjpeg-lossless-optimization pyoxipng pillow

usage: python3 lossless.py <images dir> [--check]     (--check: report what would be saved, change nothing)
"""
import io, os, sys
from PIL import Image
import mozjpeg_lossless_optimization as mozjpeg
import oxipng


def pixels(data):
    """What the image looks like: size, colour profile and the exact colour of every pixel. A lossless recompressor may
    store the same pixels differently (an opaque RGBA image as RGB, or as a palette); those compare equal here.
    16-bit and float images are compared in their own mode, never converted."""
    im = Image.open(io.BytesIO(data))
    im.load()
    if im.mode in ("I", "I;16", "I;16B", "F") or im.mode.endswith(";16"):
        return im.size, im.info.get("icc_profile"), im.mode, im.tobytes()
    return im.size, im.info.get("icc_profile"), "RGBA", im.convert("RGBA").tobytes()


def smaller(path, data):
    ext = os.path.splitext(path)[1].lower()
    if ext in (".jpg", ".jpeg"):
        return mozjpeg.optimize(data, copy=mozjpeg.COPY_MARKERS.ICC)
    if ext == ".png":
        return oxipng.optimize_from_memory(data, level=4, strip=oxipng.StripChunks.safe())
    return None


def main(argv):
    if not argv or argv[0].startswith("-"):
        print(__doc__); return 2
    root, check = argv[0], "--check" in argv
    before = after = changed = 0
    failed = []
    for dirpath, _, names in os.walk(root):
        for n in sorted(names):
            path = os.path.join(dirpath, n)
            data = open(path, "rb").read()
            try:
                new = smaller(path, data)
            except Exception as e:  # not a valid image of that type: leave it alone
                print("skipped %s: %s" % (path, e)); continue
            if new is None:
                continue
            before += len(data)
            if len(new) >= len(data):
                after += len(data); continue
            if pixels(new) != pixels(data):
                failed.append(path); after += len(data); continue
            after += len(new); changed += 1
            if not check:
                open(path, "wb").write(new)
    saved = before - after
    print("%s %d images: %.2f MB -> %.2f MB (%.1f%% smaller); every repacked image is pixel-identical"
          % ("would repack" if check else "repacked", changed, before / 1e6, after / 1e6, 100.0 * saved / before if before else 0))
    if failed:
        print("REFUSED (pixels would change, originals kept): " + ", ".join(failed))
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
