package dev.bennett.codexmeter;

final class DesignIds {
    private DesignIds() {}

    static final String CLASSIC = "classic";
    static final String ONE_UI_9 = "one_ui_9";
    static final String ONE_UI_9_5 = "one_ui_9_5";
    static final String LIQUID_GLASS = "liquid_glass";
    static final String LIQUID_GLASS_IOS_26 = "liquid_glass_ios_26";
    static final String LIQUID_GLASS_IOS_27 = "liquid_glass_ios_27";
    static final String MATERIAL_3_EXPRESSIVE = "material_3_expressive";
    static final int ONE_UI_9_VERSION = 90000;
    static final int ONE_UI_9_5_VERSION = 90500;

    static String normalize(String saved, boolean legacyOneUi9) {
        return normalize(saved, legacyOneUi9, true);
    }

    static String normalize(String saved, boolean legacyOneUi9, boolean oneUi95Available) {
        if (saved != null) {
            switch (saved) {
                case ONE_UI_9_5:
                    return oneUi95Available ? ONE_UI_9_5 : ONE_UI_9;
                case CLASSIC:
                case ONE_UI_9:
                case LIQUID_GLASS:
                case MATERIAL_3_EXPRESSIVE:
                    return saved;
                case LIQUID_GLASS_IOS_26:
                case LIQUID_GLASS_IOS_27:
                    return LIQUID_GLASS;
                default:
                    break;
            }
        }
        return legacyOneUi9 ? ONE_UI_9 : CLASSIC;
    }

    static String forSave(String choice) {
        return normalize(choice, false);
    }

    static String forSave(String choice, boolean oneUi95Available) {
        return normalize(choice, false, oneUi95Available);
    }

    /** The Design picker's entry: Liquid Glass shows as its own two designs, iOS 26.4 and iOS 27. The saved
     *  design stays "liquid_glass" with the look in glass_ios_version, so nobody's saved choice changes. */
    static String pickerId(String design, String glassVersion) {
        if (!isLiquidGlass(design)) {
            return design;
        }
        return "ios27".equals(glassVersion) ? LIQUID_GLASS_IOS_27 : LIQUID_GLASS_IOS_26;
    }

    /** The glass look a picker entry asks for ("ios26.4" / "ios27"), or null for a design that isn't glass */
    static String glassVersionFor(String choice) {
        if (LIQUID_GLASS_IOS_27.equals(choice)) {
            return "ios27";
        }
        return isLiquidGlass(choice) ? "ios26.4" : null;
    }

    static String pickerLabel(String pickerId) {
        if (LIQUID_GLASS_IOS_27.equals(pickerId)) {
            return "iOS 27";
        }
        if (isLiquidGlass(pickerId)) {
            return "iOS 26.4";
        }
        return label(pickerId);
    }

    static boolean isLiquidGlass(String id) {
        return LIQUID_GLASS.equals(id) || LIQUID_GLASS_IOS_26.equals(id)
                || LIQUID_GLASS_IOS_27.equals(id);
    }

    static boolean isOneUi9Family(String id) {
        return ONE_UI_9.equals(id) || ONE_UI_9_5.equals(id);
    }

    static boolean isMaterialExpressive(String id) {
        return MATERIAL_3_EXPRESSIVE.equals(id);
    }

    static String suggestFor(String manufacturer, String brand, int oneUiVersion) {
        return suggestFor(manufacturer, brand, oneUiVersion, true);
    }

    static String suggestFor(String manufacturer, String brand, int oneUiVersion,
            boolean oneUi95Available) {
        if (is("samsung", manufacturer) || is("samsung", brand)) {
            if (oneUi95Available && oneUiVersion >= ONE_UI_9_5_VERSION) {
                return ONE_UI_9_5;
            }
            return oneUiVersion >= ONE_UI_9_VERSION ? ONE_UI_9 : CLASSIC;
        }
        if (known(manufacturer) || known(brand)) {
            return MATERIAL_3_EXPRESSIVE;
        }
        return null;
    }

    private static boolean known(String value) {
        return value != null && !value.trim().isEmpty() && !is("unknown", value);
    }

    private static boolean is(String want, String value) {
        return value != null && want.equalsIgnoreCase(value.trim());
    }

    static String label(String id) {
        switch (normalize(id, false)) {
            case ONE_UI_9:
                return "One UI 9";
            case ONE_UI_9_5:
                return "One UI 9.5";
            case LIQUID_GLASS:
                return "Liquid Glass";
            case MATERIAL_3_EXPRESSIVE:
                return "Material 3 Expressive";
            default:
                return "One UI 8.5";
        }
    }
}
