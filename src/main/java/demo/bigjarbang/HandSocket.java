package demo.bigjarbang;

import io.quarkus.websockets.next.OnBinaryMessage;
import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import io.vertx.core.buffer.Buffer;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jboss.logging.Logger;
import tools.jackson.databind.ObjectMapper;

/** Takes the pictures of a camera, one after the other, and says what the hands in them do. No picture is kept, and none leaves this computer. */
@Singleton
@WebSocket(path = "/hands")
public class HandSocket {

    private static final Logger LOG = Logger.getLogger("BigJarBang");
    private static final int MOST = 1280;

    /** @param soon what takes a moment @param broken why it does not work @param ready for the first picture */
    public record News(String soon, String broken, boolean ready) {
    }

    @Inject
    Universe universe;
    @Inject
    Narrator narrator;
    @Inject
    ObjectMapper json;

    /** @param voice "voice" if the narrator may speak */
    @OnTextMessage
    void begin(String voice, WebSocketConnection from) {
        try {
            universe.hands(voice.equals("voice"), soon -> tell(from, new News(soon, null, false)));
            tell(from, new News(null, null, true));
        } catch (Exception e) {
            LOG.error("The hands do not work", e);
            tell(from, new News(null, "The hands do not work here: " + (e.getCause() == null ? e : e.getCause()).getMessage(), false));
        }
    }

    /** A picture: its width and height with two bytes each, then three bytes for each dot. */
    @OnBinaryMessage
    void look(Buffer picture, WebSocketConnection from) throws Exception {
        int width = picture.length() < 4 ? 0 : picture.getUnsignedShort(0);
        int height = width == 0 ? 0 : picture.getUnsignedShort(2);
        if (width > 0 && height > 0 && width <= MOST && height <= MOST && picture.length() == 4 + 3 * width * height) {
            tell(from, universe.watch(picture.getBytes(4, picture.length()), width, height));
        }
    }

    @OnClose
    void end() {
        universe.noHands();
    }

    private void tell(WebSocketConnection to, Object news) {
        if (to.isOpen()) {
            to.sendTextAndAwait(json.writeValueAsString(news));
        }
    }
}
