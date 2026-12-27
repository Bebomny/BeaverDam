import type { AnimeItemDetailsResult } from '$lib/types';
import type { PageServerLoad } from './$types';
import { backendFetch, throwBackendError } from '$lib/server/backend';

export const load: PageServerLoad = async ({ fetch, locals }) => {
	try {
		const response = await backendFetch(
			'/api/watchpost/latest?interesting=true&page=0&size=50',
			{
				method: 'GET',
				userEmail: locals.userEmail,
				headers: {
					'Content-Type': 'application/json'
				},
				fetch
			}
		);

		if (!response.ok) {
			await throwBackendError(response, 'Failed to fetch latest anime episodes');
		}

		const animeItems: AnimeItemDetailsResult[] = await response.json();

		return {
			animeItems
		};
	} catch (err) {
		console.error('Error fetching anime data:', err);
		return { animeItems: [] };
	}
};
