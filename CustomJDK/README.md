# Maxful client JDK

Build with `bash CustomJDK/build.sh /absolute/path/to/temurin-25` from the project root.
The local Linux x86-64 build uses Eclipse Temurin OpenJDK 25.0.5+8. Use a full JDK with
jlink runtime linking support or packaged modules and the Java source archive.

Select `CustomJDK/jdk/bin/java` for the client. Keep the launcher’s previous Java path
to switch back. The build leaves the launcher and system Java unchanged. Rebuild from
a patched upstream JDK for Java updates. The generated image stays local.

The build uses upstream HotSpot and jlink, includes javac, JNI headers and lib/src.zip,
and omits jlink and jpackage from the client image. Use your original JDK for packaging.
It generates a shared class archive for compact object headers. G1 can check
for idle collection after 30 seconds. Heap sizing uses the original ergonomic defaults.
Avoid setting Xms equal to Xmx if you want G1 to return unused heap. Launcher flags can override the defaults.

## Train the client image

The local build includes a Minecraft-trained shared class archive and pre-generated
method handles. To repeat training, launch your client on the same OpenJDK version with
`-XX:DumpLoadedClassList=/absolute/path/to/loaded.lst`, load a world and quit normally.
Move the existing image aside, then run

```bash
bash CustomJDK/build.sh /absolute/path/to/temurin-25 /absolute/path/to/loaded.lst
```

The script selects class names present in the new JDK image and Java method-handle
signatures for jlink and class data sharing. No game or mod bytecode is embedded.
Keep raw profiles local because they can contain file paths. Training increases the
archive size and can reduce class generation during startup. The profile is optional.
The recipe uses the upstream VM binary, without changes to HotSpot source.

## Compare memory

From this directory, set JAVA_HOME to the original JDK and run

```bash
classes=$(mktemp -d)
jdk/bin/javac -d "$classes" HeapProbe.java
"$JAVA_HOME/bin/java" -Xms32m -Xmx512m -cp "$classes" HeapProbe
jdk/bin/java -Xms32m -Xmx512m -cp "$classes" HeapProbe
```

This compares retained Java heap for small records. Actual process memory also includes
native allocations, graphics drivers, thread stacks and mapped files. Compare the same
Minecraft scene, mods, heap limits and time after loading for gameplay measurements.
