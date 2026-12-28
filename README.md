# Big Jar Bang

The first milliseconds of a Java virtual machine as a universe that you can fly through. Write one small Java method, and watch a new JVM build itself in slow motion and turn your method into a gold star.

Then make it work hard: on one core, on all cores, with a million threads, or on the GPU with [TornadoVM](https://github.com/beehive-lab/TornadoVM). Or throw in any jar, and see its classes unfold.

Everything that lights up is something that a real JVM just did, and the page always says how much slower than real you see it.

![A jar unfolds: each coral star is one of its classes](media/jar.jpg)

| | |
|---|---|
| ![Your method, compiled by C2, in the code cache](media/method.jpg)<br>Your method turns gold: C2 compiled it | ![Machine code is thrown away after a surprising number](media/surprise.jpg)<br>One surprising number, and its machine code is thrown away |
| ![Time stands still while the garbage collector works](media/garbage.jpg)<br>Time stops for the garbage collector | ![A million virtual threads as comets](media/million-threads.jpg)<br>A million virtual threads, one comet for each |

![Results come back from the GPU](media/gpu.jpg)

![Two JVMs start the same program: a normal start on the left, one with a cache on the right](media/two-jvms.jpg)

![One method as Java, and as the program that TornadoVM wrote for the GPU](media/shapes.jpg)

![Two hands made of stars hold the sky](media/hands.jpg)

![Two fingers turn over one bit of an object](media/pinch.jpg)

![The bits of one object: its header with the hash code, its class, and its fields](media/object.jpg)

## Start

You need a Mac with Apple silicon. An NVIDIA GPU on Linux may work too, but nobody has tried it yet.

With [JBang](https://www.jbang.dev/download/), without cloning anything:

```bash
jbang bigjarbang@kotselidis/big-jar-bang
```

When it is ready, the terminal says so: open http://localhost:8150. JBang fetches JDK 25 if you do not have it, and TornadoVM comes from Maven Central.

To end it, close the page: a few seconds later the server stops too. Ctrl+C in the terminal works as well, and `KEEP=true` keeps the server running without a page.

The narrator speaks at once, because most of her lines are part of the demo. Only a line with a number that was just measured is made on your computer. The network for that is a download of 164 MB, which goes on in the background when you first listen to her, and until it is there you can read those lines. It is kept in `~/.cache/big-jar-bang`. The networks that find your hands are 8 MB, when you use your hands for the first time.

In a clone of this repository, `./run.sh` builds with Maven instead, and runs the tests. `PORT` changes the port, and `GPU_MEMORY` how much GPU memory the picture may use at most (2GB).

## What you can do

- **Run** your own method. It takes a `float` and returns one. Arithmetic, `if`, and `sqrt`, `sin`, `cos`, `exp`, `abs`, `min` and `max` work.
- **Listen to a story**: one core, all cores, or the GPU. A narrator explains what happens while you watch. There are subtitles, and you can turn the voice off.

The buttons at the bottom make something happen in the JVM that is running, and the narrator tells you what you see:

- **Send a surprising number**: C2 made a bet about your method, and loses it. This is called deoptimization.
- **Make garbage**: several gigabytes of it, and see what the collector keeps and how long everybody has to wait.
- **Use all cores**, **start a million threads**, or **send it to the GPU**, and compare the times.
- **Fall into your method**: from the sky into your own star, and through its three shapes: the Java that you wrote, the bytecode that runs, and the program that TornadoVM wrote for your GPU. Point at a line of Java, and its bytecode lights up.
- **Fall into an object**: from the whole sky down to one small object in the heap, and to the bits that it is made of. Then change it. Click a bit, lock it, ask for its hash code, or let the collector move it, and watch which bits turn over, also in the header that Java never shows you.

And there is more:

- **Start two JVMs side by side**: the same small web service, once with a normal start, and once with the ahead-of-time cache that came to Java with JDK 24 and 25, out of [Project Leyden](https://openjdk.org/projects/leyden/). See how many classes the normal start has to find, read and check, and which one answers first. The page tells you the two commands to try it with your own program.
- **Use hands**: hold the sky in your hands, in front of your camera. Move one hand to turn it, and two apart to come closer. Pinch a star between thumb and index finger, with the other fingers up, and pull it out of the sky. Inside an object, a pinch turns a bit over. Make a fist, and the garbage collector really comes. Two neural networks find your fingers, in Java on the GPU with jitNN. The pictures of the camera go to the demo on your own computer and nowhere else, and none is kept.
- **Look into a program that already runs**: pick any Java program on your computer, and its universe appears, with the classes and the machine code that it has right now. Use the program, and watch what lights up. *Catch the next pause* waits for its garbage collector, and shows the pause slowly.
- **Throw a jar** anywhere on the page. *Look inside* loads its classes and runs none of its code. *Run it* starts its main class, and you see which classes it really needs.
- **Look around**: drag to turn, scroll to come closer, and click a star or a part of the JVM to read what the JVM itself wrote about it. You can move the box with your method, or close it.
- **Music**: a soft piece of three minutes, added up by the GPU. It steps back while the narrator speaks, and you can turn it off.

At the top right are the load of your CPU and GPU, and what each technology does here. On the left is what the JVM that you watch runs with: its garbage collector, how large its heap is and may become, and its version. It chooses all of this by itself, as any JVM on your computer does. To see it with other settings, start the demo with them in `JDK_JAVA_OPTIONS`, for example `-Xmx4g`. The heap can only be shown with G1.

A visit does not restart the other program and loads nothing into it. The demo asks its JVM with `jcmd`, which is part of every JDK, for a list of what is there and for its log. The list makes the program stand still once: 1.3 ms for a program with 400 classes here, and 90 ms for one with 25,000. The page shows how long it was. When you leave, or stop the demo, the log ends. It needs Java 11 or newer, tried with 21, 25 and 28, and a program that runs under your own user. If there are too many classes for the sky, only some get a star, and the page says so.

> [!WARNING]
> *Run it* starts the program in the jar on your computer, with your rights and without a sandbox. Do that only with a jar that you trust.

The page can only be opened on your own computer, and your code and jars stay there.

## What you see

| In the sky | In the JVM |
|---|---|
| White star | A class that was loaded. Classes of the same package stand together |
| Coral star | A class out of your jar |
| Blue star | Machine code from C1, the quick compiler |
| Gold star | Machine code from C2, the compiler that takes more care |
| Cloud below | The heap, with a place for every part of it: green for new objects, pink for survivors, purple for old ones |
| Everything turns to ice | A pause: all Java threads stand still |
| Block of lights | 4,096 bytes of the heap, brighter for more bits that are 1. The colored ones are the object that you fall into |
| Blue, golden or pink hand | Your own hand, 21 points of it. It is golden when it holds something, and pink when it is a fist |
| Two galaxies | Two JVMs that start. A white star is a class that was ready in a file, and an orange one had to be found, read and checked |
| Comet | One virtual thread, from its beginning to its end |
| Spark around your method | A part of the work that a thread has finished: 11 million calls |

## What is real

| | |
|---|---|
| **Real** | A second JVM runs your method or your jar, and writes down what it does. Which class, method or part of the heap lights up, in which order, and when, comes from its log. Threads and parts of the work write down their own beginning and end. The bytes and bits of an object are read from the memory of that JVM, and read again after every change. The bytecode is read from the class file that runs, and the GPU program is what TornadoVM wrote for this method on your computer, without its list of parameters. |
| **Seen again** | The two JVMs that start side by side ran before you see them, five times each and in turns, so that they do not disturb each other. You see the middle one of each. |
| **Slower, or faster** | You could not see most of this at its true speed. The clock shows the time in the life of that JVM, and below it is how much slower or faster you see it. |
| **Drawn by us** | Where things are, their colors, and the way that they fly from one place to the next. |
| **Left out** | There is room for 8,192 stars. A bigger jar loads all its classes, but not each one gets a star, and the page tells you so. |

The JVM gets no options for its heap or its compilers, only for its log, for reading its own memory without a warning, and for TornadoVM: the size of its memory on the GPU, and to write down its programs. Writing the log makes it a little slower than usual.

## The times

On an Apple M4 Pro with 12 CPU cores and 16 GPU cores, for 1,073,741,824 calls of the method that is on the page when you start:

| | Time |
|---|---|
| One thread | 617 ms |
| 12 threads | 83.2 ms |

And in the GPU's comparison, which is a separate measurement with its own loop:

| | Time |
|---|---|
| All 12 CPU cores | 66.2 ms |
| GPU, first time, with compiling | 221 ms |
| GPU, after that, with copying the numbers there and back | 5.4 ms |

And for the two JVMs that start side by side, until the first answer of the small web service:

| | Time |
|---|---|
| Normal start | 188 ms |
| With the cache | 105 ms |

These are from one run each, while other programs were busy too. In other runs, the cache made the start between 1.6 and 1.8 times as fast, all cores were between 6.4 and 9.6 times as fast as one, and the GPU between 10.7 and 18.1 times as fast as all cores. The picture stands still while the other JVM measures, so that it does not get in the way. The CPU runs plain Java, without the Vector API, which could make it faster. Another method will give other numbers: the GPU likes much arithmetic for each number.

## How it works

- [Living.java](src/main/java/demo/bigjarbang/Living.java): starts the second JVM with `-Xlog`, and follows what it writes. [Reader.java](src/main/java/demo/bigjarbang/Reader.java) understands the lines.
- [Story.java](src/main/java/demo/bigjarbang/Story.java): the clock. It decides which moment you see, how slowly, and what the narrator says.
- [Sky.java](src/main/java/demo/bigjarbang/Sky.java): the map of the JVM, and what moves on it.
- [Eye.java](src/main/java/demo/bigjarbang/Eye.java): the GPU kernels that draw it, with TornadoVM's `KernelContext`.
- [Yours.java](src/main/java/demo/bigjarbang/Yours.java): checks and compiles your method.
- [Life.java](src/main/resources/living/Life.java), [Cores.java](src/main/resources/living/Cores.java), [Far.java](src/main/resources/living/Far.java), [Star.java](src/main/resources/living/Star.java), [Dawn.java](src/main/resources/living/Dawn.java) and [Unfold.java](src/main/resources/living/Unfold.java): what runs in the other JVMs. Dawn is the small web service, Far has the kernel that calls your method on the GPU, and Star reads the bits of an object with `sun.misc.Unsafe`.
- [Narrator.java](src/main/java/demo/bigjarbang/Narrator.java): the voice, made on the CPU by [jinfer](https://github.com/qxoticai/qxotic). Her lines are in [lines.txt](src/main/resources/story/lines.txt), and how they sound in `speech.txt`. After a change, run `scripts/speak.py` and `scripts/voice.sh`.
- [Visit.java](src/main/java/demo/bigjarbang/Visit.java): how it looks into a program that already runs.
- [Fall.java](src/main/java/demo/bigjarbang/Fall.java): the way into an object, and what each of its bits is for.
- [Dive.java](src/main/java/demo/bigjarbang/Dive.java): the way into the method. It reads the bytecode with Java's own Class-File API.
- [Twins.java](src/main/java/demo/bigjarbang/Twins.java): the two JVMs that start side by side.
- [Hands.java](src/main/java/demo/bigjarbang/Hands.java) finds hands in a picture, and [Grasp.java](src/main/java/demo/bigjarbang/Grasp.java) says what they want.
- [Music.java](src/main/java/demo/bigjarbang/Music.java): the music.

## Credits

[TornadoVM](https://github.com/beehive-lab/TornadoVM) runs Java on the GPU, [Quarkus](https://quarkus.io) serves the page, and [jitNN](https://github.com/beestream-ai/jitNN) finds your hands with the two networks of Google's [MediaPipe Hands](https://github.com/google-ai-edge/mediapipe), in the [ONNX version of OpenCV Zoo](https://github.com/opencv/opencv_zoo) under the Apache License 2.0, and [jinfer](https://github.com/qxoticai/qxotic) runs [Kokoro](https://huggingface.co/hexgrad/Kokoro-82M), an open speech network with 82 million parameters under the Apache License 2.0. The narrator is a synthetic voice.

## License

[Apache License 2.0](LICENSE). The libraries, the voice and the networks have their own licenses.
