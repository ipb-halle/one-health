import { makeAutoObservable, runInAction } from 'mobx';
import { httpRequest } from '@/core/api/http/http-client';

export class FeatureFlagStore {
    documentUploadEnabled = false;
    private loadPromise: Promise<void> | null = null;

    constructor() {
        makeAutoObservable(this);
    }

    load(): Promise<void> {
        if (this.loadPromise) {
            return this.loadPromise;
        }

        this.loadPromise = (async () => {
            try {
                const data = await httpRequest<{ enabled: boolean }>(
                    '/api/features/document-upload',
                );

                runInAction(() => {
                    this.documentUploadEnabled = data.enabled;
                });
            } catch {
                runInAction(() => {
                    this.documentUploadEnabled = false;
                });
            }
        })();

        return this.loadPromise;
    }
}
