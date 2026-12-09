public enum Direction {
    NORTH(-1, 0, "↑"), EAST(0, 1, "→"), SOUTH(1, 0, "↓"), WEST(0, -1, "←");
    public final int dr, dc;
    public final String sign;
    Direction(int dr, int dc, String sign) { this.dr = dr; this.dc = dc; this.sign = sign; }
    public Direction left() { return values()[(ordinal() + 3) % 4]; }
    public Direction right() { return values()[(ordinal() + 1) % 4]; }
}
