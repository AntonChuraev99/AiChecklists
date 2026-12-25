// Splits one project fill into what the project view draws: folder groups, top-level tasks, and —
// when the list separates completed tasks (the default) — one Completed section at the end.

import type { FolderDto, ProjectViewDto, TaskDto } from '../../../data/contract';

export interface FolderGroup {
  folder: FolderDto;
  tasks: TaskDto[];
  openCount: number;
}

export interface ProjectGroups {
  folders: FolderGroup[];
  loose: TaskDto[];
  completed: TaskDto[];
  checkedCount: number;
  totalCount: number;
}

export function groupProject(view: Pick<ProjectViewDto, 'folders' | 'tasks'>, separateCompleted: boolean): ProjectGroups {
  const folderIds = new Set(view.folders.map((f) => f.id));
  const inPlace = separateCompleted ? view.tasks.filter((t) => !t.checked) : view.tasks;
  const folders = view.folders.map((folder) => {
    const tasks = inPlace.filter((t) => t.folderId === folder.id);
    const all = view.tasks.filter((t) => t.folderId === folder.id);
    return { folder, tasks, openCount: all.filter((t) => !t.checked).length };
  });
  // A task whose folder no longer exists is shown at the top level rather than lost.
  const loose = inPlace.filter((t) => t.folderId === null || !folderIds.has(t.folderId));
  const completed = separateCompleted ? view.tasks.filter((t) => t.checked) : [];
  const checkedCount = view.tasks.filter((t) => t.checked).length;
  return { folders, loose, completed, checkedCount, totalCount: view.tasks.length };
}
