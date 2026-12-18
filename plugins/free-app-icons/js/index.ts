import { lookupModule } from '@valenced/modules/finders'
import { withProps } from '@valenced/modules/finders/filters'
import { after, instead } from '@valenced/patcher'

interface PremiumIcon {
	isPremium?: boolean
	is_premium?: boolean
}

/** Clears Nitro flags on an icon or on a list of icons. */
function makeFree<T>(icons: T): T {
	if (!Array.isArray(icons)) return icons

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

export default plugin({
	start({ cleanup, logger }) {
		const restore: (() => void)[] = []

		const [iconModule] = lookupModule(
			withProps('getOfficialAlternateIcons', 'getIcons'),
		) as unknown as [any]
		const [idModule] = lookupModule(
			withProps('FreemiumAppIconIds', 'MasterAppIconIds'),
		) as unknown as [any]
		const [constantsModule] = lookupModule(
			withProps('OFFICIAL_ALTERNATE_ICONS'),
		) as unknown as [any]

		if (iconModule) {
			try {
				makeFree(iconModule.getOfficialAlternateIcons?.())
				makeFree(iconModule.getIcons?.())
			} catch {}

			if (typeof iconModule.getOfficialAlternateIcons === 'function') {
				restore.push(
					instead(iconModule, 'getOfficialAlternateIcons', (_args, original) =>
						makeFree(original()),
					),
				)
			}

			if (typeof iconModule.getIcons === 'function') {
				restore.push(
					instead(iconModule, 'getIcons', (_args, original) =>
						makeFree(original()),
					),
				)
			}

			if (typeof iconModule.getIconById === 'function') {
				restore.push(
					after(iconModule, 'getIconById', (result: unknown) => {
						if (result && typeof result === 'object') {
							try {
								const target = result as PremiumIcon
								target.isPremium = false
								target.is_premium = false
							} catch {}
						}

						return result
					}),
				)
			}
		}

		if (idModule?.MasterAppIconIds) {
			const original = idModule.FreemiumAppIconIds
			try {
				idModule.FreemiumAppIconIds = idModule.MasterAppIconIds
			} catch {}
			restore.push(() => {
				try {
					idModule.FreemiumAppIconIds = original
				} catch {}
			})
		}

		if (constantsModule) {
			try {
				makeFree(
					typeof constantsModule.OFFICIAL_ALTERNATE_ICONS === 'function'
						? constantsModule.OFFICIAL_ALTERNATE_ICONS()
						: constantsModule.OFFICIAL_ALTERNATE_ICONS,
				)
				if (Array.isArray(constantsModule.ICONS))
					makeFree(constantsModule.ICONS)
			} catch {}
		}

		for (const method of [
			'canUseAppIcons',
			'canUseCustomAppIcons',
			'isAppIconAvailable',
		]) {
			try {
				const [module] = lookupModule(withProps(method)) as unknown as [any]
				if (module && typeof module[method] === 'function') {
					restore.push(instead(module, method, () => true))
				}
			} catch {}
		}

		logger?.log?.(
			`Free App Icons: iconModule=${!!iconModule} idModule=${!!idModule} constModule=${!!constantsModule}`,
		)

		cleanup(() => {
			for (const undo of restore) {
				try {
					undo()
				} catch {}
			}
		})
	},
})
