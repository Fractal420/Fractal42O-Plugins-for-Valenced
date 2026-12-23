import { DEFAULTS } from '../defaults'
import type { ChatBubblesStorage } from '../types'

interface StorageLike {
	cache?: Partial<ChatBubblesStorage>
	get?(): Promise<Partial<ChatBubblesStorage> | undefined>
	subscribe?(listener: (data?: unknown) => void): (() => void) | void
}

let storage: StorageLike | undefined

export function setStorage(handle: StorageLike | undefined) {
	storage = handle
}

export function getStorage() {
	return storage
}

export function getSettings(): ChatBubblesStorage {
	return { ...DEFAULTS, ...(storage?.cache ?? {}) }
}

export { DEFAULTS }
