---
title: "A list deleted while the network fails comes back"
date: 2026-12-30
type: backlog
status: ready
severity: high
effort: S
why_not_now: older than the night polish; found by reading the code, not reported by anyone, and the merge was already full
modules: [feature/checklist/data]
keywords: [sync, PENDING_DELETE, pushPendingChanges, deleteChecklist, AppResult ignored, deleted list returns]
project: gisti-ai-checklists
---

# A list deleted while the network fails comes back

`SyncRepositoryImpl.pushPendingChanges` calls `firestoreDataSource.deleteChecklist(uid, cid)` and drops its `AppResult`. The next line,
`checklistDao.deleteById(entity.id)`, runs either way. If the cloud delete failed, the local mark that the list is to be deleted is gone,
the document stays in the cloud, and the next download brings the list back.

Fix: keep the `PENDING_DELETE` row when the result is an error, log it, and let the next push try again. Red test first: a failing
delete leaves the row, a later push removes both.
