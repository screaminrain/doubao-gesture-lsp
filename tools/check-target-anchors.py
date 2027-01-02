#!/usr/bin/env python3
"""Static compatibility check for a newly decoded official Doubao IME APK.

Usage (from project root):
  set PYTHONPATH=D:\\path\\to\\tools\\python   # only needed for native checks
  python tools\\check-target-anchors.py --apktool-dir D:\\work\\new-apktool ^
      --libkeyboard D:\\work\\new-apktool\\lib\\arm64-v8a\\libkeyboard.so

The script never modifies the decoded APK. Exit code 1 means at least one
known Java/resource/native anchor no longer matches and must be re-located
before rebuilding the module.
"""
from __future__ import annotations

import argparse
from pathlib import Path
import re
import struct
import sys
import xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"

RESULTS: list[tuple[str, str, str]] = []


def ok(name: str, detail: str = "") -> None:
    RESULTS.append(("OK", name, detail))


def fail(kind: str, name: str, detail: str = "") -> None:
    RESULTS.append((kind, name, detail))


def find_smali(root: Path, suffix: str) -> Path | None:
    suffix_norm = suffix.replace("/", "\\").lower()
    for p in root.rglob("*.smali"):
        if str(p).lower().endswith(suffix_norm):
            return p
    return None


def check_member(root: Path, cls_suffix: str, label: str, pattern: str,
                 flags: int = re.M) -> str | None:
    path = find_smali(root, cls_suffix)
    if path is None:
        fail("MISSING", label, f"class smali not found: {cls_suffix}")
        return None
    text = path.read_text(encoding="utf-8", errors="ignore")
    if re.search(pattern, text, flags):
        ok(label, path.relative_to(root).as_posix())
    else:
        fail("MISSING", label, f"pattern not found in {path.relative_to(root).as_posix()}")
    return text


def check_java(root: Path) -> None:
    check_member(root, "doubaoime/ImeApplication.smali", "ImeApplication.onCreate",
                 r"^\.method public final onCreate\(\)V\s*$")
    check_member(root, "doubaoime/KeyboardJni.smali", "KeyboardJni.commitSymbol",
                 r"^\.method public native commitSymbol\(Ljava/lang/String;Z\)V\s*$")
    check_member(root, "settings/AboutFragment.smali", "AboutFragment.onCreateView",
                 r"^\.method public final onCreateView\(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;\)Landroid/view/View;")

    kv = find_smali(root, "input/keyboard/KeyboardView.smali")
    if kv is None:
        fail("MISSING", "KeyboardView", "class smali not found")
    else:
        text = kv.read_text(encoding="utf-8", errors="ignore")
        checks = [
            ("KeyboardView.drawText(public)",
             r"^\.method public drawText\(Ljava/lang/String;Landroid/graphics/Typeface;IIIZFFLandroid/graphics/Rect;Z\)V"),
            ("KeyboardView.drawText(private)",
             r"^\.method private drawText\(Ljava/lang/String;Landroid/graphics/Typeface;IIZFFLandroid/graphics/Rect;Z\)V"),
            ("KeyboardView.onTouchEvent",
             r"^\.method public (?:final )?onTouchEvent\(Landroid/view/MotionEvent;\)Z"),
            ("KeyboardView.mPaint",
             r"^\.field public mPaint:Landroid/graphics/Paint;"),
        ]
        for label, pat in checks:
            if re.search(pat, text, re.M):
                ok(label)
            else:
                fail("MISSING", label, "signature changed")

    root_smali = find_smali(root, "input/keyboard/areacontrol/InputViewRoot.smali")
    if root_smali is None:
        fail("MISSING", "InputViewRoot", "class smali not found")
    else:
        text = root_smali.read_text(encoding="utf-8", errors="ignore")
        checks = [
            ("InputViewRoot landscape predicate",
             r"^\.method public final (?:i0|e0)\(\)Z\s*$"),
            ("InputViewRoot board name",
             r"^\.method public static (?:J|G)\(\)Ljava/lang/String;\s*$"),
            ("InputViewRoot show sub view (ViewGroup,Z)",
             r"^\.method public final (?:Q0|L0)\(Landroid/view/ViewGroup;Z\)V\s*$"),
        ]
        for label, pat in checks:
            if re.search(pat, text, re.M):
                ok(label)
            else:
                fail("MISSING", label, "signature changed")

    clip_candidates = []
    for name in ("i0", "e0"):
        p = find_smali(root, f"input/keyboard/ClipboardHistory/{name}.smali")
        if p is not None:
            t = p.read_text(encoding="utf-8", errors="ignore")
            if re.search(r"^\.field public final synthetic a:Lcom/bytedance/android/input/keyboard/ClipboardHistory/ClipboardHistoryItemAdapter;", t, re.M):
                clip_candidates.append((p, t))
    if not clip_candidates:
        fail("MISSING", "ClipboardHistory item click listener", "class smali not found")
    else:
        clip, text = clip_candidates[0]
        checks = [
            ("Clipboard item click onClick", r"^\.method public final onClick\(Landroid/view/View;\)V\s*$"),
            ("Clipboard item click field a adapter", r"^\.field public final synthetic a:Lcom/bytedance/android/input/keyboard/ClipboardHistory/ClipboardHistoryItemAdapter;\s*$"),
            ("Clipboard item click field b holder", r"^\.field public final synthetic b:Lcom/bytedance/android/input/keyboard/ClipboardHistory/ClipboardHistoryItemAdapter\$ItemHolder;\s*$"),
        ]
        for label, pat in checks:
            if re.search(pat, text, re.M):
                ok(label, clip.relative_to(root).as_posix())
            else:
                fail("MISSING", label, "field/method changed")

    # Common-phrase row click listener: 1.5.13 commonphrase/k0 vs 1.5.11 settings/m0
    cp_candidates = []
    for cls_suffix in ("keyboard/commonphrase/k0.smali", "fragment/settings/m0.smali"):
        p = find_smali(root, cls_suffix)
        if p is None:
            continue
        t = p.read_text(encoding="utf-8", errors="ignore")
        if re.search(r"^\.field public final synthetic a:I\s*$", t, re.M) and \
                "CommonPhraseItemAdapter;" in t:
            cp_candidates.append((p, t))
    if cp_candidates:
        p, t = cp_candidates[0]
        if re.search(r"^\.field public final synthetic b:Ljava/lang/Object;\s*$", t, re.M) and \
                re.search(r"^\.field public final synthetic c:Ljava/lang/Object;\s*$", t, re.M) and \
                re.search(r"^\.method public final onClick\(Landroid/view/View;\)V\s*$", t, re.M):
            ok("Common phrase row click listener", p.relative_to(root).as_posix())
        else:
            fail("MISSING", "Common phrase row click listener", "fields/signature changed")
    else:
        fail("MISSING", "Common phrase row click listener", "neither k0 (1.5.13) nor settings/m0 (1.5.11) matched")

    check_member(root, "doubaoime/ImeService.smali", "ImeService.P InputView field",
                 r"^\.field public static P:Lcom/bytedance/android/input/keyboard/InputView;\s*=\s*null")
    check_member(root, "basic/IAppGlobals$a.smali", "IAppGlobals$a.y()Z",
                 r"^\.method public final y\(\)Z\s*$")
    # Toolbar hooks: 1.5.13 (jm/z7/CandidateIdleView.Z,v,q0,u0) vs 1.5.11 (fm/y7/W,t,l0,p0)
    check_member(root, "common_biz/tool_bar/view/views/CandidateIdleView.smali", "CandidateIdleView click entry",
                 r"^\.method public final (?:Z|W)\(Ljava/lang/String;Z\)V\s*$")
    check_member(root, "common_biz/tool_bar/view/views/CandidateIdleView.smali", "CandidateIdleView refresh entry",
                 r"^\.method public final (?:q0|l0)\(Ljava/lang/String;\)V\s*$")
    toolbar_13 = [find_smali(root, suffix) for suffix in ("jm/c.smali", "jm/e$a.smali", "z7/n.smali", "z7/s.smali")]
    if all(p is not None for p in toolbar_13):
        ok("toolbar hook classes (1.5.13 obfuscation)", "jm.c / jm.e$a / z7.n / z7.s")
    else:
        toolbar_11 = [find_smali(root, suffix) for suffix in ("fm/b.smali", "fm/d$a.smali", "y7/q.smali", "y7/u.smali")]
        if all(p is not None for p in toolbar_11):
            ok("toolbar hook classes (1.5.11 obfuscation)", "fm.b / fm.d$a / y7.q / y7.u")
        else:
            fail("MISSING", "toolbar hook classes", "neither 1.5.13 nor 1.5.11 toolbar classes found")


def check_manifest(root: Path) -> None:
    manifest = root / "AndroidManifest.xml"
    if not manifest.exists():
        fail("MISSING", "AndroidManifest.xml", "not found")
        return
    try:
        tree = ET.parse(manifest)
        app = tree.getroot().find("application")
        package = tree.getroot().attrib.get("package", "")
        ok("AndroidManifest package", package)
        if package != "com.bytedance.android.doubaoime":
            fail("MISMATCH", "target package", package)
        activity = None
        if app is not None:
            for item in app.findall("activity"):
                if item.attrib.get(ANDROID + "name") == "com.bytedance.android.input.z_link.impl.ImeZLinkDeepLinkActivity":
                    activity = item
                    break
        if activity is None:
            fail("MISSING", "ImeZLinkDeepLinkActivity declaration")
        else:
            exported = activity.attrib.get(ANDROID + "exported")
            process = activity.attrib.get(ANDROID + "process", "")
            if exported == "true" and process in ("", package):
                ok("ImeZLinkDeepLinkActivity exported/main process", f"process={process or 'main'}")
            else:
                fail("MISMATCH", "ImeZLinkDeepLinkActivity exported/process",
                     f"exported={exported}, process={process}")
    except Exception as exc:
        fail("ERROR", "parse AndroidManifest.xml", str(exc))


def check_resources(root: Path) -> None:
    public = root / "res" / "values" / "public.xml"
    if not public.exists():
        fail("MISSING", "res/values/public.xml", "needed by build-swipe-dex.py")
        return
    text = public.read_text(encoding="utf-8", errors="ignore")
    if re.search(r'<public type="id" name="dev_options_info" id="0x[0-9a-f]+"', text):
        ok("resource id/dev_options_info")
    else:
        fail("MISSING", "resource id/dev_options_info")
    # These names are the high-value donor remaps. If renamed upstream, the
    # script simply won't remap that literal; this is a warning to inspect.
    for res_name in ("keyboard_whole", "keyboard_whole_llm", "native_candidate_bar"):
        if not re.search(rf'name="{re.escape(res_name)}"', text):
            fail("WARN", f"donor remap resource id/{res_name}", "missing in target public.xml")
        else:
            ok(f"donor remap resource id/{res_name}")


def check_native(lib_path: Path | None) -> None:
    if lib_path is None:
        fail("WARN", "native checks", "no --libkeyboard supplied")
        return
    if not lib_path.is_file():
        fail("MISSING", "libkeyboard.so", str(lib_path))
        return
    try:
        import lief
    except ImportError:
        lief = None
    if lief is None:
        check_native_pure_python(lib_path)
        return
    try:
        binary = lief.parse(str(lib_path))
        text_sec = binary.get_section(".text")
        data = bytes(text_sec.content)
        base = text_sec.virtual_address
        symbols = {}
        for f in binary.exported_functions:
            if f.name in ("_ZN2ui12NumberLayout6SetPosERKNS_7CUIRectEb",
                          "_ZN2ui25IsLandscape26SplitEnabledEv"):
                symbols[f.name] = f.address
        for name, addr in symbols.items():
            ok("native export " + name, hex(addr))
        for name in ("_ZN2ui12NumberLayout6SetPosERKNS_7CUIRectEb",
                     "_ZN2ui25IsLandscape26SplitEnabledEv"):
            if name not in symbols:
                fail("MISSING", "native export " + name)
        setpos = symbols.get("_ZN2ui12NumberLayout6SetPosERKNS_7CUIRectEb")
        if setpos is not None:
            chunk = data[setpos - base:setpos - base + 0x1000]
            words = [struct.unpack_from("<I", chunk, i)[0] for i in range(0, len(chunk) - 3, 4)]
            for desc, word in (("asr w24,w8,#1", 0x13017D18), ("csel w21,w8,w23,ne", 0x1A971115)):
                count = words.count(word)
                if count == 1:
                    ok("native SetPos pattern " + desc, f"offset +{hex(words.index(word) * 4)}")
                else:
                    fail("MISMATCH", "native SetPos pattern " + desc, f"count={count}, expected 1")
        split = symbols.get("_ZN2ui25IsLandscape26SplitEnabledEv")
        if split is not None:
            chunk = data[split - base:split - base + 0x20]
            words = [struct.unpack_from("<I", chunk, i)[0] for i in range(0, len(chunk) - 3, 4)]
            # Match ldrb w0, [x8, #imm12]: mask imm12 and offset bits, keep opcode/Rn/Rt
            ldrb_words = [w for w in words[:8] if (w & 0xFFC003E0) == 0x39400100]
            if len(ldrb_words) == 1:
                ok("native Split ldrb w0,[x8,#imm] pattern",
                   f"word={hex(ldrb_words[0])}")
            else:
                fail("MISMATCH", "native Split ldrb pattern",
                     "first words=" + " ".join(hex(w) for w in words[:8]))
    except Exception as exc:
        fail("ERROR", "native parse", str(exc))


def _elf_sections_and_symbols(raw: bytes):
    """Minimal ELF64 little-endian parser (no external deps)."""
    if raw[:4] != b"\x7fELF" or raw[4] != 2 or raw[5] != 1:
        raise ValueError("expected ELF64 little-endian shared library")
    e_shoff = struct.unpack_from("<Q", raw, 40)[0]
    e_shentsize, e_shnum = struct.unpack_from("<HH", raw, 58)
    secs = [struct.unpack_from("<IIQQQQIIQQ", raw, e_shoff + i * e_shentsize)
            for i in range(e_shnum)]
    shstr = secs[struct.unpack_from("<H", raw, 62)[0]]

    def sec_name(sh):
        off = shstr[4] + sh[0]
        return raw[off:raw.find(b"\0", off)].decode("utf-8", "ignore")

    symbols = {}
    for sec in secs:
        if sec[1] != 11:  # SHT_DYNSYM
            continue
        strsec = secs[sec[6]]
        for off in range(sec[4], sec[4] + sec[5], sec[9]):
            st_name, _, _, _, st_value, _ = struct.unpack_from("<IBBHQQ", raw, off)
            if not st_name:
                continue
            name_off = strsec[4] + st_name
            name = raw[name_off:raw.find(b"\0", name_off)].decode("utf-8", "ignore")
            if st_value:
                symbols[name] = st_value
    return secs, sec_name, symbols


def _va_to_offset(secs, va: int) -> int:
    for s in secs:
        if s[1] == 1 and s[3] <= va < s[3] + s[5]:  # SHT_PROGBITS
            return s[4] + (va - s[3])
    raise ValueError(f"no PROGBITS section covers vaddr {hex(va)}")


def _verify_patch_library():
    """Verify our bundled libdoubao_ime_patch.so has the masked ldrb loop."""
    patch_so = Path(__file__).resolve().parent.parent / \
        "app/src/main/jniLibs/arm64-v8a/libdoubao_ime_patch.so"
    if not patch_so.is_file():
        fail("MISSING", "bundled libdoubao_ime_patch.so", str(patch_so))
        return
    raw = patch_so.read_bytes()
    # At vaddr 0x4ec0 (file offset 0xec0): ldr w4,[x20,x9,lsl#2], and, cmp, b.eq
    # Read the 15-word loop block and verify its key instructions and immediates.
    block = struct.unpack_from("<15I", raw, 0xEC0)
    has_mask = block[1] == (0x52800000 | (0x3E0 << 5) | 10) and \
        block[2] == (0x72800000 | (1 << 21) | (0xFFC0 << 5) | 10) and \
        block[3] == (0x52800000 | (0x100 << 5) | 11) and \
        block[4] == (0x72800000 | (1 << 21) | (0x3940 << 5) | 11)
    has_ldr_scaled = (block[5] & 0xFFE0FC00) == (0xB8607800 & 0xFFE0FC00)
    has_step4 = block[9] == (0x91000000 | (1 << 10) | (9 << 5) | 9)  # add x9, x9, #1
    has_cmp8 = block[10] == (0xF100001F | (8 << 10) | (9 << 5))  # cmp x9, #8
    if has_mask and has_ldr_scaled and has_step4 and has_cmp8:
        ok("bundled patch .so masked ldrb loop (0x4ec0)")
    else:
        fail("MISMATCH", "bundled patch .so masked ldrb loop",
             " ".join(hex(w) for w in block))


def check_native_pure_python(lib_path: Path) -> None:
    try:
        raw = lib_path.read_bytes()
        secs, _, symbols = _elf_sections_and_symbols(raw)
        for name in ("_ZN2ui12NumberLayout6SetPosERKNS_7CUIRectEb",
                     "_ZN2ui25IsLandscape26SplitEnabledEv"):
            addr = symbols.get(name)
            if addr is None:
                fail("MISSING", "native export " + name)
                continue
            ok("native export " + name, hex(addr))
            if name.endswith("SetPosERKNS_7CUIRectEb"):
                off = _va_to_offset(secs, addr)
                words = [struct.unpack_from("<I", raw, off + i)[0] for i in range(0, 0x1000, 4)]
                for desc, word in (("asr w24,w8,#1", 0x13017D18), ("csel w21,w8,w23,ne", 0x1A971115)):
                    count = words.count(word)
                    if count == 1:
                        ok("native SetPos pattern " + desc, f"offset +{hex(words.index(word) * 4)}")
                    else:
                        fail("MISMATCH", "native SetPos pattern " + desc, f"count={count}, expected 1")
            else:
                off = _va_to_offset(secs, addr)
                words = [struct.unpack_from("<I", raw, off + i * 4)[0] for i in range(8)]
                ldrb_words = [w for w in words if (w & 0xFFC003E0) == 0x39400100]
                if len(ldrb_words) == 1:
                    ok("native Split ldrb w0,[x8,#imm] pattern", f"word={hex(ldrb_words[0])}")
                else:
                    fail("MISMATCH", "native Split ldrb pattern",
                         "first words=" + " ".join(hex(w) for w in words))
        _verify_patch_library()
    except Exception as exc:
        fail("ERROR", "native parse (pure python)", str(exc))


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--apktool-dir", required=True)
    ap.add_argument("--libkeyboard", default="")
    args = ap.parse_args()
    root = Path(args.apktool_dir).resolve()
    if not root.is_dir():
        print("apktool dir not found:", root)
        return 2
    check_manifest(root)
    check_java(root)
    check_resources(root)
    check_native(Path(args.libkeyboard).resolve() if args.libkeyboard else None)

    counts = {"OK": 0, "MISSING": 0, "MISMATCH": 0, "WARN": 0, "ERROR": 0}
    for status, name, detail in RESULTS:
        counts[status] = counts.get(status, 0) + 1
        print(f"[{status:8}] {name}" + (f"  -- {detail}" if detail else ""))
    print("\nSUMMARY:", " ".join(f"{k}={v}" for k, v in counts.items()))
    hard_fail = counts["MISSING"] + counts["MISMATCH"] + counts["ERROR"]
    if hard_fail:
        print("RESULT: FAIL — re-locate the missing/mismatched anchors before rebuilding.")
        return 1
    print("RESULT: PASS — all known anchors match this decoded target.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
