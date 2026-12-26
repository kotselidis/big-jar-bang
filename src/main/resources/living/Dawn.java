import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** A small web service: it starts, answers its first question, and ends. It runs in both of the JVMs that start side by side. */
final class Dawn {
    record Planet(String name, double year) { }

    public static void main(String[] args) throws Exception {
        var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/planets", call -> {
            var names = Pattern.compile(",").splitAsStream("Mercury,Venus,Earth,Mars").toList();
            String body = IntStream.range(0, names.size()).mapToObj(i -> new Planet(names.get(i), 0.24 * (i + 1)))
                    .map(p -> String.format(Locale.ROOT, "{\"name\":\"%s\",\"year\":%.2f}", p.name(), p.year())).collect(Collectors.joining(",", "[", "]"));
            byte[] bytes = (LocalDate.now().format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)) + body).getBytes(StandardCharsets.UTF_8);
            call.sendResponseHeaders(200, bytes.length);
            try (var out = call.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        try (var client = HttpClient.newHttpClient()) {
            var answer = client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/planets")).build(), HttpResponse.BodyHandlers.ofString());
            if (!answer.body().contains("Earth")) {
                throw new IllegalStateException(answer.body());
            }
            System.out.println(System.nanoTime()); // the first question is answered
            System.out.flush();
        }
        server.stop(0);
    }
}
