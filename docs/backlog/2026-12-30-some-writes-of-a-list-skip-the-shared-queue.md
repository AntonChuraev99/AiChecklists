# Some writes of a list skip the shared queue

**Статус:** Planned
**Severity:** medium

A task's list is stored as one row, so a write reads all of it and puts it back whole. Two such writes at once keep only
one change. Since 2026-12-30 ticks, the task sheet and the project screen go one after another through `FillWrites`
(`feature/home`, `presentation/itemsheet/FillWrites.kt`). The rest still write past it:

- `TodayViewModel`: "In 1 hour", "Today", quick add;
- adding and moving a task in `InboxViewModel`, `ItemDueWrites`, `TaskDropper`, `EveningController`, `ProjectMenuWriter`;
- `FillDetailViewModel`, `AddToChecklistPickerViewModel`, `DeskViewModel.deleteLandedItem`;
- `ReminderCoordinator` and the handlers of the notification buttons.

On the project screen moving, reordering, folders and undoing a deletion wait for their turn, but write the list the screen
holds, not the stored one.

What a person would see: a tick made in the same moment as one of these comes back unticked. Not reported by anyone.

## What to do

One atomic `editFill(fillId) { fill -> ... }` in `ChecklistRepository`: read and write inside one transaction. Then
`FillWrites` can go, and the callers above move to it one by one.
