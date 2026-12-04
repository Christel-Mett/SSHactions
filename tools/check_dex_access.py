#!/usr/bin/env python3
"""
Prüft eine APK auf Klassen, deren Oberklasse oder Interface package-privat ist und in einem
anderen Paket liegt (führt zur Laufzeit zu IllegalAccessError, z. B. nach R8-Repackaging).
Nur Python-Standardbibliothek, kein Android SDK nötig.
Aufruf (im Projektordner): python3 tools/check_dex_access.py <apk>  – Rückgabe 0 = OK, 1 = Fehler gefunden.
Gedacht für die unsignierte Release-APK vor jedem signierten Release-Build (siehe AGENTS.md, Release).
"""
import struct
import sys
import zipfile

ACC_PUBLIC = 0x1


def uleb128(data, off):
    result, shift = 0, 0
    while True:
        b = data[off]
        off += 1
        result |= (b & 0x7F) << shift
        if b < 0x80:
            return result, off
        shift += 7


def read_dex(data):
    u4 = lambda off: struct.unpack_from("<I", data, off)[0]
    string_ids_off = u4(0x3C)
    type_ids_size, type_ids_off = u4(0x40), u4(0x44)
    class_defs_size, class_defs_off = u4(0x60), u4(0x64)

    def string(idx):
        data_off = u4(string_ids_off + 4 * idx)
        _, off = uleb128(data, data_off)
        end = data.index(b"\x00", off)
        return data[off:end].decode("utf-8", "replace")

    types = [string(u4(type_ids_off + 4 * i)) for i in range(type_ids_size)]
    classes = {}
    for i in range(class_defs_size):
        base = class_defs_off + 32 * i
        class_idx, flags, super_idx, interfaces_off = struct.unpack_from("<IIII", data, base)
        interfaces = []
        if interfaces_off:
            count = u4(interfaces_off)
            interfaces = [types[struct.unpack_from("<H", data, interfaces_off + 4 + 2 * j)[0]]
                          for j in range(count)]
        superclass = types[super_idx] if super_idx != 0xFFFFFFFF else None
        classes[types[class_idx]] = (flags, superclass, interfaces)
    return classes


def package(descriptor):
    name = descriptor[1:-1]
    return name.rsplit("/", 1)[0] if "/" in name else ""


def main(apk):
    classes = {}
    with zipfile.ZipFile(apk) as z:
        for name in z.namelist():
            if name.startswith("classes") and name.endswith(".dex"):
                classes.update(read_dex(z.read(name)))
    problems = []
    for cls, (_, superclass, interfaces) in classes.items():
        for parent, kind in [(superclass, "extends")] + [(i, "implements") for i in interfaces]:
            if parent is None or parent not in classes:
                continue
            parent_flags = classes[parent][0]
            if not parent_flags & ACC_PUBLIC and package(parent) != package(cls):
                problems.append(f"{cls[1:-1]} {kind} {parent[1:-1]} (package-privat, anderes Paket)")
    print(f"{len(classes)} Klassen geprüft.")
    for p in sorted(problems):
        print("FEHLER:", p)
    if not problems:
        print("OK: keine unerlaubten Zugriffe auf package-private Oberklassen/Interfaces.")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
