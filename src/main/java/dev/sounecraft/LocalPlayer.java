package dev.sounecraft;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.BitstreamException;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.DecoderException;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.sounds.SoundSource;
import net.sourceforge.jaad.mp4.MP4Container;
import net.sourceforge.jaad.mp4.api.AudioTrack;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.libc.LibCStdlib;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** Plays the first readable .mp3 or .ogg file in Sounecraft/Music. All public methods run on the client thread. */
public final class LocalPlayer {
	private static final Logger LOGGER = LoggerFactory.getLogger("sounecraft");

	private record Track(Path file, String title, ShortBuffer pcm, int channels, int sampleRate, int[] cover, BeatMap beats) {
	}

	private record LoadResult(Track track, String problem) {
	}

	private final Path folder = musicFolder();
	private int source;
	private int buffer;
	private boolean loading;
	private Path requested;
	private float duration;
	private int loadGeneration;
	/** True from the moment a song starts until its end has been handled. */
	private boolean awaitingEnd;
	/** The playlist being played, or null for the whole library. */
	private Library.Playlist playlist;
	private boolean pausedByGame;
	private BeatMap beats = BeatMap.NONE;
	private int plays;
	/** A clock of our own between the audio driver's coarse position updates. */
	private int clockSource;
	private float clockPosition;
	private long clockTime;
	private Path current;
	private String title = "No music";

	static Path musicFolder() {
		return FabricLoader.getInstance().getGameDir().resolve("Sounecraft").resolve("Music");
	}

	public LocalPlayer() {
		createFolder();
	}

	public String title() {
		return title;
	}

	/** Track names follow the common "Artist - Title" file name; no tags are read yet. */
	String displayTitle() {
		int split = trackSplit();
		return split < 0 ? title : title.substring(split + 3).strip();
	}

	String artist() {
		int split = trackSplit();
		if (split >= 0) {
			return title.substring(0, split).strip();
		}
		return isTrackTitle() ? "Unknown Artist" : "";
	}

	// The title field also carries status messages such as "Loading...".
	private boolean isTrackTitle() {
		Path file = current;
		return file != null && title.equals(nameOf(file));
	}

	private int trackSplit() {
		return isTrackTitle() ? title.indexOf(" - ") : -1;
	}

	public boolean isPlaying() {
		return hasSource() && AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING;
	}

	public void toggle() {
		if (loading) {
			return;
		}
		int state = hasSource() ? AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) : AL10.AL_STOPPED;
		if (state == AL10.AL_PLAYING) {
			AL10.alSourcePause(source);
		} else if (state == AL10.AL_PAUSED) {
			AL10.alSourcePlay(source);
		} else if (current != null && Files.isRegularFile(current)) {
			Path selected = current;
			load(() -> decode(selected));
		} else {
			load(this::decodeFirstTrack);
		}
	}

	/** Keeps the volume in step with the game's Jukebox/Note Blocks and Master sliders. */
	public void tick() {
		if (!hasSource()) {
			return;
		}
		AL10.alSourcef(source, AL10.AL_GAIN, Settings.volume() / 100f
				* Minecraft.getInstance().options.getFinalSoundSourceVolume(SoundSource.RECORDS));

		boolean gamePaused = Minecraft.getInstance().screen instanceof PauseScreen;
		if (gamePaused && Settings.on(Settings.Key.PAUSE_WITH_GAME) && isPlaying()) {
			AL10.alSourcePause(source);
			pausedByGame = true;
		} else if (!gamePaused && pausedByGame) {
			pausedByGame = false;
			if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_PAUSED) {
				AL10.alSourcePlay(source);
			}
		}

		// A source stops by itself only when the song has finished.
		if (awaitingEnd && !loading && AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_STOPPED) {
			awaitingEnd = false;
			if (Settings.get(Settings.Key.REPEAT).equals("One")) {
				Library.Playlist keep = playlist;
				play(current);
				playlist = keep;
			} else if (Settings.on(Settings.Key.AUTO_NEXT)) {
				playFollowing();
			}
		}
	}

	/** The songs that previous, next and auto next move through. */
	private List<Path> queue() {
		if (playlist != null) {
			List<Path> files = playlist.files.stream().map(folder::resolve).filter(Files::isRegularFile).toList();
			Path playing = loading ? requested : current;
			if (files.contains(playing)) {
				return files;
			}
		}
		return tracks();
	}

	/** Plays from a playlist, which then decides what comes next. */
	void playFrom(Library.Playlist list, Path file) {
		play(file);
		playlist = list;
	}

	/** The next readable song after the current one; broken files are passed over. */
	private void playFollowing() {
		Path finished = current;
		List<Path> files = new ArrayList<>(queue());
		int from = files.indexOf(finished);
		List<Path> order = new ArrayList<>();
		boolean repeat = Settings.get(Settings.Key.REPEAT).equals("All");
		if (Settings.on(Settings.Key.SHUFFLE)) {
			order.addAll(files);
			order.remove(finished);
			Collections.shuffle(order);
			if (order.isEmpty() && repeat) {
				order.add(finished);
			}
		} else {
			for (int i = 1; i <= files.size(); i++) {
				if (repeat || from + i < files.size()) {
					order.add(files.get((from + i) % files.size()));
				}
			}
		}
		if (order.isEmpty()) {
			return; // End of the list: the finished song stays on screen.
		}
		releaseAudio();
		load(() -> {
			LoadResult result = new LoadResult(null, "No music files");
			for (int i = 0; i < order.size() && result.track() == null; i++) {
				result = decode(order.get(i));
			}
			return result;
		});
	}

	// The source disappears if Minecraft restarts its sound engine.
	private boolean hasSource() {
		return source != 0 && AL10.alIsSource(source);
	}

	private boolean hasBuffer() {
		return buffer != 0 && AL10.alIsBuffer(buffer);
	}

	private void releaseAudio() {
		if (hasSource()) {
			AL10.alSourceStop(source);
			AL10.alDeleteSources(source);
		}
		source = 0;
		if (hasBuffer()) {
			AL10.alDeleteBuffers(buffer);
		}
		buffer = 0;
	}

	private void createFolder() {
		try {
			Files.createDirectories(folder);
		} catch (IOException e) {
			LOGGER.warn("Could not create {}", folder, e);
		}
	}

	/** The supported files in the music folder, sorted by path. */
	static List<Path> tracks() {
		try (Stream<Path> list = Files.list(musicFolder())) {
			return list.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*\\.(mp3|ogg|m4a)"))
					.sorted()
					.toList();
		} catch (IOException e) {
			LOGGER.warn("Could not list {}", musicFolder(), e);
			return List.of();
		}
	}

	static String nameOf(Path file) {
		String name = file.getFileName().toString();
		return name.substring(0, name.lastIndexOf('.'));
	}

	Path current() {
		return current;
	}

	/** Plays the next (+1) or previous (-1) file in the folder, wrapping at the ends. */
	void skip(int step) {
		List<Path> files = queue();
		if (files.isEmpty()) {
			return;
		}
		// While a file is still loading, step from it so quick taps keep moving.
		Path from = loading && requested != null ? requested : current;
		int index = from == null ? -1 : files.indexOf(from);
		int next = index < 0 ? (step > 0 ? 0 : files.size() - 1) : Math.floorMod(index + step, files.size());
		if (Settings.on(Settings.Key.SHUFFLE) && files.size() > 1 && step > 0) {
			while ((next = ThreadLocalRandom.current().nextInt(files.size())) == index) {
				// Pick again: shuffle should not replay the same song.
			}
		}
		Library.Playlist keep = playlist;
		play(files.get(next));
		playlist = keep;
	}

	/** The synced lyrics at this moment: the line number, its text, and how long it has been running. */
	record Sung(Path track, List<LyricsText.Line> lines, int index, String text, float age, float duration) {
	}

	/** Null when there are no synced lyrics or the first line has not started. */
	Sung sung() {
		Lyrics.Choice choice = duration() > 0 ? Lyrics.choice(current) : null;
		if (choice == null || choice.lines().isEmpty()) {
			return null;
		}
		List<LyricsText.Line> lines = choice.lines();
		float time = position() - choice.offset;
		int index = LyricsText.indexAt(lines, time);
		if (index < 0) {
			return null;
		}
		LyricsText.Line line = lines.get(index);
		float length = index + 1 < lines.size() ? lines.get(index + 1).time() - line.time() : 5;
		return new Sung(current, lines, index, line.text().isEmpty() ? "\u266A" : line.text(), time - line.time(), length);
	}

	/** The sung line right now, or null when there are no synced lyrics for this track. */
	String lyricLine() {
		Lyrics.Choice choice = duration() > 0 ? Lyrics.choice(current) : null;
		if (choice == null || choice.lines().isEmpty()) {
			return null;
		}
		int index = LyricsText.indexAt(choice.lines(), position() - choice.offset);
		String line = index < 0 ? "" : choice.lines().get(index).text();
		return line.isEmpty() ? "\u266A" : line;
	}

	/** Seconds into the current track. */
	float position() {
		if (!hasSource()) {
			return 0;
		}
		float reported = AL10.alGetSourcef(source, AL11.AL_SEC_OFFSET);
		if (!isPlaying()) {
			clockSource = 0;
			return reported;
		}
		long now = System.nanoTime();
		float estimate = clockPosition + (now - clockTime) / 1e9f;
		if (clockSource != source || Math.abs(estimate - reported) > 0.12f) {
			clockSource = source;
			clockPosition = reported;
			clockTime = now;
			return reported;
		}
		return estimate;
	}

	BeatMap beats() {
		return beats;
	}

	/** Counts songs started, so a replay is told apart from the song still playing. */
	int plays() {
		return plays;
	}

	/** When the first words are sung, or -1 without synced lyrics. */
	float firstLyricTime() {
		Lyrics.Choice choice = current == null ? null : Lyrics.choice(current);
		if (choice != null) {
			for (LyricsText.Line line : choice.lines()) {
				if (!line.text().isEmpty()) {
					return line.time() + choice.offset;
				}
			}
		}
		return -1;
	}

	/** Title and band for the song card: from the chosen lyrics, else from the file name. */
	String songTitle() {
		Lyrics.Choice choice = current == null ? null : Lyrics.choice(current);
		if (choice != null && choice.title != null && !choice.title.isBlank()) {
			return choice.title;
		}
		String name = displayTitle();
		return LyricsText.query(name.substring(name.indexOf(" - ") < 0 ? 0 : name.indexOf(" - ") + 3));
	}

	String songArtist() {
		Lyrics.Choice choice = current == null ? null : Lyrics.choice(current);
		return choice != null && choice.artist != null && !choice.artist.isBlank() ? choice.artist : artist();
	}

	/** Length of the current track in seconds, or 0 when nothing is loaded. */
	float duration() {
		return hasSource() && !loading ? duration : 0;
	}

	void play(Path file) {
		playlist = null;
		requested = file;
		releaseAudio();
		load(() -> decode(file));
	}

	private void load(Supplier<LoadResult> decoder) {
		int generation = ++loadGeneration;
		loading = true;
		title = "Loading...";
		CompletableFuture.supplyAsync(decoder).whenComplete((result, error) ->
				Minecraft.getInstance().execute(() -> {
					if (generation != loadGeneration) {
						if (result != null && result.track() != null) {
							LibCStdlib.free(result.track().pcm());
						}
						return;
					}
					loading = false;
					if (error != null) {
						LOGGER.warn("Could not load music", error);
						releaseAudio();
						current = null;
						CoverArt.use(null);
						title = "Playback error";
					} else if (result == null || result.track() == null) {
						releaseAudio();
						current = null;
						CoverArt.use(null);
						title = result != null && result.problem() != null ? result.problem() : "Playback error";
					} else {
						start(result.track());
					}
				}));
	}

	// Runs in the background so a large file does not freeze the game.
	private LoadResult decodeFirstTrack() {
		createFolder();
		String lastProblem = "No music files";
		for (Path file : tracks()) {
			LoadResult result = decode(file);
			if (result.track() != null) {
				return result;
			}
			if (result.problem() != null) {
				lastProblem = result.problem();
			}
		}
		return new LoadResult(null, lastProblem);
	}

	/** Returns a LoadResult with null track for a corrupt or unreadable file. The content decides the decoder, not the file name. */
	private LoadResult decode(Path file) {
		try {
			byte[] bytes = Files.readAllBytes(file);
			String format = sniff(bytes);
			String name = nameOf(file);
			Track track = switch (format) {
				case "MP3 or AAC" -> decodeMp3(file, name, bytes);
				case "M4A/MP4" -> decodeM4a(file, name, bytes);
				default -> decodeVorbis(file, name, bytes);
			};
			if (track == null) {
				String problem = "Can't play: " + format;
				LOGGER.warn("Skipping unreadable file {} (detected format: {}, {} bytes)", file, format, bytes.length);
				return new LoadResult(null, problem);
			}
			return new LoadResult(new Track(track.file(), track.title(), track.pcm(), track.channels(),
					track.sampleRate(), CoverArt.read(file, bytes),
					BeatMap.of(track.pcm(), track.channels(), track.sampleRate())), null);
		} catch (IOException | BitstreamException | DecoderException | RuntimeException e) {
			LOGGER.warn("Skipping {}", file, e);
			return new LoadResult(null, "Damaged file");
		}
	}

	private static Track decodeVorbis(Path file, String name, byte[] bytes) {
		ByteBuffer data = MemoryUtil.memAlloc(bytes.length);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			data.put(bytes).flip();
			IntBuffer channels = stack.mallocInt(1);
			IntBuffer sampleRate = stack.mallocInt(1);
			ShortBuffer pcm = STBVorbis.stb_vorbis_decode_memory(data, channels, sampleRate);
			if (pcm == null) {
				return null;
			}
			if (channels.get(0) > 2) {
				LibCStdlib.free(pcm);
				return null;
			}
			return new Track(file, name, pcm, channels.get(0), sampleRate.get(0), null, null);
		} finally {
			MemoryUtil.memFree(data);
		}
	}

	private static Track decodeMp3(Path file, String name, byte[] bytes) throws BitstreamException, DecoderException {
		Bitstream stream = new Bitstream(new ByteArrayInputStream(bytes));
		Decoder decoder = new Decoder();
		List<short[]> frames = new ArrayList<>();
		int total = 0;
		int channels = 0;
		int sampleRate = 0;
		Header header;
		while ((header = stream.readFrame()) != null) {
			SampleBuffer output = (SampleBuffer) decoder.decodeFrame(header, stream);
			channels = output.getChannelCount();
			sampleRate = output.getSampleFrequency();
			frames.add(Arrays.copyOf(output.getBuffer(), output.getBufferLength()));
			total += output.getBufferLength();
			stream.closeFrame();
		}
		if (total == 0) {
			return null;
		}
		ShortBuffer pcm = LibCStdlib.malloc((long) total * Short.BYTES).asShortBuffer();
		for (short[] frame : frames) {
			pcm.put(frame);
		}
		pcm.flip();
		return new Track(file, name, pcm, channels, sampleRate, null, null);
	}

	/** AAC audio in an MP4 container. Returns null if there is none we can play. */
	private static Track decodeM4a(Path file, String name, byte[] bytes) throws IOException {
		List<byte[]> packets;
		byte[] config;
		FragmentedMp4.Audio fragmented = FragmentedMp4.read(bytes);
		if (fragmented != null) {
			// YouTube downloads: the MP4 reader below cannot follow their fragments.
			packets = fragmented.frames();
			config = fragmented.config();
		} else {
			try (RandomAccessFile input = new RandomAccessFile(file.toFile(), "r")) {
				List<net.sourceforge.jaad.mp4.api.Track> audio =
						new MP4Container(input).getMovie().getTracks(AudioTrack.AudioCodec.AAC);
				if (audio.isEmpty()) {
					return null;
				}
				AudioTrack source = (AudioTrack) audio.get(0);
				config = source.getDecoderSpecificInfo();
				packets = new ArrayList<>();
				while (source.hasMoreFrames()) {
					packets.add(source.readNextFrame().getData());
				}
			}
		}

		net.sourceforge.jaad.aac.Decoder decoder = new net.sourceforge.jaad.aac.Decoder(config);
		net.sourceforge.jaad.aac.SampleBuffer output = new net.sourceforge.jaad.aac.SampleBuffer();
		List<short[]> frames = new ArrayList<>();
		int total = 0;
		int channels = 0;
		int sampleRate = 0;
		for (byte[] packet : packets) {
			decoder.decodeFrame(packet, output);
			channels = output.getChannels();
			sampleRate = output.getSampleRate();
			byte[] data = output.getData();
			short[] frame = new short[data.length / 2];
			ByteBuffer.wrap(data)
					.order(output.isBigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN)
					.asShortBuffer()
					.get(frame);
			frames.add(frame);
			total += frame.length;
		}
		if (total == 0 || channels > 2) {
			return null;
		}
		ShortBuffer pcm = LibCStdlib.malloc((long) total * Short.BYTES).asShortBuffer();
		for (short[] frame : frames) {
			pcm.put(frame);
		}
		pcm.flip();
		return new Track(file, name, pcm, channels, sampleRate, null, null);
	}

	/** Guesses what a file really contains from its first bytes, whatever its name says. */
	private static String sniff(byte[] bytes) {
		if (bytes.length == 0) {
			return "empty file";
		}
		String head = new String(bytes, 0, Math.min(bytes.length, 64), StandardCharsets.ISO_8859_1);
		if (head.startsWith("OggS")) {
			if (head.contains("OpusHead")) {
				return "Opus, not Vorbis";
			}
			return head.contains("vorbis") ? "damaged Vorbis" : "other Ogg codec";
		}
		if (head.startsWith("ID3") || bytes.length > 1 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xE0) == 0xE0) {
			return "MP3 or AAC";
		}
		if (head.length() > 8 && head.startsWith("ftyp", 4)) {
			return "M4A/MP4";
		}
		if (head.startsWith("RIFF")) {
			return "WAV";
		}
		return head.startsWith("\u001A\u0045\u00DF\u00A3") ? "WebM" : "unknown format";
	}

	private void start(Track track) {
		releaseAudio();
		AL10.alGetError();
		source = AL10.alGenSources();
		buffer = AL10.alGenBuffers();
		AL10.alBufferData(buffer, track.channels() == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16,
				track.pcm(), track.sampleRate());
		duration = (float) track.pcm().limit() / track.channels() / track.sampleRate();
		LibCStdlib.free(track.pcm());
		AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
		// Not positioned in the world: it sounds the same wherever the player looks.
		AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
		tick();
		AL10.alSourcePlay(source);
		awaitingEnd = true;
		beats = track.beats();
		plays++;
		clockSource = 0;
		CoverArt.use(track.cover());
		int error = AL10.alGetError();
		if (error != AL10.AL_NO_ERROR) {
			LOGGER.warn("OpenAL error {}", error);
			releaseAudio();
			current = null;
			title = "Playback error";
		} else {
			current = track.file();
			title = track.title();
		}
	}
}
