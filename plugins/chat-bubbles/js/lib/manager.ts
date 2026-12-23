import { configureBubbles, hookBubbles, unhookBubbles } from '../native'
import { getSettings, getStorage } from './state'
import { buildNativeConfig } from './theme'
import type { PluginCleanupApi } from '@valenced/plugins/types'
import type { ChatBubblesStorage } from '../types'

const APPEARANCE_EVENTS = [
	'CACHE_LOADED',
	'SELECTIVELY_SYNCED_USER_SETTINGS_UPDATE',
	'THEME_UPDATE',
]

export function updateBubbleAppearance(settings?: ChatBubblesStorage) {
	try {
		void configureBubbles(buildNativeConfig(settings ?? getSettings()))
	} catch (e) {
		console.error('[ChatBubbles] bubbles.configure failed:', e)
	}
}

export function startBubbles(cleanup: PluginCleanupApi) {
	let stop = () => {}

	void (async () => {
		try {
			await new Promise(r => setTimeout(r, 0))

			const hooked = await hookBubbles()
			if (hooked === null) return
			if (!hooked) {
				console.warn('[ChatBubbles] native hook did not install')
			}

			const subs: Array<() => void> = []

			const rev = (globalThis as { valenced?: any }).valenced
			const dispatcher =
				rev?.discord?.common?.flux?.Dispatcher ?? rev?.discord?.flux?.Dispatcher
			if (dispatcher?.subscribe) {
				for (const event of APPEARANCE_EVENTS) {
					dispatcher.subscribe(event, updateBubbleAppearance)
					subs.push(() => {
						try {
							dispatcher.unsubscribe(event, updateBubbleAppearance)
						} catch {}
					})
				}
			}

			const storage = getStorage()
			if (storage?.subscribe) {
				subs.push(
					storage.subscribe(() => {
						updateBubbleAppearance()
					}) ?? (() => {}),
				)
			}

			stop = () => {
				for (const un of subs) {
					try {
						un()
					} catch {}
				}
				void unhookBubbles().catch(() => {})
			}

			updateBubbleAppearance()
		} catch (err) {
			console.warn('[ChatBubbles] startBubbles error:', err)
		}
	})()

	cleanup(() => {
		try {
			stop()
		} catch {}
	})
}
