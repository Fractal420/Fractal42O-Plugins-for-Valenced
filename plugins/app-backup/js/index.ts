import SettingsComponent from './settings'

export default plugin({
	start({ logger }) {
		logger?.log?.('App Backup: ready')
	},
	SettingsComponent,
})
