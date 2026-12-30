package dev.sounecraft;

import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Where a song hits, and how loud each hit is, worked out from its samples. */
record BeatMap(float[] times, float[] strength) {
	static final BeatMap NONE = new BeatMap(new float[0], new float[0]);
	private static final int WINDOW = 1024;

	/** Strength runs from 0 to 1, relative to the loudest parts of the song. */
	static BeatMap of(ShortBuffer pcm, int channels, int sampleRate) {
		int windows = pcm.limit() / channels / WINDOW;
		if (windows < 8 || sampleRate <= 0) {
			return NONE;
		}
		// Energy of the low end (a running average acts as the filter): that is where the drums hit.
		float[] energy = new float[windows];
		float low = 0;
		for (int w = 0; w < windows; w++) {
			double sum = 0;
			for (int i = 0; i < WINDOW; i++) {
				low += (pcm.get((w * WINDOW + i) * channels) / 32768f - low) * 0.03f;
				sum += low * low;
			}
			energy[w] = (float) Math.sqrt(sum / WINDOW);
		}
		float[] sorted = energy.clone();
		Arrays.sort(sorted);
		float loud = sorted[(int) (windows * 0.95f)];
		if (loud <= 0.001f) {
			return NONE;
		}

		int around = sampleRate / WINDOW / 2; // half a second on each side
		float seconds = (float) WINDOW / sampleRate;
		List<float[]> beats = new ArrayList<>();
		float last = -1;
		for (int w = 1; w < windows - 1; w++) {
			int from = Math.max(0, w - around);
			int to = Math.min(windows, w + around + 1);
			float average = 0;
			for (int i = from; i < to; i++) {
				average += energy[i];
			}
			average /= to - from;
			float time = w * seconds;
			if (energy[w] > average * 1.3f && energy[w] > loud * 0.3f && energy[w] >= energy[w - 1]
					&& energy[w] >= energy[w + 1] && time - last >= 0.28f) {
				beats.add(new float[]{time, Math.min(1, energy[w] / loud)});
				last = time;
			}
		}
		float[] times = new float[beats.size()];
		float[] strength = new float[beats.size()];
		for (int i = 0; i < times.length; i++) {
			times[i] = beats.get(i)[0];
			strength[i] = beats.get(i)[1];
		}
		return new BeatMap(times, strength);
	}

	/** The strongest beat after from and up to to, or 0 when there is none. */
	float between(float from, float to) {
		int at = Arrays.binarySearch(times, from);
		float best = 0;
		for (int i = at < 0 ? -at - 1 : at + 1; i < times.length && times[i] <= to; i++) {
			best = Math.max(best, strength[i]);
		}
		return best;
	}

	/** The colour that stands out in a picture, as bright ARGB, or 0 for a grey picture. */
	static int dominantColor(int[] argb) {
		float[] weight = new float[24];
		float[] hueSum = new float[24];
		float total = 0;
		for (int pixel : argb) {
			if (pixel >>> 24 == 0) {
				continue;
			}
			int r = pixel >> 16 & 0xFF, g = pixel >> 8 & 0xFF, b = pixel & 0xFF;
			int max = Math.max(r, Math.max(g, b));
			int range = max - Math.min(r, Math.min(g, b));
			if (range < 30 || max < 50) {
				continue;
			}
			float hue = max == r ? (g - b) / (float) range : max == g ? 2 + (b - r) / (float) range : 4 + (r - g) / (float) range;
			hue = (hue / 6 + 1) % 1;
			int bin = Math.min(23, (int) (hue * 24));
			float w = (float) range / max * range / 255;
			weight[bin] += w;
			hueSum[bin] += hue * w;
			total += w;
		}
		if (total < argb.length * 0.005f) {
			return 0;
		}
		int best = 0;
		for (int i = 1; i < 24; i++) {
			if (weight[i] > weight[best]) {
				best = i;
			}
		}
		return bright(hueSum[best] / weight[best], 0.55f);
	}

	/** Full brightness colour of a hue (0 to 1) at the given saturation. */
	static int bright(float hue, float saturation) {
		int argb = 0xFF000000;
		for (int channel = 0; channel < 3; channel++) {
			float k = (5 - channel * 2 + hue * 6) % 6;
			float value = 1 - saturation * Math.max(0, Math.min(1, Math.min(k, 4 - k)));
			argb |= Math.round(value * 255) << (16 - channel * 8);
		}
		return argb;
	}
}
