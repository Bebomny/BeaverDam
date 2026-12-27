import { error, isHttpError, json, type RequestHandler } from '@sveltejs/kit';
import { backendFetch, throwBackendError } from '$lib/server/backend';

export const POST: RequestHandler = async ({ request, locals, fetch }) => {
	if (!locals.isAdmin || !locals.userEmail) {
		throw error(403, 'Forbidden');
	}

	const { seriesId, anilistId } = await request.json();

	if (!seriesId || !anilistId) {
		throw error(400, 'Missing seriesId or anilistId');
	}

	try {
		const response = await backendFetch(
			`/api/watchpost/series/${seriesId}/metadata/anilist/${anilistId}`,
			{
				method: 'POST',
				userEmail: locals.userEmail,
				headers: {
					'Content-Type': 'application/json'
				},
				fetch
			}
		);

		if (!response.ok) {
			await throwBackendError(response, 'Backend failed to assign anilist ID');
		}

		return json({ success: true });
	} catch (err) {
		if (isHttpError(err)) {
			throw err;
		}
		console.error('BFF fetch error on manual assignment:', err);
		throw error(500, 'Internal Server Error connecting to backend');
	}
};
