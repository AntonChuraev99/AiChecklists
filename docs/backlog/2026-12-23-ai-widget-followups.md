# AI widget: what is left after the first version

**Status:** open · **Created:** 2026-12-23 · **Spec:** `docs/designs/ai-widget-2026-12-23/FEATURE_SPEC.md`

## Decide before the release

1. **The launcher's widget list has no AI kind** on Android 9+ (`hide_from_picker` in `desk_widget_ai_info.xml`). It goes to the phone's screen only from Gisti. Showing it costs one flag; then a person with no AI widget yet must get a clear way to make one from `WidgetConfigActivity`. On Android 7-8.1 it is listed already.
2. **The Hindi strings** need a native speaker.

## Found by the review of 2026-12-23, not fixed

3. **Undo right after Keep** (`DeskAiStudioController.onKeepUndone`): if another widget came back into the draft in the same moment, the tile is removed and its widget is not returned; only a line in the log. There is no place for two drafts in the model. The simplest way out: no Undo while the place is taken (`DeskViewModel`).
4. **Keep after a killed process**: if the process dies between creating the list and saving the draft, a second Keep makes a second equal list.
5. **A failed read of the draft store** counts as an empty draft (`DeskAiDraftStoreImpl`), and the next write drops the id of a paid request.
6. **The date dialog closes when the phone is turned.** The draft stays.
7. **A widget placed by the build of 2026-12-23 before the fix** that already shows another list than its tile does not mend itself: change the list of the tile once more, or place the widget again.

## Seen on the Pixel 9 on 2026-12-24, not fixed

8. **The price comes late on the first opening**: the sheet opens without "20 credits", the line appears about two seconds later and pushes the sheet up, and the button works in between. The price is requested only when the sheet opens (`DeskAiStudioController.open`, `DeskAiPrice`).
9. **White corners under the panel of the draft** on the cream ground.
10. **Empty drawings in "Change"**: with no data the small pictures of the objects show only the pot or the basket.
11. **The words stay in the field** after a cancelled change came back finished, though the change is already applied.
12. **Phone on its side with the keyboard open**: "Rebuild" is below the visible part; the panel scrolls to it.

## Not in the first version

Dictation in the description, "To the phone's screen" right after Keep, "The widget is ready" on other screens.
