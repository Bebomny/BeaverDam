import type { PageServerLoad } from './$types';
import type { MonitoredGuildResult } from '$lib/types';
import { backendFetch, throwBackendError } from '$lib/server/backend';

export const load: PageServerLoad = async ({ fetch }) => {
	try {
		const response = await backendFetch('/api/analytics/monitoredguilds', { fetch });

		if (!response.ok) {
			await throwBackendError(response, 'Failed to fetch guilds');
		}

		const monitoredGuilds: MonitoredGuildResult[] = await response.json();

		return {
			monitoredGuilds
		};
	} catch (err) {
		console.error(err);
		return { monitoredGuilds: [] };
	}
};
