package dev.bennett.codexmeter;

final class SignInFlow {
    enum Phase { IDLE, WAITING_FOR_SERVICE, CONNECTING, CONNECTED }

    enum Event {
        RESUME_PENDING,
        SERVICE_STARTED,
        SERVICE_FAILED_TO_START,
        SERVICE_SUCCEEDED,
        SERVICE_FAILED,
        CANCELLED,
        CONNECT,
        CONNECT_SUCCEEDED,
        CONNECT_FAILED,
    }

    private Phase phase = Phase.IDLE;

    Phase phase() {
        return phase;
    }

    boolean waitingForService() {
        return phase == Phase.WAITING_FOR_SERVICE;
    }

    boolean connecting() {
        return phase == Phase.CONNECTING;
    }

    boolean on(Event event) {
        Phase next = next(phase, event);
        if (next == null) return false;
        phase = next;
        return true;
    }

    private static Phase next(Phase phase, Event event) {
        if (phase == Phase.CONNECTED) return null;
        switch (event) {
            case RESUME_PENDING:
                return phase == Phase.IDLE ? Phase.WAITING_FOR_SERVICE : null;
            case SERVICE_STARTED:
                return phase == Phase.CONNECTING ? null : Phase.WAITING_FOR_SERVICE;
            case SERVICE_FAILED_TO_START:
            case CANCELLED:
                return phase == Phase.CONNECTING ? null : Phase.IDLE;
            case SERVICE_SUCCEEDED:
            case CONNECT_SUCCEEDED:
                return event == Event.CONNECT_SUCCEEDED && phase != Phase.CONNECTING ? null : Phase.CONNECTED;
            case SERVICE_FAILED:
                return phase == Phase.CONNECTING ? Phase.CONNECTING : Phase.IDLE;
            case CONNECT:
                return phase == Phase.CONNECTING ? null : Phase.CONNECTING;
            case CONNECT_FAILED:
                return phase == Phase.CONNECTING ? Phase.IDLE : null;
            default:
                return null;
        }
    }
}
