package dev.sounecraft;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.BitstreamException;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.DecoderException;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.openal.AL10;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.libc.LibCStdlib;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** Plays the first readable .mp3 or .ogg file in Sounecraft/Music. All public methods run on the client thread. */
public final class LocalPlayer {
	private static final Logger LOGGER = LoggerFactory.getLogger("sounecraft");

	private record Track(String title, ShortBuffer pcm, int channels, int sampleRate) {
	}

	private final Path folder = musicFolder();
	private int source;
	private int buffer;
	private boolean loading;
	private volatile Path current;
	private String title = "No music";
	// Why the last load found nothing to play; written by the background thread.
	private volatile String problem;

	static Path musicFolder() {
		return FabricLoader.getInstance().getGameDir().resolve("Sounecraft").resolve("Music");
	}

	public LocalPlayer() {
		createFolder();
	}

	public String title() {
		return title;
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
		} else {
			load(this::decodeFirstTrack);
		}
	}

	/** Keeps the volume in step with the game's Jukebox/Note Blocks and Master sliders. */
	public void tick() {
		if (hasSource()) {
			AL10.alSourcef(source, AL10.AL_GAIN,
					Minecraft.getInstance().options.getFinalSoundSourceVolume(SoundSource.RECORDS));
		}
	}

	// The source disappears if Minecraft restarts its sound engine.
	private boolean hasSource() {
		return source != 0 && AL10.alIsSource(source);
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
			return list.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*\\.(mp3|ogg)"))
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

	void play(Path file) {
		if (loading) {
			return;
		}
		if (hasSource()) {
			AL10.alSourceStop(source);
		}
		current = file;
		load(() -> decode(file));
	}

	private void load(Supplier<Track> decoder) {
		loading = true;
		title = "Loading...";
		CompletableFuture.supplyAsync(decoder).whenComplete((track, error) ->
				Minecraft.getInstance().execute(() -> {
					loading = false;
					if (error != null) {
						LOGGER.warn("Could not load music", error);
						title = "Playback error";
					} else if (track == null) {
						title = problem;
					} else {
						start(track);
					}
				}));
	}

	// Runs in the background so a large file does not freeze the game.
	private Track decodeFirstTrack() {
		createFolder();
		problem = "No music files";
		for (Path file : tracks()) {
			Track track = decode(file);
			if (track != null) {
				current = file;
				return track;
			}
		}
		return null;
	}

	/** Returns null for a corrupt or unreadable file. The content decides the decoder, not the file name. */
	private Track decode(Path file) {
		try {
			byte[] bytes = Files.readAllBytes(file);
			String format = sniff(bytes);
			String name = nameOf(file);
			Track track = format.equals("MP3 or AAC") ? decodeMp3(name, bytes) : decodeVorbis(name, bytes);
			if (track == null) {
				problem = "Can't play: " + format;
				LOGGER.warn("Skipping unreadable file {} (detected format: {}, {} bytes)", file, format, bytes.length);
			}
			return track;
		} catch (IOException | BitstreamException | DecoderException | RuntimeException e) {
			problem = "Damaged file";
			LOGGER.warn("Skipping {}", file, e);
			return null;
		}
	}

	private static Track decodeVorbis(String name, byte[] bytes) {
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
			return new Track(name, pcm, channels.get(0), sampleRate.get(0));
		} finally {
			MemoryUtil.memFree(data);
		}
	}

	private static Track decodeMp3(String name, byte[] bytes) throws BitstreamException, DecoderException {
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
		return new Track(name, pcm, channels, sampleRate);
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
		if (hasSource()) {
			AL10.alDeleteSources(source);
			AL10.alDeleteBuffers(buffer);
		}
		AL10.alGetError();
		source = AL10.alGenSources();
		buffer = AL10.alGenBuffers();
		AL10.alBufferData(buffer, track.channels() == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16,
				track.pcm(), track.sampleRate());
		LibCStdlib.free(track.pcm());
		AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
		// Not positioned in the world: it sounds the same wherever the player looks.
		AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
		tick();
		AL10.alSourcePlay(source);
		int error = AL10.alGetError();
		if (error != AL10.AL_NO_ERROR) {
			LOGGER.warn("OpenAL error {}", error);
			title = "Playback error";
		} else {
			title = track.title();
		}
	}
}
