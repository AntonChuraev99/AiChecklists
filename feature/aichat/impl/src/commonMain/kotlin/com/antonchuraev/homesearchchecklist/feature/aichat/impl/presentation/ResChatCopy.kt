package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_choice_action_add
import aichecklists.core.designsystem.generated.resources.chat_choice_action_attach
import aichecklists.core.designsystem.generated.resources.chat_choice_action_complete
import aichecklists.core.designsystem.generated.resources.chat_choice_action_create
import aichecklists.core.designsystem.generated.resources.chat_choice_action_create_items
import aichecklists.core.designsystem.generated.resources.chat_choice_action_delete
import aichecklists.core.designsystem.generated.resources.chat_choice_action_move
import aichecklists.core.designsystem.generated.resources.chat_choice_action_set_reminder
import aichecklists.core.designsystem.generated.resources.chat_choice_apply_actions
import aichecklists.core.designsystem.generated.resources.chat_choice_cancel
import aichecklists.core.designsystem.generated.resources.chat_choice_create_from_file
import aichecklists.core.designsystem.generated.resources.chat_choice_edit
import aichecklists.core.designsystem.generated.resources.chat_choice_execute_all
import aichecklists.core.designsystem.generated.resources.chat_choice_execute_one
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_add
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_attach
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_complete
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_create
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_default
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_delete
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_move
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_set_reminder
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_undo
import aichecklists.core.designsystem.generated.resources.chat_choice_move_reminders
import aichecklists.core.designsystem.generated.resources.chat_choice_move_to_list
import aichecklists.core.designsystem.generated.resources.chat_choice_other
import aichecklists.core.designsystem.generated.resources.chat_choice_undo
import aichecklists.core.designsystem.generated.resources.chat_choice_which_list
import aichecklists.core.designsystem.generated.resources.chat_choice_which_list_truncated
import aichecklists.core.designsystem.generated.resources.chat_object_file_a11y
import aichecklists.core.designsystem.generated.resources.chat_object_item_a11y
import aichecklists.core.designsystem.generated.resources.chat_object_name_a11y
import aichecklists.core.designsystem.generated.resources.chat_object_time_a11y
import aichecklists.core.designsystem.generated.resources.chat_plan_title
import aichecklists.core.designsystem.generated.resources.chat_preview_checklist_label
import aichecklists.core.designsystem.generated.resources.chat_preview_files_count
import aichecklists.core.designsystem.generated.resources.chat_question_add
import aichecklists.core.designsystem.generated.resources.chat_question_attach
import aichecklists.core.designsystem.generated.resources.chat_question_complete
import aichecklists.core.designsystem.generated.resources.chat_question_create
import aichecklists.core.designsystem.generated.resources.chat_question_delete
import aichecklists.core.designsystem.generated.resources.chat_question_set_reminder
import aichecklists.core.designsystem.generated.resources.inbox_checklist_name
import aichecklists.core.designsystem.generated.resources.inbox_reminder_time_in_past
import aichecklists.core.designsystem.generated.resources.items_count
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatCopy
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatCopyKey
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/**
 * Android implementation of the [ChatCopy] port: Compose Resources.
 *
 * Tolerates the unit-test host, where `getString` throws ("Resources.getSystem not mocked"): it
 * degrades to a stable non-blank token ("…" / the bare count) so a choice block still builds with
 * the right structure — the same contract the ViewModel's old `choiceString` / `choicePlural` had.
 */
internal class ResChatCopy(private val logger: AppLogger) : ChatCopy {

    override suspend fun text(key: ChatCopyKey, vararg args: Any): String =
        runCatching { if (args.isEmpty()) getString(key.res) else getString(key.res, *args) }
            .getOrElse { e ->
                logger.warning(TAG, "text: resource resolution failed (test env?) — ${e.message}")
                "…"
            }

    override suspend fun itemsCount(count: Int): String =
        runCatching { getPluralString(Res.plurals.items_count, count, count) }
            .getOrElse { e ->
                logger.warning(TAG, "itemsCount: resource resolution failed (test env?) — ${e.message}")
                count.toString()
            }

    private companion object {
        const val TAG = "ChatViewModel"

        /** Exhaustive: a new [ChatCopyKey] does not compile until it is mapped. */
        val ChatCopyKey.res: StringResource
            get() = when (this) {
                ChatCopyKey.QuestionAdd -> Res.string.chat_question_add
                ChatCopyKey.QuestionDelete -> Res.string.chat_question_delete
                ChatCopyKey.QuestionComplete -> Res.string.chat_question_complete
                ChatCopyKey.QuestionCreate -> Res.string.chat_question_create
                ChatCopyKey.QuestionSetReminder -> Res.string.chat_question_set_reminder
                ChatCopyKey.QuestionAttach -> Res.string.chat_question_attach
                ChatCopyKey.MoveReminders -> Res.string.chat_choice_move_reminders
                ChatCopyKey.CreateFromFile -> Res.string.chat_choice_create_from_file
                ChatCopyKey.ApplyActions -> Res.string.chat_choice_apply_actions
                ChatCopyKey.PlanTitle -> Res.string.chat_plan_title
                ChatCopyKey.WhichList -> Res.string.chat_choice_which_list
                ChatCopyKey.WhichListTruncated -> Res.string.chat_choice_which_list_truncated
                ChatCopyKey.ActionAdd -> Res.string.chat_choice_action_add
                ChatCopyKey.ActionDelete -> Res.string.chat_choice_action_delete
                ChatCopyKey.ActionComplete -> Res.string.chat_choice_action_complete
                ChatCopyKey.ActionCreate -> Res.string.chat_choice_action_create
                ChatCopyKey.ActionCreateItems -> Res.string.chat_choice_action_create_items
                ChatCopyKey.ActionSetReminder -> Res.string.chat_choice_action_set_reminder
                ChatCopyKey.ActionMove -> Res.string.chat_choice_action_move
                ChatCopyKey.ActionAttach -> Res.string.chat_choice_action_attach
                ChatCopyKey.ExecutingAdd -> Res.string.chat_choice_executing_add
                ChatCopyKey.ExecutingDelete -> Res.string.chat_choice_executing_delete
                ChatCopyKey.ExecutingComplete -> Res.string.chat_choice_executing_complete
                ChatCopyKey.ExecutingCreate -> Res.string.chat_choice_executing_create
                ChatCopyKey.ExecutingSetReminder -> Res.string.chat_choice_executing_set_reminder
                ChatCopyKey.ExecutingMove -> Res.string.chat_choice_executing_move
                ChatCopyKey.ExecutingAttach -> Res.string.chat_choice_executing_attach
                ChatCopyKey.ExecutingDefault -> Res.string.chat_choice_executing_default
                ChatCopyKey.ExecutingUndo -> Res.string.chat_choice_executing_undo
                ChatCopyKey.Edit -> Res.string.chat_choice_edit
                ChatCopyKey.Cancel -> Res.string.chat_choice_cancel
                ChatCopyKey.Other -> Res.string.chat_choice_other
                ChatCopyKey.Undo -> Res.string.chat_choice_undo
                ChatCopyKey.MoveToList -> Res.string.chat_choice_move_to_list
                ChatCopyKey.ExecuteAll -> Res.string.chat_choice_execute_all
                ChatCopyKey.ExecuteOne -> Res.string.chat_choice_execute_one
                ChatCopyKey.PreviewFilesCount -> Res.string.chat_preview_files_count
                ChatCopyKey.PreviewChecklistLabel -> Res.string.chat_preview_checklist_label
                ChatCopyKey.ObjectItemA11y -> Res.string.chat_object_item_a11y
                ChatCopyKey.ObjectNameA11y -> Res.string.chat_object_name_a11y
                ChatCopyKey.ObjectTimeA11y -> Res.string.chat_object_time_a11y
                ChatCopyKey.ObjectFileA11y -> Res.string.chat_object_file_a11y
                ChatCopyKey.ReminderTimeInPast -> Res.string.inbox_reminder_time_in_past
                ChatCopyKey.InboxName -> Res.string.inbox_checklist_name
            }
    }
}
