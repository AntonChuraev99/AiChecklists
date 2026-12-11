import { describe, expect, it } from 'vitest';
import { MockGistiStore } from '../../../data/mock/MockGistiStore';
import type { ProjectViewDto } from '../../../data/contract';
import { groupProject } from './groupProject';

function tripView(): ProjectViewDto {
  let view: ProjectViewDto | undefined;
  new MockGistiStore().subscribeProject(2, null, (v) => (view = v), () => {})();
  return view!;
}

describe('groupProject', () => {
  it('moves checked tasks into one Completed section when the list separates them', () => {
    const groups = groupProject(tripView(), true);
    expect(groups.folders.map((f) => [f.folder.text, f.tasks.map((t) => t.id), f.openCount])).toEqual([
      ['Documents', ['bt-2', 'bt-3'], 2],
      ['Tech', ['bt-4', 'bt-6'], 2],
      ['Clothes', ['bt-7', 'bt-9'], 2],
    ]);
    expect(groups.completed.map((t) => t.id)).toEqual(['bt-1', 'bt-5', 'bt-8']);
    expect([groups.checkedCount, groups.totalCount]).toEqual([3, 9]);
  });

  it('keeps checked tasks in place when the list does not separate them', () => {
    const groups = groupProject(tripView(), false);
    expect(groups.folders[0]!.tasks.map((t) => t.id)).toEqual(['bt-1', 'bt-2', 'bt-3']);
    expect(groups.completed).toEqual([]);
  });

  it('shows a task whose folder is gone at the top level instead of losing it', () => {
    const view = tripView();
    const orphan = { ...view.tasks[0]!, id: 'orphan', checked: false, folderId: 'f-deleted' };
    const groups = groupProject({ folders: view.folders, tasks: [...view.tasks, orphan] }, true);
    expect(groups.loose.map((t) => t.id)).toEqual(['orphan']);
  });
});
