package demo.bigjarbang;

import io.quarkus.websockets.next.CloseReason;
import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.UserData;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import io.vertx.core.buffer.Buffer;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import org.jboss.logging.Logger;
import tools.jackson.databind.ObjectMapper;

/** The page asks for one picture after the other, and sends methods. The newest page gets the universe. */
@Singleton
@WebSocket(path = "/sky")
public class SkySocket {

    private static final int MOVED = 4000; // tells the older page not to come back by itself
    private static final Logger LOG = Logger.getLogger("BigJarBang");

    /** One of them: a look, which asks for a picture; a method to run, and maybe a story to tell about it, with a voice; jar, "run" or "look", for the jar that was thrown last; again, to see the beginning again; skip, to go to the present; a moment, by its letter; close, for its numbers; a place that somebody clicked; programs, for a list of what runs here; the number of one of them, to visit it; or leave, to let go of it; touch, a letter for something to do with the object that one looks into, or a bit of it; or rise, back to the sky. */
    public record Wish(Universe.Look look, String run, Integer tour, Boolean voice, String jar, String arguments, Boolean again, Boolean skip, String moment, Boolean close, double[] pick, Boolean programs, Long visit, Boolean leave, String touch, Integer bit, Boolean rise) {
    }

    /** @param ready false while the kernels are compiled @param text the method that was run last @param ran the new JVM started @param broken why it did not @param soon what takes a moment @param programs that one could visit, or null */
    public record News(boolean ready, String problem, String text, boolean ran, String broken, boolean picked, Universe.Found found, String soon, java.util.List<Visit.Program> programs) {
        News(boolean ready, String problem, String text, boolean ran, String broken, boolean picked, Universe.Found found, String soon) {
            this(ready, problem, text, ran, broken, picked, found, soon, null);
        }
    }

    @Inject
    Universe universe;
    @Inject
    ObjectMapper json;

    @Inject
    Narrator narrator;

    private static final UserData.TypedKey<ReentrantLock> TURN = new UserData.TypedKey<>("turn");

    private final AtomicInteger turns = new AtomicInteger();
    private volatile WebSocketConnection page;

    @OnOpen
    void open(WebSocketConnection next) {
        next.userData().put(TURN, new ReentrantLock());
        var before = page;
        page = next;
        if (before != null && before.isOpen()) {
            before.close(new CloseReason(MOVED, "moved")).subscribe().with(done -> { }, failed -> { });
        }
        send(next, news(universe.text(), false, null));
    }

    @OnClose
    void close(WebSocketConnection gone) {
        if (page == gone) {
            page = null;
        }
    }

    @OnTextMessage
    void wish(String text, WebSocketConnection from) throws Exception {
        var wish = json.readValue(text, Wish.class);
        if (!universe.ready()) {
            send(from, news(null, false, null));
        } else if (wish.look != null) {
            show(from, universe.frame(wish.look));
        } else if (wish.again != null) {
            universe.again();
        } else if (wish.skip != null) {
            universe.skip();
        } else if (wish.moment != null && wish.moment.length() == 1) {
            char moment = wish.moment.charAt(0);
            Thread.ofVirtual().start(() -> tell(moment, Boolean.TRUE.equals(wish.voice), from));
        } else if (wish.touch != null && wish.touch.matches("[ASLHC]")) {
            universe.touch(wish.touch.charAt(0), Boolean.TRUE.equals(wish.voice));
        } else if (wish.bit != null && wish.bit >= 0 && wish.bit <= 64) {
            universe.touch((char) (128 + wish.bit), Boolean.TRUE.equals(wish.voice));
        } else if (wish.rise != null) {
            universe.rise();
        } else if (wish.close != null) {
            universe.close();
        } else if (wish.pick != null && wish.pick.length == 2) {
            send(from, new News(true, "", null, false, null, true, universe.find(wish.pick[0], wish.pick[1]), null));
        } else if (wish.programs != null) {
            Thread.ofVirtual().start(() -> {
                try {
                    send(from, new News(true, "", null, false, null, false, null, null, Visit.programs()));
                } catch (Yours.Broken e) {
                    send(from, news(null, false, e.getMessage()));
                }
            });
        } else if (wish.visit != null) {
            Thread.ofVirtual().start(() -> visit(wish.visit, Boolean.TRUE.equals(wish.voice), from));
        } else if (wish.leave != null) {
            turns.incrementAndGet();
            universe.leave();
        } else if (wish.run != null || wish.jar != null) {
            Thread.ofVirtual().start(() -> run(wish, from)); // the pictures go on meanwhile
        }
    }

    private void run(Wish wish, WebSocketConnection from) {
        int turn = turns.incrementAndGet();
        try {
            int tour = wish.tour == null ? 0 : Math.clamp(wish.tour, 0, 3);
            boolean voice = Boolean.TRUE.equals(wish.voice) && tour > 0;
            String silent = voice ? prepare(tour, turn, from) : null;
            if (turns.get() != turn) {
                return; // somebody did not want to wait
            }
            if (wish.jar != null) {
                universe.open(wish.jar.equals("run"), wish.arguments);
            } else {
                universe.run(wish.run, tour, voice && silent == null);
            }
            send(from, new News(true, "", null, true, null, false, null, silent));
        } catch (Yours.Broken e) {
            send(from, news(null, false, e.getMessage()));
        } catch (Exception e) {
            LOG.error("The JVM did not start", e);
            send(from, news(null, false, "The JVM did not start: " + e.getMessage()));
        }
    }

    private void visit(long pid, boolean voice, WebSocketConnection from) {
        int turn = turns.incrementAndGet();
        try {
            String silent = voice ? prepare(Story.VISIT, turn, from) : null;
            if (turns.get() == turn) {
                send(from, new News(true, "", null, false, null, false, null, "Going in"));
                universe.visit(pid, voice && silent == null);
                send(from, new News(true, "", null, true, null, false, null, silent));
            }
        } catch (Yours.Broken e) {
            send(from, news(null, false, e.getMessage()));
        } catch (Exception e) {
            LOG.error("The visit did not begin", e);
            send(from, news(null, false, "It did not work: " + e.getMessage()));
        }
    }

    private void tell(char moment, boolean voice, WebSocketConnection from) {
        int tour = Story.moment(moment);
        if (tour > 0) {
            int turn = turns.incrementAndGet();
            String silent = voice ? prepare(tour, turn, from) : null;
            if (turns.get() == turn) {
                universe.ask(moment, voice && silent == null);
                send(from, new News(true, "", null, false, null, false, null, silent == null ? "" : silent));
            }
        }
    }

    /** Before something is measured, because the CPU must be quiet then. @return why there is no voice, or null */
    private String prepare(int tour, int turn, WebSocketConnection from) {
        try {
            narrator.prepare(tour, text -> {
                if (turns.get() == turn) {
                    send(from, new News(true, "", null, false, null, false, null, text));
                }
            });
            return null;
        } catch (java.io.IOException e) {
            LOG.warn(e.getMessage());
            return e.getMessage() + ". You can read what she says.";
        }
    }

    private News news(String text, boolean ran, String broken) {
        return new News(universe.ready(), universe.problem(), text, ran, broken, false, null, null);
    }

    private void send(WebSocketConnection to, News news) {
        if (to.isOpen()) {
            alone(to, () -> to.sendTextAndAwait(json.writeValueAsString(news)));
        }
    }

    /** Words and pixels in one message, so that a name is never next to the wrong picture: length of the words, the words, the pixels. */
    private void show(WebSocketConnection to, Universe.Picture picture) {
        byte[] words = json.writeValueAsBytes(picture.scene());
        alone(to, () -> to.sendBinaryAndAwait(Buffer.buffer(4 + words.length + picture.pixels().length).appendInt(words.length).appendBytes(words).appendBytes(picture.pixels())));
    }

    /** A picture goes out in many pieces, and no other message may get between them. */
    private static void alone(WebSocketConnection to, Runnable message) {
        var turn = to.userData().get(TURN);
        turn.lock();
        try {
            message.run();
        } catch (RuntimeException e) { // the page left just now
            LOG.debug("Nobody is there", e);
        } finally {
            turn.unlock();
        }
    }
}
