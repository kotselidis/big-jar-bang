package demo.bigjarbang;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Not a test, but the tool behind scripts/voice.sh: it can use the narrator as she is. */
class VoiceTest {

    @Test
    @EnabledIfSystemProperty(named = "voice", matches = "make")
    void make() throws Exception {
        var all = new ByteArrayOutputStream();
        var list = new StringBuilder("# key | where it begins in voice.bin | bytes | seconds\n");
        for (var line : new Narrator().all().entrySet()) {
            var small = Files.createTempFile("voice", ".mp3");
            var ffmpeg = new ProcessBuilder("ffmpeg", "-v", "error", "-y", "-i", line.getValue().toString(), "-map_metadata", "-1", "-c:a", "libmp3lame", "-b:a", "48k", "-write_xing", "0", "-id3v2_version", "0", small.toString()).inheritIO().start();
            assertEquals(0, ffmpeg.waitFor());
            byte[] bytes = Files.readAllBytes(small);
            Files.delete(small);
            double seconds = (Files.size(line.getValue()) - 44) / 2.0 / 24000;
            list.append(String.format(Locale.ROOT, "%s|%d|%d|%.2f%n", line.getKey(), all.size(), bytes.length, seconds));
            all.write(bytes);
        }
        var to = Path.of("src/main/resources/story");
        Files.write(to.resolve("voice.bin"), all.toByteArray());
        Files.writeString(to.resolve("voice.txt"), list.toString());
    }
}
