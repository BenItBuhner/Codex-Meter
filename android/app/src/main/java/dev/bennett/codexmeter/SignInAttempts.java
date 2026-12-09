package dev.bennett.codexmeter;

final class SignInAttempts {
    enum State { RUNNING, CANCELLED, FINISHED }

    static final class Attempt {
        final UsageProvider provider;
        private volatile State state = State.RUNNING;

        Attempt(UsageProvider provider) {
            this.provider = provider;
        }

        State state() {
            return state;
        }
    }

    private Attempt current;

    synchronized Attempt begin(UsageProvider provider) {
        if (current != null) return null;
        current = new Attempt(provider);
        return current;
    }

    synchronized Attempt current() {
        return current;
    }

    synchronized void cancel() {
        if (current != null) {
            current.state = State.CANCELLED;
            current = null;
        }
    }

    synchronized boolean finish(Attempt own) {
        if (own != null && own != current) return false;
        if (current != null && current.state == State.RUNNING) current.state = State.FINISHED;
        current = null;
        return true;
    }

    synchronized boolean shouldStop(Attempt own) {
        return own == null ? current == null : own.state != State.RUNNING || own != current;
    }

    synchronized boolean superseded(Attempt own) {
        return own != null && own != current;
    }
}
