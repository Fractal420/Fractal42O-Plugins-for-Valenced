import { configureBubbles, hookBubbles, unhookBubbles } from '../native'
import { getSettings, getStorage } from './state'
import { buildNativeConfig } from './theme'
import type { PluginCleanupApi } from '@valenced/plugins/types'
import type { ChatBubblesStorage, NativeBubbleConfig } from '../types'

const APPEARANCE_EVENTS = [
	'CACHE_LOADED',
	'SELECTIVELY_SYNCED_USER_SETTINGS_UPDATE',
	'THEME_UPDATE',
]

let configureFailures = 0
let configureRetry: ReturnType<typeof setTimeout> | null = null

function scheduleConfigureRetry() {
	if (configureRetry || configureFailures > 6) return
	const delay = 300 * configureFailures
	configureRetry = setTimeout(() => {
		configureRetry = null
		updateBubbleAppearance()
	}, delay)
}

export function updateBubbleAppearance(settings?: ChatBubblesStorage) {
	let config: NativeBubbleConfig
	try {
		config = buildNativeConfig(settings ?? getSettings())
	} catch (e) {
		console.error('[ChatBubbles] config build failed:', e)
		return
	}
	void configureBubbles(config)
		.then(ok => {
			if (ok === null) {
				configureFailures += 1
				scheduleConfigureRetry()
			} else {
				configureFailures = 0
			}
		})
		.catch(e => {
			console.warn('[ChatBubbles] bubbles.configure failed:', e)
			configureFailures += 1
			scheduleConfigureRetry()
		})
}

export function startBubbles(cleanup: PluginCleanupApi) {
	let stop = () => {}

	void (async () => {
		try {
			const subs: Array<() => void> = []

			const storage = getStorage()
			if (storage?.subscribe) {
				subs.push(
					storage.subscribe(() => {
						configureFailures = 0
						updateBubbleAppearance()
					}) ?? (() => {}),
				)
			}

			if (storage && !storage.cache && typeof storage.get === 'function') {
				await Promise.race([
					storage.get().catch(() => undefined),
					new Promise(resolve => setTimeout(resolve, 1500)),
				])
			}

			await new Promise(r => setTimeout(r, 0))

			const hooked = await hookBubbles()
			if (hooked === null) {
				console.warn(
					'[ChatBubbles] native hook not ready; will retry configure',
				)
			} else if (!hooked) {
				console.warn('[ChatBubbles] native hook did not install')
			}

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

			stop = () => {
				if (configureRetry) {
					clearTimeout(configureRetry)
					configureRetry = null
				}
				configureFailures = 0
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
