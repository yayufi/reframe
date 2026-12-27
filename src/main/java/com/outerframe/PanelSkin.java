package com.outerframe;

import java.awt.Rectangle;
import java.awt.TexturePaint;
import java.awt.image.BufferedImage;
import java.util.Random;

/** The stone behind the minimap, inventory and chat in Clear View and Modern Fixed-style. */
final class PanelSkin
{
    static final TexturePaint STONE = stone(0x493e33, 4);

    private PanelSkin() {}

    /** Generate the seamless stone texture once. */
    private static TexturePaint stone(int rgb, int contrast)
    {
        final int size = 64;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(31337L + rgb);
        int[][] cloud = new int[16][16];
        for (int[] row : cloud)
        {
            for (int j = 0; j < row.length; j++)
            {
                row[j] = random.nextInt(2 * contrast + 1) - contrast;
            }
        }
        for (int y = 0; y < size; y++)
        {
            int iy = y >> 2, fy = y & 3;
            for (int x = 0; x < size; x++)
            {
                int ix = x >> 2, fx = x & 3;
                int[] a = cloud[iy], b = cloud[(iy + 1) & 15];
                int u = a[ix] * (4 - fx) + a[(ix + 1) & 15] * fx;
                int v = b[ix] * (4 - fx) + b[(ix + 1) & 15] * fx;
                int shade = (u * (4 - fy) + v * fy) / 16 + random.nextInt(2 * contrast + 1) - contrast;
                if (random.nextInt(16) == 0)
                {
                    shade += random.nextBoolean() ? contrast : -contrast;
                }
                image.setRGB(x, y, rgb + shade * 0x010101);
            }
        }
        return new TexturePaint(image, new Rectangle(0, 0, size, size));
    }
}
