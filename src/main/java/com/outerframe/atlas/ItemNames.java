package com.outerframe.atlas;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import javax.swing.*;
import lombok.*;
import net.runelite.client.callback.*;
import net.runelite.client.game.*;

/** Resolve item names for route requirements on the client thread. */
@RequiredArgsConstructor
final class ItemNames implements IntFunction<String> {
    final ClientThread clientThread;
    final ItemManager itemManager;
    final Map<Integer, String> names = new ConcurrentHashMap<>();
    final Map<Integer, Long> looked = new ConcurrentHashMap<>();
    static final long RETRY_MS = 30_000;

    public String apply(int id) {
        String name = names.get(id);
        return name != null || !looked.containsKey(id) ? name : "Item " + id;
    }

    /** Client thread. */
    String lookUp(int id) {
        try {
            var item = itemManager.getItemComposition(id);
            String name = item == null ? null : item.getName();
            return name == null || name.isEmpty() || "null".equals(name) ? null : name;
        } catch (RuntimeException e) {
            return null;
        }
    }

    boolean wanted(int id, long now) {
        Long at = looked.get(id);
        return !names.containsKey(id) && (at == null || now - at >= RETRY_MS);
    }

    public void resolve(Collection<Integer> ids, Runnable done) {
        // Previews run without a client.
        long now = System.currentTimeMillis();
        if (clientThread == null || ids.stream().noneMatch(id -> wanted(id, now))) {
            return;
        }
        clientThread.invoke(() -> {
            long at = System.currentTimeMillis();
            for (int id : ids) {
                if (!wanted(id, at)) {
                    continue;
                }
                String name = names.containsKey(id) ? null : lookUp(id);
                if (name != null) {
                    names.put(id, name);
                }
                looked.put(id, at);
            }
            SwingUtilities.invokeLater(done);
        });
    }
}
