package models;


public final class ChampionshipPoints {
    private static final int[] SCALE = {0, 25, 18, 15, 12, 10, 8, 6, 4, 2, 1};

    private ChampionshipPoints() {}

    public static int forResult(ResultStatus status, Integer place) {
        if (status != ResultStatus.CLASSIFIED || place == null || place < 1 || place >= SCALE.length) return 0;
        return SCALE[place];
    }
}
