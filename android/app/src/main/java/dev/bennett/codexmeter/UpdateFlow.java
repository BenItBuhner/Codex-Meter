package dev.bennett.codexmeter;

final class UpdateFlow {
    enum Phase { IDLE, CHECKING, AWAITING_PERMISSION, INSTALLING }

    private Phase phase = Phase.IDLE;
    private boolean autoInstall;

    Phase phase() {
        return this.phase;
    }

    boolean busy() {
        return this.phase == Phase.CHECKING || this.phase == Phase.INSTALLING;
    }

    boolean check() {
        return move(Phase.IDLE, Phase.CHECKING);
    }

    boolean checked() {
        return move(Phase.CHECKING, Phase.IDLE);
    }

    boolean askPermission() {
        return move(Phase.IDLE, Phase.AWAITING_PERMISSION);
    }

    boolean permissionDeclined() {
        return move(Phase.AWAITING_PERMISSION, Phase.IDLE);
    }

    boolean returnedWithPermission(boolean canInstall) {
        return canInstall && move(Phase.AWAITING_PERMISSION, Phase.IDLE);
    }

    boolean install() {
        return move(Phase.IDLE, Phase.INSTALLING);
    }

    boolean installed() {
        return move(Phase.INSTALLING, Phase.IDLE);
    }

    void requestAutoInstall(boolean value) {
        this.autoInstall = value;
    }

    boolean takeAutoInstall() {
        boolean value = this.autoInstall;
        this.autoInstall = false;
        return value;
    }

    private boolean move(Phase from, Phase to) {
        if (this.phase != from) {
            return false;
        }
        this.phase = to;
        return true;
    }
}
