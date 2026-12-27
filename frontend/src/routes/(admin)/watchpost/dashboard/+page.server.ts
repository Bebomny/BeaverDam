import type { PageServerLoad } from './$types';
import { backendFetch } from '$lib/server/backend';

export const load: PageServerLoad = async ({ fetch, locals }) => {
	const requestOptions = {
		method: 'GET',
		userEmail: locals.userEmail,
		headers: {
			'Content-Type': 'application/json'
		},
		fetch
	};

	try {
		const [
			unsubmittedSeriesResponse,
			missingMetadataResponse,
			statsResponse,
			latestSeriesResponse
		] = await Promise.all([
			backendFetch('/api/watchpost/series/latest?unsubmitted=true&page=0&size=50', requestOptions),
			backendFetch('/api/watchpost/series/missing-metadata?page=0&size=50', requestOptions),
			backendFetch('/api/watchpost/stats', requestOptions),
			backendFetch('/api/watchpost/series/latest?unsubmitted=false&page=0&size=5', requestOptions)
		]);

		if (
			!unsubmittedSeriesResponse.ok ||
			!missingMetadataResponse.ok ||
			!statsResponse.ok ||
			!latestSeriesResponse.ok
		) {
			throw new Error(`Failed to fetch dashboard data. Statuses: 
                ${unsubmittedSeriesResponse.status}, ${missingMetadataResponse.status}, ${statsResponse.status}, ${latestSeriesResponse.status}`);
		}

		const [unsubmittedShowSeries, showSeriesWithoutMetadata, stats, latestShowSeries] =
			await Promise.all([
				unsubmittedSeriesResponse.json(),
				missingMetadataResponse.json(),
				statsResponse.json(),
				latestSeriesResponse.json()
			]);

		return {
			unsubmittedShowSeries,
			showSeriesWithoutMetadata,
			stats,
			latestShowSeries
		};
	} catch (err) {
		console.error('Anime Dashboard load error:', err);

		return {
			unsubmittedShowSeries: [],
			showSeriesWithoutMetadata: [],
			stats: {
				interestingEpisodesPastWeek: -1,
				newEpisodesThisSeason: -1,
				totalEpisodesToday: -1,
				newSeriesThisSeason: -1,
				totalEpisodes: -1,
				totalInterestingEpisodes: -1,
				totalShowSeries: -1,
				totalInterestingShowSeries: 1
			},
			latestShowSeries: []
		};
	}
};
