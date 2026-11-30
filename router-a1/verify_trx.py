import hashlib
import struct
import sys
import zlib
from pathlib import Path

MAX_SIZE = 0x770000

def verify(data):
    if not 64 < len(data) <= MAX_SIZE:
        raise ValueError('image length outside RT-N11P Padavan firmware partition')
    h = bytearray(data[:64])
    magic, hcrc, stamp, size, load, entry, dcrc, osid, arch, kind, comp = struct.unpack('>7I4B', h[:32])
    if (magic, osid, arch, kind, comp) != (0x27051956, 5, 5, 2, 3):
        raise ValueError('unexpected Linux/MIPS/LZMA kernel image type')
    if h[36:48].split(b'\0', 1)[0] != b'RT-N11P':
        raise ValueError('wrong ASUS product ID')
    h[4:8] = bytes(4)
    if zlib.crc32(h) != hcrc:
        raise ValueError('header CRC mismatch')
    if size != len(data)-64 or zlib.crc32(data[64:]) != dcrc:
        raise ValueError('data size or CRC mismatch')
    return hashlib.sha256(data).hexdigest()

if __name__ == '__main__':
    for arg in sys.argv[1:]:
        p = Path(arg)
        print(verify(p.read_bytes()), p)
