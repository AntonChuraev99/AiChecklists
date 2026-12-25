// TemplatesPort: the bundled template catalog, the very file Android reads
// (`:feature:create` composeResources/files/templates.json). Vite emits it as a hashed static asset
// (`?url`), so it is fetched on demand instead of sitting in the JS bundle, and there is no copy to
// drift from the source.
import templatesUrl from '../../../../../feature/create/src/commonMain/composeResources/files/templates.json?url';
import { TemplatesPort } from 'gisti-shared';

export class StaticTemplatesPort implements TemplatesPort {
  readonly [TemplatesPort.Symbol] = true as const;

  constructor(private readonly url: string = templatesUrl) {}

  async readTemplatesJson(): Promise<string> {
    const response = await fetch(this.url);
    if (!response.ok) throw new Error(`templates.json: HTTP ${response.status}`);
    return response.text();
  }
}
