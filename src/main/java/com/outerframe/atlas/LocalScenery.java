package com.outerframe.atlas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import net.runelite.api.IndexedSprite;
import net.runelite.api.ObjectComposition;

/** Immutable render inputs. Client objects are never retained by the painter. */
final class LocalScenery {
    static final Color WALL = new Color(0xcccccc), DOOR = new Color(0xcc0000);
    static final class Definition {
        final int scene, element;
        final String name;
        final boolean door;

        Definition(ObjectComposition o) {
            scene = o.getMapSceneId();
            element = o.getMapIconId();
            name = o.getName();
            // In the classic key, interactable wall segments are red.
            boolean active = false;
            String[] actions = o.getActions();
            if (actions != null) {
                for (String action : actions) {
                    if (action != null && !action.isEmpty() && !"Hidden".equalsIgnoreCase(action)) {
                        active = true;
                        break;
                    }
                }
            }
            door = active;
        }
    }

    @RequiredArgsConstructor
    static final class Location {
        final int id, x, y, plane, type, direction;
    }

    // Packed position deltas in JS5 map locations. Each region uses its own
    // sorted definition list. Object positions are y, x, plane (low to high).
    static int smart(ByteBuffer b) {
        return b.get(b.position()) >= 0 ? b.get() : b.getShort() & 0x7fff;
    }

    static Map<Integer, List<Location>> decode(byte[] raw) {
        var chunks = new HashMap<Integer, List<Location>>();
        var b = ByteBuffer.wrap(raw);
        int id = -1;
        for (;;) {
            int change = 0, next;
            do {
                next = smart(b);
                change = Math.addExact(change, next);
            } while (next == 32767);
            if (change == 0) {
                return chunks;
            }
            id = Math.addExact(id, change);
            int position = 0, delta;
            while ((delta = smart(b)) != 0) {
                position += delta - 1;
                if (position >= 4 * 64 * 64) {
                    throw new IllegalArgumentException("Invalid object position");
                }
                int properties = b.get() & 255;
                int x = (position >> 6) & 63;
                int y = position & 63;
                var p = new Location(id, x, y, position >> 12, properties >> 2, properties & 3);
                chunks.computeIfAbsent((x >> 3) * 8 + (y >> 3), k -> new ArrayList<>()).add(p);
            }
        }
    }

    static Map<Integer, BufferedImage> snapshot(IndexedSprite[] sprites) {
        var copied = new HashMap<Integer, BufferedImage>();
        for (int i = 0; i < sprites.length; i++) {
            IndexedSprite s = sprites[i];
            if (s == null || s.getWidth() <= 0 || s.getHeight() <= 0) {
                continue;
            }
            int w = Math.max(s.getOriginalWidth(), s.getOffsetX() + s.getWidth());
            int h = Math.max(s.getOriginalHeight(), s.getOffsetY() + s.getHeight());
            if (w <= 0 || h <= 0 || w > 256 || h > 256) {
                continue;
            }
            BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            byte[] src = s.getPixels();
            int[] palette = s.getPalette();
            for (int y = 0; y < s.getHeight(); y++) {
                for (int x = 0; x < s.getWidth(); x++) {
                    int entry = src[y * s.getWidth() + x] & 255;
                    if (entry > 0 && entry < palette.length) {
                        image.setRGB(x + s.getOffsetX(), y + s.getOffsetY(), 0xff000000 | palette[entry]);
                    }
                }
            }
            copied.put(i, image);
        }
        return copied;
    }

    static boolean draws(Location p, int floor, LocalTerrain.Region ground) {
        int lift = (ground.settings(p.x, p.y, 1) & 2) != 0 ? 1 : 0;
        if (p.plane == floor + lift) {
            return (ground.settings(p.x, p.y, floor) & 24) == 0;
        }
        return floor < 3 && p.plane == floor + lift + 1
            && (ground.settings(p.x, p.y, floor + 1) & 8) != 0;
    }

    static void draw(Graphics2D g, Location p, Definition def, Map<Integer, BufferedImage> sprites,
                     int x, int y, int size, boolean decorations) {
        if (def.scene >= 0) {
            if (decorations && (p.type < 4 || p.type == 9 || p.type == 10 || p.type == 11 || p.type == 22)) {
                var sprite = sprites.get(def.scene);
                if (sprite != null) {
                    int extent = size * 2 + (def.scene == 46 || def.scene == 52 ? 1 : 0);
                    g.drawImage(sprite, x, y, extent, extent, null);
                }
            }
            return;
        }
        if (decorations || p.type > 3 && p.type != 9) {
            return;
        }
        int r = p.direction;
        int weight = Math.max(1, size / 4);
        int last = size - weight;
        g.setColor(def.door ? DOOR : WALL);
        switch (p.type) {
            case 0:
            case 2:
                for (int i = 0; i <= (p.type == 2 ? 1 : 0); i++) {
                    int side = (r + i) & 3;
                    if (side % 2 == 0) {
                        g.fillRect(x + (side == 2 ? last : 0), y, weight, size);
                    } else {
                        g.fillRect(x, y + (side == 3 ? last : 0), size, weight);
                    }
                }
                break;
            case 3:
                g.fillRect(x + (r == 1 || r == 2 ? last : 0), y + (r >= 2 ? last : 0), weight, weight);
                break;
            case 9:
                for (int i = 0; i < size; i += weight) {
                    g.fillRect(x + i, y + ((r & 1) == 0 ? last - i : i), weight, weight);
                }
                break;
            default:
                break;
        }
    }
}
