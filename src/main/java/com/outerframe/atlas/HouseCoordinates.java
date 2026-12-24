package com.outerframe.atlas;

/** Translate the player-owned house square to the western edge of the surface map. */
final class HouseCoordinates {
    static final int X = 12800, Y = 12800, SIZE = 104;
    static final int DRAWN_X = 896, DRAWN_Y = 3000;

    static boolean contains(int x, int y) {
        return x >= X && x < X + SIZE && y >= Y && y < Y + SIZE;
    }
}
