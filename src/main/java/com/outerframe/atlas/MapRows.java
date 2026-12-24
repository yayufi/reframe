package com.outerframe.atlas;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/** Read a bundled map table, preserving the caller's tab splitting rule. */
final class MapRows {
    /** Each line but {@code #} comments, split as {@code line.split("\t", limit)} does; closes {@code in}. */
    static void rows(InputStream in, int limit, Consumer<String[]> each) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (!line.startsWith("#")) {
                    each.accept(line.split("\t", limit));
                }
            }
        }
    }
}
