package dev.sounecraft;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Pulls the AAC frames out of a fragmented (DASH) MP4, the layout YouTube downloads use.
 * Expects a single audio track.
 */
final class FragmentedMp4 {
	/** The AudioSpecificConfig the decoder needs, and the raw AAC frames in order. */
	record Audio(byte[] config, List<byte[]> frames) {
	}

	private record Box(String type, int start, int body, int end) {
	}

	private FragmentedMp4() {
	}

	/** Returns null if the file is not fragmented. */
	static Audio read(byte[] file) {
		ByteBuffer data = ByteBuffer.wrap(file);
		byte[] config = null;
		int trackDefaultSize = 0;
		List<byte[]> frames = new ArrayList<>();

		for (Box box : boxes(data, 0, file.length)) {
			if (box.type.equals("moov")) {
				config = findConfig(file, box.body, box.end);
				for (Box child : boxes(data, box.body, box.end)) {
					if (child.type.equals("mvex")) {
						for (Box trex : boxes(data, child.body, child.end)) {
							if (trex.type.equals("trex")) {
								trackDefaultSize = data.getInt(trex.body + 16);
							}
						}
					}
				}
			} else if (box.type.equals("moof")) {
				for (Box traf : boxes(data, box.body, box.end)) {
					if (traf.type.equals("traf")) {
						readFragment(file, data, box.start, traf, trackDefaultSize, frames);
					}
				}
			}
		}
		if (frames.isEmpty()) {
			return null;
		}
		if (config == null) {
			throw new IllegalArgumentException("MP4 has no AAC configuration");
		}
		return new Audio(config, frames);
	}

	private static void readFragment(byte[] file, ByteBuffer data, int moofStart, Box traf, int defaultSize,
			List<byte[]> frames) {
		long base = moofStart;
		int position = -1;
		for (Box box : boxes(data, traf.body, traf.end)) {
			int flags = data.getInt(box.body) & 0xFFFFFF;
			int at = box.body + 4;
			if (box.type.equals("tfhd")) {
				at += 4; // track id
				if ((flags & 0x1) != 0) {
					base = data.getLong(at);
					at += 8;
				}
				if ((flags & 0x2) != 0) {
					at += 4;
				}
				if ((flags & 0x8) != 0) {
					at += 4;
				}
				if ((flags & 0x10) != 0) {
					defaultSize = data.getInt(at);
				}
			} else if (box.type.equals("trun")) {
				int count = data.getInt(at);
				at += 4;
				if ((flags & 0x1) != 0) {
					position = Math.toIntExact(base + data.getInt(at));
					at += 4;
				} else if (position < 0) {
					position = Math.toIntExact(base);
				}
				if ((flags & 0x4) != 0) {
					at += 4;
				}
				for (int i = 0; i < count; i++) {
					int size = defaultSize;
					if ((flags & 0x100) != 0) {
						at += 4; // duration
					}
					if ((flags & 0x200) != 0) {
						size = data.getInt(at);
						at += 4;
					}
					if ((flags & 0x400) != 0) {
						at += 4;
					}
					if ((flags & 0x800) != 0) {
						at += 4;
					}
					if (size <= 0 || position + (long) size > file.length) {
						return; // truncated download: keep what is complete
					}
					frames.add(Arrays.copyOfRange(file, position, position + size));
					position += size;
				}
			}
		}
	}

	private static List<Box> boxes(ByteBuffer data, int from, int to) {
		List<Box> result = new ArrayList<>();
		int at = from;
		while (at + 8 <= to) {
			long size = data.getInt(at) & 0xFFFFFFFFL;
			int header = 8;
			if (size == 1 && at + 16 <= to) {
				size = data.getLong(at + 8);
				header = 16;
			} else if (size == 0) {
				size = to - at;
			}
			if (size < header || at + size > to) {
				break;
			}
			String type = "" + (char) data.get(at + 4) + (char) data.get(at + 5)
					+ (char) data.get(at + 6) + (char) data.get(at + 7);
			result.add(new Box(type, at, at + header, (int) (at + size)));
			at += (int) size;
		}
		return result;
	}

	/** Finds the DecoderSpecificInfo descriptor (tag 5) inside the "esds" box. */
	private static byte[] findConfig(byte[] file, int from, int to) {
		for (int i = from; i + 4 <= to; i++) {
			if (file[i] == 'e' && file[i + 1] == 's' && file[i + 2] == 'd' && file[i + 3] == 's') {
				int at = i + 8; // skip the type, version and flags
				while (at + 2 < to) {
					int tag = file[at++] & 0xFF;
					int length = 0;
					int b;
					do {
						b = file[at++] & 0xFF;
						length = length << 7 | b & 0x7F;
					} while ((b & 0x80) != 0 && at < to);
					if (tag == 5 && at + length <= to) {
						return Arrays.copyOfRange(file, at, at + length);
					}
					// ES (3) and DecoderConfig (4) descriptors contain the next one.
					at += tag == 3 ? 3 : tag == 4 ? 13 : length;
				}
			}
		}
		return null;
	}
}
