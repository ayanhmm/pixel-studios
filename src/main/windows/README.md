# Starting on Windows

What `run.bat` and `start.bat` (in the app folder) use on Windows; a Mac uses `run.sh` alone (2026-12-24).

- `find-java.bat`: finds a JDK 21 or newer (JAVA_HOME, the PATH, the usual install folders) and puts its java.exe in `PS_JAVA`.
- `StudioBuilder.java`: builds the studio into `build/classes` when a source changed, as `run.sh` does. Java runs it straight from this source file, so it isn't part of the studio's own classes. A change to how `run.sh` builds goes here too.
