import argparse
import hashlib
import struct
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


def padavan_rootfs(data):
    """Validate the Padavan kernel boundary and return the packed SquashFS."""
    verify(data)
    offset = struct.unpack_from(">I", data, 60)[0]
    if not 77 < offset <= len(data) - 96 or offset % 16:
        raise ValueError("invalid Padavan kernel boundary")
    load, entry = struct.unpack_from(">II", data, 16)
    if load != 0x80000000 or not load <= entry < load + 32 * 1024 * 1024:
        raise ValueError("load or entry address outside the A1 RAM window")
    if data[offset:offset + 4] != b"hsqs":
        raise ValueError("SquashFS missing at the Padavan kernel boundary")
    major, minor = struct.unpack_from("<HH", data, offset + 28)
    used = struct.unpack_from("<Q", data, offset + 40)[0]
    if (major, minor) != (4, 0) or not 96 <= used <= len(data) - offset:
        raise ValueError("invalid SquashFS version or length")
    return data[offset:offset + used]


def main():
    parser = argparse.ArgumentParser(description="Check an ASUS RT-N11P uImage/TRX")
    parser.add_argument("image", nargs="+", type=Path)
    parser.add_argument("--padavan-rootfs", type=Path)
    args = parser.parse_args()
    if args.padavan_rootfs and len(args.image) != 1:
        parser.error("--padavan-rootfs requires a single image")
    for path in args.image:
        data = path.read_bytes()
        digest = verify(data)
        if args.padavan_rootfs:
            args.padavan_rootfs.write_bytes(padavan_rootfs(data))
        print(f"{digest}  {path}  {len(data)} bytes, {MAX_SIZE - len(data)} bytes available")


if __name__ == "__main__":
    main()
