package dev.bennett.codexmeter;

import java.util.Locale;

/** Pure: whether a new sign-in is the account that was signed in before. */
final class SignInAccount {
    enum Change {
        /** No earlier sign-in, or the same account: keep its numbers and history. */
        SAME,
        /** Another account: forget the old one's numbers, email and history. */
        DIFFERENT,
        /** Neither sign-in says which account it is: forget the last reading, keep history. */
        UNKNOWN
    }

    private SignInAccount() {
    }

    /** {@link ProviderClient#API_KEY_ACCOUNT}: a pasted key, which names no account. */
    private static final String API_KEY = "api_key";

    static Change compare(AuthTokens before, AuthTokens after) {
        if (before == null || after == null) return Change.SAME;
        if (API_KEY.equals(clean(before.accountId)) && API_KEY.equals(clean(after.accountId))) {
            // Two pasted keys: the key itself is the only thing that tells accounts apart.
            return clean(before.accessToken).equals(clean(after.accessToken))
                    ? Change.SAME : Change.DIFFERENT;
        }
        String beforeId = clean(before.accountId);
        String afterId = clean(after.accountId);
        if (!beforeId.isEmpty() && !afterId.isEmpty()) {
            return beforeId.equals(afterId) ? Change.SAME : Change.DIFFERENT;
        }
        String beforeEmail = clean(before.email).toLowerCase(Locale.ROOT);
        String afterEmail = clean(after.email).toLowerCase(Locale.ROOT);
        if (!beforeEmail.isEmpty() && !afterEmail.isEmpty()) {
            return beforeEmail.equals(afterEmail) ? Change.SAME : Change.DIFFERENT;
        }
        return Change.UNKNOWN;
    }

    /**
     * A stable name for the account these tokens belong to, for telling saved accounts apart:
     * the account id, else the email, else (a pasted key) a fingerprint of the key. Empty when
     * nothing identifies it. Follows {@link #compare}: two sign-ins it calls SAME get one key.
     */
    static String key(AuthTokens tokens) {
        if (tokens == null) return "";
        String id = clean(tokens.accountId);
        if (API_KEY.equals(id)) {
            return tokens.accessToken.isEmpty() ? "" : "key:" + fingerprint(tokens.accessToken);
        }
        if (!id.isEmpty()) return "id:" + id;
        String email = clean(tokens.email).toLowerCase(Locale.ROOT);
        if (!email.isEmpty()) return "email:" + email;
        return "";
    }

    /** The last four characters of a pasted key, for "API key ending 1a2b". */
    static String keyEnding(AuthTokens tokens) {
        String key = tokens == null ? "" : clean(tokens.accessToken);
        return key.length() <= 4 ? "" : key.substring(key.length() - 4);
    }

    private static String fingerprint(String secret) {
        try {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(secret.trim().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < 8; i++) out.append(String.format(Locale.ROOT, "%02x", hash[i]));
            return out.toString();
        } catch (java.security.NoSuchAlgorithmException impossible) {
            return Integer.toHexString(secret.trim().hashCode());
        }
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }
}
