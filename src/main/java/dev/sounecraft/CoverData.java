package dev.sounecraft;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;

/** Finds the picture embedded in an MP3 (ID3v2), M4A/MP4 (covr) or Ogg file. */
final class CoverData {
	private CoverData() {
	}

	/** The encoded JPEG or PNG, or null when there is none. Broken tags count as none. */
	static byte[] find(byte[] file) {
		try {
			if (starts(file, 0, "ID3")) {
				return id3(file);
			}
			if (starts(file, 0, "OggS")) {
				return ogg(file);
			}
			if (starts(file, 4, "ftyp")) {
				return mp4(file, 0, file.length, 0);
			}
		} catch (RuntimeException e) {
			return null;
		}
		return null;
	}

	private static boolean starts(byte[] data, int at, String text) {
		if (at + text.length() > data.length) {
			return false;
		}
		for (int i = 0; i < text.length(); i++) {
			if (data[at + i] != (byte) text.charAt(i)) {
				return false;
			}
		}
		return true;
	}

	private static int number(byte[] data, int at, int count, int bits) {
		int value = 0;
		for (int i = 0; i < count; i++) {
			value = value << bits | data[at + i] & (1 << bits) - 1;
		}
		return value;
	}

	private static byte[] id3(byte[] data) {
		int version = data[3];
		int end = Math.min(data.length, 10 + number(data, 6, 4, 7));
		int at = 10;
		if (version >= 3 && (data[5] & 0x40) != 0) {
			at += version == 4 ? number(data, at, 4, 7) : number(data, at, 4, 8) + 4;
		}
		int header = version == 2 ? 6 : 10;
		while (at + header <= end && data[at] != 0) {
			int size = version == 2 ? number(data, at + 3, 3, 8) : number(data, at + 4, 4, version == 4 ? 7 : 8);
			int body = at + header;
			if (size <= 0 || body + size > end) {
				return null;
			}
			if (starts(data, at, version == 2 ? "PIC" : "APIC")) {
				int encoding = data[body];
				int p = body + 1;
				if (version == 2) {
					p += 3; // three letter image format
				} else {
					while (data[p++] != 0) {
						// MIME type
					}
				}
				p++; // picture type
				if (encoding == 1 || encoding == 2) {
					while (data[p] != 0 || data[p + 1] != 0) {
						p += 2;
					}
					p += 2;
				} else {
					while (data[p++] != 0) {
						// description
					}
				}
				return Arrays.copyOfRange(data, p, body + size);
			}
			at = body + size;
		}
		return null;
	}

	/** Walks moov/udta/meta/ilst/covr/data. */
	private static byte[] mp4(byte[] data, int from, int to, int depth) {
		String[] path = {"moov", "udta", "meta", "ilst", "covr", "data"};
		int at = from;
		while (at + 8 <= to) {
			int size = number(data, at, 4, 8);
			if (size < 8 || size > to - at) {
				return null;
			}
			if (starts(data, at + 4, path[depth])) {
				if (depth == path.length - 1) {
					return Arrays.copyOfRange(data, at + 16, at + size);
				}
				// "meta" carries four bytes of version and flags before its children.
				return mp4(data, at + 8 + (depth == 2 ? 4 : 0), at + size, depth + 1);
			}
			at += size;
		}
		return null;
	}

	/** The comment header is the second packet of the stream and may span several pages. */
	private static byte[] ogg(byte[] data) {
		ByteArrayOutputStream packet = new ByteArrayOutputStream();
		int packets = 0;
		int at = 0;
		while (starts(data, at, "OggS")) {
			int segments = data[at + 26] & 0xFF;
			int body = at + 27 + segments;
			for (int i = 0; i < segments; i++) {
				int length = data[at + 27 + i] & 0xFF;
				if (packets == 1) {
					packet.write(data, body, length);
				}
				body += length;
				if (length < 255 && ++packets == 2) {
					return vorbisPicture(packet.toByteArray());
				}
			}
			at = body;
		}
		return null;
	}

	private static byte[] vorbisPicture(byte[] comments) {
		ByteBuffer buffer = ByteBuffer.wrap(comments).order(ByteOrder.LITTLE_ENDIAN);
		buffer.position(7);
		int vendor = buffer.getInt();
		buffer.position(buffer.position() + vendor);
		for (int count = buffer.getInt(); count > 0; count--) {
			byte[] entry = new byte[buffer.getInt()];
			buffer.get(entry);
			String key = "METADATA_BLOCK_PICTURE=";
			String text = new String(entry, StandardCharsets.US_ASCII);
			if (text.regionMatches(true, 0, key, 0, key.length())) {
				// A FLAC picture block: type, MIME, description, four numbers, then the image.
				ByteBuffer block = ByteBuffer.wrap(Base64.getDecoder().decode(text.substring(key.length()).strip()));
				block.getInt();
				int mime = block.getInt();
				block.position(block.position() + mime);
				int description = block.getInt();
				block.position(block.position() + description + 16);
				byte[] image = new byte[block.getInt()];
				block.get(image);
				return image;
			}
		}
		return null;
	}
}
