#!/usr/bin/env python3
"""Verify every Compose/Skiko bytecode reference in the plugin ZIP exists in the target IDE runtime.

The Compose UI Builder plugin excludes Compose and Skiko from its distribution ZIP so it shares the
IDE's single Compose runtime and Skiko native loader. If the plugin or its included compose-ui-builder
modules compile against a newer Compose ABI than the target IDE bundles, `buildPlugin` and unit tests
still pass while the installed IDE crashes with `NoSuchMethodError` or `NoClassDefFoundError`.
"""
import io
import re
import shutil
import struct
import subprocess
import sys
import zipfile
from pathlib import Path

PLATFORM_PREFIXES = (
    "androidx/compose/runtime/",
    "androidx/compose/ui/",
    "androidx/compose/foundation/",
    "androidx/compose/animation/",
    "org/jetbrains/skiko/",
)

IDE_COMPOSE_JARS = (
    "intellij.libraries.compose.runtime.desktop.jar",
    "intellij.libraries.compose.foundation.desktop.jar",
    "intellij.libraries.skiko.jar",
)

# Inherited java.lang.Object methods (constructors are NOT inherited and must never be listed here).
OBJECT_METHODS = {
    ("toString", "()Ljava/lang/String;"),
    ("hashCode", "()I"),
    ("equals", "(Ljava/lang/Object;)Z"),
    ("getClass", "()Ljava/lang/Class;"),
    ("clone", "()Ljava/lang/Object;"),
    ("notify", "()V"),
    ("notifyAll", "()V"),
    ("wait", "()V"),
    ("wait", "(J)V"),
    ("wait", "(JI)V"),
}


def strip_generics(text: str) -> str:
    out = []
    depth = 0
    for ch in text:
        if ch == "<":
            depth += 1
        elif ch == ">":
            depth = max(0, depth - 1)
        elif depth == 0:
            out.append(ch)
    return "".join(out)


def parse_javap(internal_name: str, javap_bin: str):
    """Resolve a JDK/platform class via `javap -p -s` into (super, ifaces, fields, methods)."""
    dot_name = internal_name.replace("/", ".")
    proc = subprocess.run(
        [javap_bin, "-p", "-s", dot_name],
        capture_output=True,
        text=True,
        check=False,
    )
    if proc.returncode != 0:
        return None
    lines = proc.stdout.splitlines()
    sup = None
    ifaces = []
    fields = set()
    methods = set()
    header_done = False
    prev_decl = ""
    for line in lines:
        stripped = line.strip()
        if not stripped:
            continue
        if not header_done:
            if stripped.endswith("{"):
                header_done = True
                hdr = strip_generics(stripped[:-1]).strip()
                m_ext = re.search(r"\bextends\s+(.+?)(?:\s+implements\s+|$)", hdr)
                m_imp = re.search(r"\bimplements\s+(.+)$", hdr)
                if " interface " in f" {hdr} ":
                    if m_ext:
                        for item in m_ext.group(1).split(","):
                            t = item.strip().replace(".", "/")
                            if t:
                                ifaces.append(t)
                else:
                    if m_ext:
                        sup = m_ext.group(1).strip().replace(".", "/")
                    if m_imp:
                        for item in m_imp.group(1).split(","):
                            t = item.strip().replace(".", "/")
                            if t:
                                ifaces.append(t)
            continue
        if stripped == "}":
            break
        if stripped.startswith("descriptor:"):
            desc = stripped.split("descriptor:", 1)[1].strip()
            if desc.startswith("("):
                if prev_decl == "static {}":
                    methods.add(("<clinit>", desc))
                else:
                    before_paren = prev_decl.split("(", 1)[0].strip()
                    token = before_paren.split()[-1]
                    if token == dot_name or token == dot_name.split(".")[-1]:
                        methods.add(("<init>", desc))
                    else:
                        methods.add((token, desc))
            else:
                token = prev_decl.rstrip(";").split()[-1]
                fields.add((token, desc))
        else:
            prev_decl = stripped
    return (sup, ifaces, fields, methods)


def parse_class(data: bytes):
    pos = 0
    magic, _minor, _major, cp_count = struct.unpack_from(">IHHH", data, pos)
    assert magic == 0xCAFEBABE, f"Invalid class magic: {magic:#x}"
    pos += 10
    cp = [None] * cp_count
    i = 1
    while i < cp_count:
        tag = data[pos]
        pos += 1
        if tag == 1:  # Utf8
            (length,) = struct.unpack_from(">H", data, pos)
            pos += 2
            cp[i] = ("utf8", data[pos : pos + length].decode("utf-8", "replace"))
            pos += length
        elif tag in (3, 4):
            cp[i] = (tag,)
            pos += 4
        elif tag in (5, 6):
            cp[i] = (tag,)
            pos += 8
            i += 1
        elif tag in (7, 8, 16, 19, 20):
            (idx,) = struct.unpack_from(">H", data, pos)
            pos += 2
            cp[i] = (tag, idx)
        elif tag in (9, 10, 11, 12, 17, 18):
            a, b = struct.unpack_from(">HH", data, pos)
            pos += 4
            cp[i] = (tag, a, b)
        elif tag == 15:
            pos += 3
            cp[i] = (tag,)
        else:
            raise ValueError(f"Unknown constant-pool tag {tag}")
        i += 1

    def utf8(idx):
        return cp[idx][1]

    def cls_name(idx):
        return utf8(cp[idx][1]) if idx else None

    _access, this_cls, super_cls, iface_count = struct.unpack_from(">HHHH", data, pos)
    pos += 8
    name = cls_name(this_cls)
    super_name = cls_name(super_cls)
    ifaces = []
    for _ in range(iface_count):
        (ii,) = struct.unpack_from(">H", data, pos)
        pos += 2
        ifaces.append(cls_name(ii))

    def skip_attrs(p):
        (ac,) = struct.unpack_from(">H", data, p)
        p += 2
        for _ in range(ac):
            _, alen = struct.unpack_from(">HI", data, p)
            p += 6 + alen
        return p

    fields = set()
    (fc,) = struct.unpack_from(">H", data, pos)
    pos += 2
    for _ in range(fc):
        _, n_idx, d_idx = struct.unpack_from(">HHH", data, pos)
        pos += 6
        fields.add((utf8(n_idx), utf8(d_idx)))
        pos = skip_attrs(pos)

    methods = set()
    (mc,) = struct.unpack_from(">H", data, pos)
    pos += 2
    for _ in range(mc):
        _, n_idx, d_idx = struct.unpack_from(">HHH", data, pos)
        pos += 6
        methods.add((utf8(n_idx), utf8(d_idx)))
        pos = skip_attrs(pos)

    refs = []
    for entry in cp[1:]:
        if not entry:
            continue
        tag = entry[0]
        if tag in (9, 10, 11):
            c = cls_name(entry[1])
            _, n_idx, d_idx = cp[entry[2]]
            refs.append((tag, c, utf8(n_idx), utf8(d_idx)))
        elif tag == 7:
            c = utf8(entry[1])
            if not c.startswith("["):
                refs.append((7, c, None, None))

    return name, super_name, ifaces, fields, methods, refs


def main() -> int:
    if len(sys.argv) != 3:
        print(f"Usage: {sys.argv[0]} <plugin-zip> <ide-lib-dir>", file=sys.stderr)
        return 2

    plugin_zip = Path(sys.argv[1])
    ide_lib = Path(sys.argv[2])
    assert plugin_zip.is_file(), f"Missing plugin archive: {plugin_zip}"
    ide_jars = [ide_lib / name for name in IDE_COMPOSE_JARS]
    for jar_path in ide_jars:
        assert jar_path.is_file(), f"Missing IDE bundled Compose/Skiko jar: {jar_path}"

    classes = {}
    # Load IDE runtime jars first so parent-first platform classes always take precedence.
    for jar_path in ide_jars:
        with zipfile.ZipFile(jar_path) as jar:
            for cname in jar.namelist():
                if (
                    not cname.endswith(".class")
                    or cname == "module-info.class"
                    or "META-INF/versions/" in cname
                ):
                    continue
                name, sup, ifaces, fields, methods, _ = parse_class(jar.read(cname))
                classes[name] = (sup, ifaces, fields, methods)

    plugin_entries = []
    with zipfile.ZipFile(plugin_zip) as zf:
        for entry in zf.namelist():
            if not entry.endswith(".jar"):
                continue
            jname = Path(entry).name
            if "material-icons-" in jname:
                continue
            with zipfile.ZipFile(io.BytesIO(zf.read(entry))) as jar:
                for cname in jar.namelist():
                    if (
                        not cname.endswith(".class")
                        or cname == "module-info.class"
                        or "META-INF/versions/" in cname
                    ):
                        continue
                    name, sup, ifaces, fields, methods, refs = parse_class(jar.read(cname))
                    if name not in classes:
                        classes[name] = (sup, ifaces, fields, methods)
                    plugin_entries.append((jname, name, refs))

    ide_jar_index = None
    unresolved_external = set()
    jbr_javap = ide_lib.parent / "jbr" / "bin" / "javap"
    javap_bin = str(jbr_javap) if jbr_javap.is_file() else (shutil.which("javap") or "javap")

    def resolve_class(cls: str):
        nonlocal ide_jar_index
        info = classes.get(cls)
        if info is not None:
            return info
        if cls in unresolved_external:
            return None
        if ide_jar_index is None:
            ide_jar_index = {}
            for jar_path in sorted(ide_lib.glob("*.jar")):
                try:
                    with zipfile.ZipFile(jar_path) as jar:
                        for cname in jar.namelist():
                            if (
                                cname.endswith(".class")
                                and cname != "module-info.class"
                                and "META-INF/versions/" not in cname
                            ):
                                ide_jar_index.setdefault(cname[:-6], jar_path)
                except zipfile.BadZipFile:
                    continue
        jar_path = ide_jar_index.get(cls)
        if jar_path is not None:
            with zipfile.ZipFile(jar_path) as jar:
                _name, sup, ifaces, fields, methods, _ = parse_class(jar.read(f"{cls}.class"))
                info = (sup, ifaces, fields, methods)
                classes[cls] = info
                return info
        info = parse_javap(cls, javap_bin)
        if info is not None:
            classes[cls] = info
            return info
        unresolved_external.add(cls)
        return None

    def has_member(cls: str, kind: int, member: tuple[str, str]) -> bool:
        # Constructors are never inherited; validate strictly against the referenced class.
        if kind in (10, 11) and member[0] == "<init>":
            info = classes.get(cls)
            return info is not None and member in info[3]
        if kind in (10, 11) and member in OBJECT_METHODS:
            return True
        seen = set()
        stack = [cls]
        while stack:
            cur = stack.pop()
            if not cur or cur in seen or cur == "java/lang/Object":
                continue
            seen.add(cur)
            info = resolve_class(cur)
            if not info:
                continue
            sup, ifaces, fields, methods = info
            if kind == 9 and member in fields:
                return True
            if kind in (10, 11) and member in methods:
                return True
            if sup:
                stack.append(sup)
            stack.extend(ifaces)
        return False

    missing = {}
    for jname, src_cls, refs in plugin_entries:
        for tag, target, mname, mdesc in refs:
            if not target.startswith(PLATFORM_PREFIXES):
                continue
            # @Preview is a compile-time/preview-discovery annotation never loaded at IDE runtime.
            if target.startswith("androidx/compose/ui/tooling/preview/"):
                continue
            if tag == 7:
                if target not in classes:
                    missing.setdefault(("CLASS", target, "", ""), set()).add((jname, src_cls))
            else:
                if target not in classes:
                    missing.setdefault(("CLASS", target, "", ""), set()).add((jname, src_cls))
                elif not has_member(target, tag, (mname, mdesc)):
                    kind = "FIELD" if tag == 9 else "METHOD"
                    missing.setdefault((kind, target, mname, mdesc), set()).add((jname, src_cls))

    if missing:
        print(
            f"ERROR: {len(missing)} Compose/Skiko symbol(s) in {plugin_zip.name} are missing from "
            f"the target IDE runtime ({ide_lib}):",
            file=sys.stderr,
        )
        for (kind, target, mname, mdesc), callers in sorted(missing.items()):
            jars = sorted({j for j, _ in callers})
            sample = sorted(callers)[0]
            print(f"  [{kind}] {target}.{mname}{mdesc}", file=sys.stderr)
            print(f"         <- jars={jars} (e.g. {sample[1]})", file=sys.stderr)
        return 1

    print(
        f"Verified {plugin_zip.name}: 0 missing Compose/Skiko symbols against {ide_lib.parent.name}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
