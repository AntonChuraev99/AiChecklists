# Web (React) — product events the new app does not send yet

**Status:** open · found 2026-12-24 while closing the gallery funnel · task doc:
[`web-react-migration-2026-11-04`](../active/web-react-migration-2026-11-04.md)

The app sends most product events from its ViewModels. The React app does not use them: it calls the
`:shared` facade (`GistiWebStore`), so an event exists on the web only if shared code or the facade
sends it. Done: `screen_view`, `checklist_created` (manual, template, AI, gallery), the gallery
funnel with `utm_*`, `ai_chat_opened`, the chat controller's events and sign-in.

The list comes from a code search; each web branch was not walked by hand.

## Before the rollout

Without these two the web shows neither the AI funnel nor the upgrade funnel.

| Events | Sent in the app by |
|---|---|
| `analyze` started / completed / failed | `AnalyzeViewModel`, `AnalysisJobProcessorImpl`, `AnalyzeResultPreviewViewModel` |
| Paywall shown / closed, the web "install the app" events | `PaywallRoute`, `PaywallViewModel` (on the web: `UpgradeDialog`) |

## After it

| Events | Sent in the app by |
|---|---|
| Checklist limit hit, recurring limit hit | `CreateChecklistViewModel`, `ChecklistDetailViewModel` |
| `first_ai_checklist_created` and the activation mark after a manual or AI create | `ActivationCoordinator` (shared; the facade does not call it there) |
| Fill created / completed, default fill updated | `ItemCheckWriter`, `ChecklistDetailViewModel`, `FillDetailViewModel` |
| Checklist deleted | `ChecklistDetailViewModel`, `InboxViewModel` |
| Item added / deleted / undo / text edited | `ChecklistDetailViewModel`, `ItemSheetController` |
| Reminder set / removed, repeat set / cancelled | `ChecklistDetailViewModel`, `ItemSheetController` |
| Attachment added / load failed | `ItemSheetController`, `AttachmentMaterialize` |
| `separate_completed_toggled` | `ChecklistDetailViewModel` |
| Inbox quick add, task moved, Inbox created | `InboxViewModel`, `TodayViewModel`, `EnsureInboxUseCase` (shared; the facade calls the repository) |
| Navigation taps, AI entry tapped | `App.kt`, `InboxViewModel`, `TodayViewModel`, `TemplatesViewModel` |
| Template previewed, update feed action, language selected, chat closed | the ViewModel of each screen |
| Telegram connect / linked / unlinked, reminder channel, promo | `TelegramViewModel`, `TelegramLinkClaimHandler`, `ReminderDeliveryChannelController` |

## Approach

Move the event into the shared use case that both apps call where one exists; otherwise send it from
the facade command, with the same `AnalyticsEvents` constants. Do not send from React components,
except for what only the UI knows (a screen or a dialog became visible).
