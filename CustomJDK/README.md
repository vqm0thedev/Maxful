# Maxful client JDK

Build with `bash CustomJDK/build.sh /absolute/path/to/temurin-25` from the project root.
The local Linux x86-64 build uses Eclipse Temurin OpenJDK 25.0.5+8. Use a full JDK with
jlink runtime linking support or packaged modules and the Java source archive.

Select `CustomJDK/jdk/bin/java` for the client. Keep the launcher’s previous Java path
to switch back. The build leaves the launcher and system Java unchanged. Rebuild from
a patched upstream JDK for Java updates. The generated image stays local.

The build uses upstream HotSpot and jlink, includes javac, JNI headers and lib/src.zip,
and omits jlink and jpackage from the client image. Use your original JDK for packaging.
It generates a shared class archive for compact object headers. String deduplication
trades some CPU time for fewer duplicate string arrays. G1 can check for idle collection
after 30 seconds and uses a 20–40% free heap target when resizing. Avoid setting Xms
equal to Xmx if you want G1 to return unused heap. Launcher flags can override the defaults.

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
