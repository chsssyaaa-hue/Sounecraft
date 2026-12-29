package dev.sounecraft;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure text handling for lyrics: no game or network code. */
final class LyricsText {
	record Line(float time, String text) {
	}

	private static final Pattern STAMP = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2}(?:[.:]\\d{1,3})?)]");
	// Upload noise in file names, e.g. "(Official Music Video)", "[Lyrics]", "Official Lyric Video".
	private static final Pattern NOISE = Pattern.compile(
			"(?i)[(\\[][^)\\]]*\\b(official|lyrics?|video|audio|visuali[sz]er|mv|hd|4k)\\b[^)\\]]*[)\\]]"
					+ "|\\bofficial\\s+(lyrics?\\s+|music\\s+)?(video|audio)\\b|\\bofficial\\b|\\blyrics?\\s+video\\b");

	private LyricsText() {
	}

	/** A starting search query made from an audio file name; the player can edit it. */
	static String query(String fileName) {
		String cleaned = NOISE.matcher(fileName.replace('_', ' ')).replaceAll(" ");
		return cleaned.replaceAll("\\s+-\\s+|\\s+", " ").strip();
	}

	/** Parses LRC text into lines ordered by time. Lines without a time stamp are ignored. */
	static List<Line> parse(String lrc) {
		List<Line> lines = new ArrayList<>();
		for (String raw : lrc.split("\\R")) {
			Matcher stamp = STAMP.matcher(raw);
			List<Float> times = new ArrayList<>();
			int end = 0;
			while (stamp.find() && stamp.start() == end) {
				times.add(Integer.parseInt(stamp.group(1)) * 60 + Float.parseFloat(stamp.group(2).replace(':', '.')));
				end = stamp.end();
			}
			String text = raw.substring(end).strip();
			for (float time : times) {
				lines.add(new Line(time, text));
			}
		}
		lines.sort(Comparator.comparingDouble(Line::time));
		return lines;
	}

	/**
	 * LRCLIB only times whole lines, so the word being sung is estimated from word lengths.
	 * The age is in seconds since the line started; the duration is until the next line.
	 */
	static int wordAt(String[] words, float age, float duration) {
		int total = 0;
		for (String word : words) {
			total += word.length() + 2;
		}
		// A long gap after a line is usually instrumental, so singing does not fill all of it.
		float sung = Math.min(duration * 0.92f, Math.max(1f, total * 0.11f));
		float reached = age / sung * total;
		int passed = 0;
		for (int i = 0; i < words.length; i++) {
			passed += words[i].length() + 2;
			if (reached < passed) {
				return i;
			}
		}
		return words.length - 1;
	}

	/** Index of the line being sung at this time, or -1 before the first one. */
	static int indexAt(List<Line> lines, float time) {
		int index = -1;
		for (int i = 0; i < lines.size() && lines.get(i).time() <= time; i++) {
			index = i;
		}
		return index;
	}
}
