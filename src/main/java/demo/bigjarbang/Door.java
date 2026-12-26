package demo.bigjarbang;

import io.quarkus.websockets.next.HttpUpgradeCheck;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import io.vertx.ext.web.Router;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.ObjectMapper;

/** The socket takes code. Only the demo's own page may use it, not some other page that is open in the browser. */
@ApplicationScoped
public class Door implements HttpUpgradeCheck {

    @Inject
    Universe universe;
    @Inject
    ObjectMapper json;

    @Override
    public Uni<CheckResult> perform(HttpUpgradeContext call) {
        var request = call.httpRequest();
        boolean ours = ours(request.getHeader("Origin"), request.localAddress().port());
        return ours ? CheckResult.permitUpgrade() : CheckResult.rejectUpgrade(403);
    }

    /** Takes a jar from the page. It only looks at it; to run it is another wish. */
    void routes(@Observes Router router) {
        router.post("/jar").handler(call -> {
            var request = call.request();
            if (!ours(request.getHeader("Origin"), request.localAddress().port())) {
                call.response().setStatusCode(403).end();
                return;
            }
            String name = URLDecoder.decode(String.valueOf(request.getHeader("X-Name")), StandardCharsets.UTF_8).replaceAll("[\\p{Cntrl}/\\\\]", "");
            request.body().onSuccess(body -> Thread.ofVirtual().start(() -> {
                Object answer;
                try {
                    answer = universe.keep(name.length() > 80 ? name.substring(0, 80) : name, body.getBytes());
                } catch (Exception e) {
                    answer = Map.of("broken", e instanceof Yours.Broken ? e.getMessage() : "The jar could not be kept: " + e.getMessage());
                }
                call.response().putHeader("Content-Type", "application/json").end(json.writeValueAsString(answer));
            })).onFailure(e -> call.response().setStatusCode(400).end());
            request.resume(); // Quarkus stops it until somebody listens
        });
    }

    static boolean ours(String origin, int port) {
        try {
            var from = URI.create(origin);
            return "http".equals(from.getScheme()) && Set.of("localhost", "127.0.0.1").contains(from.getHost()) && from.getPort() == port;
        } catch (RuntimeException e) {
            return false; // also without an origin
        }
    }
}
