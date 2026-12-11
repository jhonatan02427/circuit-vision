"""Inserta el bloque de firma en el APK sin firmar."""
import struct, sys
a, b = (open(x, "rb").read() for x in sys.argv[1:3])
eo = a.rfind(b"PK\x05\x06")
cd = struct.unpack_from("<I", a, eo + 16)[0]
end = bytearray(a[eo:])
struct.pack_into("<I", end, 16, cd + len(b))
open(sys.argv[3], "wb").write(a[:cd] + b + a[cd:eo] + end)
