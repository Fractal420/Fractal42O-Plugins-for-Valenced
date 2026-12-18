import { getModules } from '@valenced/modules/finders'
import { withProps } from '@valenced/modules/finders/filters'
import { after, instead } from '@valenced/patcher'
import SettingsComponent from './settings'
import type { Settings } from './settings'

interface PremiumIcon {
	isPremium?: boolean
	is_premium?: boolean
}

interface AppIconTypes {
	FreemiumAppIconIds?: unknown
	MasterAppIconIds?: unknown
}

interface AppIconUtils {
	getIcons?(...args: unknown[]): unknown
	getOfficialAlternateIcons?(...args: unknown[]): unknown
	getLimitedAlternateIcons?(...args: unknown[]): unknown
	getIconById?(...args: unknown[]): unknown
	[key: string]: unknown
}

interface ProductCatalog {
	canUserUse?(...args: unknown[]): unknown
	APP_ICONS?: unknown
	[key: string]: unknown
}

/** Clears Nitro flags on one icon or on a list of icons. */
function makeFree<T>(icons: T): T {
	if (!Array.isArray(icons)) {
		if (icons && typeof icons === 'object') {
			try {
				const target = icons as PremiumIcon
				target.isPremium = false
				target.is_premium = false
			} catch {}
		}
		return icons
	}

	for (const icon of icons) {
		if (icon && typeof icon === 'object') {
			try {
				const target = icon as PremiumIcon
				target.isPremium = false
				target.is_premium = false
			} catch {}
		}
	}

	return icons
}

export default plugin<{ jsonStorage: Settings }>({
	jsonStorage: { load: true, default: {} },
	start({ cleanup, logger }) {
		let foundCatalog = false
		let foundIcons = false
		let foundTypes = false

		// AppIconTypes: FreemiumAppIconIds lists the icons free users can pick.
		cleanup(
			getModules(
				withProps<AppIconTypes>('MasterAppIconIds'),
				(types: AppIconTypes) => {
					foundTypes = true
					const original = types.FreemiumAppIconIds
					try {
						types.FreemiumAppIconIds = types.MasterAppIconIds
					} catch {}
					makeFree(types.FreemiumAppIconIds)
					cleanup(() => {
						try {
							types.FreemiumAppIconIds = original
						} catch {}
					})
				},
			),
		)

		// AppIconUtils: every call that returns icons must return them with no premium flag.
		cleanup(
			getModules(
				withProps<any>('getIcons', 'getOfficialAlternateIcons'),
				(utils: AppIconUtils) => {
					foundIcons = true

					if (typeof utils.getIcons === 'function') {
						cleanup(
							after(utils as any, 'getIcons', (icons: unknown) =>
								makeFree(icons),
							),
						)
						try {
							makeFree(utils.getIcons())
						} catch {}
					}

					if (typeof utils.getOfficialAlternateIcons === 'function') {
						cleanup(
							after(
								utils as any,
								'getOfficialAlternateIcons',
								(icons: unknown) => makeFree(icons),
							),
						)
						try {
							makeFree(utils.getOfficialAlternateIcons())
						} catch {}
					}

					if (typeof utils.getLimitedAlternateIcons === 'function') {
						cleanup(
							after(
								utils as any,
								'getLimitedAlternateIcons',
								(icons: unknown) => makeFree(icons),
							),
						)
					}

					if (typeof utils.getIconById === 'function') {
						cleanup(
							after(utils as any, 'getIconById', (icon: unknown) =>
								makeFree(icon),
							),
						)
					}
				},
			),
		)

		// ProductCatalog: Discord checks the APP_ICONS entitlement here again
		// when premium state refreshes. Without this, the icon reverts to default.
		cleanup(
			getModules(withProps<any>('canUserUse'), (catalog: ProductCatalog) => {
				if (typeof catalog.canUserUse !== 'function') return

				foundCatalog = true
				cleanup(
					instead(
						catalog as any,
						'canUserUse',
						function (this: ProductCatalog, args: unknown[], original: any) {
							if (
								catalog.APP_ICONS !== undefined &&
								args[0] === catalog.APP_ICONS
							) {
								return true
							}
							return Reflect.apply(original, this, args)
						},
					),
				)
			}),
		)

		// Extra gates some Discord versions use for app icons.
		for (const method of [
			'canUseAppIcons',
			'canUseCustomAppIcons',
			'isAppIconAvailable',
		]) {
			cleanup(
				getModules(withProps(method), (module: Record<string, unknown>) => {
					if (typeof module[method] !== 'function') return
					cleanup(instead(module as any, method, () => true))
				}),
			)
		}

		// Constants and lists that can hold premium flags.
		cleanup(
			getModules(
				withProps<any>('OFFICIAL_ALTERNATE_ICONS'),
				(constants: Record<string, unknown>) => {
					try {
						const icons = constants.OFFICIAL_ALTERNATE_ICONS
						makeFree(typeof icons === 'function' ? icons() : icons)
						if (Array.isArray(constants.ICONS)) makeFree(constants.ICONS)
					} catch {}
				},
			),
		)

		logger?.log?.(
			`Free App Icons: types=${foundTypes} utils=${foundIcons} catalog=${foundCatalog}`,
		)
	},
	SettingsComponent,
})
