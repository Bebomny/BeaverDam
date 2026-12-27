import { error, isHttpError, json, type RequestHandler } from '@sveltejs/kit';
import { backendFetch, throwBackendError } from '$lib/server/backend';

export const GET: RequestHandler = async ({ url, locals, fetch }) => {
	if (!locals.isAdmin || !locals.userEmail) {
		throw error(403, 'Forbidden');
	}

	const searchQuery = url.searchParams.get('query') || '';

	if (!searchQuery || searchQuery.trim().length < 2) {
		return json([]);
	}

	try {
		const response = await backendFetch(
			`/api/watchpost/series/search?query=${encodeURIComponent(searchQuery.trim())}`,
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
			await throwBackendError(response, 'Backend search failed');
		}

		const results = await response.json();
		return json(results);
	} catch (err) {
		if (isHttpError(err)) {
			throw err;
		}
		console.error('BFF search proxy error: ', err);
		throw error(500, 'Internal Server Error during search');
	}
};
