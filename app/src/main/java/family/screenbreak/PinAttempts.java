package family.screenbreak;

final class PinAttempts {
    static final int LIMIT = 5;
    static final long COOLDOWN_MS = 60000;
    enum Result { ACCEPTED, REJECTED, COOLDOWN, STANDBY }

    static Result evaluate(boolean matches, int previous, boolean standby, boolean cooling) {
        if (cooling) return Result.COOLDOWN;
        if (matches) return Result.ACCEPTED;
        if (previous + 1 < LIMIT) return Result.REJECTED;
        return standby ? Result.STANDBY : Result.COOLDOWN;
    }
}
