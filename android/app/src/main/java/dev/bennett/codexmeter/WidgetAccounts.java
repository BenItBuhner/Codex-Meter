package dev.bennett.codexmeter;

import java.util.Collection;
import org.json.JSONException;
import org.json.JSONObject;

public final class WidgetAccounts {
    public static final String SAME_AS_APP = "";
    public static final String ALL = "all";
    public static final String ACTIVE = "active";

    private WidgetAccounts() {
    }

    public static String memberId(String backendId, String accountKey) {
        return backendId + "|" + accountKey;
    }

    public static String choice(String stored, String familyId) {
        if (stored == null || stored.trim().isEmpty() || familyId == null) return SAME_AS_APP;
        try {
            return new JSONObject(stored).optString(familyId, SAME_AS_APP);
        } catch (JSONException broken) {
            return SAME_AS_APP;
        }
    }

    public static String with(String stored, String familyId, String choice) {
        JSONObject map;
        try {
            map = stored == null || stored.trim().isEmpty() ? new JSONObject()
                    : new JSONObject(stored);
        } catch (JSONException broken) {
            map = new JSONObject();
        }
        if (choice == null || choice.isEmpty()) {
            map.remove(familyId);
        } else {
            try {
                map.put(familyId, choice);
            } catch (JSONException impossible) {
                return stored == null ? "" : stored;
            }
        }
        return map.length() == 0 ? "" : map.toString();
    }

    public static String resolve(String choice, Collection<String> memberIds, boolean appShowsAll) {
        int count = memberIds == null ? 0 : memberIds.size();
        if (count < 2) return ACTIVE;
        if (ALL.equals(choice)) return ALL;
        if (choice != null && !choice.isEmpty() && memberIds.contains(choice)) return choice;
        return appShowsAll ? ALL : ACTIVE;
    }

    public static boolean offersChoice(Collection<String> memberIds) {
        return memberIds != null && memberIds.size() >= 2;
    }
}
