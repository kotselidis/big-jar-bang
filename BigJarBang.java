///usr/bin/env -S -u TORNADOVM_HOME jbang "$0" "$@" ; exit $?
//JAVA 25+
//DESCRIPTION The first milliseconds of a JVM as a universe, with your method as a star. Quarkus, TornadoVM
//DEPS io.quarkus:quarkus-bom:4.0.1@pom
//DEPS io.quarkus:quarkus-jackson
//DEPS io.quarkus:quarkus-websockets-next
//DEPS io.github.beehive-lab:tornado-api:8.3.1-jdk22plus
//DEPS io.github.beehive-lab:tornado-runtime:8.3.1-jdk22plus
//DEPS io.github.beehive-lab:tornado-drivers-cuda:8.3.1-jdk22plus
//DEPS io.github.beehive-lab:tornado-drivers-metal:8.3.1-jdk22plus
//DEPS com.qxotic:jinfer-kokoro:0.4.1
//DEPS com.qxotic:jam-native:0.4.1
//SOURCES src/main/java/demo/bigjarbang/Door.java
//SOURCES src/main/java/demo/bigjarbang/Event.java
//SOURCES src/main/java/demo/bigjarbang/Eye.java
//SOURCES src/main/java/demo/bigjarbang/Living.java
//SOURCES src/main/java/demo/bigjarbang/Machine.java
//SOURCES src/main/java/demo/bigjarbang/Main.java
//SOURCES src/main/java/demo/bigjarbang/Narrator.java
//SOURCES src/main/java/demo/bigjarbang/Reader.java
//SOURCES src/main/java/demo/bigjarbang/Sky.java
//SOURCES src/main/java/demo/bigjarbang/SkySocket.java
//SOURCES src/main/java/demo/bigjarbang/Story.java
//SOURCES src/main/java/demo/bigjarbang/Thrown.java
//SOURCES src/main/java/demo/bigjarbang/Universe.java
//SOURCES src/main/java/demo/bigjarbang/Yours.java
//FILES META-INF/resources/app.js=src/main/resources/META-INF/resources/app.js
//FILES META-INF/resources/index.html=src/main/resources/META-INF/resources/index.html
//FILES META-INF/resources/style.css=src/main/resources/META-INF/resources/style.css
//FILES living/Cores.java=src/main/resources/living/Cores.java
//FILES living/Far.java=src/main/resources/living/Far.java
//FILES living/Life.java=src/main/resources/living/Life.java
//FILES living/Unfold.java=src/main/resources/living/Unfold.java
//FILES story/lines.txt=src/main/resources/story/lines.txt
//FILES story/speech.txt=src/main/resources/story/speech.txt
//FILES application.properties=src/main/resources/application.properties
//COMPILE_OPTIONS -parameters
//RUNTIME_OPTIONS --add-modules jdk.incubator.vector --enable-native-access=ALL-UNNAMED
