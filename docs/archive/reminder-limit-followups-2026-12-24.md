# Free reminder limit: finds of the review of 2026-12-24

**Статус:** Done

The owner said yes the same day, all three are fixed. They were there before the limit became one for every screen.

1. **A list that has only a repeat opens locked at the limit.** `ChecklistDetailViewModel.handleReminderClick` treats only `reminderAt` as "already has a reminder", not `repeatRule`. With five active reminders on tasks, the repeat of the list can be removed but not changed. Fix: count `repeatRule` too, red test first.
2. **The compare table of the paywall names 4 free lists**, the limit is 5 (`PaywallScreen.kt`, `free = "4"`; the fills row is a literal too). The text `paywall_v1_feature_unlimited_lists_body` is stale in the same way. Fix: take both numbers from Remote Config, as the reminder row does.
3. **The reminder row of the same table says "Recurring reminders"**, while the limit counts one-off reminders too. Fix: the label "Active reminders" in the three languages.
