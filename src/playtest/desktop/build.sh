#!/usr/bin/env bash
# Assemble only the private driver. The consumer jars stay separate throughout.
set -euo pipefail
umask 077
base=$(cd "$(dirname "$0")/../../.." && pwd)
cd "$base"
src=src/playtest/desktop
out=$(realpath -m "${1:?new driver directory}")
loader=${LAZURIA:?built loader}
build=$loader/target/loader
deps=$loader/local/loader-deps
libs=${BABRIC_LIBS:?Babric libraries}
named=$build/game/client-named.jar
game=${WL_REFERENCE_JAR:?original client}
mkdir "$out"
cp build/{aero,aero-lwjgl}.jar "$out"
compile=(javac -proc:none --release 8 -Xlint:-options -encoding UTF-8)
"${compile[@]}" -cp "$deps/lwjgl-2.9.3.jar:$out/aero.jar:$out/aero-lwjgl.jar" \
    -d "$out/upload" "$src/UploadTrial.java"
"${compile[@]}" -cp "$deps/fabric-loader-0.19.3.jar" -d "$out/boot" "$src/KnotBoot.java"
"${compile[@]}" -cp "${CLASSIC_LIBS:?private ModLoader directory}/ml.jar:$game" -d "$out/mod" "$src/mod_AeroCheck.java"
jar cf "$out/entry.jar" -C "$out/mod" .
"${compile[@]}" -cp "$out/aero.jar:$CLASSIC_LIBS/ml.jar:$game" -d "$out/pack" "$src/mod_AeroPack.java"
cp "$out/aero.jar" "$out/aero-pack-test.jar"
jar uf "$out/aero-pack-test.jar" -C "$out/pack" .
"${compile[@]}" -cp "$named:$deps/lwjgl-2.9.3.jar:$out/aero.jar:$out/aero-lwjgl.jar" \
    -d "$out/classes" "$src/AeroClient.java" examples/Press.java
jar cf "$out/named.jar" -C "$out/classes" . -C examples models
remap=(java -cp "$build/classes/core:$build/classes/spi:$build/classes/launch:$deps/*" lazuria.core.mapping.RemapTool)
for ns in clientOfficial intermediary; do
    "${remap[@]}" --tiny "$deps/calamus-intermediary-gen2-b1.7.3-v2.jar" \
        "$deps/feather-gen2-b1.7.3+build.1-v2.jar" --from named --to "$ns" \
        --in "$out/named.jar" --out "$out/$ns.jar" --cp "$named"
done
"${remap[@]}" --tiny "$libs/intermediary-upstream-b1.7.3-v2.jar" --from clientOfficial --to intermediary \
    --in "$out/clientOfficial.jar" --out "$out/station.jar" --cp "$game"
(cd "$out" && sha256sum *.jar > SHA256SUMS)
