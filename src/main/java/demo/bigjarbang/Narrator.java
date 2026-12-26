package demo.bigjarbang;

import com.qxotic.jinfer.models.kokoro.Kokoro;
import io.quarkus.runtime.ShutdownEvent;
import io.vertx.ext.web.Router;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Singleton;
import java.io.IOException;
import java.lang.foreign.Arena;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import org.jboss.logging.Logger;

/**
 * Tells the stories: Kokoro, a speech network, in jinfer, on the CPU. How her lines sound is written down in speech.txt, so nobody has to install a pronunciation program. What she said once is kept as
 * a file, also because the CPU must be quiet while the watched JVM measures.
 */
@Singleton
public class Narrator {

    private static final Logger LOG = Logger.getLogger("BigJarBang");
    private static final String FROM = "https://huggingface.co/simonfxr/kokoro.cpp-GGUF/resolve/c64650d0950e0b718b6eeb2f18620e25daf5c90b/";
    private static final double SPEED = 0.9; // calm
    private static final String[] NAMES = {"", "one.", "all.", "gpu.", "bet.", "garbage.", "million.", "all.", "gpu.", "pause.", "deep.", "inside.", "hands."};

    /** Something she says. @param key of the sound, or "" without a voice @param seconds that it takes, which may not be known yet */
    record Clip(String key, String text, CompletableFuture<Double> seconds) {
        /** Without the sound, as long as one needs to read it. */
        double lasts() {
            return seconds.isCompletedExceptionally() ? guess(text) : seconds.getNow(guess(text));
        }
    }

    private final ExecutorService thread = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("narrator").daemon().factory());
    private final Path folder = Path.of(System.getProperty("user.home"), ".cache", "big-jar-bang", "voice");
    private final Map<String, String> lines = new LinkedHashMap<>();
    private final Map<String, String> sounds = new HashMap<>();
    private final Map<String, String> checks = new HashMap<>();
    private Kokoro speech;
    private Kokoro.State state;
    private Map<Integer, Integer> tokens;
    private volatile String last = "";

    Narrator() {
        for (String line : read("story/lines.txt")) {
            String[] w = line.split("\\|");
            lines.put(w[0], w[1]);
        }
        for (String line : read("story/speech.txt")) {
            String[] w = line.split("\\|");
            checks.put(w[0], w[1]);
            sounds.put(w[0], w[2]);
        }
    }

    private static List<String> read(String name) {
        try (var in = Narrator.class.getClassLoader().getResourceAsStream(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> !l.isEmpty() && !l.startsWith("#")).toList();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    Map<String, String> lines() {
        return lines;
    }

    Map<String, String> sounds() {
        return sounds;
    }

    Map<String, String> checks() {
        return checks;
    }

    /** Such as "9 times as fast as she speaks". */
    String last() {
        return last;
    }

    void stop(@Observes ShutdownEvent event) {
        thread.shutdownNow();
    }

    void routes(@Observes Router router) {
        router.getWithRegex("/voice/([a-z]+\\.[a-z.]+-[0-9a-f]+)\\.wav").handler(call -> {
            var file = folder.resolve(call.pathParam("param0") + ".wav");
            if (Files.exists(file)) {
                call.response().putHeader("Content-Type", "audio/wav").sendFile(file.toString());
            } else {
                call.response().setStatusCode(404).end();
            }
        });
    }

    private static double guess(String text) {
        return 1 + text.length() / 14.0;
    }

    static String shown(double number) {
        return number >= 10 || number == Math.rint(number) ? String.format(Locale.ENGLISH, "%,d", Math.round(number)) : String.format(Locale.ROOT, "%.1f", number);
    }

    /** 2nd, 3rd, 11th. */
    static String nth(long n) {
        return n + (n / 10 % 10 == 1 ? "th" : n % 10 == 1 ? "st" : n % 10 == 2 ? "nd" : n % 10 == 3 ? "rd" : "th");
    }

    /** The words of a number, as in speech.txt. */
    static List<String> words(String shown) {
        String[] parts = shown.replace(",", "").split("\\.");
        var words = new ArrayList<String>();
        count(Integer.parseInt(parts[0]), words);
        if (parts.length > 1 && !parts[1].equals("0")) {
            words.add("point");
            count(Integer.parseInt(parts[1]), words);
        }
        return words;
    }

    private static void count(int n, List<String> words) {
        String[] small = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ");
        String[] tens = "twenty thirty forty fifty sixty seventy eighty ninety".split(" ");
        if (n >= 1000) {
            count(n / 1000, words);
            words.add("thousand");
            if (n % 1000 > 0) {
                count(n % 1000, words);
            }
        } else if (n >= 100) {
            words.add(small[n / 100]);
            words.add("hundred");
            if (n % 100 > 0) {
                count(n % 100, words);
            }
        } else if (n >= 20) {
            words.add(tens[n / 10 - 2]);
            if (n % 10 > 0) {
                words.add(small[n % 10]);
            }
        } else {
            words.add(small[n]);
        }
    }

    /** @param voice false for a line that is only written */
    Clip clip(String id, double number, boolean voice) {
        boolean counts = lines.get(id).contains("{n}");
        String shown = counts ? shown(number) : "";
        String text = lines.get(id).replace("{n}", shown);
        if (!voice) {
            return new Clip("", text, CompletableFuture.completedFuture(guess(text)));
        }
        String sound = counts ? sounds.get(id).replace("#", String.join(" ", words(shown).stream().map(w -> sounds.get("=" + w)).toList())) : sounds.get(id);
        String key = id + "-" + Integer.toHexString(sound.hashCode());
        return new Clip(key, text, CompletableFuture.supplyAsync(() -> {
            try {
                var file = folder.resolve(key + ".wav");
                if (!Files.exists(file)) {
                    speak(sound, file);
                }
                return (Files.size(file) - 44) / 2.0 / 24000;
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }, thread));
    }

    /** Everything of a story that can be said before something is measured. @param tour a story, or a moment as Story.moment numbers it @param news how far it is */
    void prepare(int tour, Consumer<String> news) throws IOException {
        try {
            thread.submit(() -> {
                load(news);
                return null;
            }).get();
            var clips = lines.keySet().stream().filter(id -> id.startsWith(NAMES[tour]) && !lines.get(id).contains("{n}")).map(id -> clip(id, 0, true)).toList();
            for (int i = 0; i < clips.size(); i++) {
                if (!clips.get(i).seconds.isDone()) {
                    news.accept("The narrator prepares her story, " + (i + 1) + " of " + clips.size() + ". Only the first time.");
                }
                clips.get(i).seconds.get();
            }
        } catch (InterruptedException | java.util.concurrent.ExecutionException e) {
            throw new IOException("The narrator has no voice: " + (e.getCause() == null ? e : e.getCause()).getMessage(), e);
        }
    }

    private void load(Consumer<String> news) throws IOException, InterruptedException {
        if (speech != null) {
            return;
        }
        var model = get(FROM + "kokoro-82m-f16.gguf", folder.resolve("kokoro-82m-f16.gguf"), "597926de84f5550e1526ce0abde4e496209d464afc9274d8603d14f3c04d1f67", "the narrator's voice", news);
        var heart = get(FROM + "voices/kokoro-voice-af_heart.gguf", folder.resolve("kokoro-voice-af_heart.gguf"), "c2f44076dfb8f9c098a85d634f6d6b46b038f80e3afdf695ff3b90f6d9ef473f", "the narrator's voice", news);
        speech = Kokoro.load(model, heart, Arena.ofAuto());
        state = speech.newState();
        tokens = new HashMap<>();
        String[] all = speech.configuration().tokens();
        for (int i = 0; i < all.length; i++) {
            if (all[i] != null && !all[i].isEmpty()) {
                tokens.put(all[i].codePointAt(0), i);
            }
        }
    }

    private void speak(String sound, Path to) throws IOException {
        if (speech == null) {
            throw new IOException("The voice is not here");
        }
        long begin = System.nanoTime();
        int rate = speech.configuration().sampleRate();
        var parts = new ArrayList<float[]>();
        for (String breath : sound.split("¦")) {
            parts.add(speech.synthesize(state, breath.codePoints().filter(tokens::containsKey).map(tokens::get).toArray(), SPEED, 0));
        }
        int length = parts.stream().mapToInt(p -> p.length).sum();
        var file = ByteBuffer.allocate(44 + 2 * length).order(ByteOrder.LITTLE_ENDIAN);
        file.put("RIFF".getBytes()).putInt(36 + 2 * length).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1);
        file.putInt(rate).putInt(2 * rate).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(2 * length);
        for (float[] part : parts) {
            for (float value : part) {
                file.putShort((short) Math.round(Math.clamp(value, -1f, 1f) * 32767));
            }
        }
        double faster = length / (double) rate / ((System.nanoTime() - begin) / 1e9);
        last = String.format(Locale.ROOT, "%.0f× faster than she speaks", faster);
        LOG.debugf("%s: %s", to.getFileName(), last);
        var part = Files.createTempFile(folder, "voice", ".part");
        Files.write(part, file.array());
        Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
    }

    /** A file that is downloaded once. @param what it is, for the news */
    static Path get(String from, Path to, String sha256, String what, Consumer<String> news) throws IOException, InterruptedException {
        if (Files.exists(to)) {
            return to;
        }
        Files.createDirectories(to.getParent());
        var part = Files.createTempFile(to.getParent(), "download", ".part");
        try (var http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build()) {
            var response = http.send(HttpRequest.newBuilder(URI.create(from)).header("User-Agent", "big-jar-bang/1.0").build(), BodyHandlers.ofInputStream());
            var digest = MessageDigest.getInstance("SHA-256");
            try (var in = response.body(); var out = Files.newOutputStream(part)) {
                if (response.statusCode() != 200) {
                    throw new IOException("the download answered " + response.statusCode());
                }
                long all = response.headers().firstValueAsLong("Content-Length").orElse(0) >> 20;
                byte[] piece = new byte[1 << 20];
                long have = 0;
                for (int n; (n = in.read(piece)) >= 0;) {
                    out.write(piece, 0, n);
                    digest.update(piece, 0, n);
                    if (have >> 20 != have + n >> 20) {
                        news.accept("Downloading " + what + ": " + (have + n >> 20) + " of " + all + " MB. Only the first time.");
                    }
                    have += n;
                }
            }
            if (!HexFormat.of().formatHex(digest.digest()).equals(sha256)) {
                throw new IOException("the download is damaged");
            }
            return Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every JDK has it
        } finally {
            Files.deleteIfExists(part);
        }
    }
}
