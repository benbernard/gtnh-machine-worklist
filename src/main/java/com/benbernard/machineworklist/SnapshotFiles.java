package com.benbernard.machineworklist;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import com.google.common.net.HostAndPort;

final class SnapshotFiles {

    private static final int DEFAULT_PORT = 25565;
    final Path canonical;
    private final Set<Path> aliases;

    private SnapshotFiles(Path canonical, Set<Path> aliases) {
        this.canonical = canonical;
        this.aliases = aliases;
    }

    static SnapshotFiles local(Path directory, String folder) {
        return new SnapshotFiles(file(directory, "local:" + folder), java.util.Collections.emptySet());
    }

    static SnapshotFiles server(Path directory, InetSocketAddress endpoint) {
        String previous = endpoint.getHostString() + ":" + endpoint.getPort();
        return server(directory, HostAndPort.fromParts(endpoint.getHostString(), endpoint.getPort()), previous);
    }

    static SnapshotFiles server(Path directory, String raw) {
        return server(
            directory,
            HostAndPort.fromString(raw.trim())
                .withDefaultPort(DEFAULT_PORT),
            raw);
    }

    private static SnapshotFiles server(Path directory, HostAndPort address, String previous) {
        String original = address.getHostText();
        String host = original.toLowerCase(Locale.ROOT);
        if (host.indexOf(':') < 0) host = java.net.IDN.toASCII(host);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        Path canonical = file(directory, "server:" + HostAndPort.fromParts(host, address.getPort()));
        Set<Path> aliases = new LinkedHashSet<>();
        aliases.add(file(directory, "server:" + previous));
        aliases.add(file(directory, "server:" + original + ":" + address.getPort()));
        if (address.getPort() == DEFAULT_PORT) {
            aliases.add(file(directory, "server:" + original));
            aliases.add(file(directory, "server:" + host));
        }
        aliases.remove(canonical);
        return new SnapshotFiles(canonical, aliases);
    }

    Path source() throws IOException {
        if (Files.exists(canonical)) return canonical;
        Path legacy = null;
        for (Path alias : aliases) {
            if (!Files.exists(alias)) continue;
            if (legacy != null) throw new IOException("More than one legacy file describes this server");
            legacy = alias;
        }
        return legacy == null ? canonical : legacy;
    }

    private static Path file(Path directory, String key) {
        String name = WorklistPosition.file(directory, key)
            .getFileName()
            .toString();
        return directory.resolve(name.replace(".properties", ".nbt"));
    }
}
