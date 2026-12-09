package dev.bennett.codexmeter;

import java.util.List;

interface ProviderBar {
    void update(List<UsageProvider> enabled, UsageProvider current, boolean withPriority, boolean onPriority);
}
