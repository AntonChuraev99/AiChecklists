package com.antonchuraev.homesearchchecklist.feature.aichat.impl.session

/**
 * Port: the chat UI copy the session controller needs (choice questions, chip labels, loading
 * labels, a11y descriptions of object rows).
 *
 * The controller is Compose-free and runs on every platform, so it never touches Compose
 * Resources. It names WHAT to say with a [ChatCopyKey] and the presentation resolves it: Android
 * through `getString(Res.string.*)` (`ResChatCopy` in `:feature:aichat:impl`), the React web app
 * through its i18n table keyed by [ChatCopyKey.resName]. Resolution stays where it was in the
 * ViewModel (inside the turn, before the state write), so the ordering contract of the chat — every
 * suspend value is read BEFORE `pendingChoice` lands — is unchanged.
 *
 * Implementations must never throw: a missing resource degrades to a stable placeholder ("…" for
 * text, the bare number for a plural) and is logged.
 */
interface ChatCopy {
    /** The string for [key] with positional [args] (`%1$s`, `%2$s`, …). */
    suspend fun text(key: ChatCopyKey, vararg args: Any): String

    /** "8 items" — a plural, never "$n items" (Russian needs three forms). */
    suspend fun itemsCount(count: Int): String
}

/**
 * Every string resource the chat session controller can ask for. [resName] is the
 * `composeResources` string name — the one key both Android and the web i18n table share.
 */
enum class ChatCopyKey(val resName: String) {
    // ── Questions (argument-less; the object rides in typed rows) ──
    QuestionAdd("chat_question_add"),
    QuestionDelete("chat_question_delete"),
    QuestionComplete("chat_question_complete"),
    QuestionCreate("chat_question_create"),
    QuestionSetReminder("chat_question_set_reminder"),
    QuestionAttach("chat_question_attach"),
    MoveReminders("chat_choice_move_reminders"),
    CreateFromFile("chat_choice_create_from_file"),
    ApplyActions("chat_choice_apply_actions"),

    /** The assistant's plan of several changes. */
    PlanTitle("chat_plan_title"),
    WhichList("chat_choice_which_list"),

    /** Args: shown count, total count. */
    WhichListTruncated("chat_choice_which_list_truncated"),

    // ── Primary chip verbs ──
    ActionAdd("chat_choice_action_add"),
    ActionDelete("chat_choice_action_delete"),
    ActionComplete("chat_choice_action_complete"),
    ActionCreate("chat_choice_action_create"),

    /** Args: the resolved [ChatCopy.itemsCount]. */
    ActionCreateItems("chat_choice_action_create_items"),
    ActionSetReminder("chat_choice_action_set_reminder"),
    ActionMove("chat_choice_action_move"),
    ActionAttach("chat_choice_action_attach"),

    // ── Loading labels of an executing chip ──
    ExecutingAdd("chat_choice_executing_add"),
    ExecutingDelete("chat_choice_executing_delete"),
    ExecutingComplete("chat_choice_executing_complete"),
    ExecutingCreate("chat_choice_executing_create"),
    ExecutingSetReminder("chat_choice_executing_set_reminder"),
    ExecutingMove("chat_choice_executing_move"),
    ExecutingAttach("chat_choice_executing_attach"),
    ExecutingDefault("chat_choice_executing_default"),
    ExecutingUndo("chat_choice_executing_undo"),

    // ── Secondary / escape chips ──
    Edit("chat_choice_edit"),
    Cancel("chat_choice_cancel"),
    Other("chat_choice_other"),
    Undo("chat_choice_undo"),

    /** The post-action chip label AND the MoveItem question ("Move to another list?"). */
    MoveToList("chat_choice_move_to_list"),
    ExecuteAll("chat_choice_execute_all"),

    /** The same button when the plan has one change. */
    ExecuteOne("chat_choice_execute_one"),

    // ── Object rows (value + a11y) ──
    /** Args: the files count. */
    PreviewFilesCount("chat_preview_files_count"),

    /** Args: the list name ("In checklist: Shopping"). */
    PreviewChecklistLabel("chat_preview_checklist_label"),
    ObjectItemA11y("chat_object_item_a11y"),
    ObjectNameA11y("chat_object_name_a11y"),
    ObjectTimeA11y("chat_object_time_a11y"),
    ObjectFileA11y("chat_object_file_a11y"),

    // ── Tool dispatcher (`ToolCallDispatcherImpl` in :shared) ──
    /** The refusal of a reminder time that has already passed. */
    ReminderTimeInPast("inbox_reminder_time_in_past"),

    /** Name of the system Inbox, where new items with no list named go. */
    InboxName("inbox_checklist_name"),
}
