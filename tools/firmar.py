"""Firma un APK (esquema v2) con la clave privada local. Uso: firmar.py sin_firmar.apk salida.apk firma/"""
import datetime, hashlib, pathlib, struct, sys
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding, rsa
from cryptography.x509.oid import NameOID
src, dst, d = map(pathlib.Path, sys.argv[1:4])
kf, cf = d / "clave.pem", d / "cert.der"
E, SPKI = serialization.Encoding, serialization.PublicFormat.SubjectPublicKeyInfo
if not kf.exists():
    k = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    nm = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "Circuit Vision ELT-247")])
    now = datetime.datetime(2026, 1, 1)
    c = (x509.CertificateBuilder().subject_name(nm).issuer_name(nm).public_key(k.public_key()).serial_number(x509.random_serial_number())
         .not_valid_before(now).not_valid_after(now + datetime.timedelta(days=365 * 30)).sign(k, hashes.SHA256()))
    kf.write_bytes(k.private_bytes(E.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption()))
    cf.write_bytes(c.public_bytes(E.DER))
key = serialization.load_pem_private_key(kf.read_bytes(), None)
lp = lambda b: struct.pack("<I", len(b)) + b
a = src.read_bytes()
eo = a.rfind(b"PK\x05\x06")
assert eo > 0 and eo + 22 + struct.unpack_from("<H", a, eo + 20)[0] == len(a)
size, cd = struct.unpack_from("<II", a, eo + 12)
assert cd + size == eo and a[cd - 16:cd] != b"APK Sig Block 42"
M, ds = 1 << 20, []
for s in (a[:cd], a[cd:eo], a[eo:]):
    for i in range(0, len(s), M):
        x = s[i:i + M]
        ds.append(hashlib.sha256(b"\xa5" + struct.pack("<I", len(x)) + x).digest())
top = hashlib.sha256(b"\x5a" + struct.pack("<I", len(ds)) + b"".join(ds)).digest()
A = struct.pack("<I", 0x0103)                                       # RSA PKCS#1 v1.5 con SHA-256
signed = lp(lp(A + lp(top))) + lp(lp(cf.read_bytes())) + lp(b"")
sig = key.sign(signed, padding.PKCS1v15(), hashes.SHA256())
signer = lp(signed) + lp(lp(A + lp(sig))) + lp(key.public_key().public_bytes(E.DER, SPKI))
v = lp(lp(signer))
pair = struct.pack("<QI", len(v) + 4, 0x7109871A) + v
n = len(pair) + 24
block = struct.pack("<Q", n) + pair + struct.pack("<Q", n) + b"APK Sig Block 42"
end = bytearray(a[eo:])
struct.pack_into("<I", end, 16, cd + len(block))
dst.write_bytes(a[:cd] + block + a[cd:eo] + end)
dst.with_suffix(".firma").write_bytes(block)
print("firmado:", dst, len(a) // 1048576, "MB", "sha256", hashlib.sha256(dst.read_bytes()).hexdigest())
