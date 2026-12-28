package com.outerframe;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/** Fixed-size, read-only shadow shared by the game canvas and the restore button. */
final class FrameShadow
{
    private static final int R = 32;
    private static final int MID = 2 * R;
    private static final int SIZE = 4 * R + 1;
    private static final BufferedImage TILE = tile();
    private static final Map<Color, BufferedImage> SOLID = backgrounds();

    private FrameShadow() {}

    // The first shadow is always on a flat margin. Pre-blend it once for each theme.
    private static Map<Color, BufferedImage> backgrounds()
    {
        Map<Color, BufferedImage> result = new HashMap<>();
        for (OuterFrameConfig.Background bg : OuterFrameConfig.Background.values())
        {
            if (Color.BLACK.equals(bg.color))
            {
                continue;
            }
            BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            try
            {
                g.drawImage(TILE, 0, 0, bg.color, null);
            }
            finally
            {
                g.dispose();
            }
            result.put(bg.color, image);
        }
        return Map.copyOf(result);
    }

    // A blurred rectangle is the product of independent horizontal and vertical coverage.
    // Sample the two soft edges just once, independent of the canvas size or game scale.
    private static BufferedImage tile()
    {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB_PRE);
        double[] near = coverage(2, 4);
        double[] far = coverage(1, 10);
        for (int y = 0; y < SIZE; y++)
        {
            for (int x = 0; x < SIZE; x++)
            {
                double contact = (136.0 / 255) * near[x] * near[Math.max(0, y - 4)];
                double ambient = (51.0 / 255) * far[x] * far[Math.max(0, y - 7)];
                int opacity = (int) Math.round(255 * (contact + (1 - contact) * ambient));
                image.setRGB(x, y, opacity << 24);
            }
        }
        return image;
    }

    private static double[] coverage(int spread, int sigma)
    {
        double[] weights = new double[SIZE];
        double total = 0;
        for (int i = -R; i <= R; i++)
        {
            double weight = Math.exp(-0.5 * i * i / (sigma * sigma));
            total += weight;
            for (int p = R - spread; p < SIZE - R + spread; p++)
            {
                if (p + i >= 0 && p + i < SIZE) weights[p + i] += weight;
            }
        }
        for (int i = 0; i < SIZE; i++) weights[i] /= total;
        return weights;
    }

    /** Keep the corners at native size. Stretch only the middle pixel of each straight run. */
    static void paint(Graphics2D g, int x, int y, int w, int h, Color background, boolean blend)
    {
        BufferedImage tile = blend ? TILE : SOLID.getOrDefault(background, TILE);
        int right = x + w, bottom = y + h;
        int dx = Math.min(R, w / 2), dy = Math.min(R, h / 2);
        for (int i = 0; i < 2; i++)
        {
            int u = i == 0 ? 0 : SIZE - R;
            int top = i == 0 ? y - R : bottom;
            int left = i == 0 ? x - R : right;
            // Top and bottom include both outside corners.
            g.drawImage(tile, x - R, top, x + dx, top + R, 0, u, R + dx, u + R, null);
            g.drawImage(tile, x + dx, top, right - dx, top + R, MID, u, MID + 1, u + R, null);
            g.drawImage(tile, right - dx, top, right + R, top + R, SIZE - R - dx, u, SIZE, u + R, null);
            // The sides start and end flush with the game. Never draw over its contents.
            g.drawImage(tile, left, y, left + R, y + dy, u, R, u + R, R + dy, null);
            g.drawImage(tile, left, y + dy, left + R, bottom - dy, u, MID, u + R, MID + 1, null);
            g.drawImage(tile, left, bottom - dy, left + R, bottom, u, SIZE - R - dy, u + R, SIZE - R, null);
        }
    }
}
