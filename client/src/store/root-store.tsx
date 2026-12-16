import { Instance, types } from 'mobx-state-tree';
import { GeneralSearchStore } from '../features/search/general-search/general-search-store';
import { HistorySearchStore } from '../features/search/search-history/history-search-store';
import { ScreenDeviceStore } from './ScreenDeviceStore';
import { EntityDetailStore } from './EntityDetailStore';
import { TutorialStore } from './TutorialStore';
import { WarningStore } from './WarningStore';
import { NeighborhoodExplorerStore } from './NeighborhoodExplorerStore';
import { AuthStore } from './AuthStore';
import { FeatureFlagStore } from './FeatureFlagStore';

export const RootStore = types
    .model('RootStore', {
        generalSearchStore: types.optional(GeneralSearchStore, {}),
        historySearchStore: types.optional(HistorySearchStore, {}),
        screenDeviceStore: types.optional(ScreenDeviceStore, {}),
        entityDetailStore: types.optional(EntityDetailStore, {}),
        tutorialStore: types.optional(TutorialStore, {}),
        warningStore: types.optional(WarningStore, {}),
        neighborhoodExplorerStore: types.optional(NeighborhoodExplorerStore, {}),
        authStore: types.optional(AuthStore, {}),
    })
    .volatile(() => ({
        featureFlagStore: new FeatureFlagStore(),
    }));

export interface IRootStore extends Instance<typeof RootStore> { }