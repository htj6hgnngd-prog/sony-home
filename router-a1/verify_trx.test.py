"""Verify the image checker against synthetic corruption and boundary changes."""
import struct
import zlib

from verify_trx import padavan_rootfs, verify


def fixture(offset=4096, fs_offset=4096):
    image = bytearray(fs_offset + 100)
    header = (0x27051956, 0, 0, len(image) - 64, 0x80000000, 0x80000000, 0, 5, 5, 2, 3)
    struct.pack_into(">7I4B", image, 0, *header)
    image[36:43] = b"RT-N11P"
    struct.pack_into(">I", image, 60, offset)
    image[fs_offset:fs_offset + 4] = b"hsqs"
    struct.pack_into("<HH", image, fs_offset + 28, 4, 0)
    struct.pack_into("<Q", image, fs_offset + 40, 100)
    struct.pack_into(">I", image, 24, zlib.crc32(image[64:]))
    struct.pack_into(">I", image, 4, zlib.crc32(image[:64]))
    return image


def rejects(fn, image):
    try:
        fn(image)
    except ValueError:
        return
    raise AssertionError("corruption accepted")


image = fixture()
assert len(padavan_rootfs(image)) == 100
rejects(padavan_rootfs, fixture(offset=8192, fs_offset=8192 + 4096))
assert len(padavan_rootfs(fixture(offset=4112, fs_offset=4112))) == 100
rejects(padavan_rootfs, fixture(offset=100, fs_offset=100))
image[-1] ^= 1
rejects(verify, image)
print("TRX declared boundary and integrity checks passed")
