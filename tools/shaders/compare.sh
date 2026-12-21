#!/bin/sh
# Compares Core's own shader files with the game's: sh tools/shaders/compare.sh <folder with versions/<version>/client.jar> [part of "version path"]
# Draws off the screen. JAVA_HOME: a Java 8. Uses the LWJGL that ForgeGradle has already put in the Gradle cache.
cd "$(dirname "$0")/../.." || exit 1
lib=$(find "$HOME/.gradle/caches/modules-2/files-2.1/org.lwjgl.lwjgl/lwjgl/2.9.4-nightly-20150209" -name 'lwjgl-2.9.4-nightly-20150209.jar' | head -1)
out=build/tmp/shader-compare
mkdir -p "$out"
home=$HOME
sep=:
if command -v cygpath > /dev/null; then
    lib=$(cygpath -m "$lib")
    home=$(cygpath -m "$HOME")
    sep=';'
    export MSYS2_ARG_CONV_EXCL='*'
fi
"$JAVA_HOME/bin/javac" -encoding UTF-8 -d "$out" -cp "$lib" tools/shaders/ShaderCompare.java || exit 1
"$JAVA_HOME/bin/java" -Djava.library.path="$home/.gradle/caches/minecraft/net/minecraft/natives/1.12.2" -cp "$out$sep$lib" ShaderCompare "$1" src/main/resources/assets/backportcore/shader_files "$2"
