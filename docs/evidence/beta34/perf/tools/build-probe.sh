set -e
cd ~/gtnh-b34-perf/probe; G=~/gtnh-worklist-test/gradle-home/caches; R=~/gtnh-worklist-test/build/mod/build/rfg
A=$(find $G/modules-2 -name "asm-9.8.jar" -o -name "asm-commons-9.8.jar" -o -name "asm-tree-9.8.jar" | tr "\n" ":")
DEP=$(find $G/modules-2 -name "NotEnoughItems-2.8.44-GTNH-dev.jar" -o -name "CodeChicken*-dev.jar" -o -name "lwjgl-2*.jar" -o -name "log4j-api-2*.jar" -o -name "guava-1[57]*.jar" | tr "\n" ":")
rm -rf probe-classes; mkdir -p probe-classes remap-classes
javac -nowarn --release 8 -proc:none -cp "$R/recompiled_minecraft-1.7.10.jar:$DEP:jars/machineworklist-0.1.0-beta.33.jar:jars/gson.jar" -d probe-classes src/probe/com/benbernard/machineworklist/SafetyProbe.java
javac -cp "$A" -d remap-classes src/remap/Remap.java
M=$G/minecraft/de/oceanlabs/mcp/mcp_stable/12
java -cp "$A:remap-classes" Remap $R/srg_merged_minecraft.jar methods.csv fields.csv probe-classes jars/perfprobe.jar | sort -u
